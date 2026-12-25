import express from "express";
import pg from "pg";
import { createHash, createHmac, randomBytes, timingSafeEqual } from "node:crypto";
import { fileURLToPath } from "node:url";
import { pin, semana, vence } from "./pin.js";

const { DATABASE_URL, ADMIN_CLAVE, SECRETO, PORT = 3000 } = process.env;
for (const [n, v, min] of [["DATABASE_URL", DATABASE_URL, 1], ["ADMIN_CLAVE", ADMIN_CLAVE, 10], ["SECRETO", SECRETO, 24]]) {
  if (!v || v.length < min) {
    console.error(`Falta la variable ${n}` + (min > 1 ? ` o tiene menos de ${min} caracteres.` : "."));
    process.exit(1);
  }
}

const bd = new pg.Pool({ connectionString: DATABASE_URL, max: 5 });
bd.on("error", (e) => console.error("Base de datos:", e.message));

await bd.query(`
  CREATE TABLE IF NOT EXISTS personas (
    id SERIAL PRIMARY KEY,
    usuario TEXT NOT NULL,
    siguio BOOLEAN NOT NULL DEFAULT false,
    modelo TEXT NOT NULL DEFAULT '',
    version TEXT NOT NULL DEFAULT '',
    llave TEXT NOT NULL UNIQUE,
    entro TIMESTAMPTZ NOT NULL DEFAULT now(),
    ultima TIMESTAMPTZ NOT NULL DEFAULT now(),
    veces INTEGER NOT NULL DEFAULT 1,
    bloqueada BOOLEAN NOT NULL DEFAULT false
  );
  CREATE INDEX IF NOT EXISTS personas_usuario ON personas (lower(usuario));
  CREATE TABLE IF NOT EXISTS ajustes (clave TEXT PRIMARY KEY, valor TEXT NOT NULL);
`);

// ---------- Utilidades ----------

const huella = (t) => createHash("sha256").update(String(t)).digest("hex");
const iguales = (a, b) => timingSafeEqual(Buffer.from(huella(a)), Buffer.from(huella(b)));
const texto = (v, max) => (typeof v === "string" ? v : "").replace(/[\u0000-\u001f]/g, " ").trim().slice(0, max);

async function ajustes() {
  const { rows } = await bd.query("SELECT clave, valor FROM ajustes");
  return { seguir: "", equipo: "", version: "0", descarga: "", vuelta: "0", potenciadores: "", ...Object.fromEntries(rows.map((r) => [r.clave, r.valor])) };
}
const guarda = (clave, valor) =>
  bd.query("INSERT INTO ajustes VALUES ($1, $2) ON CONFLICT (clave) DO UPDATE SET valor = $2", [clave, String(valor)]);

/** Lo que la app necesita saber. Nunca incluye el PIN. */
const publico = ({ seguir, equipo, version, descarga, potenciadores }) => ({ seguir, equipo, version, descarga, potenciadores });

/** Cuenta fallos por dirección y en total, para que nadie pueda probar PIN tras PIN. */
class Freno {
  constructor(max, minutos, total) { Object.assign(this, { max, ms: minutos * 60_000, total, m: new Map() }); }
  #limpia() { const t = Date.now(); for (const [k, v] of this.m) if (v.hasta < t) this.m.delete(k); }
  frenado(ip) {
    this.#limpia();
    let suma = 0;
    for (const v of this.m.values()) suma += v.n;
    return (this.m.get(ip)?.n ?? 0) >= this.max || suma >= this.total;
  }
  fallo(ip) {
    const v = this.m.get(ip) ?? { n: 0, hasta: Date.now() + this.ms };
    v.n++;
    this.m.set(ip, v);
  }
}
const frenoPin = new Freno(6, 15, 300);
const frenoAdmin = new Freno(6, 15, 60);

// ---------- Aplicación ----------

const app = express();
app.set("trust proxy", 1);
app.disable("x-powered-by");
app.use((_, res, sigue) => {
  res.set({
    "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff", "X-Frame-Options": "DENY", "Referrer-Policy": "no-referrer",
    "Content-Security-Policy": "default-src 'none'; style-src 'unsafe-inline'; script-src 'self'; connect-src 'self'; form-action 'none'; base-uri 'none'; frame-ancestors 'none'",
  });
  sigue();
});
app.use(express.json({ limit: "10kb" }));

