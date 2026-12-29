'use strict';
const $ = (s) => document.querySelector(s);
const el = (t, p = {}, ...h) => { const n = document.createElement(t); for (const [k, v] of Object.entries(p)) if (k.startsWith('on')) n[k] = v; else if (k === 'dentro') n.innerHTML = v; else if (k in n && k !== 'list') n[k] = v; else n.setAttribute(k, v); n.append(...h.filter((x) => x !== null && x !== undefined)); return n; };
const icono = (d) => `<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">${d}</svg>`;
const DIBUJOS = {
  ninguna: icono('<path d="M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 2.2c1.5 0 2.9.5 4 1.3L6.500 16A6.800 6.800 0 0 1 12 5.200zm0 13.600a6.700 6.700 0 0 1-4-1.300L17.500 8A6.800 6.800 0 0 1 12 18.800z"/>'),
  corazones: icono('<path d="M12 20.500C5 15.500 2.500 12 2.500 8.600A4.800 4.800 0 0 1 12 6.500a4.800 4.800 0 0 1 9.500 2.100c0 3.400-2.500 6.900-9.500 11.900z"/>'),
  petalos: icono('<path d="M12 2c3 2.500 3 6 0 8.500C9 8 9 4.500 12 2zM3 8.500c3.900-.4 6.500 1.700 7.200 5.500C6.300 14.400 3.700 12.300 3 8.500zM21 8.500c-3.900-.4-6.500 1.700-7.200 5.500 3.900.4 6.500-1.700 7.200-5.500zM12 13.500c3 2.500 3 6 0 8.500-3-2.500-3-6 0-8.500z"/>'),
  confeti: icono('<path d="M3 21 8.500 7.500l8 8zM14 3h2.500v4H14zM19 11h3v2.500h-3zM17.500 5.500l2-2 1.700 1.700-2 2zM9.500 2.500l2 1.500-1.500 2-2-1.500z"/>'),
  estrellas: icono('<path d="m12 2 3 6.800 7.300.7-5.500 4.900 1.600 7.200L12 17.900l-6.400 3.700 1.600-7.200L1.700 9.500 9 8.800z"/>'),
  fuego: icono('<path d="M13 1.500c.5 4 5.500 6 5.500 12A6.500 6.500 0 0 1 12 21.500a6.500 6.500 0 0 1-6.500-7c0-3 1.700-4.600 2.700-6.500.6 1.500 1.300 2.200 2.300 2.700C10.200 7 11 4 13 1.500z"/>'),
  fuegos: icono('<path d="M11 2h2v5h-2zM11 17h2v5h-2zM2 11h5v2H2zM17 11h5v2h-5zM4.200 5.600l1.400-1.400 3.600 3.600-1.400 1.400zM14.800 16.200l1.400-1.400 3.600 3.600-1.400 1.400zM4.200 18.400l3.600-3.600 1.400 1.400-3.600 3.600zM14.800 7.800l3.600-3.600 1.400 1.400-3.600 3.600z"/><circle cx="12" cy="12" r="2.200"/>'),
  corona: icono('<path d="M2.500 7 7 11l5-7 5 7 4.500-4L19.500 17h-15zM4.500 18.500h15V21h-15z"/>'),
};
const SIGUE = icono('<path d="M10 4a4 4 0 1 1 0 8 4 4 0 0 1 0-8zM2 20c0-4 3.600-6 8-6s8 2 8 6zM18 5h2v3h3v2h-3v3h-2v-3h-3V8h3z"/>');
const COMPARTE = icono('<path d="M14 4l8 7-8 7v-4C8 14 4.500 16 2 20c.5-6 4-11 12-12z"/>');
const ANIM = { corazones: 'Corazones', petalos: 'Pétalos', confeti: 'Confeti', estrellas: 'Estrellas', fuego: 'Fuego', fuegos: 'Fuegos artificiales', corona: 'Corona y monedas', ninguna: 'Ninguna' };
const TONOS = ['#7FE0E8', '#5AA9FF', '#9C9BFF', '#C78BFF', '#FF7AC6', '#FF8A5C', '#FFC35C'];
const METAS = { seguidores: ['Seguidores nuevos', 'Meta de seguidores'], taps: ['Taps', 'Meta de taps'], compartidos: ['Compartidos', 'Meta de compartidos'], regalos: ['Regalos', 'Meta de regalos'], monedas: ['Monedas', 'Meta de monedas'] };
const CAPAS = { alertas: 'Alertas', batalla: 'Batalla', ventas: 'Ventas', meta: 'Meta', ranking: 'Ranking', chat: 'Chat' };

