import { antes, solo, cosa, tiempo } from './numeros.js';

// ---------- Lo que TikTok cuenta de una batalla. Igual que DatoBatalla en Batalla.kt. ----------

const ABRE = 4, TERMINA = 5, CORTA = 6;
/** Los potenciadores que se anuncian, con el número que usa TikTok. */
const POTENCIADORES = { 2: ['los guantes', 'golpe'], 3: ['la neblina', 'viento'], 5: ['el cronómetro', 'reloj'], 12: ['los guantes', 'golpe'] };

const id = (p) => { const n = p.grande(); return n ? String(n) : ''; };
/** Algunas horas llegan en segundos y otras en milisegundos. */
const ms = (h) => h >= 1 && h <= 99_999_999_999 ? h * 1000 : h;
/** Recorre los campos de un mensaje: cada función lee el suyo y los demás se saltan. */
function campos(p, f) { while (p.sigue()) if (f[p.campo]) f[p.campo](p); else p.salta(); }

const hora = (p) => { let h = 0; campos(p, { 4: () => { h = p.numero(); } }); return ms(h); };
function marco(p) {
  // En protobuf, un número que vale 0 no viaja: si no viene el estado, no ha empezado.
  let dura = 0, extra = 0, fin = 0; const m = { estado: 0, inicio: 0, fin: 0 };
  campos(p, { 2: () => { m.inicio = ms(p.numero()); }, 3: () => { dura = p.numero(); }, 5: () => { m.estado = p.numero(); }, 9: () => { extra = p.numero(); }, 10: () => { fin = ms(p.numero()); } });
  m.fin = fin > 0 ? fin : m.inicio > 0 && dura > 0 ? m.inicio + (dura + extra) * 1000 : 0;
  return m;
}
function lado(quien, p) {
  const l = { quien, puntos: 0, apoyos: [] };
  campos(p, {
    1: () => { const a = { id: '', nombre: '', puntos: 0 }, m = p.mensaje(); campos(m, { 1: () => { a.id = id(m); }, 2: () => { a.puntos = m.numero(); }, 3: () => { a.nombre = m.texto(); } }); l.apoyos.push(a); },
    2: () => { l.puntos = p.numero(); },
    3: () => { const t = p.texto(); if (!l.quien && /^\d+$/.test(t) && !/^0+$/.test(t)) l.quien = t; },
  });
  return l;
}
/** Un par clave y valor, que es como viajan los marcadores de cada cuenta. */
function par(p) { let k = '', l = null; campos(p, { 1: () => { k = id(p); }, 2: () => { l = lado(k, p.mensaje()); } }); return l ? { ...l, quien: l.quien || k } : { quien: k, puntos: 0, apoyos: [] }; }
const miembros = (p, l) => { const u = p.mensaje(); campos(u, { 1: () => { l.push(id(u)); } }); };
function equipo(p) { const e = { miembros: [], puntos: 0, apoyos: [] }; campos(p, { 2: () => miembros(p, e.miembros), 3: () => { e.puntos = p.numero(); }, 4: () => { e.apoyos.push(...lado('', p.mensaje()).apoyos); } }); return e; }
function equipoFinal(p) { const e = { miembros: [], resultado: 0 }; campos(p, { 2: () => miembros(p, e.miembros), 3: () => { e.resultado = p.numero(); } }); return e; }
function ficha(p) {
  let a = null;
  campos(p, { 1: () => { a = { id: '', usuario: '', nombre: '', foto: '' }; const m = p.mensaje(); campos(m, { 1: () => { a.id = id(m); }, 2: () => { a.nombre = m.texto(); }, 4: () => { a.usuario = m.texto(); } }); } });
  return a;
}

