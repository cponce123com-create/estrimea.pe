'use strict';
/* Lo que se suma a las alertas: la voz del programa, la batalla, las ventas y la ruleta. Usa las piezas de capa.js. */

// ---------- Lo que dice el programa ----------

/** Lo que falta decir: { voces, sonido, volumen, urge, texto, alEmpezar, alTerminar }. Lo urgente, como la batalla, va primero y no espera a las alertas. */
const lecturas = []; let leyendo = false;
async function leeChat() {
  if (leyendo) return; leyendo = true;
  for (;;) {
    const i = lecturas.findIndex((l) => l.urge), x = i >= 0 ? lecturas.splice(i, 1)[0] : mostrando ? null : lecturas.shift();
    if (!x) break;
    x.alEmpezar?.();
    if (tiene('alertas') && conSonido(x)) { if (x.sonido) { suena(`/efectos/${x.sonido}.ogg`, x.volumen); await espera(700); } for (const v of x.voces) await habla(v); if (!x.voces.length) await espera(1500); }
    else if (x.texto) await espera(Math.max(2500, x.texto.length * 62));
    x.alTerminar?.();
  }
  leyendo = false;
}
const DE_BATALLA = ['tarde', 'empieza', 'adelante', 'atras', 'golpe', 'recta', 'termina', 'corta'];
/** Una frase del programa. */
function dicho(m) {
  const urge = DE_BATALLA.includes(m.que), x = { ...m, urge }, oye = tiene('alertas') && conSonido(m);
  if (urge) {
    if (m.que === 'recta') musica(oye); else if (m.sonido && oye) suena(`/efectos/${m.sonido}.ogg`, m.volumen);
    x.sonido = '';
    if (tiene('batalla')) {
      if (m.que === 'empieza') cartel('¡Batalla!', '', 3000);
      if (m.que === 'termina') { cartel(m.gano > 0 ? '¡Ganamos!' : m.gano < 0 ? 'Será la próxima' : '¡Empate!', m.marcador.map(miles).join(' a '), 6000, m.gano < 0); if (m.gano > 0) Animaciones.lanza('fuegos', 6); }
    }
    // Lo que se iba a decir antes de la batalla ya no viene al caso.
    for (let i = lecturas.length - 1; i >= 0; i--) if (lecturas[i].urge) lecturas.splice(i, 1);
  }
  if (tiene('ventas')) {
    if (m.que === 'pedido') x.alEmpezar = () => pedido(m);
    if (m.que === 'comercial') { x.alEmpezar = () => vitrina(m); x.alTerminar = () => vitrina(null); }
  }
  if (!tiene('alertas') && !x.alEmpezar) return;
  lecturas.push(x); leeChat();
}
let tension = null;
/** La música de los últimos treinta segundos. */
function musica(prende) { tension?.pause(); tension = null; if (prende) { tension = new Audio('/efectos/suspenso.ogg'); tension.volume = .5; tension.play().catch(() => {}); } }

// ---------- Batalla ----------

let segundero = 0;
function cartel(t, d, ms, pierde = false) { const c = $('#cartel'), [b, s] = c.children; b.textContent = t; s.textContent = d; c.className = pierde ? 'pierde' : ''; c.hidden = true; void c.offsetWidth; c.hidden = false; clearTimeout(cartel.r); cartel.r = setTimeout(() => { c.hidden = true; }, ms); }
function batalla(m) {
  const ve = m.activa && tiene('batalla'), z = $('#batalla');
  if (!m.activa) musica(false);
  document.body.classList.toggle('en-batalla', ve); z.hidden = !ve; clearInterval(segundero);
  if (!ve) return;
  const hasta = m.queda >= 0 ? performance.now() + m.queda : 0, [a, , b] = z.querySelector('.nombres').children, [i, n, s] = z.querySelector('.tira').children, total = m.nuestros + m.suyos;
  a.textContent = m.yo; b.textContent = m.rival; n.textContent = miles(m.nuestros); s.textContent = miles(m.suyos);
  i.style.width = `calc(${total ? Math.min(82, Math.max(18, m.nuestros / total * 100)) : 50}% + 4rem)`;
  z.querySelector('p').textContent = m.figura ? `Quien más aporta: ${m.figura}` : '';
  const late = () => { const q = hasta ? Math.max(0, hasta - performance.now()) : -1; $('#reloj').textContent = q < 0 ? 'VS' : cuenta(q); z.classList.toggle('recta', q >= 0 && q <= 30000); };
  late(); segundero = setInterval(late, 250);
}
const cuenta = (ms) => { const t = Math.ceil(ms / 1000); return `${Math.floor(t / 60)}:${String(t % 60).padStart(2, '0')}`; };

// ---------- Ventas ----------

