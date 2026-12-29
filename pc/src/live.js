import https from 'node:https';
import http from 'node:http';
import { gunzipSync } from 'node:zlib';
import { randomBytes } from 'node:crypto';
import { Proto, Escribe } from './proto.js';
import { conecta } from './enchufe.js';
import { leeBatalla } from './batalla.js';

/** Direcciones de los servicios. Se pueden cambiar para hacer pruebas. */
export const Puntos = { tiktok: 'https://www.tiktok.com', firma: 'https://api.eulerstream.com', chat: 'https://webcast.tiktok.com' };

export const NAVEGADOR = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Safari/537.36';
const TIKTOK = {
  'User-Agent': NAVEGADOR, Accept: 'text/html,application/json,application/protobuf', Referer: 'https://www.tiktok.com/',
  Origin: 'https://www.tiktok.com', 'Accept-Language': 'es-419,es;q=0.9', Cookie: 'tt-target-idc=useast1a',
};
const COMUNES = {
  aid: '1988', app_language: 'es', app_name: 'tiktok_web', browser_language: 'es-419', browser_name: 'Mozilla', browser_online: 'true',
  browser_platform: 'Win32', browser_version: NAVEGADOR.slice(NAVEGADOR.indexOf('/') + 1), cookie_enabled: 'true', screen_height: '1080',
  screen_width: '1920', tz_name: Intl.DateTimeFormat().resolvedOptions().timeZone || 'America/Lima', webcast_language: 'es',
};
const WEB = {
  ...COMUNES, device_platform: 'web_pc', focus_state: 'true', from_page: 'user', history_len: '10', is_fullscreen: 'false', is_page_visible: 'true',
  channel: 'tiktok_web', os: 'windows', region: 'PE', priority_region: 'PE', user_is_login: 'true', data_collection_enabled: 'true',
  referer: 'https://www.tiktok.com/', root_referer: 'https://www.tiktok.com/',
  device_id: '7' + Array.from({ length: 18 }, () => Math.floor(Math.random() * 10)).join(''),
};
const CHAT = {
  version_code: '180800', ...COMUNES, device_platform: 'web', identity: 'audience', live_id: '12', ws_direct: '0', sup_ws_ds_opt: '1',
  update_version_code: '2.0.0', did_rule: '3', heartbeat_duration: '0', resp_content_type: 'protobuf', history_comment_count: '6',
  client_enter: '1', last_rtt: '143.7',
};

