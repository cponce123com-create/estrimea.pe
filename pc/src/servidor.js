import http from 'node:http';
import dns from 'node:dns/promises';
import fs from 'node:fs';
import path from 'node:path';
import { atiende } from './enchufe.js';

const TIPOS = { html: 'text/html; charset=utf-8', js: 'text/javascript; charset=utf-8', css: 'text/css; charset=utf-8', svg: 'image/svg+xml', ttf: 'font/ttf', png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', gif: 'image/gif', webp: 'image/webp', webm: 'video/webm', mp4: 'video/mp4', mp3: 'audio/mpeg', ogg: 'audio/ogg', wav: 'audio/wav', m4a: 'audio/mp4' };
export const SUBIBLES = { video: ['webm', 'mp4', 'gif', 'png', 'webp', 'jpg', 'jpeg'], audio: ['mp3', 'ogg', 'wav', 'm4a'] };
const TOPE_ARCHIVO = 150 * 1024 * 1024;
export const CAPAS = ['todo', 'alertas', 'batalla', 'ventas', 'meta', 'ranking', 'chat'];

/** LIVE Studio no acepta «localhost» ni números: se usa un nombre público que siempre apunta a la propia PC. */
const NOMBRES = ['localtest.me', 'lvh.me', '127.0.0.1.nip.io'];
export async function buscaNombre(resuelve = (n) => dns.lookup(n, { all: true })) {
  for (const n of NOMBRES) try {
    const l = await Promise.race([resuelve(n), new Promise((_, mal) => setTimeout(() => mal(new Error('tarde')), 4000).unref())]);
    if (l.length && l.every((d) => d.address === '::1' || d.address.startsWith('127.'))) return n;
  } catch { /* se prueba el siguiente */ }
  return '';
}

export class Servidor {
  #clientes = new Set(); #escuchas = []; puerto = 0; corto = false; nombre = '';
  /** op: { web, efectos, letras, archivos, api: {ruta: fn(cuerpo, consulta, pide)}, voz(id), alEntrar(cliente), alAviso(cliente, m), alContar() } */
  constructor(op) { this.op = op; }

  async abre(puertos) {
    for (const p of puertos) { const s = await this.#escucha('127.0.0.1', p); if (s) { this.puerto = s.address().port; break; } }
    if (!this.puerto) throw new Error('No hay un puerto libre');
    await this.#escucha('::1', this.puerto);
    return this.puerto;
  }
  /** Con el puerto 80 el enlace queda sin número, que es lo que mejor acepta LIVE Studio. */
  async abreCorto(p = 80) { this.corto = !!(await this.#escucha('127.0.0.1', p)); if (this.corto) await this.#escucha('::1', p); }
  #escucha(ip, p) {
    return new Promise((r) => {
      const s = http.createServer((a, b) => this.#pide(a, b).catch((e) => { console.error('Pedido:', e.message); if (!b.headersSent) b.writeHead(500); b.end(); }));
      s.requestTimeout = 0;
      s.on('upgrade', (a, b, c) => this.#sube(a, b, c));
      s.once('error', () => r(null));
      s.listen({ host: ip, port: p, exclusive: true }, () => { this.#escuchas.push(s); r(s); });
    });
  }
  cierra() { for (const c of this.#clientes) c.e.cierra(); for (const s of this.#escuchas) { s.close(); s.closeAllConnections(); } }

  get direccion() { return `http://127.0.0.1:${this.puerto}`; }
  enlaces() {
    const f = (b) => Object.fromEntries(CAPAS.map((c) => [c, `${b}/capa/${c}`]));
    return { obs: f(this.direccion), studio: this.nombre ? f(`http://${this.nombre}${this.corto ? '' : ':' + this.puerto}`) : null };
  }

  emite(m) { const t = JSON.stringify(m); for (const c of this.#clientes) if (!c.e.atrasado) c.e.envia(t); }
  /** Los ajustes y los pedidos solo van al panel, nunca a lo que se ve en el live. */
  alPanel(m) { const t = JSON.stringify(m); for (const c of this.#clientes) if (c.panel && !c.e.atrasado) c.e.envia(t); }
  /** Cuántas pantallas hay puestas en LIVE Studio u OBS, sin contar la vista previa del panel. */
  pantallas() { return [...this.#clientes].filter((c) => c.capa && !c.vista).length; }
  conSonido() { return [...this.#clientes].filter((c) => c.capa && !c.vista && c.sonido).length; }

  /** 'panel', 'capa' o vacío si quien pide no viene de esta PC con un nombre conocido. Evita que otra web se haga pasar por este programa. */
  #quien(pide) {
    const h = (pide.headers.host || '').toLowerCase();
    if (h === `127.0.0.1:${this.puerto}` || h === `localhost:${this.puerto}`) return 'panel';
    return NOMBRES.some((n) => h === n || h === `${n}:${this.puerto}`) ? 'capa' : '';
  }

  async #pide(pide, da) {
    const quien = this.#quien(pide);
    if (!quien) { da.writeHead(403).end('No permitido'); return; }
    const u = new URL(pide.url, 'http://x'), ruta = decodeURIComponent(u.pathname);
    da.setHeader('Cache-Control', 'no-store'); da.setHeader('X-Content-Type-Options', 'nosniff');
    if (ruta.startsWith('/api/')) {
      const f = quien === 'panel' && this.op.api[pide.method + ' ' + ruta];
      const o = pide.headers.origin;
      if (!f || (o && !this.#mio(o)) || (pide.method !== 'GET' && pide.headers['x-estrimea'] !== '1')) { da.writeHead(f ? 403 : 404).end(); return; }
      try { const r = await f(pide, u.searchParams); da.writeHead(200, { 'Content-Type': 'application/json' }).end(JSON.stringify(r ?? {})); }
      catch (e) { da.writeHead(400, { 'Content-Type': 'application/json' }).end(JSON.stringify({ error: e.message })); }
      return;
    }
    if (pide.method !== 'GET' && pide.method !== 'HEAD') { da.writeHead(405).end(); return; }
    let m;
    if (ruta === '/' && quien === 'panel') return this.#archivo(pide, da, this.op.web, 'panel.html');
    if ((m = /^\/capa\/(\w+)$/.exec(ruta)) && CAPAS.includes(m[1])) return this.#archivo(pide, da, this.op.web, 'capa.html');
    if ((m = /^\/voz\/(\d+)$/.exec(ruta))) { const w = await this.op.voz(m[1]); if (!w) { da.writeHead(404).end(); return; } da.writeHead(200, { 'Content-Type': 'audio/wav', 'Content-Length': w.length }).end(w); return; }
    if ((m = /^\/(web|efectos|letras|archivos)\/([^/\\]+)$/.exec(ruta))) return this.#archivo(pide, da, this.op[m[1]], m[2]);
    da.writeHead(404).end('No existe');
  }
  #mio(o) { try { const h = new URL(o).host.toLowerCase(); return h === `127.0.0.1:${this.puerto}` || h === `localhost:${this.puerto}`; } catch { return false; } }

  async #archivo(pide, da, carpeta, n) {
    const f = path.join(carpeta, n), tipo = TIPOS[n.split('.').pop().toLowerCase()];
    const e = tipo && !n.startsWith('.') ? await fs.promises.stat(f).catch(() => null) : null;
    if (!e?.isFile()) { da.writeHead(404).end('No existe'); return; }
    const r = /^bytes=(\d*)-(\d*)$/.exec(pide.headers.range || '');
    let a = 0, b = e.size - 1;
    if (r && (r[1] || r[2])) { if (r[1]) { a = Number(r[1]); if (r[2]) b = Math.min(b, Number(r[2])); } else a = Math.max(0, e.size - Number(r[2])); if (a > b) { da.writeHead(416, { 'Content-Range': `bytes */${e.size}` }).end(); return; } }
    da.writeHead(r ? 206 : 200, { 'Content-Type': tipo, 'Content-Length': b - a + 1, 'Accept-Ranges': 'bytes', ...(r ? { 'Content-Range': `bytes ${a}-${b}/${e.size}` } : {}) });
    if (pide.method === 'HEAD' || !e.size) { da.end(); return; }
    const s = fs.createReadStream(f, { start: a, end: b }); s.on('error', () => da.destroy()); da.on('close', () => s.destroy()); s.pipe(da);
  }

  #sube(pide, socket, cabeza) {
    socket.on('error', () => {});
    const u = new URL(pide.url, 'http://x'), o = pide.headers.origin;
    let bien = !!this.#quien(pide) && u.pathname === '/ws';
    if (bien && o) try { bien = new URL(o).host.toLowerCase() === pide.headers.host.toLowerCase(); } catch { bien = false; }
    const e = bien && atiende(pide, socket, cabeza);
    if (!e) { socket.destroy(); return; }
    const q = u.searchParams, capa = CAPAS.includes(q.get('capa')) ? q.get('capa') : '';
    const c = { e, capa, vista: q.has('vista'), sonido: q.get('sonido') !== '0' && (capa === 'todo' || capa === 'alertas'), panel: !capa && this.#quien(pide) === 'panel' };
    this.#clientes.add(c);
    const late = setInterval(() => e.late(), 20000);
    e.vigila(60000);
    e.alCerrar = () => { clearInterval(late); this.#clientes.delete(c); this.op.alContar(); };
    e.alLlegar = (t) => { let m; try { m = JSON.parse(t); } catch { return; } this.op.alAviso(c, m); };
    this.op.alEntrar(c); this.op.alContar();
  }

  /** Guarda un archivo que sube la persona desde el panel. */
  async recibe(pide, nombre, carpeta) {
    const p = nombre.lastIndexOf('.'), ext = nombre.slice(p + 1).toLowerCase();
    if (p < 1 || ![...SUBIBLES.video, ...SUBIBLES.audio].includes(ext)) throw new Error('Usa un video WebM o MP4, una imagen PNG, GIF o WebP, o un audio MP3, OGG, WAV o M4A.');
    if (Number(pide.headers['content-length']) > TOPE_ARCHIVO) throw new Error('El archivo pesa más de 150 MB.');
    const base = nombre.slice(0, p).normalize('NFC').replace(/[^\p{L}\d _-]/gu, '').trim().slice(0, 60) || 'archivo';
    let n = `${base}.${ext}`; for (let i = 2; fs.existsSync(path.join(carpeta, n)); i++) n = `${base} ${i}.${ext}`;
    const f = path.join(carpeta, n), s = fs.createWriteStream(f + '.subiendo');
    let total = 0;
    try {
      for await (const d of pide) { total += d.length; if (total > TOPE_ARCHIVO) throw new Error('El archivo pesa más de 150 MB.'); if (!s.write(d)) await new Promise((r) => s.once('drain', r)); }
      await new Promise((bien, mal) => { s.on('error', mal); s.end(bien); });
      if (!total) throw new Error('El archivo está vacío.');
      fs.renameSync(f + '.subiendo', f);
    } catch (e) { s.destroy(); fs.rmSync(f + '.subiendo', { force: true }); throw e; }
    return n;
  }
}

/** Lee el cuerpo JSON de un pedido. */
export async function json(pide) { const t = []; let n = 0; for await (const d of pide) { n += d.length; if (n > 2_000_000) throw new Error('Demasiado grande'); t.push(d); } return JSON.parse(Buffer.concat(t).toString('utf8') || '{}'); }