app.get("/salud", (_, res) => res.json({ bien: true }));
app.get("/api/config", async (_, res) => res.json(publico(await ajustes())));

app.post("/api/activar", async (req, res) => {
  const b = req.body ?? {};
  if (frenoPin.frenado(req.ip)) return res.status(429).json({ error: "Demasiados intentos. Espera 15 minutos y vuelve a probar." });
  const usuario = texto(b.usuario, 40).replace(/^@/, "");
  if (!/^[\p{L}\p{N}._]{2,40}$/u.test(usuario)) return res.status(400).json({ error: "Revisa tu usuario de TikTok." });
  const a = await ajustes();
  const n = semana(Date.now());
  if (!iguales(texto(b.pin, 8), pin(SECRETO, n, a.vuelta))) {
    frenoPin.fallo(req.ip);
    return res.status(403).json({ error: "Ese PIN no es válido. Cambia cada semana: pide el nuevo a quien te invitó." });
  }
  const { rowCount } = await bd.query("SELECT 1 FROM personas WHERE lower(usuario) = lower($1) AND bloqueada", [usuario]);
  if (rowCount) return res.status(403).json({ error: "Tu acceso está en pausa. Habla con quien administra la app." });
  if (a.seguir && String(b.siguio) !== "true") return res.status(400).json({ error: `Primero sigue a @${a.seguir}.` });
  const llave = randomBytes(32).toString("base64url");
  await bd.query("INSERT INTO personas (usuario, siguio, modelo, version, llave) VALUES ($1, $2, $3, $4, $5)",
    [usuario, String(b.siguio) === "true", texto(b.modelo, 60), texto(b.version, 12), huella(llave)]);
  res.json({ llave, ...publico(a) });
});

app.post("/api/abrir", async (req, res) => {
  const { rows } = await bd.query(
    "UPDATE personas SET ultima = now(), veces = veces + 1, version = $2 WHERE llave = $1 RETURNING bloqueada",
    [huella(texto(req.body?.llave, 100)), texto(req.body?.version, 12)]);
  // Una llave que ya no existe es de alguien a quien se quitó de la lista.
  if (!rows.length) return res.json({ bloqueo: "Quien administra la app quitó tu acceso. Escríbele si crees que es un error." });
  if (rows[0].bloqueada) return res.json({ bloqueo: "Quien administra la app puso tu acceso en pausa. Escríbele si crees que es un error." });
  res.json(publico(await ajustes()));
});

// ---------- Panel ----------

const HORAS = 12;
const firma = (t) => createHmac("sha256", SECRETO).update(`sesion:${huella(ADMIN_CLAVE)}:${t}`).digest("base64url");

function dentro(req) {
  const c = /(?:^|;\s*)sesion=(\d+)\.([\w-]+)/.exec(req.headers.cookie ?? "");
  return Boolean(c) && Number(c[1]) > Date.now() && iguales(c[2], firma(c[1]));
}
const galleta = (valor, segundos) =>
  `sesion=${valor}; Path=/; HttpOnly; SameSite=Strict; Max-Age=${segundos}${process.env.NODE_ENV === "production" ? "; Secure" : ""}`;

app.post("/admin/entrar", (req, res) => {
  if (frenoAdmin.frenado(req.ip)) return res.status(429).json({ error: "Demasiados intentos. Espera 15 minutos." });
  if (!iguales(typeof req.body?.clave === "string" ? req.body.clave : "", ADMIN_CLAVE)) {
    frenoAdmin.fallo(req.ip);
    return res.status(403).json({ error: "La clave no es correcta." });
  }
  const hasta = String(Date.now() + HORAS * 3_600_000);
  res.set("Set-Cookie", galleta(`${hasta}.${firma(hasta)}`, HORAS * 3600)).json({ bien: true });
});
app.post("/admin/salir", (_, res) => res.set("Set-Cookie", galleta("", 0)).json({ bien: true }));

