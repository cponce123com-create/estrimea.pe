import fs from 'node:fs';
import path from 'node:path';

export const MONTOS = [1, 5, 10, 20, 30, 50, 100];
const nivel = (desde, animacion, sonido, segundos) => ({ id: 'n' + desde, tipo: 'nivel', desde, activa: true, animacion, sonido, volumen: 80, segundos, medio: '', sinVerde: false, texto: '{nombre} envió {regalo}', voz: true });
export const DE_SERIE = {
  usuario: '', llave: '',
  alertas: [
    nivel(1, 'corazones', 'brillo', 4), nivel(5, 'petalos', 'acierto', 4), nivel(10, 'confeti', 'jingle', 5), nivel(20, 'estrellas', 'aplausos', 5),
    nivel(30, 'fuego', 'fanfarria', 6), nivel(50, 'fuegos', 'victoria', 7), nivel(100, 'corona', 'gol', 8),
    { ...nivel(0, 'confeti', 'copas', 4), id: 'sigue', tipo: 'sigue', texto: '{nombre} empezó a seguir', voz: true },
    { ...nivel(0, 'estrellas', 'subida', 4), id: 'comparte', tipo: 'comparte', texto: '{nombre} compartió el live', voz: false, activa: false },
  ],
  meta: { activa: true, tipo: 'seguidores', objetivo: 20, titulo: 'Meta de seguidores', sube: true },
  ranking: { activo: true, monedas: false },
  batalla: { activa: true, voz: true, apodo: '' },
  ruleta: { opciones: 'Bailar\nCantar una canción\nContar un chiste\nImitar a un famoso\nSaludar a un desconocido\nHacer diez sentadillas', porRegalo: false, monedas: 30 },
  venta: { activa: false, responde: true, cada: 15, pago: '', envio: '', lugar: '', hora: '' },
  narra: 2,
  chat: { activo: false, lee: true, groserias: '', maximo: 120, silenciados: '' },
};

const TEXTO = (max) => (v) => typeof v === 'string' ? v.replace(/[\u0000-\u001f]/g, ' ').slice(0, max) : undefined;
const LINEAS = (max) => (v) => typeof v === 'string' ? v.replace(/[^\S\n]|[\u0000-\u0009\u000b-\u001f]/g, ' ').slice(0, max) : undefined;
const SINO = (v) => typeof v === 'boolean' ? v : undefined;
const NUMERO = (a, b) => (v) => Number.isFinite(Number(v)) && v !== '' && v !== null ? Math.min(b, Math.max(a, Math.round(Number(v)))) : undefined;
const UNO = (...l) => (v) => l.includes(v) ? v : undefined;
export const ANIMACIONES = ['ninguna', 'corazones', 'petalos', 'confeti', 'estrellas', 'fuego', 'fuegos', 'corona'];
export const METAS = ['seguidores', 'taps', 'compartidos', 'regalos', 'monedas'];
const ALERTA = {
  id: TEXTO(40), tipo: UNO('nivel', 'regalo', 'sigue', 'comparte'), desde: NUMERO(0, 1e6), activa: SINO, animacion: UNO(...ANIMACIONES), sonido: TEXTO(200), volumen: NUMERO(0, 100),
  segundos: NUMERO(2, 30), medio: TEXTO(200), sinVerde: SINO, texto: TEXTO(120), voz: SINO, regaloId: TEXTO(30), regaloNombre: TEXTO(80), regaloImagen: TEXTO(600), monedas: NUMERO(0, 1e6),
};
const FORMA = {
  usuario: TEXTO(40), llave: TEXTO(200),
  meta: { activa: SINO, tipo: UNO(...METAS), objetivo: NUMERO(1, 1e9), titulo: TEXTO(40), sube: SINO },
  ranking: { activo: SINO, monedas: SINO },
  batalla: { activa: SINO, voz: SINO, apodo: TEXTO(30) },
  ruleta: { opciones: LINEAS(1000), porRegalo: SINO, monedas: NUMERO(1, 1e6) },
  venta: { activa: SINO, responde: SINO, cada: NUMERO(0, 180), pago: TEXTO(200), envio: TEXTO(200), lugar: TEXTO(120), hora: TEXTO(120) },
  narra: NUMERO(0, 7),
  chat: { activo: SINO, lee: SINO, groserias: TEXTO(2000), maximo: NUMERO(20, 300), silenciados: TEXTO(2000) },
};
/** Copia solo lo conocido y con valores válidos: lo demás se queda como estaba. */
function mezcla(base, nuevo, forma) {
  const r = { ...base };
  for (const [k, f] of Object.entries(forma)) if (nuevo && Object.hasOwn(nuevo, k)) {
    const v = typeof f === 'function' ? f(nuevo[k]) : mezcla(base[k] ?? {}, nuevo[k], f);
    if (v !== undefined) r[k] = v;
  }
  return r;
}

/** Los ajustes, en un archivo de la carpeta de datos de la persona. */
export class Datos {
  constructor(carpeta) {
    this.carpeta = carpeta; this.archivos = path.join(carpeta, 'archivos');
    fs.mkdirSync(this.archivos, { recursive: true });
    let v = {};
    try { v = JSON.parse(fs.readFileSync(path.join(carpeta, 'ajustes.json'), 'utf8')); } catch (e) {
      // Un archivo dañado se aparta en vez de borrarlo.
      if (e.code !== 'ENOENT') try { fs.renameSync(path.join(carpeta, 'ajustes.json'), path.join(carpeta, 'ajustes-danado.json')); } catch { /* nada que apartar */ }
    }
    this.v = structuredClone(DE_SERIE);
    this.cambia(v, false);
  }
  cambia(n, guarda = true) {
    const r = mezcla(this.v, n, FORMA);
    if (Array.isArray(n?.alertas)) {
      const vistas = new Set();
      r.alertas = n.alertas.slice(0, 300).map((a) => mezcla({ ...DE_SERIE.alertas.find((x) => x.id === a?.id) ?? { ...DE_SERIE.alertas[2], tipo: 'regalo' } }, a, ALERTA)).filter((a) => a.id && !vistas.has(a.id) && vistas.add(a.id));
      // Las de serie no se pueden borrar, solo apagar.
      for (const s of DE_SERIE.alertas) if (!vistas.has(s.id)) r.alertas.push(structuredClone(s));
    }
    this.v = r;
    if (guarda) this.#escribe('ajustes.json', r);
  }
  /** Se escribe aparte y se cambia de golpe, para que un corte de luz no deje el archivo a medias. */
  #escribe(n, v) { const f = path.join(this.carpeta, n); fs.writeFileSync(f + '.nuevo', JSON.stringify(v, null, 1)); fs.renameSync(f + '.nuevo', f); }
  lee(n) { try { return JSON.parse(fs.readFileSync(path.join(this.carpeta, n), 'utf8')); } catch { return null; } }
  guarda(n, v) { try { this.#escribe(n, v); } catch (e) { console.error('No se pudo guardar', n, e.message); } }
}
