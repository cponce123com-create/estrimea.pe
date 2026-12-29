import { Narrador } from './batalla.js';
import { Tienda, Contesta, esDuda, VENTA_VACIA, disponibles, hay, queda } from './tienda.js';
import { nombreLimpio, tieneGroseria, limpia, deChat, diRegalo, numeroDe } from './texto.js';

const COLORES = ['#7FB4FF', '#FF9E7D', '#C7A2FF', '#7FE0E8', '#FFB0D0', '#B9E07A', '#F5D26B'];
const lista = (t) => t.split(/[,\n]/).map((x) => x.trim()).filter(Boolean);

/** Qué alerta le toca a un evento: primero la de ese regalo y, si no hay, la de más monedas que alcance. */
export function elige(alertas, e) {
  const activas = alertas.filter((a) => a.activa);
  if (e.tipo !== 'regalo') return activas.find((a) => a.tipo === e.tipo) ?? null;
  // Apagar la alerta de un regalo lo deja en silencio: no pasa a la de monedas. TikTok repite algunos regalos con otro número.
  const suya = alertas.find((a) => a.tipo === 'regalo' && a.regaloId === e.regaloId)
    ?? alertas.find((a) => a.tipo === 'regalo' && a.monedas === e.monedas && a.regaloNombre && a.regaloNombre.toLowerCase() === e.regalo.toLowerCase());
  if (suya) return suya.activa ? suya : null;
  const valor = Math.max(1, e.monedas * e.cantidad);
  return activas.filter((a) => a.tipo === 'nivel' && a.desde <= valor).sort((a, b) => b.desde - a.desde)[0] ?? null;
}

/** Un texto largo se dice por partes, cortando en los puntos: así la voz empieza antes. */
export function partes(t, tope = 220) {
  if (t.length <= tope + 60) return [t];
  const r = [];
  for (const f of t.split(/(?<=[.!?])\s+/).filter((x) => x.trim())) if (r.length && r.at(-1).length + f.length < tope) r[r.length - 1] += ' ' + f; else r.push(f);
  return r;
}

const vacia = () => ({ sala: '', seguidores: 0, taps: 0, compartidos: 0, regalos: 0, monedas: 0, publico: 0, objetivo: 0, gente: {} });

