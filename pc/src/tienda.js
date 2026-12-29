import { antes, solo, cosa as contar } from './numeros.js';
import { enLlano, deChat } from './texto.js';
import * as L from './listas-tienda.js';

/**
 * El asistente de ventas. Igual que Tienda.kt en la app: compara los comentarios con el catálogo, sin internet, y solo dice lo que está escrito.
 * Un producto: { id, nombre, precio, opciones: [{ nombre, fuera, precio, stock }], fuera, stock, combos: [{ cuantos, precio, cadaUno }], foto }.
 * Los precios van en céntimos; 0 es «sin precio». Un stock de -1 es «no se lleva la cuenta».
 */

// ---------- Productos ----------

const agotada = (o) => o.fuera || o.stock === 0;
const porOpcion = (p) => p.opciones.some((o) => o.stock >= 0);
/** Cuántos quedan de esa opción o, sin ella, de todo. -1: no se sabe o no hay límite. */
export const queda = (p, o = null) => !porOpcion(p) ? p.stock : o ? o.stock : p.opciones.every((x) => x.stock >= 0) ? p.opciones.reduce((s, x) => s + x.stock, 0) : -1;
const agotado = (p) => p.fuera || (!porOpcion(p) && p.stock === 0);
export const hay = (p) => !agotado(p) && (!p.opciones.length || p.opciones.some((o) => !agotada(o)));
export const disponibles = (p) => agotado(p) ? [] : p.opciones.filter((o) => !agotada(o));
/** Lo que cuestan n al precio normal, con los combos que más convengan. */
export function costo(p, n) {
  if (p.precio <= 0) return 0;
  const cada = Math.min(p.precio, ...p.combos.filter((c) => c.cadaUno && n >= c.cuantos).map((c) => c.precio)), c = [0];
  for (let i = 1; i <= n; i++) { c[i] = c[i - 1] + cada; for (const x of p.combos) if (!x.cadaUno && x.cuantos <= i) c[i] = Math.min(c[i], c[i - x.cuantos] + x.precio); }
  return c[n];
}
export function centimos(t) { const m = /\d{1,6}(?:[.,]\d{1,2})?/.exec(t); if (!m) return 0; const [a, b = ''] = m[0].replace(',', '.').split('.'); return Number(a) * 100 + Number(b.padEnd(2, '0')); }
/** Para la pantalla: 1250 es «12.50». */
export const monto = (c) => c % 100 === 0 ? String(c / 100) : `${Math.floor(c / 100)}.${String(c % 100).padStart(2, '0')}`;
/** Para la voz: 150 es «un sol cincuenta». */
export function soles(c) { const s = Math.floor(c / 100), r = c % 100; return !s ? contar(r, 'céntimo', 'céntimos') : contar(s, 'sol', 'soles') + (r ? ' ' + solo(r) : ''); }
const limpio = (t) => t.replace(/[\u0000-\u001f|~]/g, ' ').trim().slice(0, 60);

/** «grande 12, chico 8.50»: una opción puede traer su precio al final. Conserva lo que estaba agotado y su stock. */
export function leeOpciones(t, previas = []) {
  const vistas = new Set();
  return t.split(/[,\n]/).map((x) => x.trim()).filter(Boolean).map((x) => {
    const m = L.CON_PRECIO.exec(x);
    // «Talla 38» y «38» son tallas, no precios.
    const [n, p] = m && !/^(talla|número|numero|nro|modelo)$/i.test(m[1]) ? [m[1].replace(L.COLA, '').trim(), centimos(m[2])] : [x, 0];
    const ya = previas.find((o) => o.nombre.toLowerCase() === n.toLowerCase());
    return { nombre: n.slice(0, 40), fuera: ya?.fuera ?? false, precio: p, stock: ya?.stock ?? -1 };
  }).filter((o) => !vistas.has(o.nombre.toLowerCase()) && vistas.add(o.nombre.toLowerCase())).slice(0, 40);
}
/** «3 por 10, desde 12 a 8», separados por comas o en varias líneas. */
export function leeCombos(t) {
  const vistos = new Set();
  return t.toLowerCase().replace(/á/g, 'a').replace(/(\d),\s*(a|por) /g, '$1 $2 ').replace(/,(?=\d{1,3} ?(?:por|x|a)\b)/g, ';').split(/[\n;]|,(?!\d)/).map((x) => {
    const m = L.COMBO.exec(x.trim().replace(/^la /, '').replace(/^los /, '').replace(/^las /, ''));
    if (!m) return null;
    const n = /^\d+$/.test(m[2]) ? Number(m[2]) : m[2].includes('par') ? 2 : m[2].includes('media') ? 6 : 12, p = centimos(m[3]);
    return n < 2 || n > 500 || p <= 0 ? null : { cuantos: n, precio: p, cadaUno: !!m[1] || !!m[4] };
  }).filter((c) => c && !vistos.has(c.cuantos + '' + c.cadaUno) && vistos.add(c.cuantos + '' + c.cadaUno)).sort((a, b) => a.cuantos - b.cuantos).slice(0, 6);
}
/** Varios de una vez, uno por línea: «Blusas 10» o «Marcianos 1: mango, papaya». */
export const leeVarios = (t) => t.split('\n').map((l) => {
  const x = l.trim().replace(/^[-•* ]+/, '');
  if (!x) return null;
  const i = x.indexOf(':'), a = (i < 0 ? x : x.slice(0, i)).trim(), m = L.CON_PRECIO.exec(a.replace(/[.,]+$/, ''));
  const nombre = limpio((m ? m[1].replace(L.COLA, '') : a).trim().replace(/[, -]+$/, ''));
  return /\p{L}/u.test(nombre) ? { id: 0, nombre, precio: m ? centimos(m[2]) : 0, opciones: leeOpciones(i < 0 ? '' : x.slice(i + 1)), fuera: false, stock: -1, combos: [], foto: '' } : null;
}).filter(Boolean);

export const total = (p) => p.cosas.reduce((s, c) => s + c.cuanto * c.precio, 0) - (p.rebaja || 0);

// ---------- Palabras ----------

