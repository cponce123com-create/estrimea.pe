import { nombreLimpio, tieneGroseria, limpia, deChat, diRegalo, numeroDe } from './texto.js';

const COLORES = ['#7FB4FF', '#FF9E7D', '#C7A2FF', '#7FE0E8', '#FFB0D0', '#B9E07A', '#F5D26B'];
const partes = (t) => t.split(/[,\n]/).map((x) => x.trim()).filter(Boolean);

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

const vacia = () => ({ sala: '', seguidores: 0, taps: 0, compartidos: 0, regalos: 0, monedas: 0, publico: 0, objetivo: 0, gente: {} });

/** Recibe lo que pasa en el live y decide qué sale en pantalla. */
export class Cerebro {
  #dichos = new Map(); #n = 0; #recientes = []; #siguen = new Set(); #reloj = null;
  constructor(datos, emite) { this.datos = datos; this.emite = emite; this.s = { ...vacia(), ...datos.lee('sesion.json') }; }

  /** Si es el mismo live de antes, las cuentas siguen donde estaban aunque se haya cerrado el programa. */
  sala(id) { if (this.s.sala !== id) { this.s = { ...vacia(), sala: id }; this.#siguen.clear(); } this.muestra(); }
  reinicia() { this.s = { ...vacia(), sala: this.s.sala }; this.#siguen.clear(); this.muestra(); }

  #guarda() { if (!this.#reloj) this.#reloj = setTimeout(() => { this.#reloj = null; this.datos.guarda('sesion.json', this.s); }, 3000); }
  cierra() { clearTimeout(this.#reloj); this.datos.guarda('sesion.json', this.s); }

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

  evento(e, prueba = false) {
    const v = this.datos.v, s = this.s, malas = partes(v.chat.groserias);
    if (e.tipo === 'publico') { if (s.publico !== e.cantidad) { s.publico = e.cantidad; this.muestra(); } return; }
    if (partes(v.chat.silenciados.toLowerCase()).some((x) => x.replace(/^@/, '') === e.usuario.toLowerCase())) return;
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
    const a = e.alerta ?? elige(v.alertas, e);
    if (!a) return;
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
    this.emite({ t: 'chat', nombre, color, foto: e.foto || '', texto: e.texto.trim().slice(0, 200), voz: lee && /[\p{L}\d]/u.test(dice) ? this.dicho(`${nombre} dice: ${dice}`, voz) : '' });
  }
}
