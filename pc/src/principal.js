import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { isSea } from 'node:sea';
import { Datos } from './datos.js';
import { Cerebro } from './cerebro.js';
import { Live, Puntos, limpiaUsuario, bajaRegalos } from './live.js';
import { Servidor, buscaNombre, json, SUBIBLES } from './servidor.js';
import { Voz, trabajaVoz } from './voz.js';

export const VERSION = '0.1';
const PUERTOS = [21500, 21501, 21502, 21503];
const M = process.env;
const BASE = M.ESTRIMEA_BASE || path.join(path.dirname(process.execPath), 'programa');
const CARPETA = M.ESTRIMEA_DATOS || path.join(M.APPDATA || path.join(os.homedir(), '.config'), 'Estrimea PC');
if (M.ESTRIMEA_PRUEBA) Object.assign(Puntos, JSON.parse(M.ESTRIMEA_PRUEBA));

const abreEnNavegador = (u) => { if (M.ESTRIMEA_CALLADA) return; try { (process.platform === 'win32' ? spawn('rundll32', ['url.dll,FileProtocolHandler', u], { detached: true, stdio: 'ignore' }) : spawn('xdg-open', [u], { detached: true, stdio: 'ignore' })).on('error', () => {}).unref(); } catch { /* la dirección ya está escrita en la ventana */ } };
const yaEsta = (p) => new Promise((r) => { const q = http.get({ host: '127.0.0.1', port: p, path: '/api/hola', timeout: 1500 }, (x) => { let t = ''; x.on('data', (d) => t += d); x.on('end', () => { try { r(JSON.parse(t).estrimea === true); } catch { r(false); } }); }); q.on('error', () => r(false)); q.on('timeout', () => { q.destroy(); r(false); }); });