let E = null, elegida = 'n1', donde = 'studio', oye = false, regalos = [];

// ---------- Hablar con el programa ----------

function nota(t) { const n = $('#nota'); n.textContent = t; n.classList.add('ve'); clearTimeout(nota.r); nota.r = setTimeout(() => n.classList.remove('ve'), 3200); }
async function pide(ruta, cuerpo, crudo) {
  try {
    const r = await fetch('/api/' + ruta, cuerpo === undefined ? {} : { method: 'POST', headers: { 'x-estrimea': '1' }, body: crudo ? cuerpo : JSON.stringify(cuerpo) });
    const j = await r.json().catch(() => ({}));
    if (!r.ok) throw new Error(j.error || 'No se pudo completar.');
    return j;
  } catch (e) { nota(e instanceof TypeError ? 'Estrimea PC está cerrado. Vuelve a abrirlo.' : e.message); return null; }
}
let reloj;
/** Guarda poco después del último cambio. */
function guarda(pinta = true) { clearTimeout(reloj); reloj = setTimeout(ya, 350); if (pinta) pintaAlertas(); }
function ya() { clearTimeout(reloj); reloj = 0; const { alertas, meta, ranking, chat, batalla, ruleta, venta, narra } = E.ajustes, antes = metaAntes; metaAntes = JSON.stringify(meta); return pide('ajustes', { alertas, ranking, chat, batalla, ruleta, venta, narra, ...(antes !== metaAntes ? { meta } : {}) }); }

let metaAntes = '';
function une() {
  const ws = new WebSocket(`ws://${location.host}/ws`);
  ws.onclose = () => { $('#fase').className = 'error'; $('#fase').textContent = 'Estrimea PC está cerrado. Vuelve a abrirlo.'; setTimeout(une, 1500); };
  ws.onmessage = (x) => { const m = JSON.parse(x.data); if (m.t === 'estado') llega(m); if (m.t === 'regalos') traeRegalos(); if (m.t === 'negocio') llegaNegocio(m); };
}
/** Pone al día los ajustes sin cambiar los objetos que el editor ya tiene en la mano. Lo que se está escribiendo manda sobre lo que llega. */
function junta(mios, llegan) {
  if (reloj || document.activeElement?.matches('#editor input,.tarjetas input,.tarjetas textarea')) return mios;
  for (const k of ['meta', 'ranking', 'chat', 'batalla', 'ruleta', 'venta']) Object.assign(mios[k], llegan[k]);
  mios.narra = llegan.narra;
  mios.alertas = llegan.alertas.map((a) => { const x = mios.alertas.find((y) => y.id === a.id); return x ? Object.assign(x, a) : a; });
  return mios;
}
function llega(m) {
  const primera = !E, archivos = E && JSON.stringify(E.archivos) !== JSON.stringify(m.archivos), vozAntes = E?.voz.estado;
  if (E) m.ajustes = junta(E.ajustes, m.ajustes);
  E = m;
  const f = $('#fase'), malas = E.voz.estado === 'fallo';
  f.className = E.fase; f.textContent = E.texto || 'Escribe tu usuario y conecta. Si aún no estás en vivo, espero.';
  if (primera) { $('#usuario').value = E.ajustes.usuario; metaAntes = JSON.stringify(E.ajustes.meta); $('#vista').src = '/capa/todo?vista=1&sonido=1'; pintaTodo(); }
  $('#conecta').textContent = E.fase === 'apagado' || E.fase === 'error' ? 'Conectar' : 'Desconectar';
  $('#conecta').className = E.fase === 'apagado' || E.fase === 'error' ? 'lleno' : '';
  const p = $('#pantallas'); p.className = E.pantallas ? 'hay' : ''; p.textContent = E.pantallas ? (E.pantallas === 1 ? 'Conectado a tu live' : `${E.pantallas} fuentes conectadas`) : 'Aún sin conectar';
  pintaEnlace(); $('#pasos').hidden = E.pantallas > 0;
  const a = $('#aviso'), t = E.falla ? `Tu programa de transmisión no pudo mostrar «${E.falla}». Conviértelo a WebM y súbelo de nuevo.` : malas ? 'Las voces no pudieron cargar. Las alertas y los sonidos sí funcionan.' : '';
  a.hidden = !t; a.textContent = t;
  if (archivos || vozAntes !== E.voz.estado) { if (!document.activeElement?.closest('#editor input')) pintaEditor(); }
}