const plata = (c) => 'S/ ' + (c % 100 ? (c / 100).toFixed(2) : c / 100);
let fijo = null, giro = 0, vence = 0;
function tarjeta(p, casa, comercial) {
  const t = nodo('div', 'tarjeta'), d = nodo('div', 'datos'), hasta = performance.now() + p.acaba, oferta = p.acaba ? ' oferta' : '';
  if (p.foto) { const i = nodo('img'); i.onerror = () => i.remove(); i.src = archivo(p.foto); t.append(i); } else d.style.gridColumn = '1/-1';
  if (casa) d.append(nodo('span', 'casa', casa));
  d.append(nodo('h2', '', p.nombre));
  if (p.precio) { const x = nodo('div', 'precio' + oferta); if (p.desde) x.append(nodo('small', '', 'desde')); x.append(plata(p.precio)); if (p.antes) x.append(nodo('s', '', plata(p.antes))); d.append(x); }
  if (p.combos.length) d.append(nodo('p', 'opciones', p.combos.map(([n, c, cada]) => cada ? `Desde ${n}, a ${plata(c)} cada uno` : `${n} por ${plata(c)}`).join('. ')));
  if (p.opciones.length) d.append(nodo('p', 'opciones', p.opciones.join(', ')));
  if (p.quedan > 0 && p.hay) d.append(nodo('p', 'quedan', p.quedan === 1 ? '¡Queda el último!' : `¡Solo quedan ${p.quedan}!`));
  const pie = nodo('div', 'pide' + oferta);
  pie.append(nodo('span', '', !p.hay ? 'Agotado por ahora' : comercial ? 'Escribe «quiero» y el producto' : 'Escribe «mío» para pedirlo'));
  clearInterval(vence);
  if (p.acaba) { const reloj = nodo('span'), late = () => { reloj.textContent = cuenta(Math.max(0, hasta - performance.now())); }; pie.append(reloj); late(); vence = setInterval(late, 500); }
  t.append(d, pie);
  return t;
}
function pon(t) { const z = $('#producto'); z.hidden = !t; document.body.classList.toggle('vende', !!t); z.replaceChildren(...(t ? [t] : [])); }
function producto(m) { fijo = m.producto; if (tiene('ventas') && !giro) pon(fijo && tarjeta(fijo, '', false)); }
/** Durante el comercial pasan todos los productos, y al final vuelve el que estaba fijo. */
function vitrina(m) {
  clearInterval(giro); giro = 0;
  if (!m?.productos.length) { producto({ producto: fijo }); return; }
  let i = 0; const l = m.productos, pasa = () => pon(tarjeta(l[i++ % l.length], m.negocio, true));
  pasa(); giro = setInterval(l.length > 1 ? pasa : () => {}, Math.max(1800, Math.min(4000, m.texto.length * 62 / l.length)));
}
function pedido(m) { const z = $('#aviso-pedido'); z.replaceChildren(nodo('b', '', m.nombre), ' pidió ' + m.cosas.join(', ')); z.hidden = true; void z.offsetWidth; z.hidden = false; clearTimeout(pedido.r); pedido.r = setTimeout(() => { z.hidden = true; }, 7000); }

// ---------- Ruleta ----------

const GAJOS = [['#3DE0B0', '#0B0D17'], ['#FF4D7E', '#fff'], ['#FFC35C', '#0B0D17'], ['#5B6CFF', '#fff'], ['#FF8A5C', '#0B0D17'], ['#9B5DE5', '#fff']];
function rueda(l) {
  const c = nodo('canvas'); c.width = c.height = 860; const g = c.getContext('2d'), paso = Math.PI * 2 / l.length;
  g.translate(430, 430);
  l.forEach((t, i) => {
    // El último gajo no repite el color del primero, que tiene al lado.
    const [f, x] = GAJOS[i && i === l.length - 1 && i % 6 === 0 ? 3 : i % 6];
    g.save(); g.rotate(i * paso); g.fillStyle = f; g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, 400, 0, paso); g.closePath(); g.fill(); g.lineWidth = 7; g.strokeStyle = '#0B0D17'; g.stroke();
    g.rotate(paso / 2); g.fillStyle = x; g.textAlign = 'right'; g.textBaseline = 'middle';
    let n = Math.min(46, 250 * paso); const letra = () => { g.font = `700 ${n}px Outfit`; }; letra(); while (n > 18 && g.measureText(t).width > 275) { n--; letra(); }
    let v = t; while (g.measureText(v).width > 275) v = v.replace(/…$/, '').slice(0, -1).trimEnd() + '…';
    g.fillText(v, 375, 0); g.restore();
  });
  g.lineWidth = 26; g.strokeStyle = '#0B0D17'; g.beginPath(); g.arc(0, 0, 402, 0, 7); g.stroke();
  return c;
}
async function ruleta(m) {
  const z = $('#ruleta'), g = z.querySelector('canvas').getContext('2d'), p = z.querySelector('p'), paso = Math.PI * 2 / m.opciones.length, dura = 4300, oye = conSonido(m);
  await document.fonts.load('700 40px Outfit');
  // Termina con el gajo elegido arriba, en un punto cualquiera de él.
  const r = rueda(m.opciones), fin = -Math.PI / 2 - (m.sale + .5 + (Math.random() - .5) * .7) * paso + Math.PI * 14;
  p.textContent = m.quien ? `Gira por ${m.quien}` : ''; z.hidden = false; document.body.classList.add('girando');
  if (oye) suena('/efectos/ruleta.ogg', 80);
  const t0 = performance.now(), pinta = () => {
    const t = Math.min(1, (performance.now() - t0) / dura);
    g.clearRect(0, 0, 860, 860); g.save(); g.translate(430, 430); g.rotate(fin * (1 - (1 - t) ** 3.4)); g.drawImage(r, -430, -430); g.restore();
    for (const [c, a] of [['#0B0D17', 62], ['#F3F4F8', 40]]) { g.fillStyle = c; g.beginPath(); g.arc(430, 430, a, 0, 7); g.fill(); }
    g.lineJoin = 'round'; g.lineWidth = 16; g.strokeStyle = '#0B0D17'; g.beginPath(); g.moveTo(384, 12); g.lineTo(476, 12); g.lineTo(430, 102); g.closePath(); g.stroke(); g.fill();
    if (t < 1 && !z.hidden) requestAnimationFrame(pinta);
  };
  pinta(); await espera(dura + 150); pinta();
  p.textContent = m.opciones[m.sale]; Animaciones.lanza('confeti', 3);
  if (oye) { suena('/efectos/acierto.ogg', 70); await Promise.all([habla(m.voces[0]), espera(3500)]); } else await espera(4000);
  z.hidden = true; document.body.classList.remove('girando');
}
