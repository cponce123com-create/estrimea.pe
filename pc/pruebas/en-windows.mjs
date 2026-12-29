/** Abre el .exe en Windows y revisa lo que solo se puede comprobar ahí: el motor de voz, el puerto 80 y el nombre para LIVE Studio. */
import { spawn } from 'node:child_process';
import path from 'node:path';
import fs from 'node:fs';
import os from 'node:os';
import { conecta } from '../src/enchufe.js';

const D = 'http://127.0.0.1:21500', H = { 'x-estrimea': '1' }, z = (ms) => new Promise((r) => setTimeout(r, ms));
const dice = (t) => console.log('::notice title=Windows::' + t), falla = (t) => { console.log('::error title=Windows::' + t); process.exitCode = 1; };
const p = spawn(path.resolve(process.argv[2]), [], { env: { ...process.env, ESTRIMEA_CALLADA: '1', ESTRIMEA_DATOS: fs.mkdtempSync(path.join(os.tmpdir(), 'Datos ñ ')) }, stdio: 'inherit' });
const abre = Date.now();
while (!(await fetch(D + '/api/hola').then((r) => r.ok, () => false))) { if (Date.now() - abre > 60000) { falla('El programa no abrió'); process.exit(); } await z(200); }
const tardo = Date.now() - abre, m = [], e = await conecta('ws://127.0.0.1:21500/ws', {});
const c = await conecta('ws://127.0.0.1:21500/ws?capa=todo', {});
e.alLlegar = c.alLlegar = (t) => m.push(JSON.parse(t));
const estado = () => m.filter((x) => x.t === 'estado').at(-1);
await fetch(D + '/api/regalos');
for (let i = 0; i < 120 && (!estado() || estado().voz.estado === 'cargando' || !estado().enlaces.studio); i++) await z(1000);
dice(`abre en ${tardo} ms; voz ${estado().voz.estado} ${estado().voz.motivo} a los ${Math.round((Date.now() - abre) / 1000)} s`);
if (estado().voz.estado !== 'lista') falla('Las voces no cargaron');
const s = estado().enlaces.studio?.todo;
if (!s) falla('No hay enlace para LIVE Studio'); else {
  const r = await fetch(s); dice(`enlace ${s} responde ${r.status}`); if (!r.ok) falla('El enlace no abre');
}
for (const id of ['n1', 'n100', 'sigue']) {
  const n = m.length; await fetch(D + '/api/prueba', { method: 'POST', headers: H, body: JSON.stringify({ id }) });
  let a; for (let i = 0; i < 50 && !(a = m.slice(n).find((x) => x.t === 'alerta')); i++) await z(100);
  const t = Date.now(), w = a?.voz ? await fetch(D + '/voz/' + a.voz) : null, b = w ? Buffer.from(await w.arrayBuffer()) : Buffer.alloc(0);
  dice(`${id}: «${a?.texto}» voz ${w?.status}, ${((b.length - 44) / 48000).toFixed(1)} s de audio generados en ${((Date.now() - t) / 1000).toFixed(1)} s`);
  if (w?.status !== 200 || b.length < 20000) falla('Sin voz en ' + id);
}
const pon = async (r2, c2) => { const r = await fetch(D + '/api/' + r2, { method: 'POST', headers: H, body: JSON.stringify(c2) }); if (!r.ok) falla(`${r2}: ${r.status}`); };
await pon('ajustes', { venta: { activa: true } }); await pon('negocio', { negocio: 'Dulce Lu', rubro: 'comida' }); await pon('varios', { texto: 'Mini donas 1.50: chocolate, vainilla' }); await pon('muestra', { id: 1 }); await pon('ruleta', {}); await pon('batalla', {});
await z(17000);
const vistos = m.filter((x) => ['dicho', 'ruleta'].includes(x.t)); let segundos = 0;
for (const v of vistos.flatMap((x) => x.voces)) { const r = await fetch(D + '/voz/' + v); if (r.ok) segundos += (await r.arrayBuffer()).byteLength / 48000; else falla('Sin voz en una frase del programa'); }
dice(`${vistos.length} frases de venta, ruleta y batalla, ${segundos.toFixed(1)} s de voz; producto en pantalla: ${m.findLast((x) => x.t === 'producto')?.producto?.nombre}; marcador: ${m.filter((x) => x.t === 'batalla' && x.activa).length} cambios`);
if (vistos.length < 4 || segundos < 6) falla('Faltan frases');
const g = await (await fetch(D + '/api/regalos')).json(); dice(`TikTok entregó ${g.regalos.length} regalos`);
await fetch(D + '/api/cierra', { method: 'POST', headers: H, body: '{}' });
const cerro = await Promise.race([new Promise((r) => p.once('exit', () => r(true))), z(8000)]); if (!cerro) { falla('No se cerró'); p.kill(); }
process.exit();
