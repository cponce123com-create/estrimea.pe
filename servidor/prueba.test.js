// Prueba del servidor completo. Necesita una base de datos vacía en DATABASE_URL:  node --test
import test from "node:test";
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { pin, semana, vence } from "./pin.js";

const SECRETO = "secreto-de-prueba-largo-1234567890", ADMIN_CLAVE = "clave-de-prueba", PORT = "3977";
const U = `http://localhost:${PORT}`;
const pon = (r, b, h = {}) => fetch(U + r, { method: "POST", headers: { "Content-Type": "application/json", ...h }, body: JSON.stringify(b) });
const lunes = Date.UTC(2026, 11, 21, 5); // lunes 21 de diciembre de 2026, 00:00 en Lima

test("el PIN cambia los lunes a medianoche de Lima", () => {
  assert.equal(semana(lunes) - semana(lunes - 1), 1);
  assert.equal(semana(lunes + 7 * 86400000 - 1), semana(lunes));
  assert.equal(vence(semana(lunes)), lunes + 7 * 86400000);
  assert.match(pin(SECRETO, 5, "0"), /^\d{8}$/);
  assert.notEqual(pin(SECRETO, 5, "0"), pin(SECRETO, 6, "0"));
  assert.notEqual(pin(SECRETO, 5, "0"), pin(SECRETO, 5, "1"));
});

test("recorrido completo", async (t) => {
  const p = spawn("node", ["servidor.js"], { env: { ...process.env, SECRETO, ADMIN_CLAVE, PORT }, stdio: ["ignore", "pipe", "inherit"] });
  t.after(() => p.kill());
  await new Promise((r) => p.stdout.once("data", r));
  const ip = (n) => ({ "X-Forwarded-For": `10.0.0.${n}` });

  assert.match(await (await fetch(U + "/privacidad")).text(), /<h1>Privacidad/);
  assert.equal((await fetch(U + "/admin/datos")).status, 401);
  assert.equal((await pon("/admin/datos/pin", {})).status, 401);
  assert.equal((await fetch(U + "/admin/datos", { headers: { cookie: `sesion=${Date.now() + 1e6}.falsa` } })).status, 401);
  assert.equal((await pon("/admin/entrar", { clave: "otra" }, ip(1))).status, 403);
  const e = await pon("/admin/entrar", { clave: ADMIN_CLAVE }, ip(1));
  const g = e.headers.get("set-cookie");
  assert.match(g, /HttpOnly; SameSite=Strict/);
  const c = { cookie: g.split(";")[0] };
  assert.equal((await pon("/admin/datos/ajustes", { seguir: "@carlos", equipo: "javascript:alert(1)", descarga: "", version: "5" }, c)).status, 400);
  assert.equal((await pon("/admin/datos/ajustes", { seguir: "https://www.tiktok.com/@carlos.ponce?x=1", equipo: "https://vm.tiktok.com/abc", descarga: "", version: "6" }, c)).status, 200);
  assert.deepEqual(await (await fetch(U + "/api/config")).json(), { seguir: "carlos.ponce", equipo: "https://vm.tiktok.com/abc", version: "6", descarga: "", potenciadores: "" });
  assert.equal((await pon("/admin/datos/potenciadores", { 2: "los guantes" })).status, 401);
  assert.equal((await pon("/admin/datos/potenciadores", { 2: " los guantazos\t9 ", 3: "", 99: "x", 6: "el martillo\n5\tmalo" }, c)).status, 200);
  assert.equal((await (await fetch(U + "/api/config")).json()).potenciadores, "2\tlos guantazos 9\n6\tel martillo 5 malo");

  const datos = async () => (await fetch(U + "/admin/datos", { headers: c })).json();
  const d = await datos();
  const malo = d.pin === "00000000" ? "11111111" : "00000000";
  assert.equal((await pon("/api/activar", { usuario: "ana", pin: malo, siguio: "true" }, ip(2))).status, 403);
  assert.equal((await pon("/api/activar", { usuario: "<b>", pin: d.pin, siguio: "true" }, ip(2))).status, 400);
  assert.equal((await pon("/api/activar", { usuario: "ana", pin: d.pin, siguio: "false" }, ip(2))).status, 400);
  const r = await (await pon("/api/activar", { usuario: "@Ana.99", pin: d.pin, siguio: "true", modelo: "Xiaomi", version: "0.5" }, ip(2))).json();
  assert.ok(r.llave.length > 40);
  assert.equal((await (await pon("/api/abrir", { llave: r.llave, version: "0.6" })).json()).seguir, "carlos.ponce");
  assert.ok((await (await pon("/api/abrir", { llave: "inventada" })).json()).bloqueo);

  // Cambiar el PIN no afecta a quien ya entró.
  await pon("/admin/datos/pin", {}, c);
  const d2 = await datos();
  assert.notEqual(d2.pin, d.pin);
  assert.equal((await pon("/api/activar", { usuario: "beto", pin: d.pin, siguio: "true" }, ip(3))).status, 403);
  assert.ok(!(await (await pon("/api/abrir", { llave: r.llave })).json()).bloqueo);

  const ana = d2.personas.find((x) => x.usuario === "Ana.99");
  assert.equal(ana.version, "0.6"); assert.equal(ana.siguio, true); assert.equal(ana.llave, undefined);
  await pon(`/admin/datos/persona/${ana.id}`, { accion: "bloquear" }, c);
  assert.ok((await (await pon("/api/abrir", { llave: r.llave })).json()).bloqueo);
  assert.equal((await pon("/api/activar", { usuario: "ana.99", pin: d2.pin, siguio: "true" }, ip(4))).status, 403);
  await pon(`/admin/datos/persona/${ana.id}`, { accion: "permitir" }, c);
  assert.ok(!(await (await pon("/api/abrir", { llave: r.llave })).json()).bloqueo);
  await pon(`/admin/datos/persona/${ana.id}`, { accion: "quitar" }, c);
  assert.ok((await (await pon("/api/abrir", { llave: r.llave })).json()).bloqueo);

  // Después de varios fallos se frena, incluso con el PIN correcto.
  for (let i = 0; i < 6; i++) await pon("/api/activar", { usuario: "x1", pin: malo, siguio: "true" }, ip(5));
  assert.equal((await pon("/api/activar", { usuario: "x1", pin: d2.pin, siguio: "true" }, ip(5))).status, 429);
  assert.equal((await pon("/api/activar", { usuario: "caro", pin: d2.pin, siguio: "true" }, ip(6))).status, 200);
  assert.equal((await fetch(U + "/api/activar", { method: "POST", headers: { "Content-Type": "application/json" }, body: "{mal" })).status, 400);
  assert.equal((await fetch(U + "/servidor.js")).status, 404);
  assert.equal((await fetch(U + "/admin")).status, 200);
});