app.use("/admin/datos", (req, res, sigue) => (dentro(req) ? sigue() : res.status(401).json({ error: "Vuelve a entrar." })));

app.get("/admin/datos", async (_, res) => {
  const a = await ajustes();
  const n = semana(Date.now());
  const { rows } = await bd.query(
    "SELECT id, usuario, siguio, modelo, version, entro, ultima, veces, bloqueada FROM personas ORDER BY entro DESC LIMIT 2000");
  res.json({ pin: pin(SECRETO, n, a.vuelta), vence: vence(n), ajustes: publico(a), personas: rows });
});
app.post("/admin/datos/pin", async (_, res) => {
  await guarda("vuelta", Number((await ajustes()).vuelta) + 1);
  res.json({ bien: true });
});
app.post("/admin/datos/ajustes", async (req, res) => {
  const b = req.body ?? {};
  const seguir = texto(b.seguir, 200).replace(/^(https?:\/\/)?(www\.)?tiktok\.com\//i, "").replace(/^@/, "").split(/[/?]/)[0];
  if (seguir && !/^[\p{L}\p{N}._]{2,40}$/u.test(seguir)) return res.status(400).json({ error: "Revisa el usuario que hay que seguir." });
  const enlaces = { equipo: texto(b.equipo, 500), descarga: texto(b.descarga, 500) };
  for (const u of Object.values(enlaces)) if (u && !(u.startsWith("https://") && URL.canParse(u))) return res.status(400).json({ error: "Los enlaces deben empezar con https://" });
  const version = texto(String(b.version ?? "0"), 6) || "0";
  if (!/^\d+$/.test(version)) return res.status(400).json({ error: "La versión es un número entero." });
  for (const [k, v] of Object.entries({ seguir, version, ...enlaces })) await guarda(k, v);
  res.json({ bien: true });
});
/** Los números son los que usa TikTok. La app los lee uno por línea: número, tabulación, nombre. */
const POTENCIADORES = [2, 3, 5, 12, 6, 7, 8, 10, 11];
app.post("/admin/datos/potenciadores", async (req, res) => {
  const b = req.body ?? {};
  const lineas = POTENCIADORES.map((n) => [n, texto(b[n], 40)]).filter(([, t]) => t);
  await guarda("potenciadores", lineas.map((l) => l.join("\t")).join("\n"));
  res.json({ bien: true });
});
app.post("/admin/datos/persona/:id", async (req, res) => {
  const id = Number(req.params.id);
  if (!Number.isInteger(id) || id < 1 || id > 2 ** 31 - 1) return res.status(400).json({ error: "Persona inválida." });
  const accion = req.body?.accion;
  // Se bloquea a la persona, no solo un celular: si reinstala, sigue en pausa.
  if (accion === "bloquear" || accion === "permitir") {
    await bd.query("UPDATE personas SET bloqueada = $2 WHERE lower(usuario) = (SELECT lower(usuario) FROM personas WHERE id = $1)", [id, accion === "bloquear"]);
  } else if (accion === "quitar") await bd.query("DELETE FROM personas WHERE id = $1", [id]);
  else return res.status(400).json({ error: "Acción inválida." });
  res.json({ bien: true });
});

const ruta = (n) => fileURLToPath(new URL(n, import.meta.url));
app.get("/", (_, res) => res.redirect("/admin"));
app.get("/admin", (_, res) => res.sendFile(ruta("./panel.html")));
app.get("/privacidad", (_, res) => res.sendFile(ruta("./privacidad.html")));
app.get("/admin/panel.js", (_, res) => res.sendFile(ruta("./panel.js")));

app.use((_, res) => res.status(404).json({ error: "No existe." }));
app.use((e, _req, res, _sigue) => {
  if (e.status && e.status < 500) return res.status(e.status).json({ error: "Los datos no son válidos." });
  console.error(e);
  res.status(500).json({ error: "El servidor tuvo un problema. Intenta en un momento." });
});

const s = app.listen(PORT, () => console.log(`Listo en el puerto ${PORT}`));
process.on("SIGTERM", () => s.close(() => bd.end().then(() => process.exit(0))));