/** Convierte un mensaje de batalla, o null si no es de los que interesan. */
export function leeBatalla(metodo, p) {
  const d = { tipo: 'batalla', clase: 'batalla', id: '', creado: 0, estado: -1, accion: 0, inicio: 0, fin: 0, lados: [], equipos: [], anfitriones: [], resultados: {}, acabo: false };
  const tiempos = (x) => { const m = marco(x); d.estado = m.estado; d.inicio = m.inicio; d.fin = m.fin; };
  switch (metodo) {
    case 'WebcastLinkMicBattle': {
      const finales = [];
      campos(p, {
        1: () => { d.creado = hora(p.mensaje()); }, 2: () => { d.id = id(p); }, 3: () => tiempos(p.mensaje()), 4: () => { d.accion = p.numero(); },
        5: () => { const e = p.mensaje(); let k = '', r = 0; campos(e, { 1: () => { k = id(e); }, 2: () => { const b = e.mensaje(); campos(b, { 1: () => { const u = id(b); if (!k) k = u; }, 2: () => { r = b.numero(); } }); } }); if (k) d.resultados[k] = r; },
        9: () => { d.lados.push(par(p.mensaje())); },
        10: () => { const e = p.mensaje(); campos(e, { 2: () => { const a = ficha(e.mensaje()); if (a) d.anfitriones.push(a); } }); },
        17: () => { finales.push(equipoFinal(p.mensaje())); }, 18: () => { d.equipos.push(equipo(p.mensaje())); },
      });
      for (const f of finales) for (const u of f.miembros) d.resultados[u] = f.resultado;
      return d;
    }
    case 'WebcastLinkMicArmies': {
      let razon = 0;
      campos(p, { 1: () => { d.creado = hora(p.mensaje()); }, 2: () => { d.id = id(p); }, 3: () => { d.lados.push(par(p.mensaje())); }, 7: () => { razon = p.numero(); }, 14: () => { d.equipos.push(equipo(p.mensaje())); }, 18: () => tiempos(p.mensaje()) });
      return { ...d, clase: 'marcador', acabo: razon === 2 };
    }
    case 'WebcastLinkmicBattleTaskMessage': {
      const r = { paso: 0, veces: 0, dura: 0, resultado: 0 };
      const dentro = (n) => () => { const s = p.mensaje(); campos(s, { [n]: () => { r.resultado = s.numero(); } }); };
      campos(p, {
        1: () => { d.creado = hora(p.mensaje()); }, 2: () => { r.paso = p.numero(); }, 20: () => { d.id = id(p); }, 5: dentro(1), 6: dentro(2),
        3: () => { const s = p.mensaje(); campos(s, { 1: () => { const c = s.mensaje(); campos(c, { 4: () => { const x = c.mensaje(); campos(x, { 2: () => { r.dura = x.numero(); }, 3: () => { r.veces = x.numero(); } }); } }); } }); },
      });
      return { ...d, clase: 'reto', reto: r };
    }
    case 'WebcastLinkMicBattleItemCard': {
      const t = { cual: 0, veces: 0, dura: 0, quien: '', nombre: '' };
      const pieza = () => {
        const c = p.campo, u = p.mensaje();
        campos(u, {
          1: () => { const i = u.mensaje(); campos(i, {
            1: () => { if (c !== 15) return i.salta(); const k = i.mensaje(); campos(k, { 4: () => { const a = ficha(k.mensaje()); if (a) t.nombre = a.nombre; } }); },
            3: () => { if (c === 15) t.veces = i.numero(); else i.salta(); }, 4: () => { if (c === 15) return i.salta(); const a = ficha(i.mensaje()); if (a) t.nombre = a.nombre; },
            5: () => { if (c === 5) t.dura = i.numero(); else i.salta(); }, 8: () => { if (c === 5) t.veces = i.numero(); else i.salta(); }, 9: () => { if (c === 8) t.dura = i.numero(); else i.salta(); },
          }); },
          2: () => { t.quien = id(u); },
        });
      };
      campos(p, { 1: () => { d.creado = hora(p.mensaje()); }, 2: () => { d.id = id(p); }, 3: () => { t.cual = p.numero(); }, ...Object.fromEntries([5, 6, 8, 9, 10, 11, 13, 14, 15].map((n) => [n, pieza])) });
      return POTENCIADORES[t.cual] ? { ...d, clase: 'tarjeta', tarjeta: t } : null;
    }
  }
  return null;
}