/** Recibe lo que pasa en el live y decide qué sale en pantalla. */
export class Cerebro {
  #dichos = new Map(); #n = 0; #recientes = []; #siguen = new Set(); #reloj = null;
  /** `emite` manda a las pantallas; `alPanel` avisa que cambió algo que solo ve quien transmite, como los pedidos. */
  constructor(datos, emite, alPanel = () => {}) {
    this.datos = datos; this.emite = emite; this.alPanel = alPanel; this.s = { ...vacia(), ...datos.lee('sesion.json') };
    this.cuenta = { usuario: '', numero: '', nombre: '' }; this.envivo = false;
    this.batallas = datos.lee('batallas.json') ?? [];
    this.tienda = new Tienda({ ...structuredClone(VENTA_VACIA), ...datos.lee('tienda.json') }, () => { this.#guardaTienda(); this.producto(); alPanel(); });
    this.contesta = new Contesta((k) => ({ ...datos.v.venta, compra: 'Escribe aquí quiero, y el producto, y te lo anoto' })[k] ?? '');
    this.#nuevoNarrador();
  }
  #nuevoNarrador() {
    this.narrador = new Narrador({
      cuenta: () => this.cuenta.usuario, numero: () => this.cuenta.numero, apodo: () => this.datos.v.batalla.apodo.trim(), decir: (n, u) => nombreLimpio(n, u, lista(this.datos.v.chat.groserias)),
      antes: (u) => { const l = this.batallas.filter((b) => b.usuario.toLowerCase() === u.toLowerCase()); return [l.filter((b) => b.gano > 0).length, l.filter((b) => b.gano < 0).length]; },
    });
  }
  /** Se conectó a una cuenta: si es otra, la batalla anterior ya no cuenta. */
  usa(cuenta) { if (cuenta.usuario && cuenta.usuario !== this.cuenta.usuario) { this.cuenta = { numero: '', nombre: '', ...cuenta }; this.#nuevoNarrador(); this.batalla(); } else Object.assign(this.cuenta, cuenta); }
  #relojTienda = null;
  #guardaTienda() { if (!this.#relojTienda) this.#relojTienda = setTimeout(() => { this.#relojTienda = null; this.datos.guarda('tienda.json', this.tienda.v); }, 300); }

  /** Si es el mismo live de antes, las cuentas siguen donde estaban aunque se haya cerrado el programa. */
  sala(id) { this.tienda.olvida(this.s.sala === id); this.contesta.olvida(); if (this.s.sala !== id) { this.s = { ...vacia(), sala: id }; this.#siguen.clear(); } this.muestra(); }
  reinicia() { this.s = { ...vacia(), sala: this.s.sala }; this.#siguen.clear(); this.muestra(); }

  #guarda() { if (!this.#reloj) this.#reloj = setTimeout(() => { this.#reloj = null; this.datos.guarda('sesion.json', this.s); }, 3000); }
  cierra() { clearTimeout(this.#reloj); clearTimeout(this.#relojTienda); clearInterval(this.#pulso); this.datos.guarda('tienda.json', this.tienda.v); this.datos.guarda('sesion.json', this.s); }

  meta() {
    const m = this.datos.v.meta, objetivo = Math.max(m.objetivo, m.sube ? this.s.objetivo : 0);
    return { ...m, objetivo, van: this.s[m.tipo] ?? 0 };
  }
  ranking() {
    const { activo, monedas } = this.datos.v.ranking;
    return { activo, gente: Object.values(this.s.gente).sort((a, b) => b.m - a.m).slice(0, 3).map((g) => ({ nombre: g.n, foto: g.f, color: g.c, ...(monedas ? { monedas: g.m } : {}) })) };
  }
  muestra() { this.emite({ t: 'cuentas', meta: this.meta(), ranking: this.ranking(), chat: { activo: this.datos.v.chat.activo }, publico: this.s.publico }); this.#guarda(); }

  /** Deja una frase lista para decirse. La voz recién se genera cuando la pantalla la pide. */
  dicho(texto, voz) { const id = String(++this.#n); this.#dichos.set(id, { texto, voz }); if (this.#dichos.size > 200) this.#dichos.delete(this.#dichos.keys().next().value); return id; }
  toma(id) { return this.#dichos.get(id); }

  // ---------- Lo que dice el narrador ----------

  /** Una frase del programa, con su efecto. Sale en orden, después de lo que ya se esté diciendo. */
  di(texto, { sonido = '', volumen = 75, voz = true, extra = {} } = {}) {
    if (texto) this.emite({ t: 'dicho', texto, sonido, volumen, voces: voz ? partes(texto).map((x) => this.dicho(x, this.datos.v.narra)) : [], ...extra });
  }

  #pulso = null; #comercialAl = Date.now(); #batallaAntes = '';
  /** El reloj: avisos de la batalla, ofertas y comerciales. */
  late() { this.#pulso = setInterval(() => { try { this.tic(Date.now()); } catch (e) { console.error('Reloj:', e); } }, 1000); }
  tic(ahora) {
    for (const d of this.narrador.tic(ahora)) this.#narra(d, ahora);
    this.batalla(ahora);
    const o = this.tienda.tic(ahora);
    if (o) { this.di(o); this.producto(); this.alPanel(); }
    const { activa, cada } = this.datos.v.venta;
    if (!activa || !cada || !this.envivo) { this.#comercialAl = ahora; return; }
    if (ahora - this.#comercialAl >= cada * 60000 && !this.narrador.activa) this.comercial(ahora);
  }

  // ---------- Batallas ----------

  /** El marcador para la pantalla. Solo se manda si cambió. */
  estadoBatalla(ahora = Date.now()) {
    const n = this.narrador, q = n.queda(ahora);
    return { t: 'batalla', activa: n.activa && this.datos.v.batalla.activa, yo: this.datos.v.batalla.apodo.trim() || nombreLimpio(this.cuenta.nombre, this.cuenta.usuario || 'Nosotros'), rival: n.rival || 'Rival', nuestros: n.nuestros, suyos: n.suyos,
      queda: q, figura: n.apoyos[0]?.puntos > 0 ? nombreLimpio(n.apoyos[0].nombre, n.apoyos[0].id) : '' };
  }
  batalla(ahora = Date.now()) {
    const e = this.estadoBatalla(ahora), firma = JSON.stringify({ ...e, queda: Math.round((e.queda + ahora) / 3000) });
    if (!e.activa ? this.#batallaAntes !== '' : firma !== this.#batallaAntes) { this.#batallaAntes = e.activa ? firma : ''; this.emite(e); }
  }
  #narra(d, ahora) {
    const { activa, voz } = this.datos.v.batalla, f = d.que === 'termina' && this.narrador.fin;
    if (f) { this.batallas = [{ al: ahora, ...f }, ...this.batallas].slice(0, 200); this.datos.guarda('batallas.json', this.batallas); this.alPanel(); }
    if (activa) this.di(d.texto, { sonido: d.sonido, voz, extra: { que: d.que, ...(f ? { gano: f.gano, marcador: [f.nuestros, f.suyos] } : {}) } });
  }

  // ---------- Ruleta ----------

  opciones() { return this.datos.v.ruleta.opciones.split('\n').map((x) => x.trim().replace(/\.+$/, '')).filter(Boolean).slice(0, 16); }
  gira(quien = '') {
    const l = this.opciones();
    if (l.length < 2) throw new Error('Escribe al menos dos opciones, una por línea.');
    const sale = Math.floor(Math.random() * l.length);
    this.emite({ t: 'ruleta', opciones: l, sale, quien, voces: [this.dicho(`${quien ? quien + ' giró la ruleta. ' : ''}Toca: ¡${l[sale]}!`, this.datos.v.narra)] });
    return l[sale];
  }

  // ---------- Ventas ----------

  #paraVer(p) {
    const oferta = this.tienda.oferta.hasta > 0 && this.tienda.oferta.id === p.id ? this.tienda.oferta : null, l = disponibles(p), precios = l.map((o) => o.precio || p.precio).filter((c) => c > 0), n = queda(p);
    const desde = !oferta && new Set(precios).size > 1;
    return { id: p.id, nombre: p.nombre, foto: p.foto, precio: oferta ? oferta.precio : desde ? Math.min(...precios) : precios[0] ?? p.precio, desde, antes: oferta && p.precio > oferta.precio ? p.precio : 0, acaba: oferta ? Math.max(1, oferta.hasta - Date.now() - 6000) : 0,
      opciones: l.map((o) => o.nombre).slice(0, 12), combos: oferta ? [] : p.combos.map((c) => [c.cuantos, c.precio, c.cadaUno]).slice(0, 2), quedan: n >= 0 && n <= 10 ? n : -1, hay: hay(p) };
  }
  estadoProducto() { const p = this.datos.v.venta.activa ? this.tienda.enPantalla : null; return { t: 'producto', producto: p ? this.#paraVer(p) : null }; }
  producto() { this.emite(this.estadoProducto()); }
  comercial(ahora = Date.now()) {
    this.#comercialAl = ahora;
    const { pago, envio } = this.datos.v.venta, t = this.tienda.comercial([pago, envio]);
    if (!t) return false;
    this.di(t, { sonido: 'jingle', volumen: 45, extra: { que: 'comercial', negocio: this.tienda.v.negocio.trim(), productos: this.tienda.v.productos.filter(hay).slice(0, 24).map((p) => this.#paraVer(p)) } });
    return true;
  }
  /** Lo que la tienda entendió de un comentario: { leer, responde } o null si no era para ella. */
  #vende(e, nombre, ahora) {
    const r = this.tienda.llega(e.usuario, nombre, e.texto, ahora), { responde } = this.datos.v.venta;
    if (r) {
      if (r.clave === 'pedido') {
        const p = this.tienda.v.pedidos.findLast((x) => x.usuario === e.usuario.toLowerCase());
        return { leer: false, sale: () => this.di(r.dice, { sonido: 'registradora', extra: { que: 'pedido', nombre, cosas: p.cosas.map((c) => `${c.cuanto} × ${c.que}`).slice(0, 4) } }) };
      }
      return { leer: !r.pedido, sale: () => { if (r.dice && (r.pedido || responde)) this.di(r.dice); } };
    }
    if (this.contesta.conoce(e.texto)) return { leer: true, sale: () => { const t = responde && this.contesta.responde(e.texto, nombre, ahora); if (t) this.di(t); } };
    if (esDuda(e.texto)) this.tienda.duda({ usuario: e.usuario, nombre, texto: e.texto.slice(0, 200), hora: ahora });
    return null;
  }

  // ---------- Lo que llega del live ----------

  evento(e, prueba = false) {
    if (e.tipo === 'batalla') { const ahora = Date.now(); for (const d of this.narrador.llega(e, ahora)) this.#narra(d, ahora); this.batalla(ahora); return; }
    const v = this.datos.v, s = this.s, malas = lista(v.chat.groserias);
    if (e.tipo === 'publico') { if (s.publico !== e.cantidad) { s.publico = e.cantidad; this.muestra(); } return; }
    if (lista(v.chat.silenciados.toLowerCase()).some((x) => x.replace(/^@/, '') === e.usuario.toLowerCase())) return;
    const nombre = nombreLimpio(e.nombre, e.usuario, malas), color = COLORES[numeroDe(e.usuario, 7)], voz = numeroDe(e.usuario, 8);
    if (e.tipo === 'chat') return this.#chat(e, nombre, color, voz, malas);
    // Quien deja de seguir y vuelve a seguir no suma otra vez.
    if (e.tipo === 'sigue' && !prueba) { if (this.#siguen.has(e.usuario)) return; this.#siguen.add(e.usuario); }

    if (!prueba) {
      if (e.tipo === 'sigue') s.seguidores++;
      if (e.tipo === 'comparte') s.compartidos++;
      if (e.tipo === 'taps') s.taps = Math.max(s.taps + e.cantidad, e.total);
      if (e.tipo === 'regalo') {
        const m = e.monedas * e.cantidad;
        s.regalos += e.cantidad; s.monedas += m;
        const g = s.gente[e.usuario] ??= { n: nombre, f: '', c: color, m: 0 };
        g.m += m; g.n = nombre; if (e.foto) g.f = e.foto;
        const l = Object.entries(s.gente);
        if (l.length > 2000) s.gente = Object.fromEntries(l.sort((a, b) => b[1].m - a[1].m).slice(0, 1000));
      }
      this.#cumple();
      this.muestra();
      if (e.tipo === 'taps') return;
    }
    const a = e.alerta ?? elige(v.alertas, e), gira = !prueba && e.tipo === 'regalo' && v.ruleta.porRegalo && e.monedas * e.cantidad >= v.ruleta.monedas && this.opciones().length > 1;
    if (a) this.#alerta(e, a, nombre, color, voz, prueba);
    if (gira) this.gira(nombre);
  }
  #alerta(e, a, nombre, color, voz, prueba) {
    const regalo = e.tipo === 'regalo' ? diRegalo(e.regalo, e.cantidad) : '';
    const texto = a.texto.replaceAll('{nombre}', nombre).replaceAll('{regalo}', regalo).replaceAll('{cantidad}', String(e.cantidad ?? 1));
    this.emite({ t: 'alerta', prueba, nombre, color, foto: e.foto || '', regalo: e.regalo || '', cantidad: e.cantidad ?? 1, imagen: e.imagen || a.regaloImagen || '', texto,
      animacion: a.animacion, medio: a.medio, sinVerde: a.sinVerde, sonido: a.sonido, volumen: a.volumen, segundos: a.segundos,
      voz: a.voz && texto ? this.dicho(texto + (e.tipo === 'regalo' ? '. ¡Muchas gracias!' : ''), voz) : '' });
  }

  #cumple() {
    const m = this.meta();
    if (!m.activa || m.van < m.objetivo || (!m.sube && this.s.objetivo === -m.objetivo)) return;
    this.emite({ t: 'cumplida', titulo: m.titulo });
    // Al cumplirse sube sola al siguiente escalón, o se marca para no celebrarla dos veces.
    this.s.objetivo = m.sube ? (Math.floor(m.van / this.datos.v.meta.objetivo) + 1) * this.datos.v.meta.objetivo : -m.objetivo;
  }

  #chat(e, nombre, color, voz, malas) {
    const { lee, maximo } = this.datos.v.chat, ahora = Date.now();
    if (tieneGroseria(e.texto, malas)) return;
    this.#recientes = this.#recientes.filter((r) => ahora - r.h < 30000).slice(-200);
    const clave = e.usuario + '|' + e.texto.trim().toLowerCase();
    if (this.#recientes.some((r) => r.c === clave)) return;
    this.#recientes.push({ c: clave, h: ahora });
    const dice = deChat(limpia(e.texto.replaceAll('@', ' '), maximo));
    const r = this.datos.v.venta.activa ? this.#vende(e, nombre, ahora) : null;
    // En los últimos segundos de una batalla solo se oye la batalla.
    const seLee = lee && (!r || r.leer) && !(this.datos.v.batalla.activa && this.narrador.recta(ahora)) && /[\p{L}\d]/u.test(dice);
    this.emite({ t: 'chat', nombre, color, foto: e.foto || '', texto: e.texto.trim().slice(0, 200), voz: seLee ? this.dicho(`${nombre} dice: ${dice}`, voz) : '' });
    r?.sale();
  }
}
