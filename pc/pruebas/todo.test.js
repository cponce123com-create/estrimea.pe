import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { abreTikTok } from './tiktok-de-mentira.js';
import { conecta } from '../src/enchufe.js';
import { elige } from '../src/cerebro.js';
import { DE_SERIE } from '../src/datos.js';
import { limpiaUsuario, deJson } from '../src/live.js';
import { buscaNombre } from '../src/servidor.js';
import { paraVoz, tieneGroseria, nombreLimpio } from '../src/texto.js';

const aqui = path.dirname(new URL(import.meta.url).pathname), espera = (ms) => new Promise((r) => setTimeout(r, ms));
async function hasta(f, que, ms = 8000) { const t = Date.now(); for (;;) { const v = await f(); if (v) return v; if (Date.now() - t > ms) assert.fail('No pasó: ' + que); await espera(30); } }

/** Abre el programa de verdad, con su carpeta de datos aparte. */
async function abre(tik, carpeta, puerto) {
  const base = fs.mkdtempSync(path.join(os.tmpdir(), 'base-'));
  fs.mkdirSync(path.join(base, 'efectos')); fs.writeFileSync(path.join(base, 'efectos', 'lista.txt'), 'brillo\tBrillo\t10\n'); fs.symlinkSync(path.join(aqui, '../web'), path.join(base, 'web'));
  const p = spawn(process.execPath, [path.join(aqui, '../src/principal.js')], { env: { ...process.env, ESTRIMEA_BASE: base, ESTRIMEA_DATOS: carpeta, ESTRIMEA_CALLADA: '1', ESTRIMEA_PUERTO: String(puerto), ESTRIMEA_CORTO: String(puerto + 1), ESTRIMEA_PRUEBA: JSON.stringify(tik.puntos) }, stdio: ['ignore', 'pipe', 'pipe'] });
  const x = { p, dir: `http://127.0.0.1:${puerto}`, sale: '' }; p.stdout.on('data', (d) => x.sale += d); p.stderr.on('data', (d) => x.sale += d);
  x.pide = (r, c, h = {}) => fetch(x.dir + '/api/' + r, c === undefined ? { headers: h } : { method: 'POST', headers: { 'x-estrimea': '1', ...h }, body: typeof c === 'string' || Buffer.isBuffer(c) ? c : JSON.stringify(c) });
  await hasta(() => x.pide('hola').then((r) => r.ok, () => false), 'abrir');
  x.capa = async (q = 'capa=todo') => { const m = [], e = await conecta(`ws://127.0.0.1:${puerto}/ws?${q}`, {}); e.alLlegar = (t) => m.push(JSON.parse(t)); m.cierra = () => e.cierra(); return m; };
  x.cierra = async () => { p.kill('SIGTERM'); await new Promise((r) => p.once('exit', r)); };
  return x;
}

