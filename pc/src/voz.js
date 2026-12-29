import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { createRequire } from 'node:module';
import { paraVoz } from './texto.js';

export const NOMBRES = ['Camila', 'Mateo', 'Valeria', 'Diego', 'Lucía', 'Bruno', 'Daniela', 'Renzo'];
const HZ = 24000;

/**
 * Las ocho voces peruanas de la app, generadas en la propia PC, sin internet ni límite de uso.
 * El motor trabaja en un proceso aparte: si falla en pleno live, se vuelve a abrir solo y las alertas no se enteran.
 */
export class Voz {
  estado = 'cargando'; motivo = ''; #hijo = null; #espera = new Map(); #n = 0; #caidas = 0; #cerrado = false;

  /** `orden` es cómo se abre este mismo programa: [ejecutable, ...argumentos]. */
  arranca(orden, base, alCambiar) {
    const [programa, ...args] = orden, cambia = (e, m = '') => { this.estado = e; this.motivo = m; alCambiar(); };
    let h;
    try { h = this.#hijo = spawn(programa, args, { env: { ...process.env, ESTRIMEA_VOZ: base }, stdio: ['ignore', 'ignore', 'inherit', 'ipc'], serialization: 'advanced', windowsHide: true }); }
    catch (e) { cambia('fallo', e.message); return; }
    let abierto = 0, ido = false;
    h.on('message', (m) => {
      if (m.lista) { abierto = Date.now(); cambia('lista'); return; }
      if (m.falla) { cambia('fallo', m.falla); return; }
      this.#espera.get(m.id)?.(m.wav ? Buffer.from(m.wav) : null);
    });
    const seFue = () => {
      if (ido) return; ido = true;
      this.#hijo = null;
      for (const f of [...this.#espera.values()]) f(null);
      if (this.#cerrado || this.estado === 'fallo') return;
      if (abierto && Date.now() - abierto > 300_000) this.#caidas = 0;
      if (++this.#caidas >= 3) { cambia('fallo', 'El motor de voz se cerró varias veces.'); return; }
      cambia('cargando'); setTimeout(() => { if (!this.#cerrado) this.arranca(orden, base, alCambiar); }, 2000);
    };
    h.on('error', seFue); h.on('exit', seFue);
  }
  cierra() { this.#cerrado = true; this.#hijo?.kill(); }

  /** Devuelve un WAV, o null si no se pudo. */
  di(texto, voz) {
    if (this.estado !== 'lista' || !this.#hijo) return Promise.resolve(null);
    const id = ++this.#n;
    return new Promise((r) => {
      const fin = (v) => { clearTimeout(tope); this.#espera.delete(id); r(v); }, tope = setTimeout(() => fin(null), 40_000);
      this.#espera.set(id, fin);
      try { this.#hijo.send({ id, texto, voz }, (e) => { if (e) fin(null); }); } catch { fin(null); }
    });
  }
}

/** Lo que hace el proceso aparte: carga el motor y genera las frases una por una, en orden. */
export async function trabajaVoz(base) {
  process.on('disconnect', () => process.exit(0));
  const m = new Motor();
  try { await m.carga(base); } catch (e) { process.send({ falla: e.message }, () => process.exit(1)); return; }
  let cola = Promise.resolve();
  process.on('message', ({ id, texto, voz }) => { cola = cola.then(() => m.genera(texto, voz)).catch((e) => { console.error('Voz:', e.message); return null; }).then((wav) => { process.send({ id, wav }); }); });
  process.send({ lista: true });
}

class Motor {
  #motor = null; #voces = []; #pasos = 4;
  async carga(base) {
    const a = createRequire(path.join(base, 'motor', 'x.js'))('./sherpa-onnx.node'), f = (n) => path.join(base, 'voces', n);
    const config = { model: { pocket: { lmFlow: f('lm_flow.int8.onnx'), lmMain: f('lm_main.int8.onnx'), encoder: f('encoder.onnx'), decoder: f('decoder.int8.onnx'), textConditioner: f('text_conditioner.onnx'), vocabJson: f('vocab.json'), tokenScoresJson: f('token_scores.json') }, numThreads: 2, provider: 'cpu', debug: false }, maxNumSentences: 1 };
    const manija = await a.createOfflineTtsAsync(config);
    this.#voces = NOMBRES.map((_, i) => { const b = fs.readFileSync(f(`voz_${i}.bin`)); return new Float32Array(b.buffer.slice(b.byteOffset, b.byteOffset + b.length)); });
    this.#motor = { a, manija };
    // La primera frase siempre tarda más: se gasta aquí, sin que suene.
    if (!await this.genera('Hola, ya estoy lista.', 0)) throw new Error('El motor no generó audio.');
  }

  async genera(texto, voz) {
    const t = paraVoz(texto), antes = performance.now();
    if (!/[\p{L}\d]/u.test(t)) return null;
    // El tope según el largo es por si alguna vez no sabe cuándo terminar. Son 12 cuadros y medio por segundo.
    const r = await this.#motor.a.offlineTtsGenerateAsyncWithConfig(this.#motor.manija, { text: t, enableExternalBuffer: false, generationConfig: { silenceScale: 0.4, speed: 1, referenceAudio: this.#voces[voz], referenceSampleRate: HZ, numSteps: this.#pasos, extra: { max_frames: String(Math.min(500, 40 + t.length * 2)) } } });
    if (!r?.samples?.length) return null;
    // Cuánto tarda por cada segundo de voz: si a la PC le sobra fuerza, se usa en más calidad.
    const costo = (performance.now() - antes) / 1000 / (r.samples.length / r.sampleRate);
    if (costo < 0.35 && this.#pasos < 8) this.#pasos++; else if (costo > 0.7 && this.#pasos > 2) this.#pasos--;
    return wav(r.samples, r.sampleRate);
  }
}

/** Deja todas las voces a un volumen parecido, sin que lleguen a saturar, y las guarda como WAV. */
export function wav(x, hz) {
  let suma = 0, n = 0;
  for (const v of x) if (Math.abs(v) > 0.01) { suma += v * v; n++; }
  const nivel = n ? Math.sqrt(suma / n) : 0, sube = nivel > 0.001 ? Math.min(5, Math.max(0.5, 0.16 / nivel)) : 1;
  const b = Buffer.alloc(44 + x.length * 2);
  b.write('RIFF', 0); b.writeUInt32LE(36 + x.length * 2, 4); b.write('WAVEfmt ', 8); b.writeUInt32LE(16, 16); b.writeUInt16LE(1, 20); b.writeUInt16LE(1, 22);
  b.writeUInt32LE(hz, 24); b.writeUInt32LE(hz * 2, 28); b.writeUInt16LE(2, 32); b.writeUInt16LE(16, 34); b.write('data', 36); b.writeUInt32LE(x.length * 2, 40);
  for (let i = 0; i < x.length; i++) {
    const v = x[i] * sube, a = Math.abs(v), s = a <= 0.6 ? v : (0.6 + 0.38 * Math.tanh((a - 0.6) / 0.38)) * Math.sign(v);
    b.writeInt16LE(Math.max(-32768, Math.min(32767, Math.trunc(s * 32767))), 44 + i * 2);
  }
  return b;
}
