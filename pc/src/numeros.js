/** Números dichos con palabras. Igual que Numeros en la app. */
const HASTA_29 = 'cero uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete dieciocho diecinueve veinte veintiuno veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve'.split(' ');
const DECENAS = ['', '', '', 'treinta', 'cuarenta', 'cincuenta', 'sesenta', 'setenta', 'ochenta', 'noventa'];
const CIENTOS = ['', 'ciento', 'doscient', 'trescient', 'cuatrocient', 'quinient', 'seiscient', 'setecient', 'ochocient', 'novecient'];
export const cifraSola = (c) => HASTA_29[c];
function menosDeMil(n, ella) {
  if (n === 100) return 'cien';
  const p = [], c = Math.floor(n / 100), r = n % 100, uno = ella ? 'una' : 'un';
  if (c === 1) p.push('ciento'); else if (c > 1) p.push(CIENTOS[c] + (ella ? 'as' : 'os'));
  if (r === 1) p.push(uno); else if (r === 21) p.push(ella ? 'veintiuna' : 'veintiún'); else if (r > 0 && r < 30) p.push(HASTA_29[r]);
  else if (r) p.push(DECENAS[Math.floor(r / 10)] + (r % 10 ? ' y ' + (r % 10 === 1 ? uno : HASTA_29[r % 10]) : ''));
  return p.join(' ');
}
/** Para poner delante de una palabra: «veintiún regalos», «veintiuna personas». */
export function antes(n, ella = false) {
  if (n < 0) return 'menos ' + antes(-n, ella);
  if (n === 0) return 'cero';
  const p = [], m = Math.floor(n / 1e6), k = Math.floor(n % 1e6 / 1000), r = n % 1000;
  if (m === 1) p.push('un millón'); else if (m) p.push(antes(m) + ' millones');
  if (k === 1) p.push('mil'); else if (k) p.push(menosDeMil(k, ella) + ' mil');
  if (r) p.push(menosDeMil(r, ella));
  return p.join(' ');
}
/** Sin una palabra detrás: «uno», «veintiuno». */
export const solo = (n) => { const t = antes(n); return t.endsWith('veintiún') ? t.slice(0, -2) + 'uno' : t === 'un' || t.endsWith(' un') ? t + 'o' : t; };
export const cosa = (n, una, varias, ella = false) => antes(n, ella) + (n >= 1e6 && n % 1e6 === 0 ? ' de' : '') + ' ' + (n === 1 ? una : varias);
export function tiempo(ms) {
  const m = Math.floor(ms / 60000), h = Math.floor(m / 60), r = m % 60;
  return m < 1 ? 'menos de un minuto' : !h ? cosa(r, 'minuto', 'minutos') : !r ? cosa(h, 'hora', 'horas', true) : cosa(h, 'hora', 'horas', true) + ' y ' + cosa(r, 'minuto', 'minutos');
}
