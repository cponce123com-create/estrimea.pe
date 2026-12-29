'use strict';
const $ = (s) => document.querySelector(s), P = new URLSearchParams(location.search);
const CAPA = location.pathname.split('/').pop(), VISTA = P.has('vista'), tiene = (n) => CAPA === n || CAPA === 'todo';
let sonido = P.get('sonido') !== '0' && tiene('alertas'), ajenas = 0;
document.body.classList.add(CAPA);

function mide() {
  const ancha = innerWidth > innerHeight, base = { meta: 900, ranking: 440, chat: 760, batalla: 1000, ventas: 720 }[CAPA];
  document.body.classList.toggle('ancha', ancha && !base);
  document.documentElement.style.fontSize = (base ? innerWidth / base : Math.min(innerWidth, innerHeight) / 1080) * 10 + 'px';
}
addEventListener('resize', mide); mide();
Animaciones.monta($('#lienzo'));

const espera = (ms) => new Promise((r) => setTimeout(r, ms));
const nodo = (t, c, x) => { const n = document.createElement(t); if (c) n.className = c; if (x !== undefined) n.textContent = x; return n; };
const letra = (n) => [...n].find((c) => /[\p{L}\d]/u.test(c))?.toUpperCase() ?? '?';
/** La foto de perfil y, si no carga, su inicial. */
function foto(clase, url, nombre, color) {
  const inicial = () => { const i = nodo('span', clase, letra(nombre)); i.style.setProperty('--color', color); return i; };
  if (!url) return inicial();
  const i = nodo('img', clase); i.referrerPolicy = 'no-referrer'; i.style.setProperty('--color', color); i.onerror = () => i.replaceWith(inicial()); i.src = url; return i;
}

// ---------- Sonido ----------

const archivo = (n) => '/archivos/' + encodeURIComponent(n);
const falla = (n) => ws?.readyState === 1 && ws.send(JSON.stringify({ t: 'falla', nombre: n }));
function suena(url, volumen, nombre) {
  const a = new Audio(url); a.volume = volumen / 100;
  a.acaba = new Promise((r) => { a.onended = r; a.onpause = r; a.onerror = () => { if (nombre && a.error?.code >= 3) falla(nombre); r(); }; });
  a.play().catch(() => {});
  return a;
}
let hablando = Promise.resolve();
/** Las voces nunca se pisan: cada una espera a que termine la anterior. */
function habla(id) {
  const r = hablando.then(async () => {
    const a = new Audio('/voz/' + id);
    await new Promise((fin) => { const tope = setTimeout(fin, 45000), ya = () => { clearTimeout(tope); fin(); }; a.onended = ya; a.onerror = ya; a.play().catch(ya); });
  });
  hablando = r; return r;
}

// ---------- Alertas ----------

const cola = []; let mostrando = false, envivo = false;
/** La vista previa del panel suena al probar, si no hay otra pantalla que ya esté sonando. */
const conSonido = (a) => VISTA ? sonido || (ajenas === 0 && (a.prueba || !envivo)) : sonido;

