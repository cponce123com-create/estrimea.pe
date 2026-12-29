import { INSULTOS, ELLA, EL } from './listas.js';

// ---------- Insultos ----------

const LETRA = /\p{L}/u, LETRA_O_CIFRA = /[\p{L}\d]/u;
const DISFRAZ = { 0: 'o', 1: 'i', 3: 'e', 4: 'a', '@': 'a', 5: 's', $: 's' };
/** Sin tildes, ni letras repetidas, ni números disfrazados. */
function llano(t) {
  let s = '', antes = ' ';
  const todo = [...t.toLowerCase().normalize('NFKD').replace(/\p{Mn}/gu, '')];
  todo.forEach((c, i) => {
    let k = DISFRAZ[c] ?? c;
    if (c === '!' && i > 0 && LETRA.test(todo[i - 1]) && LETRA.test(todo[i + 1] ?? '')) k = 'i';
    const letra = LETRA.test(k);
    // La erre y la ele dobles se conservan: «perra» no es «pera».
    if (letra) { if (k !== antes || ((k === 'r' || k === 'l') && s.at(-2) !== k)) s += k; } else if (antes !== ' ') s += ' ';
    antes = letra ? k : ' ';
  });
  return s.trim();
}
const CLAVES = INSULTOS.map(llano).filter(Boolean);
export function tieneGroseria(t, mias = []) {
  const limpio = llano(t), junto = limpio.replace(/(?<= |^)\p{L}(?: \p{L}){2,}(?= |$)/gu, (x) => x.replaceAll(' ', ''));
  const textos = [` ${limpio} `, ` ${junto} `], claves = mias.length ? CLAVES.concat(mias.map(llano).filter(Boolean)) : CLAVES;
  if (claves.some((p) => textos.some((x) => x.includes(` ${p} `) || x.includes(` ${p}s `)))) return true;
  // Una letra tapada con un signo: «p*ta», «m#erda».
  for (const [m] of t.toLowerCase().matchAll(/\p{L}+[*#_%x.\-]{1,3}\p{L}+/gu)) {
    if (claves.includes(llano(m.replace(/[^\p{L}\d]/gu, '')))) return true;
    const r = new RegExp('^' + [...m].map((c) => LETRA_O_CIFRA.test(c) ? c : '\\p{L}').join('') + '$', 'u');
    if (m.replace(/\P{L}/gu, '').length >= 2 && claves.some((p) => !p.includes(' ') && r.test(p))) return true;
  }
  return false;
}

// ---------- Limpieza ----------

/** Quita emojis y letras decoradas que las voces leen mal, y conserva cualquier idioma. */
const sinEmojis = (t) => t.normalize('NFKC').replace(/[\uFE00-\uFE0F\u20E3\u200D]/g, '').replace(/[^\p{L}\p{Nd}\p{Mn}\s\x00-\x7F¿¡€°]/gu, ' ');

export function limpia(texto, maximo) {
  let t = sinEmojis(texto.replace(/(https?:\/\/|www\.)\S+/gi, ' enlace ').replace(/\[[\p{L}\d_ ]{2,20}\]/gu, ' '))
    .replace(/(\p{L}{2,3}?)\1{3,}/giu, (_, a) => a.repeat(3)).replace(/(\p{L})\1{2,}/gu, '$1$1').replace(/([^\p{L}\d\s])\1+/gu, '$1').replace(/\s+/g, ' ').trim();
  if (t.length > maximo) { const c = t.lastIndexOf(' ', maximo); t = t.slice(0, c > maximo / 2 ? c : maximo).trim(); }
  return t;
}
/** El nombre como se muestra y se dice: sin cifras largas, sin insultos y sin gritar. */
export function nombreLimpio(nombre, usuario, mias = []) {
  const arma = (t) => {
    let r = limpia(t.replace(/[_.@]/g, ' '), 60);
    const cifras = (r.match(/\d/g) || []).length;
    if (/^(user|usuario) ?[a-z0-9 ]*\d[a-z0-9 ]*$/i.test(r) && cifras > 2) return 'Un user';
    r = cifras <= 4 ? r.replace(/(\p{L})(\d{2,})$/u, '$1 $2') : r.replace(/\d+/g, ' ').replace(/\s+/g, ' ').trim();
    // Letras sueltas entre los números, sin nada que pronunciar: «x7k29d83h».
    if (cifras > 4 && !r.split(' ').some((p) => (p.match(/\p{L}/gu) || []).length > 1)) return '';
    // Al recortar un nombre largo no debe quedar «Una persona con un».
    return r.length > 24 ? limpia(r, 24).replace(/( (de|del|con|un|una|el|la|los|las|y|en|a|por|para))+$/i, '') : r;
  };
  let b = arma(nombre); if (!LETRA_O_CIFRA.test(b)) b = arma(usuario);
  if (b.length > 3 && b === b.toUpperCase()) b = b[0] + b.slice(1).toLowerCase();
  return !LETRA_O_CIFRA.test(b) || tieneGroseria(b, mias) || tieneGroseria(nombre.replace(/\d{2,}/g, ' '), mias) ? 'Alguien' : b;
}

// ---------- Regalos ----------

const plural = (w) => /[óáí]n$/i.test(w) ? w.slice(0, -2) + { ó: 'o', á: 'a', í: 'i' }[w.at(-2).toLowerCase()] + 'nes' : /z$/i.test(w) ? w.slice(0, -1) + 'ces' : /[sx]$/i.test(w) ? w : /[aeiouáéó]$/i.test(w) ? w + 's' : w + 'es';
/** Dice los regalos con naturalidad: «una Rosa», «7 Rosas». */
export function diRegalo(nombre, n) {
  nombre = nombre.trim() || 'un regalo';
  const p = nombre.split(' ')[0].toLowerCase().replace(/[^\p{L}\d]/gu, '');
  if (n <= 1) return p === 'águila' || EL.has(p) ? `un ${nombre}` : ELLA.has(p) ? `una ${nombre}` : nombre;
  const i = nombre.indexOf(' '), resto = i < 0 ? '' : nombre.slice(i + 1);
  // Solo se pone en plural si se conoce la palabra y no arrastra un adjetivo que quedaría mal.
  if (!(ELLA.has(p) || EL.has(p)) || (resto && !/^del? /i.test(resto))) return `${n} ${nombre}`;
  return `${n} ${plural(i < 0 ? nombre : nombre.slice(0, i))}${resto ? ' ' + resto : ''}`;
}

// ---------- Pronunciación ----------

const HASTA_29 = 'cero uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete dieciocho diecinueve veinte veintiuno veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve'.split(' ');
const DECENAS = ['', '', '', 'treinta', 'cuarenta', 'cincuenta', 'sesenta', 'setenta', 'ochenta', 'noventa'];
const CIENTOS = ['', 'ciento', 'doscientos', 'trescientos', 'cuatrocientos', 'quinientos', 'seiscientos', 'setecientos', 'ochocientos', 'novecientos'];
const menosDeMil = (n) => n === 100 ? 'cien' : [CIENTOS[Math.floor(n / 100)], ((r) => !r ? '' : r === 1 ? 'un' : r === 21 ? 'veintiún' : r < 30 ? HASTA_29[r] : DECENAS[Math.floor(r / 10)] + (r % 10 ? ' y ' + (r % 10 === 1 ? 'un' : HASTA_29[r % 10]) : ''))(n % 100)].filter(Boolean).join(' ');
/** Para poner delante de una palabra: «veintiún regalos». */
export function enPalabras(n) {
  if (n === 0) return 'cero';
  const m = Math.floor(n / 1e6), k = Math.floor(n % 1e6 / 1000), r = n % 1000;
  return [m === 1 ? 'un millón' : m ? enPalabras(m) + ' millones' : '', k === 1 ? 'mil' : k ? menosDeMil(k) + ' mil' : '', r ? menosDeMil(r) : ''].filter(Boolean).join(' ');
}
const solo = (n) => enPalabras(n).replace(/veintiún$/, 'veintiuno').replace(/(^| )un$/, '$1uno');
const FEMENINO = (n) => enPalabras(n).replace(/veintiún$/, 'veintiuna').replace(/(^| )un$/, '$1una');
const numeros = (t) => !/\d/.test(t) ? t : t.replace(/(?<![\d:])([01]?\d|2[0-3]):([0-5]\d)(?![\d:])/g, (_, h, m) => FEMENINO(Number(h)) + (m === '00' ? ' en punto' : ' y ' + solo(Number(m))))
  .replace(/(?<![\d.,])\d{1,3}(?:[.,]\d{3})+(?![\d.,]*\d)/g, (x) => x.replace(/[.,]/g, ''))
  .replace(/(\d{1,9})[.,](\d{1,2})(?!\d)/g, '$1 con $2')
  .replace(/\d+/g, (n, i, todo) => {
    const antes = todo[i - 1] ?? '', despues = todo[i + n.length] ?? '', palabra = /^\s*(\p{L}*)/u.exec(todo.slice(i + n.length))[1];
    // Un número largo o que empieza en cero se dice cifra por cifra, como un teléfono.
    const dicho = n.length > 8 || (n.length > 1 && n[0] === '0') ? [...n].map((c) => HASTA_29[c]).join(' ')
      : palabra && !['con', 'y', 'a'].includes(palabra) && despues === ' ' ? enPalabras(Number(n)) : solo(Number(n));
    return (LETRA.test(antes) ? ' ' : '') + dicho + (LETRA.test(despues) ? ' ' : '');
  })
  .replace(/%/g, ' por ciento');

const CORTAS = { q: 'que', k: 'que', xq: 'porque', pq: 'porque', tb: 'también', tmb: 'también', tmbn: 'también', xfa: 'por favor', xfavor: 'por favor', pf: 'por favor', plis: 'por favor', bn: 'bien', dnd: 'donde', tqm: 'te quiero mucho', tkm: 'te quiero mucho', ntp: 'no te preocupes', msj: 'mensaje', slds: 'saludos', grax: 'gracias', aki: 'aquí', d: 'de', m: 'me', xd: '', xdd: '' };
/** Cambia abreviaturas de chat por palabras y quita las mayúsculas sostenidas, que las voces deletrean. */
export function deChat(t) {
  t = t.replace(/\b[sS]\/\.? ?(\d+(?:[.,]\d+)?)/g, '$1 soles');
  const l = t.match(/\p{L}/gu) || [];
  if (l.length > 4 && l.filter((c) => c !== c.toLowerCase()).length > l.length * 0.7) t = t[0].toUpperCase() + t.slice(1).toLowerCase();
  return t.split(' ').map((w, i, l) => { if (w.toLowerCase() === 'x' && i > 0 && i < l.length - 1 && !/\d/.test(l[i - 1])) return 'por'; const c = w.replace(/^[^\p{L}\d]+|[^\p{L}\d]+$/gu, ''), n = Object.hasOwn(CORTAS, c.toLowerCase()) ? CORTAS[c.toLowerCase()] : null; return n === null ? w : n && w.replace(c, n); }).filter(Boolean).join(' ');
}

const APELLIDOS = new Set('perez lopez gomez sanchez rodriguez fernandez gonzalez hernandez martinez ramirez gutierrez alvarez jimenez vasquez vazquez suarez dominguez chavez nunez nuñez ordoñez marquez juarez benitez velasquez bermudez melendez valdez yañez ibañez narvaez galvez lapiz'.split(' '));
const TILDE = { A: 'Á', E: 'É', I: 'Í', O: 'Ó', U: 'Ú', a: 'á', e: 'é', i: 'í', o: 'ó', u: 'ú' };
/** Dónde está la vocal fuerte de cada sílaba. */
function nucleos(b) {
  const vocal = (c) => !!c && 'aeiouáéíóúü'.includes(c), r = [];
  let i = 0;
  while (i < b.length) {
    if (!vocal(b[i]) || (b[i] === 'u' && i > 0 && 'qg'.includes(b[i - 1]) && b[i + 1] && 'ei'.includes(b[i + 1]))) { i++; continue; }
    let fin = i;
    while (vocal(b[fin + 1])) fin++;
    // En «diez» o «cruz» la fuerte es la abierta, o la última si son dos cerradas.
    let k = fin;
    for (let j = i; j <= fin; j++) if ('aeoáéó'.includes(b[j])) k = j;
    r.push(k);
    i = fin + 1;
  }
  return r;
}
/** Las voces aprendieron el español de España: la zeta y la ce suave se escriben con ese para que suenen latinas. */
function ese(p) {
  if (!/[zc]/i.test(p)) return p;
  const b = p.toLowerCase();
  if (b.endsWith('z') && !/[áéíóú]/.test(b)) {
    // Sin la zeta final, la palabra perdería su acento: feliz -> felís; López -> Lópes.
    const n = nucleos(b);
    if (n.length > 1) { const i = APELLIDOS.has(b) ? n.at(-2) : n.at(-1); if (TILDE[p[i]]) p = p.slice(0, i) + TILDE[p[i]] + p.slice(i + 1); }
  }
  return p.replace(/zz/gi, 'ts').replace(/z/g, 's').replace(/Z/g, 'S').replace(/(?<=[sx])c(?=[eiéí])/gi, '').replace(/c(?=[eiéí])/g, 's').replace(/C(?=[eiéí])/g, 'S');
}
/** Lo que recibe el motor de voz. Los signos de apertura y las repeticiones hacen que agregue sílabas que no están. */
export function paraVoz(t) {
  t = t.replace(/(?<![\p{L}\d.@_])live(s?)(?![\p{L}\d_])/giu, 'laiv$1').replace(/(?<![\p{L}\d.@_])user(?![\p{L}\d_])/giu, 'iúser');
  t = numeros(t).replace(/\p{L}+/gu, ese).replace(/[¡¿]/g, '').replace(/…/g, '.').replace(/([.!?,])[.!?,]+/g, '$1').replace(/\s+/g, ' ').trim();
  return /[\p{L}\d]$/u.test(t) ? t + '.' : t;
}

/** Un número fijo para cada cuenta, entre 0 y tope - 1. Es el mismo reparto que usa la app: cada persona conserva su voz y su color. */
export function numeroDe(usuario, tope) {
  let h = 2166136261;
  const u = usuario.toLowerCase();
  for (let i = 0; i < u.length; i++) h = Math.imul(h ^ u.charCodeAt(i), 16777619) >>> 0;
  h = (h ^ (h >>> 15)) >>> 0;
  return h % tope;
}