const mayus = (t) => t && t[0].toUpperCase() + t.slice(1);
/** «Marcianos» en medio de una frase; «BB» se queda igual. */
const minus = (t) => t.length > 1 && t[1] !== t[1].toLowerCase() ? t : t && t[0].toLowerCase() + t.slice(1);
const VOCALES = 'aeiouáéíóú', vocal = (c) => !!c && VOCALES.includes(c.toLowerCase());
/** Une singular y plural: «marciano» y «marcianos», «pantalón» y «pantalones». */
const raiz = (w) => w.length > 5 && w.endsWith('es') && 'nrldz'.includes(w.at(-3)) ? w.slice(0, -2) : w.length > 3 && w.endsWith('s') ? w.slice(0, -1) : w.length > 4 && w.endsWith('e') && 'nrld'.includes(w.at(-2)) ? w.slice(0, -1) : w;
/** Perdona una letra equivocada en palabras largas: «maracuya» y «maracuja». */
export function parecido(a, b) {
  if (a === b) return true;
  if (a.length < 5 || b.length < 5 || Math.abs(a.length - b.length) > 1) return false;
  const n = Math.min(a.length, b.length); let i = 0, j = 0;
  while (i < n && a[i] === b[i]) i++;
  while (j < n - i && a[a.length - 1 - j] === b[b.length - 1 - j]) j++;
  return Math.max(a.length, b.length) - i - j <= 1 && i > 0;
}
const PARA = new Set(['de', 'con', 'para', 'en', 'talla', 'sin', 'a']);
/** «Mini donas»: estas palabras no cambian, y el género lo da la que sigue. */
const FIJAS = new Set(['mini', 'maxi', 'super', 'súper', 'extra']);
function porPalabra(t, f) { const p = t.split(' '); for (let i = 0; i < p.length && !PARA.has(p[i]); i++) if (!FIJAS.has(p[i].toLowerCase()) || i === p.length - 1) p[i] = f(p[i]); return p.join(' '); }
export const singular = (t) => porPalabra(t, (w) => w.endsWith('iones') || w.endsWith('ones') ? w.slice(0, -4) + 'ón' : w.length > 4 && w.endsWith('es') && 'rlnd'.includes(w.at(-3)) && vocal(w.at(-4)) ? w.slice(0, -2) : w.length > 3 && w.endsWith('s') && vocal(w.at(-2)) ? w.slice(0, -1) : w);
export const plural = (t) => porPalabra(t, (w) => !w || w.at(-1).toLowerCase() === 's' || /\d$/.test(w) ? w : w.endsWith('ón') ? w.slice(0, -2) + 'ones' : vocal(w.at(-1)) ? w + 's' : w.endsWith('z') ? w.slice(0, -1) + 'ces' : /\p{L}$/u.test(w) ? w + 'es' : w);
const unir = (l) => l.length < 2 ? l.join('') : l.slice(0, -1).join(', ') + (/^h?i(?!e)/i.test(l.at(-1)) ? ' e ' : ' y ') + l.at(-1);
/** Las letras de una talla se dicen por su nombre: «talla eme». */
const decirTallas = (t) => t.replace(new RegExp(L.TALLA_EN, 'gi'), (_, x) => 'talla ' + L.LETRAS[x.toLowerCase()]);
const articulo = (t) => /(a|ión)$/.test(primera(t)) ? 'una ' : 'un ';
const primera = (t) => { const p = t.split(' '); return p.length > 1 && FIJAS.has(p[0].toLowerCase()) ? p[1] : p[0]; };
const esTalla = (o) => L.TALLAS.test(o.nombre.trim());
const tamano = (o) => L.TAMANOS.has(enLlano(o.nombre));
const algunaDe = (l, t) => l.some((x) => t.includes(` ${x} `));
const numero = (w) => /^\d+$/.test(w) ? Number(w) : null;
const cantidad = (w) => Object.hasOwn(L.CANTIDADES, w) ? L.CANTIDADES[w] : numero(w);

export const RUBROS = { comida: ['de ', 'Caseros'], ropa: ['en ', 'Amigas'], belleza: ['en ', 'Amigas'], otro: ['', 'Caseros'] };
export const VENTA_VACIA = { negocio: '', vende: '', rubro: 'otro', productos: [], pedidos: [], dudas: [], enPantalla: 0 };
const ESPERA = 30000;

export class Tienda {
  #dicho = new Map(); #falta = new Map(); #ultimo = ''; #ultimoMs = 0; #vuelta = 0; #avisos = 0;
  oferta = { id: 0, precio: 0, hasta: 0 };
  /** `v` son los datos, que se guardan con `guarda()` cada vez que cambian. */
  constructor(v, guarda = () => {}) { this.v = v; this.guarda = guarda; }

  producto(id) { return this.v.productos.find((p) => p.id === id) ?? null; }
  get enPantalla() { return this.v.enPantalla ? this.producto(this.v.enPantalla) : null; }
  get #enNegocio() { return this.v.negocio.trim() ? ` en ${this.v.negocio.trim()}` : ''; }
  get #vende() { return this.v.vende.trim().replace(/\.+$/, '').replace(/^(?:vendo|vendemos) /i, ''); }

  // ---------- Producto en pantalla y oferta ----------