export async function empieza() {
  const puertos = M.ESTRIMEA_PUERTO ? [Number(M.ESTRIMEA_PUERTO)] : PUERTOS;
  // Si ya está abierto, solo se muestra el panel: dos a la vez se pelearían por el mismo live.
  for (const p of puertos) if (await yaEsta(p)) { console.log('Estrimea PC ya estaba abierto.'); abreEnNavegador(`http://127.0.0.1:${p}/`); return null; }

  const datos = new Datos(CARPETA), voz = new Voz();
  let live = null, fase = { fase: 'apagado', texto: '' }, regalos = datos.lee('regalos.json') ?? [], bajando = false, intento = 0, falla = '';
  const efectos = fs.readFileSync(path.join(BASE, 'efectos', 'lista.txt'), 'utf8').split('\n').map((l) => l.trim().split('\t')).filter((p) => p.length >= 2).map(([id, nombre]) => ({ id, nombre }));

  const archivos = () => fs.readdirSync(datos.archivos).filter((n) => !n.endsWith('.subiendo')).sort((a, b) => a.localeCompare(b)).map((n) => ({ nombre: n, video: SUBIBLES.video.includes(n.split('.').pop().toLowerCase()) }));
  const estado = () => ({ t: 'estado', version: VERSION, ...fase, ajustes: { ...datos.v, llave: datos.v.llave ? '●●●●' : '' }, enlaces: servidor.enlaces(), pantallas: servidor.pantallas(), sonando: servidor.conSonido(), voz: { estado: voz.estado, motivo: voz.motivo }, archivos: archivos(), efectos, falla });
  const avisa = () => servidor.emite(estado());

  async function actualizaRegalos(sala) {
    if (bajando || (regalos.length > 50 && Date.now() - (datos.lee('regalos-fecha.json')?.al ?? 0) < 86_400_000)) return;
    // Si TikTok no la entrega, se vuelve a pedir recién al minuto.
    if (Date.now() - intento < 60_000) return;
    bajando = true; intento = Date.now();
    const l = await bajaRegalos(sala);
    bajando = false;
    if (l.length) { regalos = l; datos.guarda('regalos.json', l); datos.guarda('regalos-fecha.json', { al: Date.now() }); servidor.emite({ t: 'regalos' }); }
  }
  function desconecta() { live?.termina(); live = null; fase = { fase: 'apagado', texto: '' }; }

  const servidor = new Servidor({
    web: path.join(BASE, 'web'), efectos: path.join(BASE, 'efectos'), letras: path.join(BASE, 'letras'), archivos: datos.archivos,
    async voz(id) { const d = cerebro.toma(id); return d ? await (d.wav ??= voz.di(d.texto, d.voz)) : null; },
    alEntrar(c) { c.e.envia(JSON.stringify(c.panel ? estado() : { t: 'hola' })); c.e.envia(JSON.stringify({ t: 'cuentas', meta: cerebro.meta(), ranking: cerebro.ranking(), chat: { activo: datos.v.chat.activo }, publico: cerebro.s.publico })); },
    alAviso(c, m) { if (c.capa && m.t === 'falla' && typeof m.nombre === 'string') { falla = m.nombre.slice(0, 200); avisa(); } },
    alContar: () => avisa(),
    api: {
      'GET /api/hola': () => ({ estrimea: true, version: VERSION }),
      'GET /api/regalos': () => { actualizaRegalos(cerebro.s.sala); return { regalos, bajando }; },
      'POST /api/ajustes': async (p) => { const n = await json(p); if (n.llave === '●●●●') delete n.llave; datos.cambia(n); if (n.meta) cerebro.s.objetivo = 0; falla = ''; avisa(); cerebro.muestra(); },
      'POST /api/conecta': async (p) => {
        const u = limpiaUsuario((await json(p)).usuario ?? '');
        if (!u) throw new Error('Escribe tu usuario de TikTok.');
        desconecta(); datos.cambia({ usuario: u });
        live = new Live(u, datos.v.llave, {
          fase(f, t) { fase = { fase: f, texto: t }; console.log(' ', t); avisa(); },
          sala(id) { cerebro.sala(id); actualizaRegalos(id); },
          evento(e) { cerebro.evento(e); },
        });
        live.empieza();
      },
      'POST /api/desconecta': () => { desconecta(); avisa(); },
      'POST /api/reinicia': () => cerebro.reinicia(),
      'POST /api/prueba': async (p) => {
        const { id } = await json(p), a = datos.v.alertas.find((x) => x.id === id);
        if (!a) throw new Error('Esa alerta ya no existe.');
        const cual = a.tipo === 'regalo' ? { id: a.regaloId, nombre: a.regaloNombre, monedas: a.monedas, imagen: a.regaloImagen }
          : regalos.find((r) => r.monedas === a.desde && r.imagen) ?? regalos.find((r) => r.monedas >= a.desde && r.imagen) ?? { id: '0', nombre: 'Rosa', monedas: a.desde, imagen: '' };
        const e = a.tipo === 'nivel' || a.tipo === 'regalo' ? { tipo: 'regalo', regalo: cual.nombre, regaloId: cual.id, cantidad: 1, monedas: cual.monedas, imagen: cual.imagen } : { tipo: a.tipo };
        cerebro.evento({ ...e, usuario: datos.v.usuario || 'estrimea', nombre: 'Prueba', foto: '', alerta: a }, true);
      },
      'POST /api/archivo': async (p, q) => { const n = await servidor.recibe(p, q.get('nombre') ?? '', datos.archivos); falla = ''; avisa(); return { nombre: n }; },
      'POST /api/borra': async (p) => { const { nombre } = await json(p); if (!archivos().some((a) => a.nombre === nombre)) throw new Error('Ese archivo ya no existe.'); fs.rmSync(path.join(datos.archivos, nombre)); datos.cambia({ alertas: datos.v.alertas.map((a) => ({ ...a, medio: a.medio === nombre ? '' : a.medio, sonido: a.sonido === 'archivo:' + nombre ? '' : a.sonido })) }); avisa(); },
      'POST /api/cierra': () => { setTimeout(() => cierra(), 200); },
    },
  });
  const cerebro = new Cerebro(datos, (m) => servidor.emite(m));

  let cerrando = false;
  const cierra = () => { if (cerrando) return; cerrando = true; live?.termina(); voz.cierra(); cerebro.cierra(); servidor.cierra(); process.exit(0); };
  process.on('SIGINT', cierra); process.on('SIGTERM', cierra); process.on('SIGHUP', cierra);

  await servidor.abre(puertos);
  if (M.ESTRIMEA_CORTO !== '0') await servidor.abreCorto(M.ESTRIMEA_CORTO ? Number(M.ESTRIMEA_CORTO) : 80);
  console.log(`\n  Estrimea PC ${VERSION}\n\n  Panel: ${servidor.direccion}\n  Deja esta ventana abierta mientras transmites. Al cerrarla, las alertas se apagan.\n`);
  abreEnNavegador(servidor.direccion + '/');

  const busca = async () => { const antes = servidor.nombre; servidor.nombre = await buscaNombre(); if (servidor.nombre !== antes) avisa(); setTimeout(busca, servidor.nombre ? 600_000 : 15_000).unref(); };
  busca();
  voz.arranca(isSea() ? [process.execPath] : [process.execPath, process.argv[1]], BASE, avisa);
  return { servidor, cerebro, datos, cierra };
}

process.on('uncaughtException', (e) => console.error('Error inesperado:', e));
process.on('unhandledRejection', (e) => console.error('Error inesperado:', e));
if (M.ESTRIMEA_VOZ) trabajaVoz(M.ESTRIMEA_VOZ);
else empieza().then((x) => { if (!x) process.exit(0); }).catch((e) => { console.error('\n  No se pudo abrir Estrimea PC:', e.message, '\n'); setTimeout(() => process.exit(1), 15000); });