// ---------- El narrador. Igual que Narrador en Batalla.kt. ----------

const MARCAS = [120, 60, 30, 10];
const puntos = (n) => cosa(n, 'punto', 'puntos');
const quedan = (t) => (t.startsWith('un ') ? 'Queda ' : 'Quedan ') + t + '.';
const veces = (n) => cosa(n, 'vez', 'veces', true);

/** Sigue una batalla y decide qué contar y cuándo. op: { cuenta(), numero(), decir(nombre, usuario), apodo(), antes(usuario) -> [ganadas, perdidas] } */
export class Narrador {
  #o; #id = ''; #ultima = ''; #rivalUsuario = ''; #rivales = 1; #yo = ''; #desfase = 0; #fin = 0; #empezo = 0; #gente = new Map(); #guerreros = new Map();
  #lider = 0; #liderAl = 0; #dichoAl = 0; #figura = ''; #figuraAl = 0; #golpeAl = 0; #marcas = new Set(); #van = 0; #racha = 0; #cuantas = 0; #multiplo = ''; #multiploS = 0;
  activa = false; nuestros = 0; suyos = 0; rival = ''; apoyos = []; fin = null;
  constructor(o) { this.#o = o; }

  /** Milisegundos que faltan, o -1 si no se sabe. */
  queda(ahora) { return !this.activa || !this.#fin ? -1 : Math.max(0, this.#fin - ahora - this.#desfase); }
  recta(ahora) { const q = this.queda(ahora); return q >= 0 && q <= 30000; }

  #nombre(a) { return this.#o.decir(a.nombre, a.id); }
  #tanteo() {
    const n = this.nuestros, s = this.suyos;
    return !n && !s ? 'Todavía no hay puntos.' : n > s ? `Vamos ganando ${solo(n)} contra ${solo(s)}.` : n < s ? `Vamos perdiendo ${solo(n)} contra ${solo(s)}. Faltan ${puntos(s - n)} para alcanzarlos.` : `Vamos empatados en ${solo(n)}.`;
  }

  llega(d, ahora) {
    if (d.creado > 0) { const x = d.creado - ahora; this.#desfase = Math.abs(x) <= 4000 ? 0 : x; }
    for (const a of d.anfitriones) if (a.id) this.#gente.set(a.id, a);
    if (d.clase === 'reto') { const l = this.activa ? this.#reto(d.reto) : []; if (l.length) this.#dichoAl = ahora; return l; }
    if (d.clase === 'tarjeta') { if (!this.activa) return []; this.#dichoAl = ahora; return this.#tarjeta(d.tarjeta); }
    return this.#marcha(d, ahora);
  }

  #marcha(d, ahora) {
    if (!d.id || d.id === this.#ultima) return [];
    const acabo = d.accion === TERMINA || d.accion === CORTA || d.estado >= 2 || d.acabo;
    const quien = this.#o.numero() || [...this.#gente.values()].find((a) => a.usuario.toLowerCase() === this.#o.cuenta().toLowerCase())?.id || this.#yo;
    if (d.id !== this.#id) {
      // Una invitación todavía no es una batalla.
      const abre = d.accion === ABRE || d.estado === 1 || (d.clase === 'marcador' && d.estado === -1);
      if (acabo || !abre || !quien || (d.fin > 0 && d.fin < ahora + this.#desfase)) return [];
      if (d.lados.length && !d.equipos.length && !d.lados.some((l) => l.quien === quien)) return [];
      if (d.anfitriones.length && !d.anfitriones.some((a) => a.id === quien)) return [];
      this.#yo = quien;
      return [this.#empieza(d, ahora)];
    }
    if (!this.activa) return [];
    if (d.fin > 0) this.#fin = d.fin;
    const nuevos = this.#anota(d);
    return acabo ? [this.#termina(d, ahora, d.accion === CORTA)] : this.#cuenta(nuevos, ahora);
  }

  /** Actualiza el marcador. Devuelve cuánto sumó cada apoyo nuestro desde la última vez. */
  #anota(d) {
    const orden = (l) => l.slice().sort((a, b) => b.puntos - a.puntos), previos = new Map(this.apoyos.map((a) => [a.id, a.puntos]));
    const eq = d.equipos.find((e) => e.miembros.includes(this.#yo));
    if (eq) {
      this.nuestros = eq.puntos;
      const otros = d.equipos.filter((e) => e !== eq); if (otros.length) this.suyos = Math.max(...otros.map((e) => e.puntos));
      this.#rivales = 2;
      if (eq.apoyos.length) this.apoyos = orden(eq.apoyos);
    } else if (d.lados.length) {
      const m = d.lados.find((l) => l.quien === this.#yo);
      if (m) { this.nuestros = m.puntos; if (m.apoyos.length) this.apoyos = orden(m.apoyos); }
      const otros = d.lados.filter((l) => l.quien !== this.#yo);
      if (otros.length) { const mejor = orden(otros)[0]; this.suyos = mejor.puntos; this.#rivales = otros.length; const a = this.#gente.get(mejor.quien); if (a) this.#bautiza(a); }
    }
    return this.apoyos.map((a) => ({ a, suma: a.puntos - (previos.get(a.id) ?? 0) })).filter((x) => x.suma > 0);
  }
  #bautiza(a) { this.rival = this.#o.decir(a.nombre, a.usuario); this.#rivalUsuario = a.usuario; }

  #empieza(d, ahora) {
    this.#id = d.id; this.activa = true; this.#cuantas++;
    Object.assign(this, { nuestros: 0, suyos: 0, rival: '', apoyos: [], fin: null });
    this.#rivalUsuario = ''; this.#rivales = 1; this.#lider = 0; this.#figura = '';
    this.#marcas.clear(); this.#fin = d.fin; this.#empezo = this.#dichoAl = this.#liderAl = this.#figuraAl = ahora; this.#golpeAl = 0;
    const otros = d.anfitriones.filter((a) => a.id !== this.#yo);
    if (otros.length) { this.#rivales = otros.length; this.#bautiza(this.#gente.get(otros[0].id)); }
    this.#anota(d);
    this.#lider = this.#signo();
    const tarde = (d.inicio > 0 && ahora + this.#desfase - d.inicio > 25000) || (!d.inicio && this.nuestros + this.suyos > 0);
    const q = this.queda(ahora), t = q >= 55000 ? tiempo(q + 5000) : '';
    const contra = d.equipos.length ? ' por equipos' : this.#rivales > 1 ? ` contra ${cosa(this.#rivales, 'rival', 'rivales')}` : this.rival ? ` contra ${this.rival}` : '';
    if (tarde) return { texto: `Estamos en batalla${contra}. ${this.#tanteo()}${t ? ' ' + quedan(t) : ''}`, sonido: '', que: 'tarde' };
    const [g, p] = this.#rivales === 1 && this.#rivalUsuario ? this.#o.antes(this.#rivalUsuario) : [0, 0];
    const historia = !g && !p ? '' : !p ? ` Ya le ganamos ${veces(g)}.` : !g ? ` Nos debe la revancha: nos ganó ${veces(p)}.` : ` Hasta hoy, le ganamos ${veces(g)} y nos ganó ${antes(p, true)}.`;
    return { texto: `¡Empieza la batalla${contra}!${t ? ` Tenemos ${t}.` : ''}${historia} ¡Todos a dar taps!`, sonido: 'fanfarria', que: 'empieza' };
  }
  #signo() { return Math.sign(this.nuestros - this.suyos); }

  #cuenta(nuevos, ahora) {
    const s = this.#signo(), q = this.queda(ahora), n = this.nuestros, r = this.suyos;
    // Cambio de líder, sin repetirlo si se pasan una y otra vez.
    if (s && s !== this.#lider && ahora - this.#liderAl > 9000) {
      const primera = !this.#lider && n + r < 200;
      this.#lider = s; this.#liderAl = ahora;
      if (!primera) return [s > 0 ? this.#ya(ahora, ['¡Pasamos adelante!', '¡Les dimos la vuelta!', '¡Arriba nosotros!'][this.#van++ % 3] + ` Vamos ${solo(n)} contra ${solo(r)}.`, 'subida', 'adelante')
        : this.#ya(ahora, ['¡Nos pasaron!', '¡Atención, vamos abajo!', '¡Tomaron la delantera!'][this.#van++ % 3] + ` Faltan ${puntos(r - n)} para alcanzarlos. ¡Taps, taps!`, 'alerta', 'atras')];
    }
    // Un aporte grande de una sola persona.
    const golpe = nuevos.reduce((m, x) => !m || x.suma > m.suma ? x : m, null);
    if (golpe && golpe.suma >= Math.max(300, Math.floor((n + r) / 5)) && ahora - this.#golpeAl > 12000) {
      this.#golpeAl = ahora; this.#figura = this.apoyos[0].id; this.#figuraAl = ahora;
      return [this.#ya(ahora, `¡Qué golpe de ${this.#nombre(golpe.a)}! Sumó ${puntos(golpe.suma)}. ` + this.#tanteo(), 'bocina', 'golpe')];
    }
    const f = this.apoyos[0];
    if (f && f.id !== this.#figura && f.puntos >= 20 && ahora - this.#dichoAl > 7000 && ahora - this.#figuraAl > (this.#figura ? 40000 : 0) && (q < 0 || q > 15000)) {
      const primero = !this.#figura;
      this.#figura = f.id; this.#figuraAl = ahora;
      return [this.#ya(ahora, primero ? `${this.#nombre(f)} abre el marcador para nosotros. ¡Gracias!` : `${this.#nombre(f)} pasa a ser quien más aporta, con ${puntos(f.puntos)}.`)];
    }
    return [];
  }
  #ya(ahora, texto, sonido = '', que = '') { this.#dichoAl = ahora; return { texto, sonido, que }; }

  /** Se llama cada segundo: los avisos de tiempo y el marcador de rato en rato. */
  tic(ahora) {
    if (!this.activa) return [];
    const n = this.nuestros, s = this.suyos;
    if (this.#fin > 0) {
      const q = this.#fin - ahora - this.#desfase;
      // Si TikTok no avisa el final, se da por terminada con el último marcador.
      if (q < -15000) return [this.#termina(null, ahora, false)];
      // La voz tarda un poco en salir, así que se adelanta tres segundos.
      const m = MARCAS.findLast((x) => q - 3000 <= x * 1000);
      if (m && q > 0 && !this.#marcas.has(m)) {
        for (const x of MARCAS) if (x >= m) this.#marcas.add(x);
        if (this.#fin - this.#desfase - this.#empezo > (m + 25) * 1000 && q > (m - 12) * 1000) return [
          m === 120 ? this.#ya(ahora, `Quedan dos minutos. ${this.#tanteo()}`) : m === 60 ? this.#ya(ahora, `¡Último minuto! ${this.#tanteo()}`, 'reloj')
            : m === 30 ? this.#ya(ahora, '¡Treinta segundos! ' + (n > s ? `Vamos ganando por ${solo(n - s)}. ¡A defender!` : n < s ? `Faltan ${puntos(s - n)}. ¡Todo por el todo!` : '¡Estamos empatados!'), 'suspenso', 'recta')
              : this.#ya(ahora, '¡Últimos segundos! ¡Vamos, vamos!')];
      }
      if (q < 35000) return [];
    }
    return ahora - this.#dichoAl > 60000 && n + s > 0 ? [this.#ya(ahora, this.#tanteo() + (n < s ? ' ¡Vamos con esos taps!' : ''))] : [];
  }

  #reto(r) {
    const v = r.veces > 1 ? `los puntos valen por ${solo(r.veces)}` : 'los puntos valen más';
    if (r.veces > 1) this.#multiplo = v;
    if (r.dura > 0) this.#multiploS = r.dura;
    const s = this.#multiploS;
    if (r.paso === 0) return [{ texto: `¡Hay un reto en la batalla! Si lo cumplimos, ${v} durante un rato.`, sonido: '', que: '' }];
    if (r.paso === 2) return [{ texto: r.resultado === 0 || r.resultado === 2 ? `¡Reto cumplido! Ahora ${this.#multiplo || v}${s >= 5 && s <= 300 ? ` durante ${cosa(s, 'segundo', 'segundos')}` : ''}. ¡Aprovechen!` : 'El reto no se cumplió. ¡Seguimos!', sonido: '', que: '' }];
    return [];
  }

  #tarjeta(t) {
    const [nombre, sonido] = POTENCIADORES[t.cual], nuestra = !t.quien || t.quien === this.#yo, quien = t.nombre && nuestra ? this.#o.decir(t.nombre, '') : '';
    const usa = nuestra ? `¡${quien || 'Alguien de los nuestros'} usó ${nombre}!` : `¡Cuidado! El otro lado usó ${nombre}.`;
    return [{ texto: usa + (t.cual === 2 || t.cual === 12 ? (nuestra ? (t.veces > 1 ? ` Los puntos pueden valer por ${solo(t.veces)}.` : '') + ' ¡Es el momento de los regalos!' : '')
      : t.cual === 3 ? ' El marcador quedó escondido.' : t.dura >= 1 && t.dura <= 600 ? ` Hay ${cosa(t.dura, 'segundo', 'segundos')} más.` : ' Hay más tiempo.'), sonido, que: '' }];
  }

  #termina(d, ahora, cortada) {
    this.activa = false; this.#ultima = this.#id;
    const oficial = { 0: 1, 1: -1, 2: 0 }[d?.resultados[this.#yo]], gano = oficial ?? this.#signo(), n = this.nuestros, s = this.suyos;
    for (const a of this.apoyos) this.#guerreros.set(a.id, { nombre: a.nombre, puntos: (this.#guerreros.get(a.id)?.puntos ?? 0) + a.puntos });
    if (cortada) { this.fin = null; return { texto: `La batalla terminó antes de tiempo. Quedó ${solo(n)} contra ${solo(s)}.`, sonido: '', que: 'corta' }; }
    this.fin = { rival: this.rival, usuario: this.#rivalUsuario, gano, nuestros: n, suyos: s, figura: this.apoyos[0] ? this.#nombre(this.apoyos[0]) : '' };
    this.#racha = gano > 0 ? Math.max(this.#racha, 0) + 1 : gano < 0 ? Math.min(this.#racha, 0) - 1 : 0;
    const varios = this.#rivales > 1, quien = this.rival || (varios ? 'los rivales' : 'el rival'), apodo = this.#o.apodo(), cuanto = `${solo(n)} contra ${solo(s)}`;
    const t = [gano > 0 ? `¡Ganamos la batalla${apodo ? ', ' + apodo : ''}! Quedó ${cuanto}.` : gano < 0 ? `Esta vez ${varios && !this.rival ? 'ganaron' : 'ganó'} ${quien}, ${cuanto}.` : `¡Empate! Quedó ${cuanto}.`];
    if (gano > 0 && this.#racha > 1) t.push(`Van ${cosa(this.#racha, 'victoria seguida', 'victorias seguidas', true)}.`);
    const f = this.apoyos[0];
    if (f?.puntos > 0) t.push(`La figura fue ${this.#nombre(f)}, con ${puntos(f.puntos)}.`);
    if (this.apoyos.length > 1) t.push(`Gracias también a ${this.apoyos.slice(1, 3).map((a) => this.#nombre(a)).join(' y ')}.`);
    if (this.#cuantas > 1) { const g = [...this.#guerreros].reduce((m, x) => !m || x[1].puntos > m[1].puntos ? x : m, null); if (g && g[0] !== f?.id) t.push(`Sumando todas las batallas de hoy, quien más ha aportado es ${this.#o.decir(g[1].nombre, '')}.`); }
    if (gano < 0) t.push('¡Vamos por la revancha!');
    return { texto: t.join(' '), sonido: gano > 0 ? 'victoria' : gano < 0 ? 'trombon' : '', que: 'termina' };
  }
}