test('de principio a fin: conecta, alertas, meta, ranking y vuelta a abrir', async () => {
  const tik = await abreTikTok(), carpeta = fs.mkdtempSync(path.join(os.tmpdir(), 'datos-'));
  let x = await abre(tik, carpeta, 23110);
  const m = await x.capa(), de = (t) => m.filter((a) => a.t === t);
  await x.pide('ajustes', { meta: { tipo: 'seguidores', objetivo: 2 } });
  const listo = new Promise((r) => { tik.alAbrir = r; });
  assert.equal((await x.pide('conecta', { usuario: 'https://www.tiktok.com/@carlos.live?x=1' })).status, 200);
  await listo;
  assert.match(tik.pedido.headers.cookie, /^ttwid=1%7Cabc$/); assert.match(tik.pedido.url, /wrss=a%2Fb%2Bc/); assert.match(tik.pedido.url, /room_id=7500000000000000123/);
  await hasta(() => tik.llegaron.includes('im_enter_room') && tik.llegaron.includes('hb'), 'entrar a la sala');

  tik.manda([tik.chat('ana', 'Ana', 'Hola a todos'), tik.chat('beto', 'Beto', 'eres una mierda'), tik.chat('ana', 'Ana', 'Hola a todos')]);
  await hasta(() => tik.llegaron.includes('ack'), 'confirmar');
  tik.manda([tik.regalo('ana', 'Ana', 'Rosa', 1, 3, { racha: true, termina: false }), tik.regalo('ana', 'Ana', 'Rosa', 1, 7, { racha: true }), tik.regalo('leo', 'Leo', 'León', 29999), tik.sigue('ceci', 'Ceci'), tik.sigue('ceci', 'Ceci')], { comprime: false });
  await hasta(() => de('alerta').length >= 3, 'tres alertas');
  await espera(200);
  assert.deepEqual(de('chat').map((c) => c.texto), ['Hola a todos']);
  assert.deepEqual(de('alerta').map((a) => [a.texto, a.animacion, a.cantidad]), [['Ana envió 7 Rosas', 'petalos', 7], ['Leo envió un León', 'corona', 1], ['Ceci empezó a seguir', 'confeti', 1]]);
  assert.deepEqual(de('cuentas').at(-1).ranking.gente.map((g) => g.nombre), ['Leo', 'Ana']);
  assert.ok(!JSON.stringify(de('cuentas')).includes('29999'), 'las monedas no salen si no se piden');
  assert.equal(de('cuentas').at(-1).meta.van, 1);
  tik.manda([tik.sigue('dan', 'Dan')]);
  await hasta(() => de('cumplida').length === 1, 'meta cumplida');
  assert.equal(de('cuentas').at(-1).meta.objetivo, 4);

  // Se corta la conexión: vuelve sola. Y al cerrar y abrir en el mismo live, las cuentas siguen.
  await x.cierra();
  x = await abre(tik, carpeta, 23110);
  const m2 = await x.capa();
  await x.pide('conecta', { usuario: 'carlos.live' });
  await hasta(() => m2.filter((a) => a.t === 'cuentas').at(-1)?.meta.van === 2, 'recordar las cuentas');
  await hasta(() => x.sale.includes('Conectado a @carlos.live'), 'volver a conectar');
  tik.manda([tik.termina()]);
  await hasta(() => x.sale.includes('El live terminó'), 'fin del live');
  await x.pide('conecta', { usuario: 'nadie' });
  await hasta(() => x.sale.includes('No encuentro la cuenta @nadie'), 'cuenta inexistente');
  await x.cierra(); tik.cierra();
});

test('solo esta PC y este programa pueden mandar', async () => {
  const tik = await abreTikTok(), x = await abre(tik, fs.mkdtempSync(path.join(os.tmpdir(), 'datos-')), 23120);
  const con = (host, ruta, h = {}) => new Promise((r) => { import('node:http').then(({ default: http }) => http.get({ host: '127.0.0.1', port: 23120, path: ruta, headers: { host, ...h } }, (a) => { a.resume(); r(a.statusCode); })); });
  assert.equal(await con('malo.com', '/capa/todo'), 403);
  assert.equal(await con('localtest.me:23120', '/capa/todo'), 200);
  assert.equal(await con('localtest.me', '/capa/todo'), 200);
  assert.equal(await con('localtest.me', '/'), 404);
  assert.equal(await con('localtest.me', '/api/regalos'), 404);
  assert.equal(await con('127.0.0.1:23120', '/archivos/..%2Fajustes.json'), 404);
  assert.equal(await con('127.0.0.1:23120', '/archivos/..%5Cajustes.json'), 404);
  assert.equal((await fetch(x.dir + '/api/conecta', { method: 'POST', body: '{"usuario":"x"}' })).status, 403);
  assert.equal((await x.pide('conecta', { usuario: 'x' }, { origin: 'https://malo.com' })).status, 403);
  await assert.rejects(conecta('ws://127.0.0.1:23120/ws', { origin: 'https://malo.com' }));
  assert.equal((await x.pide('archivo?nombre=virus.exe', 'x')).status, 400);
  const r = await (await x.pide('archivo?nombre=' + encodeURIComponent('../../mi león #1.webm'), Buffer.alloc(5000, 7))).json();
  assert.equal(r.nombre, 'mi león 1.webm');
  const v = await fetch(x.dir + '/archivos/' + encodeURIComponent(r.nombre), { headers: { range: 'bytes=100-199' } });
  assert.equal(v.status, 206); assert.equal((await v.arrayBuffer()).byteLength, 100); assert.equal(v.headers.get('content-range'), 'bytes 100-199/5000');
  // Borrar un video lo quita de las alertas que lo usaban.
  const a = structuredClone(DE_SERIE.alertas); a[0].medio = r.nombre; await x.pide('ajustes', { alertas: a });
  await x.pide('borra', { nombre: r.nombre });
  const p = await x.capa('');
  await hasta(() => p.find((e) => e.t === 'estado'), 'estado');
  assert.equal(p.find((e) => e.t === 'estado').ajustes.alertas[0].medio, '');
  await x.cierra(); tik.cierra();
});

