import { createHash, randomBytes } from 'node:crypto';
import https from 'node:https';
import http from 'node:http';

const FIRMA = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11';
const TOPE = 16_000_000;

/** Un WebSocket ya abierto, de cliente o de servidor. Sin librerías. */
export class Enchufe {
  #s; #cliente; #resto = Buffer.alloc(0); #partes = []; #tam = 0; #cod = 0; #cerrado = false; #reloj = null;
  alLlegar = () => {}; alCerrar = () => {};

  constructor(socket, cliente, cabeza) {
    this.#s = socket; this.#cliente = cliente;
    socket.setNoDelay(true); socket.setTimeout(0);
    socket.on('data', (d) => this.#recibe(d));
    socket.on('error', () => this.cierra());
    socket.on('close', () => this.#fin());
    socket.on('end', () => this.cierra());
    if (cabeza?.length) setImmediate(() => this.#recibe(cabeza));
  }
  /** Si no llega nada en este tiempo, la conexión se da por caída. */
  vigila(ms) { this.#ms = ms; this.#toca(); }
  #ms = 0;
  #toca() { if (!this.#ms) return; clearTimeout(this.#reloj); this.#reloj = setTimeout(() => this.cierra(), this.#ms); this.#reloj.unref?.(); }
  #fin() { if (this.#cerrado) return; this.#cerrado = true; clearTimeout(this.#reloj); this.alCerrar(); }

  envia(d) { typeof d === 'string' ? this.#marco(1, Buffer.from(d)) : this.#marco(2, d); }
  late() { this.#marco(9, Buffer.alloc(0)); }
  cierra() { if (this.#cerrado) return; try { this.#marco(8, Buffer.alloc(0)); this.#s.destroySoon?.(); } catch { /* ya estaba cerrado */ } this.#fin(); }
  get atrasado() { return this.#s.writableLength > 4_000_000; }

  #marco(codigo, cuerpo) {
    if (this.#cerrado || this.#s.destroyed) return;
    const n = cuerpo.length, m = this.#cliente ? 0x80 : 0;
    const h = n < 126 ? Buffer.from([0x80 | codigo, m | n]) : n < 65536 ? Buffer.from([0x80 | codigo, m | 126, n >> 8, n & 255])
      : (() => { const b = Buffer.alloc(10); b[0] = 0x80 | codigo; b[1] = m | 127; b.writeBigUInt64BE(BigInt(n), 2); return b; })();
    if (!this.#cliente) { this.#s.write(Buffer.concat([h, cuerpo])); return; }
    const k = randomBytes(4), c = Buffer.from(cuerpo);
    for (let i = 0; i < n; i++) c[i] ^= k[i & 3];
    this.#s.write(Buffer.concat([h, k, c]));
  }

  #recibe(d) {
    if (this.#cerrado) return;
    this.#toca();
    let b = this.#resto.length ? Buffer.concat([this.#resto, d]) : d;
    while (b.length >= 2) {
      const final = b[0] & 0x80, codigo = b[0] & 15, tapado = b[1] & 0x80;
      let n = b[1] & 127, i = 2;
      if (n === 126) { if (b.length < 4) break; n = b.readUInt16BE(2); i = 4; }
      else if (n === 127) { if (b.length < 10) break; n = Number(b.readBigUInt64BE(2)); i = 10; }
      if (n + this.#tam > TOPE) { this.cierra(); return; }
      const k = tapado ? i : -1;
      if (tapado) i += 4;
      if (b.length < i + n) break;
      let c = b.subarray(i, i + n);
      if (tapado) { c = Buffer.from(c); for (let j = 0; j < n; j++) c[j] ^= b[k + (j & 3)]; }
      b = b.subarray(i + n);
      if (codigo === 8) { this.cierra(); return; }
      if (codigo === 9) { this.#marco(10, c); continue; }
      if (codigo === 10) continue;
      if (codigo) this.#cod = codigo;
      this.#partes.push(c); this.#tam += n;
      if (!final) continue;
      const todo = this.#partes.length === 1 ? this.#partes[0] : Buffer.concat(this.#partes);
      this.#partes = []; this.#tam = 0;
      try { this.alLlegar(this.#cod === 1 ? todo.toString('utf8') : todo); } catch (e) { console.error('Mensaje no entendido:', e.message); }
      if (this.#cerrado) return;
    }
    this.#resto = Buffer.from(b);
  }
}

const acepta = (llave) => createHash('sha1').update(llave + FIRMA).digest('base64');

/** Abre una conexión hacia afuera, con las cabeceras que hagan falta. */
export function conecta(url, cabeceras, espera = 20000) {
  return new Promise((bien, mal) => {
    const corte = url.indexOf('/', url.indexOf('://') + 3), base = new URL(corte < 0 ? url : url.slice(0, corte));
    const seguro = base.protocol === 'wss:';
    const llave = randomBytes(16).toString('base64');
    const p = (seguro ? https : http).request({
      host: base.hostname, port: base.port || (seguro ? 443 : 80), path: corte < 0 ? '/' : url.slice(corte), agent: false,
      headers: { ...cabeceras, Upgrade: 'websocket', Connection: 'Upgrade', 'Sec-WebSocket-Version': '13', 'Sec-WebSocket-Key': llave },
    });
    p.setTimeout(espera, () => p.destroy(new Error('Sin respuesta')));
    p.on('error', mal);
    p.on('response', (r) => { r.resume(); mal(new Error('TikTok rechazó la conexión ' + (r.headers['handshake-msg'] || r.statusCode))); });
    p.on('upgrade', (r, socket, cabeza) => {
      if (r.headers['sec-websocket-accept'] !== acepta(llave)) { socket.destroy(); mal(new Error('Respuesta de conexión inválida')); return; }
      bien(new Enchufe(socket, true, cabeza));
    });
    p.end();
  });
}

/** Atiende a una página que quiere conectarse a este programa. */
export function atiende(pide, socket, cabeza) {
  const llave = pide.headers['sec-websocket-key'];
  if (!llave) { socket.destroy(); return null; }
  socket.write(`HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${acepta(llave)}\r\n\r\n`);
  return new Enchufe(socket, false, cabeza);
}