/** Quita el fondo verde de un video, cuadro por cuadro. */
function sinVerde(v) {
  const l = nodo('canvas'), g = l.getContext('webgl', { premultipliedAlpha: false, alpha: true });
  if (!g) return v;
  const crea = (t, s) => { const x = g.createShader(t); g.shaderSource(x, s); g.compileShader(x); return x; };
  const p = g.createProgram();
  g.attachShader(p, crea(g.VERTEX_SHADER, 'attribute vec2 a;varying vec2 v;void main(){v=vec2(a.x*.5+.5,.5-a.y*.5);gl_Position=vec4(a,0.,1.);}'));
  g.attachShader(p, crea(g.FRAGMENT_SHADER, 'precision mediump float;varying vec2 v;uniform sampler2D t;void main(){vec4 c=texture2D(t,v);float o=max(c.r,c.b);float d=c.g-o;float a=1.-smoothstep(.08,.26,d);c.g=min(c.g,o+.04);gl_FragColor=vec4(c.rgb,a);}'));
  g.linkProgram(p); g.useProgram(p);
  g.bindBuffer(g.ARRAY_BUFFER, g.createBuffer()); g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), g.STATIC_DRAW);
  const lugar = g.getAttribLocation(p, 'a'); g.enableVertexAttribArray(lugar); g.vertexAttribPointer(lugar, 2, g.FLOAT, false, 0, 0);
  g.bindTexture(g.TEXTURE_2D, g.createTexture());
  for (const [k, x] of [[g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE], [g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE], [g.TEXTURE_MIN_FILTER, g.LINEAR]]) g.texParameteri(g.TEXTURE_2D, k, x);
  const pinta = () => {
    if (!l.isConnected && v.currentTime > .5) return;
    if (v.readyState >= 2) { if (l.width !== v.videoWidth) { l.width = v.videoWidth; l.height = v.videoHeight; g.viewport(0, 0, l.width, l.height); } g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, v); g.drawArrays(g.TRIANGLE_STRIP, 0, 4); }
    requestAnimationFrame(pinta);
  };
  requestAnimationFrame(pinta);
  return l;
}
async function video(a) {
  const v = nodo('video'); v.playsInline = true; v.muted = !conSonido(a); v.volume = a.volumen / 100;
  const listo = await new Promise((r) => { v.onloadeddata = () => r(true); v.onerror = () => r(false); setTimeout(() => r(false), 6000); v.src = archivo(a.medio); });
  if (!listo) { falla(a.medio); return null; }
  return v;
}

async function muestra(a) {
  const prisa = cola.length > 3, seg = prisa ? Math.min(3, a.segundos) : a.segundos, z = $('#alerta'), m = $('#medio'), f = $('#frase');
  let v = null, pieza = null;
  if (a.medio) {
    if (/\.(webm|mp4)$/i.test(a.medio)) { v = await video(a); pieza = v && (a.sinVerde ? sinVerde(v) : v); }
    else { pieza = nodo('img', 'propio'); pieza.onerror = () => falla(a.medio); pieza.src = archivo(a.medio); }
  }
  if (!pieza && a.imagen) { pieza = nodo('img', 'regalo'); pieza.referrerPolicy = 'no-referrer'; const i = pieza; i.onerror = () => i.replaceWith(foto('cara', a.foto, a.nombre, a.color)); i.src = a.imagen; }
  m.replaceChildren(pieza ?? foto('cara', a.foto, a.nombre, a.color));
  if (a.cantidad > 1) m.append(nodo('span', 'veces', '×' + a.cantidad));
  z.style.setProperty('--color', a.color);
  const i = a.texto.indexOf(a.nombre);
  f.replaceChildren(...(i < 0 ? [a.texto] : [a.texto.slice(0, i), nodo('b', '', a.nombre), a.texto.slice(i + a.nombre.length).trim()]));
  z.className = 'entra'; z.hidden = false;
  Animaciones.lanza(a.animacion, seg);
  let efecto = null;
  if (conSonido(a) && a.sonido) efecto = a.sonido.startsWith('archivo:') ? suena(archivo(a.sonido.slice(8)), a.volumen, a.sonido.slice(8)) : suena(`/efectos/${a.sonido}.ogg`, a.volumen);
  let dura = espera(seg * 1000);
  // Un video se ve entero, hasta treinta segundos.
  if (v) { v.play().catch(() => { v.muted = true; v.play().catch(() => {}); }); dura = Promise.race([new Promise((r) => { v.onended = r; }), espera(Math.min(30, Math.max(seg, (v.duration || 0) + 1)) * 1000)]); }
  let voz = null;
  if (a.voz && !prisa && conSonido(a)) voz = espera(Math.min(1400, seg * 300)).then(() => { if (efecto) efecto.volume *= .35; if (v) v.volume *= .35; return habla(a.voz); });
  await dura; await voz;
  z.className = 'sale'; await espera(350);
  z.hidden = true; m.replaceChildren(); v?.pause();
  if (efecto && !efecto.paused) { for (let k = 0; k < 8; k++) { efecto.volume *= .7; await espera(40); } efecto.pause(); }
}
async function atiende() {
  if (mostrando) return; mostrando = true; document.body.classList.add('ocupada');
  while (cola.length) try { const a = cola.shift(); await (a.t === 'ruleta' ? ruleta(a) : muestra(a)); } catch (e) { console.error(e); }
  mostrando = false; document.body.classList.remove('ocupada'); leeChat();
}