// ---------- Enlace ----------

const ayuda = {
  studio: 'En LIVE Studio: Añadir fuente, Enlace, pega y pon la resolución en 1080 × 1920. Activa el sonido de la fuente para que tu público oiga las alertas.',
  obs: 'En OBS: Fuentes, el botón +, Navegador, pega y pon 1080 de ancho y 1920 de alto. Marca «Controlar audio a través de OBS».',
};
async function copia(t) { try { await navigator.clipboard.writeText(t); nota('Enlace copiado'); } catch { nota('Selecciona el enlace y cópialo con Ctrl+C'); } }
function pintaEnlace() {
  const l = E.enlaces[donde], firma = donde + JSON.stringify(E.enlaces);
  if (pintaEnlace.antes === firma) return; pintaEnlace.antes = firma;
  for (const b of document.querySelectorAll('[data-donde]')) b.setAttribute('aria-selected', b.dataset.donde === donde);
  $('#url').textContent = l?.todo ?? 'Buscando el nombre para tu PC. Necesita internet.'; $('#copia').disabled = !l; $('#pasos').textContent = ayuda[donde] + (donde === 'studio' && l && /:\d+\//.test(l.todo.slice(7)) ? ' Si lo rechaza por el número, cierra el programa que ocupa el puerto 80 y vuelve a abrir Estrimea PC, o usa OBS.' : '');
  $('#sueltos').replaceChildren(...(l ? Object.entries(CAPAS).map(([k, n]) => el('div', {}, n, el('code', {}, l[k]), el('button', { onclick: () => copia(l[k]) }, 'Copiar'))) : []));
}

// ---------- Alertas ----------

const una = () => E.ajustes.alertas.find((a) => a.id === elegida) ?? E.ajustes.alertas[0];
const nombreDe = (a) => a.tipo === 'nivel' ? (a.desde === 1 ? 'Desde 1 moneda' : `Desde ${a.desde} monedas`) : a.tipo === 'regalo' ? a.regaloNombre : a.tipo === 'sigue' ? 'Nuevo seguidor' : 'Compartió el live';
const elige = (a) => { elegida = a.id; pintaAlertas(); pintaEditor(); };
const sonidoDe = (a) => !a.sonido ? 'Sin sonido' : a.sonido.startsWith('archivo:') ? a.sonido.slice(8) : E.efectos.find((x) => x.id === a.sonido)?.nombre ?? '';
function pintaAlertas() {
  const l = E.ajustes.alertas, marca = (a) => (a.id === elegida ? ' elegida' : '') + (a.activa ? '' : ' apagada');
  const niveles = l.filter((a) => a.tipo === 'nivel').sort((a, b) => a.desde - b.desde);
  $('#escalera').replaceChildren(...niveles.map((a, i) => el('button', { className: marca(a), style: `--n:${i};--tono:${TONOS[i % 7]}`, 'aria-label': `${nombreDe(a)}: ${ANIM[a.animacion]}`, onclick: () => elige(a) },
    el('span', { dentro: DIBUJOS[a.animacion] }), el('span', {}, el('b', {}, String(a.desde)), el('br'), el('small', {}, a.desde === 1 ? 'moneda' : 'monedas')))));
  $('#otras').replaceChildren(...l.filter((a) => a.tipo !== 'nivel').map((a) => el('button', { className: 'otra' + marca(a), style: `--tono:${a.tipo === 'regalo' ? '#FFC35C' : '#3DE0B0'}`, onclick: () => elige(a) },
    a.tipo === 'regalo' ? a.regaloImagen ? el('img', { src: a.regaloImagen, alt: '', referrerPolicy: 'no-referrer' }) : el('span', { dentro: DIBUJOS[a.animacion] }) : el('span', { style: 'display:grid', dentro: a.tipo === 'sigue' ? SIGUE : COMPARTE }),
    el('span', {}, nombreDe(a), el('small', {}, a.activa ? sonidoDe(a) : 'Apagada')))));
}
const sino = (texto, valor, cambia) => el('label', { className: 'sino' }, el('input', { type: 'checkbox', role: 'switch', checked: valor, onchange: (e) => cambia(e.target.checked) }), texto);
const campo = (texto, ...h) => el('label', { className: 'campo' }, el('span', {}, texto), ...h);
function regla(texto, a, k, min, max, unidad) { const v = el('b', {}, a[k] + unidad); return el('label', { className: 'campo' }, el('span', {}, texto, v), el('input', { type: 'range', min, max, value: a[k], oninput: (e) => { a[k] = Number(e.target.value); v.textContent = a[k] + unidad; guarda(false); } })); }
function sube(que, listo) {
  const i = el('input', { type: 'file', accept: que === 'video' ? '.webm,.mp4,.gif,.png,.webp,.jpg,.jpeg' : '.mp3,.ogg,.wav,.m4a' });
  i.onchange = async () => { const f = i.files[0]; if (!f) return; nota(`Guardando ${f.name}`); const r = await pide('archivo?nombre=' + encodeURIComponent(f.name), f, true); if (r) { if (!E.archivos.some((x) => x.nombre === r.nombre)) E.archivos.push({ nombre: r.nombre, video: que === 'video' }); listo(r.nombre); nota('Listo'); } };
  i.click();
}
let muestra = null;
function escucha(a) { muestra?.pause(); if (!a.sonido) return; muestra = new Audio(a.sonido.startsWith('archivo:') ? '/archivos/' + encodeURIComponent(a.sonido.slice(8)) : `/efectos/${a.sonido}.ogg`); muestra.volume = a.volumen / 100; muestra.play().catch(() => nota('Este audio no se pudo reproducir')); }
function pintaEditor() {
  const a = una(), pon = (k, v, todo = true) => { a[k] = v; guarda(); if (todo) pintaEditor(); };
  const videos = E.archivos.filter((x) => x.video), audios = E.archivos.filter((x) => !x.video);
  const opcion = (v, t, s) => el('option', { value: v, selected: v === s }, t);
  $('#editor').replaceChildren(
    el('div', { className: 'cabeza', style: 'margin:0' }, el('h3', {}, nombreDe(a)), sino('Activa', a.activa, (v) => pon('activa', v, false)),
      a.tipo === 'regalo' ? el('button', { className: 'quita', onclick: () => { E.ajustes.alertas = E.ajustes.alertas.filter((x) => x !== a); elegida = 'n1'; guarda(); pintaEditor(); } }, 'Quitar este regalo') : null,
      el('button', { className: 'lleno derecha', onclick: async () => { await ya(); pide('prueba', { id: a.id }); } }, 'Probar')),
    el('div', { className: 'tipos', role: 'group', 'aria-label': 'Animación' }, ...Object.entries(ANIM).map(([k, n]) => el('button', { 'aria-pressed': a.animacion === k, onclick: () => pon('animacion', k), dentro: DIBUJOS[k] + `<span>${n}</span>` }))),
    el('div', { className: 'campos' },
      el('div', { className: 'campo' }, el('span', {}, 'Tu video o imagen'), el('div', { className: 'junto' },
        el('select', { 'aria-label': 'Tu video o imagen', onchange: (e) => pon('medio', e.target.value) }, opcion('', 'La imagen del regalo', a.medio), ...videos.map((x) => opcion(x.nombre, x.nombre, a.medio))),
        el('button', { onclick: () => sube('video', (n) => pon('medio', n)) }, 'Subir'))),
      el('div', { className: 'campo' }, el('span', {}, 'Sonido'), el('div', { className: 'junto' },
        el('select', { 'aria-label': 'Sonido', onchange: (e) => { pon('sonido', e.target.value); escucha(a); } }, opcion('', 'Sin sonido', a.sonido),
          audios.length ? el('optgroup', { label: 'Tus audios' }, ...audios.map((x) => opcion('archivo:' + x.nombre, x.nombre, a.sonido))) : null,
          el('optgroup', { label: 'Efectos de Estrimea' }, ...E.efectos.map((x) => opcion(x.id, x.nombre, a.sonido)))),
        el('button', { onclick: () => escucha(a), 'aria-label': 'Escuchar', title: 'Escuchar', dentro: '▶' }), el('button', { onclick: () => sube('audio', (n) => { pon('sonido', 'archivo:' + n); escucha(a); }) }, 'Subir'))),
      regla('Volumen', a, 'volumen', 0, 100, ' %'), regla('Dura', a, 'segundos', 2, 30, ' s'),
      campo('Texto', el('input', { value: a.texto, maxLength: 120, oninput: (e) => { a.texto = e.target.value; guarda(false); } })),
      el('div', {}, sino(E.voz.estado === 'cargando' ? 'Decirlo con voz (cargando voces)' : 'Decirlo con voz', a.voz, (v) => pon('voz', v, false)),
        /\.(webm|mp4)$/i.test(a.medio) ? sino('Quitar el fondo verde del video', a.sinVerde, (v) => pon('sinVerde', v, false)) : null)));
}

// ---------- Meta, ranking y chat ----------

function pintaExtras() {
  const { meta: m, ranking: r, chat: c } = E.ajustes, g = () => guarda(false);
  const texto = (o, k, p = {}) => el('input', { value: o[k], oninput: (e) => { o[k] = e.target.value; g(); }, ...p });
  $('#extras').replaceChildren(
    el('div', {}, el('h3', {}, sino('Meta del live', m.activa, (v) => { m.activa = v; g(); })),
      campo('Qué se cuenta', el('select', { onchange: (e) => { if (Object.values(METAS).some((x) => x[1] === m.titulo)) m.titulo = METAS[e.target.value][1]; m.tipo = e.target.value; g(); pintaExtras(); } }, ...Object.entries(METAS).map(([k, n]) => el('option', { value: k, selected: k === m.tipo }, n[0])))),
      campo('Cuántos', el('input', { type: 'number', min: 1, value: m.objetivo, oninput: (e) => { if (e.target.value > 0) { m.objetivo = Number(e.target.value); g(); } } })),
      campo('Título', texto(m, 'titulo', { maxLength: 40 })), sino('Al cumplirse, subir la meta', m.sube, (v) => { m.sube = v; g(); })),
    el('div', {}, el('h3', {}, sino('Ranking de donadores', r.activo, (v) => { r.activo = v; g(); })), el('p', { className: 'pie' }, 'Muestra a las tres personas que más regalan.'), sino('Mostrar cuántas monedas', r.monedas, (v) => { r.monedas = v; g(); })),
    el('div', {}, el('h3', {}, sino('Leer el chat en voz alta', c.lee, (v) => { c.lee = v; g(); })), sino('Mostrar el chat en pantalla', c.activo, (v) => { c.activo = v; g(); }),
      campo('Más palabras que no quieres', texto(c, 'groserias', { placeholder: 'separadas por comas' })), campo('Cuentas silenciadas', texto(c, 'silenciados', { placeholder: '@usuario, @otro' })), el('p', { className: 'pie' }, 'Los insultos comunes ya se saltan.'),
      campo('Voz que narra batallas, ventas y ruleta', el('select', { onchange: (e) => { E.ajustes.narra = Number(e.target.value); g(); } }, ...E.voces.map((n, i) => el('option', { value: i, selected: i === E.ajustes.narra }, n))))));
}

// ---------- Regalos ----------

async function traeRegalos() { const r = await pide('regalos'); if (!r) return; regalos = r.regalos; if ($('#regalos').open) pintaRegalos(r.bajando); }
const llano = (t) => t.toLowerCase().normalize('NFD').replace(/\p{Mn}/gu, '');
function pintaRegalos(bajando) {
  const q = llano($('#busca').value.trim()), l = regalos.filter((r) => llano(r.nombre).includes(q) || String(r.monedas) === q).slice(0, 240);
  $('#lista-regalos').replaceChildren(...(l.length ? l.map((r) => el('button', { onclick: () => agrega(r) }, r.imagen ? el('img', { src: r.imagen, alt: '', loading: 'lazy', referrerPolicy: 'no-referrer' }) : null, r.nombre, el('small', {}, `${r.monedas} ${r.monedas === 1 ? 'moneda' : 'monedas'}`)))
    : [el('p', { className: 'pie' }, regalos.length ? 'Ningún regalo se llama así.' : bajando ? 'Bajando la lista de TikTok.' : 'TikTok no entregó la lista. Revisa tu internet y abre esto otra vez.')]));
}
function agrega(r) {
  $('#regalos').close();
  const l = E.ajustes.alertas; let a = l.find((x) => x.regaloId === r.id);
  if (!a) {
    const base = l.filter((x) => x.tipo === 'nivel' && x.desde <= Math.max(1, r.monedas)).sort((x, y) => y.desde - x.desde)[0];
    a = { ...base, id: 'r' + r.id, tipo: 'regalo', activa: true, medio: '', regaloId: r.id, regaloNombre: r.nombre, regaloImagen: r.imagen, monedas: r.monedas };
    l.push(a); guarda();
  }
  elige(a);
}

// ---------- Botones ----------

function pintaTodo() { pintaAlertas(); pintaEditor(); pintaExtras(); pintaMas(); }
function pintaOye() { const b = $('#oye'); b.setAttribute('aria-pressed', oye); b.textContent = oye ? 'Se oye aquí' : 'Oír el live aquí'; $('#vista').contentWindow?.postMessage({ sonido: oye }, location.origin); }
$('#vista').onload = pintaOye;
$('#oye').onclick = () => { oye = !oye; pintaOye(); };
$('#reinicia').onclick = async () => { if (await pide('reinicia', {})) nota('Meta y ranking en cero'); };
$('#conexion').onsubmit = (e) => { e.preventDefault(); if ($('#conecta').textContent === 'Desconectar') pide('desconecta', {}); else pide('conecta', { usuario: $('#usuario').value }); };
$('#copia').onclick = () => copia($('#url').textContent);
for (const b of document.querySelectorAll('[data-donde]')) b.onclick = () => { donde = b.dataset.donde; pintaEnlace(); };
$('#agrega').onclick = () => { $('#busca').value = ''; $('#regalos').showModal(); pintaRegalos(true); traeRegalos(); };
$('#busca').oninput = () => pintaRegalos();
$('#cierra-regalos').onclick = () => $('#regalos').close();
addEventListener('load', () => { une(); pintaOye(); });