test('qué alerta le toca a cada regalo', () => {
  const l = structuredClone(DE_SERIE.alertas), r = (monedas, cantidad = 1, id = '1', regalo = 'X') => elige(l, { tipo: 'regalo', monedas, cantidad, regaloId: id, regalo })?.id;
  assert.deepEqual([0, 1, 4, 5, 19, 20, 99, 100, 40000].map((n) => r(n)), ['n1', 'n1', 'n1', 'n5', 'n10', 'n20', 'n50', 'n100', 'n100']);
  assert.equal(r(1, 30), 'n30');
  l.find((a) => a.id === 'n100').activa = false; assert.equal(r(500), 'n50');
  l.push({ ...l[0], id: 'r9', tipo: 'regalo', regaloId: '9', regaloNombre: 'Rosa', monedas: 1 });
  assert.equal(r(1, 1, '9'), 'r9'); assert.equal(r(1, 1, '10', 'rosa'), 'r9');
  l.at(-1).activa = false; assert.equal(r(1, 1, '9'), undefined);
});

test('piezas sueltas', async () => {
  assert.equal(limpiaUsuario(' @Ana.B_1 '), 'Ana.B_1');
  assert.deepEqual(deJson('{"g":[{"id":7934567890123456789,"name":"León","diamond_count":29999}]}')[0].id, '7934567890123456789');
  const pub = (n) => n === 'lvh.me' ? [{ address: '127.0.0.1' }] : n === 'localtest.me' ? [{ address: '8.8.8.8' }] : [];
  assert.equal(await buscaNombre(async (n) => pub(n)), 'lvh.me');
  assert.equal(await buscaNombre(async () => { throw new Error('sin internet'); }), '');
  assert.equal(paraVoz('¡Feliz live, López! Son las 8:30'), 'Felís laiv, Lópes! Son las ocho y treinta.');
  assert.ok(tieneGroseria('p u t a')); assert.ok(!tieneGroseria('la computadora')); assert.equal(nombreLimpio('puta madre', 'x'), 'Alguien');
});

test('si el motor de voz se cae, las alertas siguen', async () => {
  const tik = await abreTikTok(), x = await abre(tik, fs.mkdtempSync(path.join(os.tmpdir(), 'datos-')), 23130);
  // En esta prueba no hay motor: la voz falla y el programa tiene que seguir en pie.
  const p = await x.capa(''), c = await x.capa();
  await hasta(() => p.filter((e) => e.t === 'estado').at(-1)?.voz.estado === 'fallo', 'avisar que no hay voces');
  await x.pide('prueba', { id: 'n100' });
  const a = await hasta(() => c.find((e) => e.t === 'alerta'), 'alerta sin voz');
  assert.equal(a.animacion, 'corona'); assert.equal((await fetch(x.dir + '/voz/' + a.voz)).status, 404);
  await x.cierra(); tik.cierra();
});