// ---------- Chat ----------

function chat(m) {
  if (m.voz && tiene('alertas') && conSonido(m)) {
    lecturas.push({ voces: [m.voz], chat: true });
    // Si se juntan muchos comentarios se saltan los más viejos, nunca una respuesta a un cliente.
    const l = lecturas.filter((x) => x.chat); if (l.length > 5) lecturas.splice(lecturas.indexOf(l[0]), 1);
    leeChat();
  }
  const c = $('#chat'); if (!tiene('chat')) return;
  const d = nodo('div'), p = nodo('p'), b = nodo('b', '', m.nombre + ' ');
  d.style.setProperty('--color', m.color); p.append(b, m.texto); d.append(foto('foto', m.foto, m.nombre, m.color), p);
  c.append(d);
  const tope = CAPA === 'chat' ? 14 : 5; while (c.children.length > tope || (CAPA === 'chat' && c.children.length > 1 && c.firstChild.offsetTop < 0)) c.firstChild.remove();
  if (CAPA !== 'chat') setTimeout(() => d.remove(), 20000);
}

// ---------- Cuentas ----------

const miles = (n) => n.toLocaleString('es-PE');
function cuentas(m) {
  $('#meta').hidden = !(CAPA === 'meta' || (CAPA === 'todo' && m.meta.activa));
  $('#meta-titulo').textContent = m.meta.titulo; $('#meta-cuenta').textContent = `${miles(m.meta.van)} / ${miles(m.meta.objetivo)}`;
  $('#meta .barra i').style.width = Math.min(100, m.meta.van / m.meta.objetivo * 100) + '%';
  $('#chat').hidden = !(CAPA === 'chat' || (CAPA === 'todo' && m.chat.activo));
  const g = m.ranking.gente; $('#ranking').hidden = !((CAPA === 'ranking' || (CAPA === 'todo' && m.ranking.activo)) && g.length);
  const firma = JSON.stringify(g); if (cuentas.antes === firma) return; cuentas.antes = firma;
  $('#ranking ol').replaceChildren(...g.map((x, i) => { const l = nodo('li'); l.style.setProperty('--puesto', ['#FFC35C', '#C9D1E3', '#E08A4B'][i]); l.append(foto('foto', x.foto, x.nombre, x.color), nodo('span', '', x.nombre)); if (x.monedas !== undefined) l.append(nodo('em', '', miles(x.monedas))); return l; }));
}
function cumplida() { if (!tiene('meta')) return; const m = $('#meta'); m.classList.add('cumplida'); setTimeout(() => m.classList.remove('cumplida'), 3000); if (CAPA === 'todo') { Animaciones.lanza('confeti', 4); if (sonido) suena('/efectos/victoria.ogg', 70); } }

// ---------- Conexión con el programa ----------

let ws, reintento = 1000;
function une() {
  ws = new WebSocket(`ws://${location.host}/ws?capa=${CAPA}&sonido=${sonido ? 1 : 0}${VISTA ? '&vista=1' : ''}`);
  ws.onopen = () => { reintento = 1000; };
  ws.onclose = () => { setTimeout(une, reintento); reintento = Math.min(5000, reintento * 1.5); };
  ws.onmessage = (e) => {
    const m = JSON.parse(e.data);
    if (m.t === 'alerta' && tiene('alertas')) { if (cola.length < 40) cola.push(m); atiende(); }
    else if (m.t === 'chat') chat(m);
    else if (m.t === 'cuentas') cuentas(m);
    else if (m.t === 'cumplida') cumplida();
    else if (m.t === 'ruleta' && tiene('alertas')) { if (cola.length < 40) cola.push(m); atiende(); }
    else if (m.t === 'dicho') dicho(m);
    else if (m.t === 'batalla') batalla(m);
    else if (m.t === 'producto') producto(m);
    else if (m.t === 'sonando') { ajenas = m.n; envivo = m.envivo; }
  };
}
addEventListener('load', une);
// El panel prende o apaga el sonido de la vista previa.
if (VISTA) addEventListener('message', (e) => { if (e.origin === location.origin && typeof e.data?.sonido === 'boolean') sonido = e.data.sonido; });
