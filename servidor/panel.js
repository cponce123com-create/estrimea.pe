const $ = (id) => document.getElementById(id);
let datos = null;

async function pide(ruta, cuerpo) {
  const r = await fetch(ruta, cuerpo === undefined ? {} : { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(cuerpo) });
  const j = await r.json().catch(() => ({}));
  if (r.status === 401) muestra(false);
  if (!r.ok) throw new Error(j.error || "No se pudo conectar. Intenta de nuevo.");
  return j;
}

function muestra(dentro) {
  $("puerta").hidden = dentro;
  $("panel").hidden = !dentro;
  $("salir").hidden = !dentro;
}

let reloj;
function nota(t) {
  $("nota").textContent = t;
  $("nota").hidden = false;
  clearTimeout(reloj);
  reloj = setTimeout(() => ($("nota").hidden = true), 3500);
}

const fecha = (t) => new Date(t).toLocaleString("es-PE", { timeZone: "America/Lima", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit", hour12: false });

function crea(tipo, texto, clase) {
  const e = document.createElement(tipo);
  if (texto) e.textContent = texto;
  if (clase) e.className = clase;
  return e;
}

function pintaPersonas() {
  const b = $("buscar").value.trim().toLowerCase().replace(/^@/, "");
  const l = datos.personas.filter((p) => p.usuario.toLowerCase().includes(b));
  const semana = datos.personas.filter((p) => Date.now() - new Date(p.ultima) < 7 * 86400000).length;
  $("cuantas").textContent = datos.personas.length ? `${datos.personas.length} en total, ${semana} la abrieron en los últimos 7 días` : "";
  $("lista").replaceChildren(...l.map((p) => {
    const f = crea("div", "", "persona");
    const d = crea("div");
    const s = crea("strong");
    const a = crea("a", "@" + p.usuario);
    a.href = "https://www.tiktok.com/@" + encodeURIComponent(p.usuario);
    a.target = "_blank";
    a.rel = "noreferrer";
    s.append(a);
    d.append(s);
    if (p.bloqueada) d.append(crea("span", "En pausa", "marca"));
    d.append(crea("p", `${p.siguio ? "Tocó «Seguir»" : "No pasó por «Seguir»"}. Entró el ${fecha(p.entro)}. Última vez: ${fecha(p.ultima)}.`));
    d.append(crea("p", `${p.modelo || "Celular desconocido"}, versión ${p.version || "?"}, ${p.veces} ${p.veces === 1 ? "uso" : "usos"}`));
    const c = crea("div", "", "botones");
    const pausa = crea("button", p.bloqueada ? "Permitir" : "Pausar");
    pausa.onclick = () => cambia(p, p.bloqueada ? "permitir" : "bloquear");
    const quita = crea("button", "Quitar");
    quita.onclick = () => confirm(`¿Quitar a @${p.usuario} de la lista? La app se le cerrará y necesitará un PIN para volver.`) && cambia(p, "quitar");
    c.append(pausa, quita);
    f.append(d, c);
    return f;
  }));
  if (!l.length) $("lista").append(crea("p", datos.personas.length ? "Nadie coincide con la búsqueda." : "Todavía no ha entrado nadie. Comparte la invitación para empezar."));
}

async function cambia(p, accion) {
  try { await pide(`/admin/datos/persona/${p.id}`, { accion }); await carga(); nota("Listo"); } catch (e) { nota(e.message); }
}

async function carga() {
  datos = await pide("/admin/datos");
  muestra(true);
  $("pin").textContent = datos.pin.slice(0, 4) + " " + datos.pin.slice(4);
  $("vence").textContent = `Sirve hasta el ${new Date(datos.vence - 60000).toLocaleString("es-PE", { timeZone: "America/Lima", weekday: "long", day: "numeric", month: "long", hour: "2-digit", minute: "2-digit", hour12: false })}. Quien ya entró no lo necesita más.`;
  for (const [k, v] of Object.entries(datos.ajustes)) if (k !== "potenciadores" && document.activeElement?.name !== k) $("ajustes").elements[k].value = k === "version" && v === "0" ? "" : v;
  const nombres = Object.fromEntries((datos.ajustes.potenciadores || "").split("\n").map((l) => l.split("\t")));
  for (const c of $("potenciadores").querySelectorAll("input")) if (document.activeElement !== c) c.value = nombres[c.name] || "";
  pintaPersonas();
}

$("puerta").onsubmit = async (e) => {
  e.preventDefault();
  $("error").hidden = true;
  try { await pide("/admin/entrar", { clave: $("clave").value }); $("clave").value = ""; await carga(); }
  catch (x) { $("error").textContent = x.message; $("error").hidden = false; }
};
$("salir").onclick = async () => { await pide("/admin/salir", {}); muestra(false); };
$("buscar").oninput = pintaPersonas;
$("copiar").onclick = async () => {
  const a = datos.ajustes;
  const t = `Te invito a usar Strimea.pe, la app que lee en voz alta los comentarios de tu live.\n` +
    (a.descarga ? `Descárgala: ${a.descarga}\n` : "") + `Tu PIN: ${datos.pin}\nSirve solo esta semana.`;
  try { await navigator.clipboard.writeText(t); nota("Invitación copiada"); } catch { nota("Tu navegador no deja copiar. El PIN es " + datos.pin); }
};
$("nuevo").onclick = async () => {
  if (!confirm("El PIN actual dejará de servir. Quien ya entró no se ve afectado. ¿Cambiarlo?")) return;
  try { await pide("/admin/datos/pin", {}); await carga(); nota("PIN cambiado"); } catch (e) { nota(e.message); }
};
$("ajustes").onsubmit = async (e) => {
  e.preventDefault();
  $("errorAjustes").hidden = true;
  try { await pide("/admin/datos/ajustes", Object.fromEntries(new FormData(e.target))); document.activeElement?.blur(); await carga(); nota("Guardado"); }
  catch (x) { $("errorAjustes").textContent = x.message; $("errorAjustes").hidden = false; }
};

$("potenciadores").onsubmit = async (e) => {
  e.preventDefault();
  try { await pide("/admin/datos/potenciadores", Object.fromEntries(new FormData(e.target))); document.activeElement?.blur(); await carga(); nota("Nombres guardados. Cada app los recibe al abrirse."); }
  catch (x) { nota(x.message); }
};

carga().catch(() => muestra(false));