const codifica = (t) => encodeURIComponent(t).replace(/[!'()]/g, (c) => '%' + c.charCodeAt(0).toString(16).toUpperCase());
const consulta = (m) => Object.entries(m).map(([k, v]) => codifica(k) + '=' + codifica(v)).join('&');

/** Falla con un mensaje para mostrar. Si es definitiva, no se vuelve a intentar. */
export class Fallo extends Error { constructor(m, definitivo = false, espera = 0) { super(m); this.definitivo = definitivo; this.espera = espera; } }

export function baja(url, cabeceras, saltos = 3) {
  return new Promise((bien, mal) => {
    const p = (url.startsWith('https:') ? https : http).get(url, { headers: cabeceras }, (r) => {
      if (r.statusCode >= 300 && r.statusCode < 400 && r.headers.location && saltos > 0) {
        r.resume(); baja(new URL(r.headers.location, url).href, cabeceras, saltos - 1).then(bien, mal); return;
      }
      const t = []; let n = 0;
      r.on('data', (d) => { n += d.length; if (n > 16_000_000) p.destroy(new Error('Respuesta demasiado grande')); else t.push(d); });
      r.on('end', () => { const cuerpo = Buffer.concat(t); bien({ codigo: r.statusCode, cuerpo, texto: () => cuerpo.toString('utf8'), cabecera: (k) => [r.headers[k]].flat()[0] }); });
      r.on('error', mal);
    });
    p.setTimeout(20000, () => p.destroy(new Error('Sin respuesta')));
    p.on('error', mal);
  });
}

/** Deja solo el nombre de usuario, aunque peguen el enlace completo. */
export const limpiaUsuario = (t) => String(t).trim().replace(/^(https?:\/\/)?(www\.|m\.)?tiktok\.com\//i, '').split('?')[0].split('/')[0].replace(/^@/, '').replace(/[^\p{L}\d._]/gu, '');

/** Un número que está directamente dentro de un objeto, sin confundirlo con otros del mismo nombre. */
function numeroEn(json, objeto, campo) {
  let i = json.indexOf(`"${objeto}"`);
  if (i < 0) return null;
  i = json.indexOf('{', i);
  if (i < 0) return null;
  let nivel = 0;
  while (i < json.length) {
    const c = json[i];
    if (c === '{' || c === '[') nivel++;
    else if (c === '}' || c === ']') { if (--nivel === 0) return null; }
    else if (c === '"') {
      let j = i + 1;
      while (j < json.length && json[j] !== '"') j += json[j] === '\\' ? 2 : 1;
      if (nivel === 1 && json.slice(i + 1, j) === campo) { const m = /^\s*:\s*"?(\d+)/.exec(json.slice(j + 1, j + 60)); if (m) return m[1]; }
      i = j;
    }
    i++;
  }
  return null;
}
const deTexto = (t) => { try { return JSON.parse('"' + t + '"'); } catch { return t; } };
export const deSala = (t) => ({
  // La cuenta que transmite: hace falta para saber cuál de los lados de una batalla es el nuestro.
  cuenta: { numero: numeroEn(t, 'user', 'id') ?? '', nombre: deTexto(/"nickname"\s*:\s*"((?:[^"\\]|\\.)*)"/.exec(t)?.[1] ?? '').trim() },
  estado: ((n) => n === null ? null : Number(n))(numeroEn(t, 'liveRoom', 'status')),
  sala: [...t.matchAll(/"roomId"\s*:\s*"?(\d+)/g)].map((m) => m[1]).find((n) => n.length > 5) ?? null,
});

/**
 * Escucha el chat de un live con solo el nombre de usuario. No pide contraseña ni inicia sesión. Igual que TikTokLive.kt en la app.
 * Pasos: 1) busca el número de sala, 2) pide la firma a Euler Stream, 3) se conecta al chat de TikTok.
 * No es un servicio oficial: TikTok puede cambiarlo.
 */
export class Live {
  #activo = false; #web = null; #vistos = new Set(); #despierta = () => {};
  /** avisos: { fase(nombre, texto), sala(numero), evento(e) } */
  constructor(usuario, llave, avisos) { this.usuario = usuario; this.llave = llave; this.avisos = avisos; }

  empieza() { this.#activo = true; this.#corre(); }
  termina() { this.#activo = false; this.#web?.cierra(); this.#despierta(); }
  #avisa(f, t) { if (this.#activo) this.avisos.fase(f, t); }
  #duerme(ms) { return new Promise((r) => { const t = setTimeout(r, ms); this.#despierta = () => { clearTimeout(t); r(); }; }); }

  async #corre() {
    let fallos = 0;
    const retraso = (n) => Math.min(5000 * 2 ** Math.min(n - 1, 4), 60000);
    this.#avisa('conectando', `Buscando el live de @${this.usuario}`);
    while (this.#activo) {
      let pausa;
      try {
        const sala = await this.#buscaSala();
        if (!this.#activo) return;
        if (!sala) { fallos = 0; this.#avisa('esperando', `@${this.usuario} no está en vivo. Me conecto solo cuando empiece.`); pausa = 20000; }
        else {
          this.#avisa('conectando', 'Conectando al chat');
          this.avisos.sala(sala);
          let desde = 0;
          const fin = await this.#escucha(sala, () => { desde = Date.now(); this.#avisa('envivo', `Conectado a @${this.usuario}`); });
          if (fin) { fallos = 0; this.#avisa('esperando', 'El live terminó. Me conecto solo cuando empiece otro.'); pausa = 30000; }
          else {
            // Si se corta apenas abre, cada vez se espera más para no agotar las conexiones gratuitas.
            fallos = desde && Date.now() - desde > 60000 ? 1 : fallos + 1;
            pausa = retraso(fallos);
            this.#avisa('reintentando', `Se cortó la conexión. Reintento en ${Math.round(pausa / 1000)} s.`);
          }
        }
      } catch (e) {
        if (!this.#activo) return;
        if (e.definitivo) { this.#avisa('error', e.message); this.#activo = false; return; }
        fallos++;
        pausa = Math.max(e.espera || 0, retraso(fallos));
        this.#avisa('reintentando', `${e instanceof Fallo ? e.message : 'Sin conexión al chat.'} Reintento en ${Math.round(pausa / 1000)} s.`);
        if (!(e instanceof Fallo)) console.error('Conexión:', e.message);
      }
      if (this.#activo) await this.#duerme(pausa);
    }
  }

  async #buscaSala() {
    const api = await baja(`${Puntos.tiktok}/api-live/user/room/?` + consulta({ ...WEB, uniqueId: this.usuario, sourceType: '54' }), TIKTOK).catch(() => null);
    if (api?.codigo === 200) {
      const t = api.texto();
      if (t.includes('user_not_found')) throw new Fallo(`No encuentro la cuenta @${this.usuario}. Revisa cómo está escrita.`, true);
      const { estado, sala, cuenta } = deSala(t);
      this.avisos.cuenta?.(cuenta);
      // 4 significa que el live terminó; 2, que está al aire.
      if (estado === 4) return null;
      if (sala && estado !== null) return sala;
      if (!sala && t.includes('"user"') && /"statusCode"\s*:\s*0\b/.test(t)) return null;
    }
    const html = await baja(`${Puntos.tiktok}/@${codifica(this.usuario)}/live`, TIKTOK).catch(() => null);
    if (html?.codigo === 200) {
      const bloque = /<script id="SIGI_STATE" type="application\/json">(.*?)<\/script>/s.exec(html.texto())?.[1] ?? '';
      const i = bloque.indexOf('"liveRoomUserInfo"');
      if (i >= 0) { const { estado, sala, cuenta } = deSala(bloque.slice(i)); this.avisos.cuenta?.(cuenta); return estado === 4 ? null : sala; }
    }
    throw new Fallo('TikTok no respondió a la búsqueda del live.');
  }

  async #pideFirma(sala) {
    const r = await baja(`${Puntos.firma}/webcast/rooms/${sala}/connect?` + consulta({ client: 'botonera-live', user_agent: NAVEGADOR, client_enter: 'true', platform: 'web' }), {
      'User-Agent': 'EstrimeaPC/1.0', Accept: 'application/protobuf,application/json', ...(this.llave ? { 'x-api-key': this.llave } : {}),
    });
    if (r.codigo === 429) throw new Fallo('Muchas conexiones seguidas.', false, Math.min(600000, Math.max(15000, (Number(r.cabecera('retry-after')) || 60) * 1000)));
    if (r.codigo === 401 || r.codigo === 403) throw new Fallo('El servicio de conexión no aceptó la llave.', true);
    if (r.codigo === 402) throw new Fallo('El servicio de conexión pide un plan de pago para este live.', true);
    if (r.codigo !== 200) throw new Fallo(`El servicio de conexión falló (${r.codigo}).`);
    const e = { servidor: '', cursor: '', extra: '', ruta: {} };
    const p = new Proto(r.cuerpo);
    while (p.sigue()) switch (p.campo) {
      case 2: e.cursor = p.texto(); break;
      case 5: e.extra = p.texto(); break;
      case 7: { const m = p.mensaje(); let k = '', v = ''; while (m.sigue()) { if (m.campo === 1) k = m.texto(); else if (m.campo === 2) v = m.texto(); else m.salta(); } if (k && v) e.ruta[k] = v; break; }
      case 10: e.servidor = p.texto(); break;
      default: p.salta();
    }
    const g = (r.cabecera('x-set-tt-cookie') || '').split(';')[0].trim();
    if (!e.servidor || !e.cursor || !g) throw new Fallo('El servicio de conexión respondió incompleto.');
    const c = g.indexOf('='), valor = c < 0 ? '' : g.slice(c + 1);
    let claro = valor; try { claro = decodeURIComponent(valor); } catch { /* se usa tal cual */ }
    e.galleta = (c < 0 ? g : g.slice(0, c)) + '=' + codifica(claro);
    e.sala = r.cabecera('x-room-id') || sala;
    return e;
  }

  /** Escucha hasta que se corte. Devuelve true si el live terminó. */
  async #escucha(salaInicial, alAbrir) {
    const e = await this.#pideFirma(salaInicial);
    if (!this.#activo) return false;
    const url = e.servidor + (e.servidor.includes('?') ? '&' : '?') + consulta({ ...CHAT, compress: 'gzip', room_id: e.sala, internal_ext: e.extra, cursor: e.cursor, ...e.ruta }) + '&version_code=270000';
    const s = await conecta(url, { 'User-Agent': NAVEGADOR, Cookie: e.galleta });
    if (!this.#activo) { s.cierra(); return false; }
    this.#web = s;
    s.vigila(35000);
    return new Promise((listo) => {
      let n = 1, terminado = false;
      const fin = (v) => { if (terminado) return; terminado = true; clearInterval(latido); this.#web = null; listo(v); };
      const late = () => s.envia(marco('hb', new Escribe().numero(1, e.sala).numero(2, n++).listo()));
      const latido = setInterval(late, 10000);
      s.alCerrar = () => fin(false);
      s.alLlegar = (d) => { if (this.#abreMarco(s, d)) { fin(true); s.cierra(); } };
      s.envia(marco('im_enter_room', new Escribe().numero(1, e.sala).numero(4, 12).texto(5, 'audience').numero(8, randomBytes(8).readBigUInt64BE() >> 1n | 1n).texto(9, '0').listo()));
      late();
      alAbrir();
    });
  }

  #abreMarco(s, datos) {
    let registro = 0n, formato = '', cuerpo = Buffer.alloc(0);
    const p = new Proto(datos);
    while (p.sigue()) { if (p.campo === 2) registro = p.grande(); else if (p.campo === 6) formato = p.texto(); else if (p.campo === 8) cuerpo = p.bytes(); else p.salta(); }
    if (formato !== 'pb' || !cuerpo.length) return false;
    if (cuerpo[0] === 31 && cuerpo[1] === 139) cuerpo = gunzipSync(cuerpo, { maxOutputLength: 16_000_000 });
    const mensajes = []; let extra = '', confirma = false;
    const r = new Proto(cuerpo);
    while (r.sigue()) { if (r.campo === 1) mensajes.push(r.bytes()); else if (r.campo === 5) extra = r.texto(); else if (r.campo === 9) confirma = r.numero() !== 0; else r.salta(); }
    if (confirma && registro && extra) s.envia(marco('ack', Buffer.from(extra), registro));
    let fin = false;
    // Un mensaje raro no corta el chat.
    for (const m of mensajes) try { if (this.#abreMensaje(m)) fin = true; } catch { /* se salta */ }
    return fin;
  }

  #abreMensaje(datos) {
    let metodo = '', cuerpo = Buffer.alloc(0), id = 0n, viejo = false;
    const p = new Proto(datos);
    while (p.sigue()) { if (p.campo === 1) metodo = p.texto(); else if (p.campo === 2) cuerpo = p.bytes(); else if (p.campo === 3) id = p.grande(); else if (p.campo === 6) viejo = p.numero() !== 0; else p.salta(); }
    if (metodo === 'WebcastControlMessage') {
      const c = new Proto(cuerpo);
      while (c.sigue()) if (c.campo === 2) { const a = c.numero(); return a === 3 || a === 4; } else c.salta();
      return false;
    }
    const e = lee(metodo, cuerpo);
    if (!e) return false;
    if (id) {
      if (this.#vistos.has(id)) return false;
      this.#vistos.add(id);
      if (this.#vistos.size > 600) this.#vistos.delete(this.#vistos.values().next().value);
    }
    // De una batalla sí interesa lo anterior: así se sabe contra quién es si ya había empezado.
    if ((!viejo || e.tipo === 'batalla') && this.#activo) this.avisos.evento(e);
    return false;
  }
}

function marco(tipo, cuerpo, registro = 0n) {
  const p = new Escribe();
  if (registro) p.numero(2, registro);
  return p.texto(6, 'pb').texto(7, tipo).bytes(8, cuerpo).listo();
}

function persona(p) {
  let numero = 0n, nombre = '', usuario = '', foto = '';
  while (p.sigue()) switch (p.campo) {
    case 1: numero = p.grande(); break;
    case 3: nombre = p.texto(); break;
    case 38: usuario = p.texto(); break;
    case 9: case 10: { const m = p.mensaje(); if (!foto) foto = imagen(m); break; }
    default: p.salta();
  }
  const u = usuario || (numero ? String(numero) : nombre);
  return { usuario: u, nombre: nombre.trim() || u, foto };
}
/** La misma foto viene en varias direcciones. Se evita HEIC, que los navegadores no abren. */
function imagen(p) {
  const todas = [];
  try { while (p.sigue()) if (p.campo === 1) todas.push(p.texto()); else p.salta(); } catch { /* sin foto, pero el mensaje se lee */ }
  const buenas = todas.filter((u) => u.startsWith('https://'));
  return buenas.find((u) => !u.includes('.heic')) ?? '';
}

/** Convierte un mensaje de TikTok en un evento, o null si no interesa. */
export function lee(metodo, datos) {
  const p = new Proto(datos);
  let q = { usuario: '', nombre: '', foto: '' };
  if (/^WebcastLink[Mm]ic(Battle|Armies)/.test(metodo)) return leeBatalla(metodo, p);
  switch (metodo) {
    case 'WebcastChatMessage': {
      let texto = '';
      while (p.sigue()) { if (p.campo === 2) q = persona(p.mensaje()); else if (p.campo === 3) texto = p.texto(); else p.salta(); }
      return !texto.trim() || !q.usuario ? null : { tipo: 'chat', ...q, texto };
    }
    case 'WebcastGiftMessage': {
      let cantidad = 1, termina = false, racha = false, regalo = '', id = 0n, monedas = 0, img = '';
      while (p.sigue()) switch (p.campo) {
        case 2: id = p.grande(); break;
        case 5: cantidad = p.numero(); break;
        case 7: q = persona(p.mensaje()); break;
        case 9: termina = p.numero() !== 0; break;
        case 15: { const g = p.mensaje();
          while (g.sigue()) switch (g.campo) {
            case 1: { const m = g.mensaje(); img = imagen(m); break; }
            case 5: { const n = g.grande(); if (!id) id = n; break; }
            case 11: racha = g.numero() === 1; break;
            case 12: monedas = g.numero(); break;
            case 16: regalo = g.texto(); break;
            default: g.salta();
          } break; }
        default: p.salta();
      }
      // Los regalos en racha avisan muchas veces: solo cuenta el final.
      if (!q.usuario || (racha && !termina)) return null;
      return { tipo: 'regalo', ...q, regalo: regalo.trim(), regaloId: String(id), cantidad: Math.max(1, cantidad), monedas, imagen: img };
    }
    case 'WebcastSocialMessage': {
      let clave = '';
      while (p.sigue()) {
        if (p.campo === 1) { const c = p.mensaje(); while (c.sigue()) if (c.campo === 8) { const d = c.mensaje(); while (d.sigue()) if (d.campo === 1) clave = d.texto(); else d.salta(); } else c.salta(); }
        else if (p.campo === 2) q = persona(p.mensaje()); else p.salta();
      }
      if (!q.usuario) return null;
      return clave.includes('follow') ? { tipo: 'sigue', ...q } : clave.includes('share') ? { tipo: 'comparte', ...q } : null;
    }
    case 'WebcastLikeMessage': {
      let n = 0, total = 0;
      while (p.sigue()) { if (p.campo === 2) n = p.numero(); else if (p.campo === 3) total = p.numero(); else if (p.campo === 5) q = persona(p.mensaje()); else p.salta(); }
      return q.usuario ? { tipo: 'taps', ...q, cantidad: Math.min(1000, Math.max(1, n)), total } : null;
    }
    case 'WebcastRoomUserSeqMessage': {
      let ahora = 0;
      while (p.sigue()) { if (p.campo === 3) ahora = p.numero(); else p.salta(); }
      return { tipo: 'publico', usuario: '', nombre: '', cantidad: Math.max(0, ahora) };
    }
  }
  return null;
}

/** Descarga la lista completa de regalos, con los nombres en español. */
export async function bajaRegalos(sala) {
  // Sala de un live ya terminado: sirve para pedir la lista general antes de conectarse por primera vez.
  for (const s of [sala, '7722466768404564743']) if (s) try {
    const r = await baja(`${Puntos.chat}/webcast/gift/list/?` + consulta({ ...WEB, room_id: s }), TIKTOK);
    const l = r.codigo === 200 ? deJson(r.texto()) : [];
    if (l.length) return l;
  } catch (e) { console.error('Regalos:', e.message); }
  return [];
}
/** Saca los regalos de la respuesta de TikTok, estén donde estén dentro del JSON. */
export function deJson(t) {
  const r = new Map();
  // Los números de más de 15 cifras perderían precisión: se leen como texto.
  const recorre = (o, n) => {
    if (n > 60 || !o || typeof o !== 'object') return;
    if (!Array.isArray(o) && o.id !== undefined && typeof o.name === 'string' && o.name.trim() && Number.isFinite(Number(o.diamond_count))) {
      const id = String(o.id), img = o.icon ?? o.image;
      if (/^\d+$/.test(id) && !r.has(id)) r.set(id, { id, nombre: o.name.trim(), monedas: Number(o.diamond_count), imagen: String(img?.url_list?.[0] ?? '') });
    }
    for (const v of Object.values(o)) recorre(v, n + 1);
  };
  recorre(JSON.parse(t.replace(/([:[,]\s*)(\d{16,})(?=\s*[,}\]])/g, '$1"$2"')), 0);
  return [...r.values()].sort((a, b) => a.monedas - b.monedas || a.nombre.localeCompare(b.nombre));
}