  esconde() { this.v.enPantalla = 0; this.guarda(); }
  muestra(p) {
    this.v.enPantalla = p.id; this.guarda();
    const o = p.opciones.length > 1 ? disponibles(p)[0] : null;
    return `¡Miren! ${mayus(this.conOpciones(p))}.${this.#enCombo(p)}${this.#pocos(p)}` + (hay(p) ? ` Para pedir, escriban: mío${o ? decirTallas(` ${this.#nexo(o)}${minus(o.nombre)}`) : ''}.` : '');
  }
  #enOferta(p) { return this.oferta.hasta > 0 && p.id === this.oferta.id; }
  precio(p, o = null) { return this.#enOferta(p) ? this.oferta.precio : o && o.precio > 0 ? o.precio : p.precio; }
  ofrece(p, precio, minutos, ahora) {
    this.oferta = { id: p.id, precio, hasta: ahora + 6000 + minutos * 60000 }; this.#avisos = minutos > 2 ? 0 : 1;
    return `¡Oferta relámpago! ${mayus(p.nombre)} a ${soles(precio)}, solo por ${contar(minutos, 'minuto', 'minutos')}.${p.precio > precio ? ` Antes, ${soles(p.precio)}.` : ''} ${this.#comoPedir(p)}`;
  }
  cortaOferta() { this.oferta.hasta = 0; }
  /** Una vez por segundo: recuerda la oferta y avisa cuando acaba. */
  tic(ahora) {
    if (this.oferta.hasta <= 0) return '';
    const p = this.producto(this.oferta.id), q = this.oferta.hasta - ahora;
    if (!p) { this.cortaOferta(); return ''; }
    if (q <= 0) { this.cortaOferta(); return `Se acabó la oferta de ${minus(p.nombre)}.` + (p.precio > 0 ? ` Vuelve a su precio de siempre: ${soles(p.precio)}.` : ''); }
    if (this.#avisos < 2 && q <= 60000) { this.#avisos = 2; return `¡Último minuto de la oferta! ${mayus(p.nombre)} a ${soles(this.oferta.precio)}.`; }
    return '';
  }

  #ella(p) { return primera(plural(minus(p.nombre))).endsWith('as'); }
  #quedan(p, o = null) { const n = queda(p, o); return (n === 1 ? 'queda ' : 'quedan ') + this.#hablado(this.#cosa(p, porOpcion(p) ? o : null, n)); }
  #pocos(p, o = null, tope = 5) { const n = queda(p, o); return hay(p) && n >= 1 && n <= tope ? ` ¡Solo ${this.#quedan(p, o)}!` : ''; }
  /** «De blusas quedan tres en talla ese y una en talla eme». */
  #cadaUna(p) { return `De ${minus(p.nombre)} quedan ` + unir(disponibles(p).filter((o) => o.stock > 0).map((o) => (o.stock === 1 ? (this.#ella(p) ? 'una' : 'uno') : antes(o.stock, this.#ella(p))) + ' ' + decirTallas((this.#nexo(o) === 'talla ' ? 'en talla ' : this.#nexo(o)) + minus(o.nombre)))) + '.'; }
  #combosDe(p) { return unir(p.combos.map((x) => x.cadaUno ? `desde ${antes(x.cuantos, this.#ella(p))} a ${soles(x.precio)} cada ${this.#ella(p) ? 'una' : 'uno'}` : `${antes(x.cuantos, this.#ella(p))} por ${soles(x.precio)}`)); }
  #conCombo(p) { return p.combos.length > 0 && p.precio > 0 && !this.#enOferta(p); }
  #enCombo(p) { return hay(p) && this.#conCombo(p) ? ` ¡En combo, ${this.#combosDe(p)}!` : ''; }

  // ---------- Pedidos ----------

  /** Con `nuevo` nulo se cancela, y lo que no estaba pagado ni entregado vuelve al stock. */
  cambia(p, nuevo) {
    const i = this.v.pedidos.findIndex((x) => x.usuario === p.usuario && x.hora === p.hora);
    if (i < 0) return;
    if (!nuevo) { const x = this.v.pedidos[i]; if (!x.pagado && !x.entregado) this.#mueve(x.cosas, 1); this.v.pedidos.splice(i, 1); } else this.v.pedidos[i] = { ...this.v.pedidos[i], ...nuevo };
    this.guarda();
  }
  #mueve(cosas, signo) {
    for (const c of cosas) {
      const p = c.id > 0 && this.producto(c.id); if (!p) continue;
      const pon = (x) => { if (x.stock >= 0) x.stock = Math.min(9999, Math.max(0, x.stock + signo * c.cuanto)); };
      if (porOpcion(p)) p.opciones.filter((o) => o.nombre === c.op).forEach(pon); else pon(p);
    }
    this.guarda();
  }
  /** Lo que se ahorra con los combos. Se mezclan sabores y tallas, siempre que cuesten lo normal. */
  #rebaja(cosas) {
    return [...new Set(cosas.filter((c) => c.id > 0).map((c) => c.id))].reduce((s, id) => {
      const p = this.producto(id); if (!p?.combos.length || p.precio <= 0) return s;
      const n = cosas.filter((c) => c.id === id && c.precio === p.precio).reduce((t, c) => t + c.cuanto, 0);
      return s + n * p.precio - costo(p, n);
    }, 0);
  }
  /** Suma cosas al pedido abierto de esa persona o empieza uno. Lo ya pagado no se toca. */
  #anota(u, nombre, cosas, ahora) {
    const abierto = this.v.pedidos.findLast((p) => p.usuario === u && !p.pagado && !p.avisado && !p.entregado && ahora - p.hora < 12 * 3_600_000), junto = (abierto?.cosas ?? []).map((c) => ({ ...c }));
    for (const c of cosas) { const x = junto.find((j) => j.que === c.que && j.precio === c.precio && j.id === c.id && j.op === c.op); if (x) x.cuanto = Math.min(999, x.cuanto + c.cuanto); else junto.push({ ...c }); }
    const p = { usuario: u, nombre, hora: abierto?.hora ?? ahora, cosas: junto, pagado: false, entregado: false, avisado: false, rebaja: this.#rebaja(junto) };
    if (abierto) this.cambia(abierto, p); else { this.v.pedidos.push(p); if (this.v.pedidos.length > 300) this.v.pedidos.shift(); this.guarda(); }
    return p;
  }
  borraPedidos() { this.v.pedidos = []; this.#falta.clear(); this.guarda(); }
  duda(d) { const l = this.v.dudas; if (!l.some((x) => x.usuario === d.usuario && x.texto === d.texto)) { l.push(d); if (l.length > 40) l.shift(); this.guarda(); } }
  /** Empieza un live. `mismo`: es el de antes, que se cortó. */
  olvida(mismo = false) { if (!mismo) { this.v.dudas = []; this.v.enPantalla = 0; this.guarda(); } this.#dicho.clear(); this.#falta.clear(); this.cortaOferta(); this.#vuelta = 0; }

  /** La lista entera, para mandársela a uno mismo o a quien reparte. Los asteriscos son las negritas de WhatsApp. */
  cierre() {
    const gente = new Map(); for (const p of this.v.pedidos) gente.set(p.usuario, [...(gente.get(p.usuario) ?? []), p]);
    const suma = (l) => l.reduce((s, p) => s + total(p), 0), debe = suma(this.v.pedidos.filter((p) => !p.pagado));
    const escrito = (p) => p.cosas.map((c) => `${c.cuanto} × ${c.que}` + (c.precio > 0 ? `: S/ ${monto(c.cuanto * c.precio)}` : '')).join('\n') + (p.rebaja > 0 ? `\nCombo: −S/ ${monto(p.rebaja)}` : '');
    const r = [`*Cierre de ventas*\n${gente.size} ${gente.size === 1 ? 'cliente' : 'clientes'}, S/ ${monto(suma(this.v.pedidos))} en total` + (debe > 0 ? `\nPor cobrar: S/ ${monto(debe)}` : '')];
    for (const [u, l] of gente) { const t = suma(l), d = suma(l.filter((p) => !p.pagado)); r.push(`*${l.at(-1).nombre}* (@${u})\n` + l.map(escrito).join('\n') + (t > 0 ? `\nTotal: S/ ${monto(t)}` : '') + (l.every((p) => p.pagado) ? ', pagado' : l.every((p) => p.pagado || p.avisado) ? ', dice que ya pagó' : d > 0 && d < t ? `, debe S/ ${monto(d)}` : '')); }
    const alista = new Map(); for (const p of this.v.pedidos) if (!p.entregado) for (const c of p.cosas) alista.set(c.que, (alista.get(c.que) ?? 0) + c.cuanto);
    if (alista.size) r.push('*Para alistar*\n' + [...alista].sort((a, b) => b[1] - a[1]).map(([q, n]) => `${n} × ${q}`).join('\n'));
    return r.join('\n\n');
  }

  // ---------- Entender ----------

  /** Qué producto y qué opción nombra un texto ya en llano. */
  #halla(t, l) {
    const p = t.split(' ').map(raiz);
    // Se perdonan los errores de tipeo, pero una palabra que ya está en el catálogo vale solo por sí misma: «chica» no es «chicha».
    const propias = new Set([...this.v.productos, ...l].flatMap((x) => (enLlano(x.nombre) + ' ' + x.opciones.map((o) => enLlano(o.nombre)).join(' ')).split(' ')).map(raiz));
    const calza = (a, b) => a === b || (!(propias.has(a) && propias.has(b)) && parecido(a, b)), largo = (q) => q.reduce((s, x) => s + x.length, 0);
    const esta = (que) => { const q = enLlano(que).split(' ').filter((w) => w && !L.VACIAS.has(w)).map(raiz); return q.length && q.every((x) => p.some((w) => calza(w, x))) ? largo(q) : 0; };
    const algo = (que) => largo(enLlano(que).split(' ').filter((w) => w.length > 3 && !L.VACIAS.has(w)).map(raiz).filter((x) => p.some((w) => calza(w, x))));
    // Primero el nombre completo más largo que calce: «polo manga larga» antes que «polo». Si no, el que comparta más palabras.
    const mejores = (cosas) => { for (const como of [esta, algo]) { const m = cosas.map((c) => [c, como(c.nombre)]).filter((x) => x[1] > 0); if (m.length) { const tope = Math.max(...m.map((x) => x[1])); return m.filter((x) => x[1] === tope).map((x) => x[0]); } } return []; };
    const nombrados = mejores(l);
    // Una talla como «M» o «32» solo vale después del producto o de una palabra que la anuncie; si no, puede ser una cantidad.
    const corta = (o, x) => { const i = p.lastIndexOf(raiz(enLlano(o.nombre))); if (i < 0) return false; const n = enLlano(x.nombre).split(' ').map(raiz); return p.length <= 2 || (i > 0 && L.ANUNCIA.has(p[i - 1])) || p.slice(0, i).some((w) => w.length > 2 && n.some((y) => calza(w, y))); };
    const opcion = (x) => x.opciones.find((o) => o.nombre.length <= 3 && corta(o, x)) ?? ((m) => m.find((o) => !agotada(o)) ?? m[0] ?? null)(mejores(x.opciones.filter((o) => o.nombre.length > 3)));
    if (nombrados.length) {
      const x = nombrados.find((n) => n.opciones.length && opcion(n)) ?? nombrados.find(hay) ?? nombrados[0], o = opcion(x);
      return { producto: x, opcion: o, porNombre: true, varios: nombrados.length > 1 && !o ? nombrados : [] };
    }
    const peso = (x) => (x.id === this.v.enPantalla ? 2 : 0) + (hay(x) ? 1 : 0);
    for (const x of [...l].sort((a, b) => peso(b) - peso(a))) { const o = opcion(x); if (o) return { producto: x, opcion: o, porNombre: false, varios: [] }; }
    return null;
  }

  /**
   * Lo que hay que decir ante un comentario: { dice, clave, pedido }, o null si no es para la tienda.
   * Si se acaba de contestar lo mismo, `dice` llega vacío.
   */
  llega(usuario, nombre, mensaje, ahora) {
    const l = this.v.productos, negocio = this.v.negocio.trim(), vende = this.#vende;
    if (!l.length && !negocio && !vende) return null;
    const u = usuario.toLowerCase(), t = enLlano(mensaje).split(' ').map((w) => w === 'q' || w === 'k' ? 'que' : w).join(' ');
    if (!t) return null;
    const conT = ` ${t} `, pregunta = mensaje.includes('?'), espacios = t.split(' ').length - 1, di = (clave, texto) => this.#contesta(clave, nombre, texto, ahora);
    if (L.PIROPO.test(conT)) return null;
    if (negocio && L.COMO_SE_LLAMA.test(conT)) return di('negocio', `Esto es ${negocio}.${vende ? ` Vendemos ${minus(vende)}.` : ''}`);
    if (!l.length) return vende && algunaDe(L.LISTA, conT) ? di('lista', `Vendemos ${minus(vende)}.`) : null;
    const suyosTodos = this.v.pedidos.filter((p) => p.usuario === u);
    // «Ya te yapeé»: queda por confirmar. Solo quien vende puede darlo por pagado.
    if (!pregunta && L.YA_PAGO.test(conT) && !/ (?:no|nunca|todavia|aun) /.test(conT)) {
      const debe = suyosTodos.filter((p) => !p.pagado && !p.avisado);
      if (debe.length) {
        this.#falta.delete(u);
        for (const p of debe) this.cambia(p, { avisado: true });
        const s = debe.reduce((x, p) => x + total(p), 0);
        return { dice: `Gracias, ${nombre}. Revisamos tu pago${s > 0 ? ` de ${soles(s)}` : ''} y te confirmamos.`, clave: 'aviso', pedido: true };
      }
      if (suyosTodos.some((p) => p.avisado && !p.pagado)) return di('aviso:' + u, 'Tu pago está por confirmar.');
      if (suyosTodos.length) return di('aviso:' + u, 'Tu pago ya está confirmado. ¡Gracias!');
    }
    const f = this.#falta.get(u);
    if (f) {
      if (ahora > f.hasta) this.#falta.delete(u);
      else if (espacios < 4) { const p = this.producto(f.id), o = p && disponibles(p).find((x) => this.#halla(t, [{ id: 1, nombre: '\u0000', precio: 0, opciones: [x], combos: [], stock: -1 }])); if (o) { this.#falta.delete(u); return this.#confirma(u, nombre, [this.#cosa(p, o, f.cuanto)], ahora); } }
    }
    const m = this.enPantalla;
    if (L.QUEDAN.test(conT)) {
      const h = this.#halla(t, l), con = l.filter(hay), p = h?.producto ?? m ?? (con.length === 1 ? con[0] : null), o = h?.opcion ?? null;
      if (p && hay(p) && porOpcion(p) && !o) return di(`quedan:${p.id}:${p.opciones.map((x) => x.stock)}`, disponibles(p).some((x) => x.stock > 0) ? this.#cadaUna(p) : `Sí, todavía hay ${minus(p.nombre)}.`);
      if (p && hay(p) && queda(p, o) > 0) return di(`quedan:${p.id}:${o?.nombre}:${queda(p, o)}`, `${mayus(this.#quedan(p, o))}.`);
    }
    // «Quiero dos», «me puede separar una blusa» y también, sin más, «2 de mango».
    const empieza = !algunaDe(L.CUENTA, conT) ? cantidad(L.EMPIEZA_CON.exec(t)?.[1] ?? '') ?? 0 : 0;
    if (!pregunta && !algunaDe(L.NO_PIDE, conT) && ((m && L.MIO.test(t) && espacios < 6) || algunaDe(L.PIDE, conT) || (empieza >= 1 && empieza <= 200))) {
      const r = this.#pedido(u, nombre, t, l, m, ahora); if (r) return r;
      if (l.some(hay)) {
        // «Yo quiero uno», sin decir qué.
        if (t.split(' ').every((w) => L.GENERICAS.has(w) || L.QUIERE.has(w))) return di('elige', `¿Qué te gustaría? ${this.#todo(l)}`);
        if (new RegExp(`(?:\\d{1,3}|${Object.keys(L.CANTIDADES).join('|')}) de [a-z]{4,}`).test(t)) return di('no hay', `De eso no tenemos por ahora. ${this.#todo(l)}`);
      }
    }
    // «¿Precio por mayor?», «¿hay combo?»
    if (L.POR_MAYOR.test(conT)) {
      const p = this.#halla(t, l)?.producto ?? m, con = (p ? [p] : l).filter((x) => hay(x) && this.#conCombo(x));
      if (con.length) return di(`combo:${p?.id}`, con.slice(0, 5).map((x) => `${mayus(minus(x.nombre))}: ${this.#combosDe(x)}.`).join(' '));
    }
    if (L.OFERTAS.test(conT) && this.oferta.hasta > ahora) { const p = this.producto(this.oferta.id); if (p && hay(p)) return di('oferta', `Sí, ${minus(p.nombre)} a ${soles(this.oferta.precio)}, por ${contar(Math.max(1, Math.floor((this.oferta.hasta - ahora + 59000) / 60000)), 'minuto', 'minutos')} más.`); }
    if (L.SU_CUENTA.test(conT)) {
      const suyos = suyosTodos.filter((p) => !p.entregado), debe = suyos.filter((p) => !p.pagado), s = debe.reduce((x, p) => x + total(p), 0);
      return di('cuenta:' + u, !suyos.length ? 'Todavía no tengo un pedido tuyo.' : !debe.length ? 'Tu pedido ya está pagado.' : debe.every((p) => p.avisado) ? 'Tu pago está por confirmar.' : `Llevas ${unir(debe.flatMap((p) => p.cosas).map((c) => this.#hablado(c)))}.` + (s > 0 ? ` Son ${soles(s)}.` : ''));
    }
    const abierto = suyosTodos.findLast((p) => !p.pagado && !p.avisado && !p.entregado);
    if (algunaDe([...L.QUITA, ...L.CANCELA], conT) && suyosTodos.some((p) => p.avisado && !p.pagado) && !abierto) return di('aviso:' + u, 'Ya avisaste tu pago, así que ese cambio lo ve quien vende.');
    // «Quita las medias» saca solo eso; «cancela mi pedido», todo.
    const cancelado = () => { this.cambia(abierto, null); this.#falta.delete(u); return { dice: `Listo, ${nombre}. Tu pedido quedó cancelado.`, clave: 'cancela:' + u, pedido: true }; };
    if (algunaDe(L.QUITA, conT)) {
      const x = this.#halla(t, l);
      if (x?.porNombre) {
        if (!abierto) return null;
        const que = x.opcion && this.#cosa(x.producto, x.opcion, 1).que, fuera = abierto.cosas.filter((c) => c.id === x.producto.id && (!que || c.que === que));
        if (!fuera.length) return null;
        const resto = abierto.cosas.filter((c) => !fuera.includes(c));
        if (!resto.length) return cancelado();
        this.#falta.delete(u); this.#mueve(fuera, 1);
        const n = { ...abierto, cosas: resto, rebaja: this.#rebaja(resto) }; this.cambia(abierto, n);
        return { dice: `Listo, ${nombre}. Quité ${unir(fuera.map((c) => this.#hablado(c)))}.` + (total(n) > 0 ? ` Tu pedido queda en ${soles(total(n))}.` : ''), clave: 'quita:' + u, pedido: true };
      }
    }
    if (algunaDe(L.CANCELA, conT)) return abierto ? cancelado() : null;

    const precio = algunaDe(L.PRECIO, conT), lista = algunaDe(L.LISTA, conT), pideHay = algunaDe(L.HAY, conT), interes = algunaDe(L.INTERES, conT);
    const soloPrecio = precio && (pregunta || algunaDe(L.SOLO_PRECIO, conT)) && t.replace(/^mas /, '').split(' ').every((w) => L.GENERICAS.has(w) || (m && cantidad(w) !== null));
    const nombrado = this.#halla(t, l);
    // Sin decir qué, preguntan por lo que se está enseñando.
    const x = nombrado ?? (m && (soloPrecio || (lista && m.opciones.length && L.POR_OPCION.test(conT))) ? { producto: m, opcion: null, porNombre: false, varios: [] } : null);
    if (!x) {
      // «¿Hay de fresa?», cuando fresa no está en el catálogo.
      const w = pideHay && / (?:de|sabor|talla|color|en|tamano) ([a-z0-9]{1,14}) /.exec(conT)?.[1];
      if (w) { const con = m && disponibles(m).length ? [m] : l.filter((p) => disponibles(p).length); if (!L.SIN_SENTIDO.has(w) && con.length === 1) return di('no:' + w, `De eso no tenemos por ahora. Hay ${this.conOpciones(con[0])}.`); }
      return lista || soloPrecio ? di('lista', (vende && conT.includes(' vend') ? `Vendemos ${minus(vende)}. ` : '') + this.#todo(l)) : null;
    }
    // «Zapatillas 38», sin más, también pregunta.
    const soloNombra = nombrado?.porNombre && !nombrado.varios.length && espacios < 5 && t.split(' ').every((w) => L.VACIAS.has(w) || L.ANUNCIA.has(w) || (enLlano(nombrado.producto.nombre) + ' ' + enLlano(nombrado.opcion?.nombre ?? '')).split(' ').some((y) => parecido(raiz(y), raiz(w))));
    if (!(precio || lista || pideHay || interes || pregunta || soloNombra)) return null;
    const conPrecio = (l2) => unir(l2.slice(0, 5).map((p) => minus(p.nombre) + this.#seguido(p)));
    // «¿Cuánto la chompa y la falda?»
    if (nombrado && !x.varios.length && conT.includes(' y ')) {
      const v = [...new Set(t.split(' y ').map((y) => this.#halla(y, l)).filter((h) => h?.porNombre && !h.varios.length && hay(h.producto)).map((h) => h.producto))];
      if (v.length > 1) return di('juntos:' + v.map((p) => p.id), `Tenemos ${conPrecio(v)}.`);
    }
    if (x.varios.length) { const v = x.varios.filter(hay); return v.length ? di('varios:' + x.varios.map((p) => p.id), `Tenemos ${conPrecio(v)}.`) : di('nada', 'Ya no hay por ahora.'); }
    const p = x.producto, o = x.opcion, clave = `${p.id}:${o?.nombre ?? ''}:${precio}`;
    if (!hay(p) || (o && agotada(o))) {
      const otros = l.filter((q) => hay(q) && q.id !== p.id).slice(0, 3);
      return di(clave, `Ya no hay ${this.#entero(p, o)} por ahora.` + (o && disponibles(p).length ? ` Todavía hay ${unir(disponibles(p).map((y) => this.#decirOpcion(y)))}.` : otros.length ? ` Tenemos ${unir(otros.map((q) => minus(q.nombre)))}.` : ''));
    }
    const no = !o && this.#noTiene(t, p); if (no) return di(`${clave}:${no}`, `${no} no tenemos. Hay ${this.conOpciones(p)}.`);
    // «¿Cuánto 3 polos?», «¿a cuánto la docena?»
    if (precio) {
      const n = this.#cuantos(t, x), cada = this.precio(p, o);
      if (n > 1 && cada > 0 && (o || new Set(disponibles(p).map((y) => this.precio(p, y))).size < 2)) return di(`${clave}:${n}`, `${mayus(this.#hablado(this.#cosa(p, o, n)))} salen a ${soles(cada === p.precio ? costo(p, n) : n * cada)}.`);
    }
    // «¿Tienes casaca de cuero?»: si el catálogo no dice de qué es, no se promete.
    const suyas = enLlano(p.nombre + ' ' + p.opciones.map((y) => y.nombre).join(' ')).split(' ').map(raiz), duda = [...conT.matchAll(/ (?:de|con|para) ([a-z]{4,}) /g)].some(([, w]) => !L.SIN_SENTIDO.has(w) && !suyas.some((y) => parecido(y, raiz(w))));
    if (o) return di(clave, `${duda ? 'Tenemos' : 'Sí, hay'} ${this.#entero(p, o)}${this.#aCuanto(p, o)}.${precio ? this.#enCombo(p) : ''}${this.#pocos(p, o)}`);
    return di(clave, `${!nombrado ? 'Ahora mostramos' : duda ? 'Tenemos' : 'Sí, hay'} ${this.conOpciones(p)}.${this.#enCombo(p)}${this.#pocos(p)}`);
  }

  #contesta(clave, nombre, texto, ahora) {
    const a = this.#dicho.get(clave);
    if (a !== undefined && ahora - a >= 0 && ahora - a <= ESPERA) return { dice: '', clave, pedido: false };
    this.#dicho.set(clave, ahora);
    return { dice: `Hola, ${nombre}. ${texto}`, clave, pedido: false };
  }

  #pedido(u, nombre, t, l, m, ahora) {
    if (this.#ultimo === `${u}|${t}` && ahora - this.#ultimoMs < 20000) return { dice: '', clave: 'repetido', pedido: true };
    const cosas = [], sinOpcion = []; let fuera = '', previo = null;
    for (const parte of t.split(/ y | mas | tambien /).filter((x) => x.trim())) {
      // «Dos de mango y uno de papaya»: lo segundo es del mismo producto.
      let x = this.#halla(parte, l);
      if (previo && x && !x.porNombre) x = this.#halla(parte, [previo]) ?? x;
      if (!x) { if (m && !previo && this.#porEste(parte)) x = { producto: m, opcion: null, varios: [] }; else continue; }
      const p = previo = x.producto, libres = disponibles(p);
      // «Un combo de polos» son los que trae el combo.
      const n = this.#cuantos(parte, x) * (` ${parte}`.includes(' combo') ? p.combos.find((c) => !c.cadaUno)?.cuantos ?? 1 : 1);
      const no = !x.opcion && libres.length ? this.#noTiene(parte, p) : null;
      if (x.varios.length) return { ...this.#contesta('cual:' + x.varios.map((y) => y.id), nombre, `¿Cuál te gustaría? Hay ${unir(x.varios.filter(hay).slice(0, 5).map((y) => minus(y.nombre) + this.#seguido(y)))}.`, ahora), pedido: true };
      if (!hay(p) || (x.opcion && agotada(x.opcion))) fuera = this.#entero(p, x.opcion);
      else if (no) return { dice: `${nombre}, ${minus(no)} no tenemos. Hay ${this.conOpciones(p)}.`, clave: 'no hay', pedido: true };
      else if (!x.opcion && libres.length > 1) sinOpcion.push([p, n]);
      else cosas.push(this.#cosa(p, x.opcion ?? libres[0] ?? null, n));
    }
    if (!cosas.length && !sinOpcion.length && !fuera) return null;
    this.#ultimo = `${u}|${t}`; this.#ultimoMs = ahora;
    if (!cosas.length && !sinOpcion.length) return { dice: `Lo siento, ${nombre}. Ya no hay ${fuera} por ahora.`, clave: 'agotado', pedido: true };
    let cual = '';
    if (sinOpcion.length) { const [p, n] = sinOpcion[0]; this.#falta.set(u, { id: p.id, cuanto: n, hasta: ahora + 180000 }); cual = ` ¿${mayus(minus(p.nombre))} de cuál? Hay ${unir(disponibles(p).map((o) => this.#decirOpcion(o)))}.`; }
    if (!cosas.length) return { dice: `${nombre}, claro que sí.${cual}`, clave: 'cual', pedido: true };
    const r = this.#confirma(u, nombre, cosas, ahora);
    return { ...r, dice: r.dice + cual + (fuera ? ` Pero ya no hay ${fuera} por ahora.` : '') };
  }

  /** Pide una talla o un color que ese producto no tiene: «En talla equis ele», o null. */
  #noTiene(t, p) {
    const o = p.opciones.map((x) => enLlano(x.nombre)); if (!o.length) return null;
    let w;
    if (p.opciones.some((x) => L.LETRA.test(x.nombre.trim())) && (w = / (xxs|xs|s|m|l|xl|xxl|xxxl|2xl|3xl) /.exec(` ${t} `)?.[1]) && !o.includes(w)) return 'En ' + decirTallas('talla ' + w);
    if (o.some((x) => /^\d{2}$/.test(x)) && (w = / (?:talla|numero|en|la|el|del) (\d{2}) /.exec(` ${t} `)?.[1]) && !o.includes(w)) return 'En talla ' + w;
    if (o.some((x) => L.COLORES.has(x)) && (w = t.split(' ').map((x) => x.endsWith('s') ? x.slice(0, -1) : x).map((x) => x.endsWith('a') && L.COLORES.has(x.slice(0, -1) + 'o') ? x.slice(0, -1) + 'o' : x).find((x) => L.COLORES.has(x) && !o.some((y) => y.includes(x))))) return 'En ' + w;
    return null;
  }
  /** «Quiero uno», «mío», «me llevo dos»: no dice qué, así que es lo que se está enseñando. */
  #porEste(t) { return (L.MIO.test(t) || L.DOS_PORFA.test(t) || algunaDe(L.PIDE, ` ${t} `)) && t.split(' ').every((w) => L.GENERICAS.has(w) || L.QUIERE.has(w) || L.ESTE.has(w) || cantidad(w) !== null); }

  #confirma(u, nombre, todas, ahora) {
    // Lo que no alcanza no se anota: se dice cuántos quedan para que la persona decida.
    const de = (c) => { const p = this.producto(c.id); return p && [p, porOpcion(p) ? p.opciones.find((o) => o.nombre === c.op) ?? null : null]; };
    const grupos = new Map(); for (const c of todas) if (c.id > 0) { const k = `${c.id}|${de(c)?.[1]?.nombre}`; grupos.set(k, [...(grupos.get(k) ?? []), c]); }
    const corto = [...grupos.values()].filter((g) => { const x = de(g[0]); if (!x) return false; const q = queda(...x); return q >= 0 && q < g.reduce((s, c) => s + c.cuanto, 0); });
    const cosas = todas.filter((c) => !corto.flat().includes(c)), faltan = corto.map((g) => { const [p, o] = de(g[0]); return queda(p, o) === 0 ? ` Ya no hay ${this.#entero(p, o)} por ahora.` : ` Solo ${this.#quedan(p, o)}.`; }).join('');
    if (!cosas.length) return { dice: `Lo siento, ${nombre}.${faltan}`, clave: 'pocos', pedido: true };
    const p = this.#anota(u, nombre, cosas, ahora);
    this.#mueve(cosas, -1);
    const vistos = new Set(), quedo = [...new Set(cosas.map(de).filter((x) => x && !vistos.has(`${x[0].id}|${x[1]?.nombre}`) && vistos.add(`${x[0].id}|${x[1]?.nombre}`)).map(([q, o]) => !hay(q) ? ` ¡Se agotó! Ya no hay ${minus(q.nombre)}.` : o?.stock === 0 ? ` Ya no quedan ${this.#entero(q, o)}.` : this.#pocos(q, o, 3)))].join('') + faltan;
    // Si le falta uno para el combo, se le dice: es la mejor hora para ofrecerlo.
    let anima = '';
    if (!faltan) for (const id of new Set(cosas.map((c) => c.id))) {
      const q = this.producto(id); if (!q) continue;
      const n = p.cosas.filter((c) => c.id === q.id && c.precio === q.precio).reduce((s, c) => s + c.cuanto, 0), x = q.combos.find((c) => !c.cadaUno && c.cuantos === n + 1 && this.#conCombo(q) && hay(q) && queda(q) !== 0 && costo(q, n + 1) === c.precio);
      if (x) { const e = this.#ella(q); anima = ` Con ${e ? 'una' : 'uno'} más, ${e ? 'las' : 'los'} ${antes(x.cuantos, e)} te salen a ${soles(x.precio)}.`; break; }
    }
    const suma = p.cosas.every((c) => c.precio > 0) ? (p.cosas.length > cosas.length ? ' En total, ' : ' Son ') + soles(total(p)) + (p.rebaja > 0 ? ' con el combo' : '') + '.' : '';
    return { dice: `Anotado, ${nombre}: ${unir(cosas.map((c) => this.#hablado(c)))}.${suma}${anima}${quedo}`, clave: 'pedido', pedido: true };
  }

  #cosa(p, o, n) { return { cuanto: n, que: this.#nombreCon(p, o) + (o ? ` ${this.#nexo(o)}${o.nombre}` : ''), precio: this.precio(p, o), id: p.id, op: o?.nombre ?? '' }; }
  #hablado(c) { const q = decirTallas(minus(c.que)); if (c.cuanto === 1) { const s = singular(q); return articulo(s) + s; } const s = plural(q); return antes(c.cuanto, primera(s).endsWith('as')) + ' ' + s; }
  #cuantos(parte, x) {
    // El número de una talla no es una cantidad: «quiero el pantalón 32».
    const talla = enLlano(x.producto.nombre + ' ' + (x.opcion?.nombre ?? '')).split(' ').filter((w) => numero(w) !== null);
    for (const w of parte.split(' ')) { if (talla.includes(w)) continue; const n = cantidad(w); if (n >= 1 && n <= 200) return n; }
    return 1;
  }

  // ---------- Decir ----------

  #nexo(o) { return esTalla(o) ? 'talla ' : this.v.rubro === 'comida' ? (tamano(o) ? '' : 'de ') : this.v.rubro === 'otro' || enLlano(o.nombre).startsWith('talla') ? '' : 'en '; }
  #decirOpcion(o) { return decirTallas((esTalla(o) ? 'talla ' : '') + minus(o.nombre)).replace(/^talla /, ''); }
  /** «Torta grande», pero «marcianos de mango». */
  #nombreCon(p, o) { return o && tamano(o) ? singular(p.nombre) : p.nombre; }
  #entero(p, o) { return decirTallas(minus(this.#nombreCon(p, o)) + (o ? ` ${this.#nexo(o)}${minus(o.nombre)}` : '')); }
  #aCuanto(p, o = null) { const c = this.precio(p, o); return c > 0 ? `, a ${soles(c)}` : ''; }
  /** «marcianos de maracuyá, mango y papaya, a un sol». */
  conOpciones(p, tope = 8) {
    const o = disponibles(p);
    if (!o.length) return minus(p.nombre) + this.#seguido(p);
    if (o.some((x) => x.precio > 0 && x.precio !== p.precio) && this.oferta.hasta <= 0) return `${minus(p.nombre)}: ` + unir(o.slice(0, tope).map((x) => this.#decirOpcion(x) + this.#aCuanto(p, x).replace(', a', ' a')));
    const como = o.every(esTalla) ? (o.length === 1 ? 'en talla ' : 'en tallas ') : this.#nexo(o[0]) || 'en ';
    return `${minus(p.nombre)} ${como}${unir(o.slice(0, tope).map((x) => this.#decirOpcion(x)))}${o.length > tope ? ' y más' : ''}${this.#aCuanto(p)}`;
  }
  /** El precio sin pausa; si las opciones cuestan distinto, desde cuánto. */
  #seguido(p) {
    const x = this.#enOferta(p) ? [] : disponibles(p).map((o) => this.precio(p, o)).filter((c) => c > 0);
    if (new Set(x).size > 1) return ` desde ${soles(Math.min(...x))}`;
    const c = x[0] ?? this.precio(p); return c > 0 ? ` a ${soles(c)}` : '';
  }
  /** La respuesta a «¿qué vendes?»: si hay mucho, los primeros y cuántos más. */
  #todo(l, tope = 8) {
    const con = l.filter(hay), dice = (p) => minus(p.nombre) + this.#seguido(p);
    if (!con.length) return 'Por ahora se nos agotó todo.';
    if (con.length === 1) return `Tenemos ${this.conOpciones(con[0])}.`;
    return con.length <= tope + 1 ? `Tenemos ${unir(con.map(dice))}.` : `Tenemos ${con.slice(0, tope).map(dice).join(', ')}, y ${contar(con.length - tope, 'producto', 'productos')} más. Pregunta por lo que buscas.`;
  }
  /** Todo el catálogo disponible, sin dejar nada fuera. Con pocos productos dice también sus opciones; con muchos, junta los que cuestan igual. */
  #listaCompleta() {
    const con = this.v.productos.filter(hay), de = (l, n) => Array.from({ length: Math.ceil(l.length / n) }, (_, i) => l.slice(i * n, i * n + n)), nombres = (l) => unir(l.map((p) => minus(p.nombre)));
    if (con.length <= 6) return con.map((p) => mayus(this.conOpciones(p)) + '.' + this.#enCombo(p) + this.#pocos(p)).join(' ');
    const g = new Map(); for (const p of con) { const k = this.#seguido(p); g.set(k, [...(g.get(k) ?? []), p]); }
    const r = [];
    for (const [k, l] of g) if (k && l.length > 1) for (const x of de(l, 8)) r.push(`${mayus(k.trim())}: ${nombres(x)}.`);
    for (const x of de([...g].filter(([k, l]) => k && l.length === 1).map(([, l]) => l[0]), 4)) r.push(mayus(unir(x.map((p) => minus(p.nombre) + this.#seguido(p)))) + '.');
    for (const x of de(g.get('') ?? [], 8)) r.push(`También hay ${nombres(x)}.`);
    const c = con.filter((p) => this.#conCombo(p)).slice(0, 6); if (c.length) r.push(`Y en combo: ${unir(c.map((p) => `${minus(p.nombre)}, ${this.#combosDe(p)}`))}.`);
    return r.join(' ');
  }
  #comoPedir(p) { const t = singular(this.#entero(p, disponibles(p)[0] ?? null)); return `Para pedir, escriban: quiero ${articulo(t)}${t}.`; }
  /** El comercial: siempre todos los productos disponibles, y al final un recordatorio, por turnos. Vacío si no hay nada que anunciar. */
  comercial(recuerdos) {
    const con = this.v.productos.filter(hay), a = RUBROS[this.v.rubro][1], punto = (t) => /[\p{L}\p{Nd}]$/u.test(t) ? t + '.' : t;
    const extra = recuerdos.map((t) => t.trim()).filter((t) => t && !/^(por ahora )?(no|todavia no|aun no) /.test(enLlano(t) + ' ')).map((t) => punto(mayus(t)));
    if (!con.length && !extra.length) return '';
    const v = this.#vuelta++, fin = extra.length ? extra[v % extra.length] : '';
    if (!con.length) return `${a}, un dato: ${minus(fin)}`;
    const abre = con.length === 1 ? `¡${a}, aprovechen que${this.#enNegocio} tenemos ${this.conOpciones(con[0])}!${this.#enCombo(con[0])}${this.#pocos(con[0])}`
      : (v % 2 === 0 ? `¡${a}, aprovechen! Esto es lo que tenemos hoy${this.#enNegocio}.` : `¡Atención, ${minus(a)}! Miren todo lo que hay${this.#enNegocio}.`) + ' ' + this.#listaCompleta();
    return `${abre} ${con.length === 1 ? this.#comoPedir(con[0]) : 'Para pedir, escriban quiero, y el producto.'} ${fin}`.trim();
  }
}

/** Contesta las preguntas que se repiten en un live. Igual que Contesta.kt en la app. */
export class Contesta {
  #dicho = new Map();
  /** `texto(clave)` da la respuesta que escribió la persona, o vacío. */
  constructor(texto) { this.texto = texto; }
  olvida() { this.#dicho.clear(); }
  #busca(mensaje) {
    const t = ` ${enLlano(deChat(mensaje))} `, breve = mensaje.includes('?') || t.trim().split(' ').length - 1 < 3;
    if (!t.trim()) return null;
    for (const x of L.TEMAS) {
      const r = this.texto(x.clave).trim();
      if (r && (algunaDe(x.frases, t) || (breve && algunaDe(x.cortas, t)))) return [x.clave, x.clave === 'lugar' && !/^(estoy|estamos|soy|somos|nos|me|en|te|les|transmito|transmitimos|vivo|vivimos|hoy|ahora)( |$)/.test(enLlano(r)) ? `Nos encontramos en ${r}` : r];
    }
    return null;
  }
  conoce(mensaje) { return !!this.#busca(mensaje); }
  /** La respuesta, o vacío si no es una pregunta conocida, no tiene respuesta escrita o se acaba de contestar. */
  responde(mensaje, nombre, ahora) {
    const x = this.#busca(mensaje); if (!x) return '';
    const a = this.#dicho.get(x[0]); if (a !== undefined && ahora - a <= ESPERA) return '';
    this.#dicho.set(x[0], ahora);
    const r = mayus(x[1]); return `Hola, ${nombre}. ${r}${/[\p{L}\p{Nd}]$/u.test(r) ? '.' : ''}`;
  }
}
/** Parece una pregunta de verdad, de las que conviene contestar. */
export function esDuda(mensaje) { const t = ` ${enLlano(mensaje)} `; return (t.match(/\p{L}/gu) ?? []).length >= 4 && !algunaDe(L.SALUDOS, t) && (mensaje.includes('?') || L.DUDA.some((d) => t.startsWith(` ${d} `))); }
