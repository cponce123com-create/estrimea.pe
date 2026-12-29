'use strict';
/* Pestañas de batallas, ventas y ruleta. Usa las piezas de panel.js. */

const HOJAS = {
  regalos: ['Regalos', '#FFC35C', '<path d="M4 11h7v10H5.500A1.500 1.500 0 0 1 4 19.500zM13 11h7v8.500a1.500 1.500 0 0 1-1.500 1.500H13zM3 6.500h5.200A3 3 0 0 1 12 2.700a3 3 0 0 1 3.800 3.800H21V10H3zM10 6.500a1.200 1.200 0 1 0-1.200-1.200c0 .7.500 1.200 1.200 1.200zm4 0a1.200 1.200 0 1 0-1.200-1.200V6.500z"/>'],
  batallas: ['Batallas', '#FF4D7E', '<path d="M3 3l5 .8 6.700 6.700-3.200 3.200L4 6zM21 3l-5 .8-2.200 2.200 3.200 3.200L20 6zM9.500 12.500l2.500 2.500-3 3 .9 1.500L8.500 21l-2.300-2.300L3.500 21.500l-1-1 2.800-2.700L3 15.500 4.500 14l1.500 1zM14.500 13.500l3-3L21 14l-1.500 1.500-1.500-.9 0 0zM14 13l5 5 2.500 2.500-1 1-2.800-2.700L15.500 21 14 19.500l.9-1.500-2.300-2.300z"/>'],
  ventas: ['Ventas', '#B07CFF', '<path d="M4 3h16l1.500 6a3 3 0 0 1-1.500 2.600V20a1 1 0 0 1-1 1h-6v-6H8v6H5a1 1 0 0 1-1-1v-8.400A3 3 0 0 1 2.500 9zM15 15v3h2.500v-3z"/>'],
  ruleta: ['Ruleta', '#5AA9FF', '<path d="M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm1 2.100A8 8 0 0 1 18.200 7L14 10.200a3 3 0 0 0-1-.6zM11 4.100v5.500a3 3 0 0 0-1 .6L5.800 7A8 8 0 0 1 11 4.100zM4.700 8.700 9 11.900v.8l-4.400 2.900a8 8 0 0 1 .1-6.900zM5.900 17.200l4.300-2.900a3 3 0 0 0 .8.400v5.200a8 8 0 0 1-5.100-2.700zM13 19.900v-5.200a3 3 0 0 0 .8-.4l4.300 2.900a8 8 0 0 1-5.100 2.700zM19.400 15.600 15 12.700v-.8l4.300-3.200a8 8 0 0 1 .1 6.900z"/>'],
  pantalla: ['En pantalla', '#3DE0B0', '<path d="M4 4h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2h-6v2h3v2H7v-2h3v-2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zm2 9v2h8v-2zm0-5v3h4V8z"/>'],
};
const FOTO = icono('<path d="M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zm0 13.500h14l-4.500-6-3.500 4.500-2.500-3zM8 10.500A1.700 1.700 0 1 0 8 7a1.700 1.700 0 0 0 0 3.500z"/>'), MAS = icono('<path d="M11 5h2v6h6v2h-6v6h-2v-6H5v-2h6z"/>');
const soles = (c) => 'S/ ' + (c % 100 ? (c / 100).toFixed(2) : c / 100);
let N = null, hoja = 'regalos', ficha = null;
try { hoja = HOJAS[localStorage.hoja] ? localStorage.hoja : 'regalos'; } catch { /* sin memoria de la pestaña */ }

function pintaHojas() {
  const nuevos = N ? N.pedidos.filter((p) => !p.entregado).length + N.dudas.length : 0;
  $('nav').replaceChildren(...Object.entries(HOJAS).map(([k, [n, tono, d]]) => el('button', { role: 'tab', 'aria-selected': k === hoja, style: `--tono:${tono}`, onclick: () => { hoja = k; try { localStorage.hoja = k; } catch { /* igual cambia */ } pintaHojas(); } }, el('span', { style: 'display:grid', dentro: icono(d) }), n, k === 'ventas' && nuevos ? el('i', {}, String(nuevos)) : null)));
  for (const s of document.querySelectorAll('[data-hoja]')) s.classList.toggle('vista', s.dataset.hoja === hoja);
}
/** Un campo de texto que se guarda solo con los ajustes. */
const libre = (titulo, o, k, p = {}) => campo(titulo, el(p.filas ? 'textarea' : 'input', { value: o[k], oninput: (e) => { o[k] = e.target.value; guarda(false); }, ...p }));
const gira = (o, k) => (v) => { o[k] = v; guarda(false); };

function pintaMas() {
  const { batalla: b, ruleta: r, venta: v } = E.ajustes;
  pintaHojas();
  $('#ajustes-batalla').replaceChildren(sino('Mostrar el marcador en el live', b.activa, gira(b, 'activa')), sino('Narrarla con voz', b.voz, gira(b, 'voz')), libre('Cómo te llama el narrador', b, 'apodo', { placeholder: 'Carlos', maxLength: 30 }),
    el('p', { className: 'pie' }, 'Empieza sola cuando entras a una batalla: marcador, tiempo, quién más aporta y el resultado.'));
  $('#opciones-ruleta').replaceChildren(libre('Una opción por línea', r, 'opciones', { filas: true, rows: 9 }));
  $('#ajustes-ruleta').replaceChildren(sino('Que gire con un regalo', r.porRegalo, gira(r, 'porRegalo')), campo('Desde cuántas monedas', el('input', { type: 'number', min: 1, value: r.monedas, oninput: (e) => { if (e.target.value > 0) { r.monedas = Number(e.target.value); guarda(false); } } })),
    el('p', { className: 'pie' }, 'Caben hasta 16 opciones. El resultado sale al azar.'));
  pintaRubro();
  $('#respuestas').replaceChildren(el('h3', {}, 'Lo que contesta por ti'), sino('Responder preguntas en voz alta', v.responde, gira(v, 'responde')), libre('¿Cómo se paga?', v, 'pago', { placeholder: 'Puedes pagar con Yape o Plin' }), libre('¿Hacen envíos?', v, 'envio', { placeholder: 'Sí, a todo el Perú por agencia' }),
    libre('¿Dónde están?', v, 'lugar', { placeholder: 'San Ramón, Chanchamayo' }), libre('¿Hasta qué hora?', v, 'hora', { placeholder: 'Hasta las 10 de la noche' }),
    campo('Comercial cada cuántos minutos', el('input', { type: 'number', min: 0, max: 180, value: v.cada, oninput: (e) => { v.cada = Number(e.target.value) || 0; guarda(false); } })), el('p', { className: 'pie' }, 'Con 0 no sale solo.'));
}

// ---------- Ventas ----------

function llegaNegocio(m) {
  const primera = !N, mira = (x) => JSON.stringify([x.productos, x.enPantalla, x.oferta?.id]), catalogo = primera || mira(N) !== mira(m);
  N = m; pintaHojas();
  if (catalogo) pintaCatalogo();
  if (primera) pintaRubro();
  if (primera || !$('#negocio').contains(document.activeElement)) pintaNegocio();
  pintaPedidos(); if (!$('#dudas').contains(document.activeElement)) pintaDudas(); pintaHistorial();
}
function pintaRubro() {
  $('#venta-activa').replaceChildren(sino('Vender en este live', E.ajustes.venta.activa, gira(E.ajustes.venta, 'activa')), el('select', { 'aria-label': 'Qué tipo de cosas vendes', onchange: (e) => { N.rubro = e.target.value; pide('negocio', { rubro: N.rubro }); } }, ...Object.entries({ comida: 'Comida', ropa: 'Ropa', belleza: 'Belleza', otro: 'Otra cosa' }).map(([k, n]) => el('option', { value: k, selected: k === N?.rubro }, n))));
}
function pintaNegocio() {
  let r; const manda = (k) => (e) => { N[k] = e.target.value; clearTimeout(r); r = setTimeout(() => pide('negocio', { [k]: N[k] }), 500); };
  $('#negocio').replaceChildren(el('h3', {}, 'Tu negocio'), campo('Nombre', el('input', { value: N.negocio, maxLength: 80, placeholder: 'Dulce Lu', oninput: manda('negocio') })), campo('Qué vendes', el('input', { value: N.vende, maxLength: 80, placeholder: 'Mini donas y postres', oninput: manda('vende') })));
}
function pintaCatalogo() {
  const quedan = (p) => { const s = p.opciones.some((o) => o.stock >= 0) ? p.opciones.reduce((t, o) => t + Math.max(0, o.stock), 0) : p.stock; return s >= 0 ? `Quedan ${s}` : p.opciones.length ? p.opciones.map((o) => o.nombre).slice(0, 4).join(', ') : ''; };
  const precioDe = (p) => { const l = [...new Set(p.opciones.map((o) => o.precio || p.precio).filter(Boolean))]; return l.length > 1 ? el('span', {}, el('small', {}, 'desde '), soles(Math.min(...l))) : l[0] || p.precio ? el('span', {}, soles(l[0] || p.precio)) : null; };
  $('#catalogo').replaceChildren(...N.productos.map((p) => el('div', { className: 'producto' + (p.id === N.enPantalla ? ' en' : '') + (p.hay ? '' : ' agotado') },
    el('button', { className: 'foto', 'aria-label': `Editar ${p.nombre}`, style: p.foto ? `background-image:url("/archivos/${encodeURIComponent(p.foto)}")` : '', dentro: p.foto ? '' : FOTO, onclick: () => abreFicha(p) }),
    el('div', { className: 'que' }, el('b', {}, p.nombre), precioDe(p), el('small', {}, p.hay ? quedan(p) : 'Agotado')),
    el('div', { className: 'hace' }, el('button', { className: p.id === N.enPantalla ? 'lleno' : '', onclick: () => pide('muestra', { id: p.id === N.enPantalla ? 0 : p.id }) }, p.id === N.enPantalla ? 'Quitar' : 'Mostrar'), el('button', { onclick: () => abreFicha(p) }, 'Editar')))),
    el('button', { className: 'nuevo', onclick: () => abreFicha(null), dentro: MAS + '<span>Agregar productos</span>' }));
}
function abreFicha(p) {
  const f = $('#ficha');
  if (ficha === (p?.id ?? 0) && f.children.length) { ficha = null; f.replaceChildren(); return; }
  ficha = p?.id ?? 0;
  if (!p) {
    const t = el('textarea', { rows: 6, placeholder: 'Mini donas 1: chocolate, vainilla\nTorta: grande 80, chica 35\nBlusas 25: S, M, L' });
    f.replaceChildren(el('h3', {}, 'Agregar productos'), campo('Uno por línea, con su precio y sus sabores, tallas o colores', t), el('div', { className: 'junto' }, el('button', { className: 'lleno', onclick: async () => { const r = await pide('varios', { texto: t.value }); if (r) { nota(r.cuantos === 1 ? 'Producto agregado' : `${r.cuantos} productos agregados`); abreFicha(null); } } }, 'Agregar'), el('button', { onclick: () => abreFicha(null) }, 'Cerrar')));
    t.focus(); return;
  }
  const n = (c) => c ? String(c % 100 ? (c / 100).toFixed(2) : c / 100) : '', d = { id: p.id, fuera: p.fuera }, entra = (v, x = {}) => el('input', { value: v, ...x });
  const nombre = entra(p.nombre, { maxLength: 60 }), precio = entra(n(p.precio), { inputMode: 'decimal' }), opciones = entra(p.opciones.map((o) => o.nombre + (o.precio ? ' ' + n(o.precio) : '')).join(', '), { placeholder: 'S, M, L' }), combos = entra(p.combosTexto, { placeholder: '3 por 10, desde 12 a 8' });
  const cuantos = (s) => entra(s < 0 ? '' : s, { type: 'number', min: 0, placeholder: 'sin tope' }), stock = cuantos(p.stock), stocks = p.opciones.map((o) => [o, cuantos(o.stock)]);
  const ofPrecio = entra('', { inputMode: 'decimal', placeholder: 'S/' }), ofMin = entra(5, { type: 'number', min: 1, max: 60 }), enOferta = N.oferta?.id === p.id;
  const fotos = E.archivos.filter((x) => /\.(png|jpe?g|webp|gif)$/i.test(x.nombre)); d.foto = p.foto;
  const elegir = el('select', { onchange: (e) => { d.foto = e.target.value; } }, el('option', { value: '' }, 'Sin foto'), ...fotos.map((x) => el('option', { value: x.nombre, selected: x.nombre === p.foto }, x.nombre)));
  const guardaFicha = async () => {
    const m = { ...d, nombre: nombre.value, precio: precio.value, opciones: opciones.value, combos: combos.value };
    // Solo viaja el stock que se tocó: mientras tanto pudieron entrar pedidos.
    if (stock.value !== stock.defaultValue) m.stock = stock.value;
    m.stocks = Object.fromEntries(stocks.filter(([, i]) => i.value !== i.defaultValue).map(([o, i]) => [o.nombre, i.value]));
    if (await pide('producto', m)) { nota('Guardado'); ficha = null; f.replaceChildren(); }
  };
  for (const i of [stock, ...stocks.map((x) => x[1])]) i.defaultValue = i.value;
  f.replaceChildren(el('div', { className: 'cabeza junta' }, el('h3', {}, p.nombre), sino('Agotado', p.fuera, (v) => { d.fuera = v; }), el('button', { className: 'quita', onclick: async () => { if (await pide('quita', { id: p.id })) { ficha = null; f.replaceChildren(); nota(`${p.nombre} ya no está en el catálogo`); } } }, 'Quitar del catálogo')),
    el('div', { className: 'campos' }, campo('Nombre', nombre), campo('Precio en soles', precio), campo('Sabores, tallas o colores', opciones), campo('Combos', combos),
      el('div', { className: 'campo' }, el('span', {}, 'Foto'), el('div', { className: 'junto' }, elegir, el('button', { onclick: () => sube('video', (x) => { d.foto = x; elegir.append(el('option', { value: x, selected: true }, x)); }) }, 'Subir'))),
      p.opciones.length ? el('div', { className: 'campo' }, el('span', {}, 'Cuántos quedan'), el('div', { className: 'stocks' }, ...stocks.map(([o, i]) => el('label', {}, o.nombre, i)))) : campo('Cuántos quedan', stock)),
    el('div', { className: 'campos' }, el('div', { className: 'campo' }, el('span', {}, 'Oferta relámpago: precio y minutos'), el('div', { className: 'junto' }, ofPrecio, ofMin, enOferta ? el('button', { onclick: () => pide('oferta', { corta: true }) }, 'Terminar') : el('button', { onclick: async () => { if (await pide('oferta', { id: p.id, precio: ofPrecio.value, minutos: ofMin.value })) nota('La oferta ya salió'); } }, 'Lanzar'))),
      el('div', { className: 'junto' }, el('button', { className: 'lleno', onclick: guardaFicha }, 'Guardar'), el('button', { onclick: () => { ficha = null; f.replaceChildren(); } }, 'Cerrar'))));
  f.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
}
const totalDe = (p) => p.cosas.reduce((s, c) => s + c.cuanto * c.precio, 0) - (p.rebaja || 0);
function pintaPedidos() {
  const pon = (p, que) => () => pide('pedido', { usuario: p.usuario, hora: p.hora, que });
  $('#pedidos').replaceChildren(...(N.pedidos.length ? N.pedidos.map((p) => el('div', { className: 'pedido' }, el('div', {}, `${p.nombre} (@${p.usuario})`, el('span', {}, totalDe(p) ? soles(totalDe(p)) : '')),
    el('ul', {}, ...p.cosas.map((c) => el('li', {}, `${c.cuanto} × ${c.que}`))), p.avisado && !p.pagado ? el('span', { className: 'estado' }, 'Dice que ya pagó. Revisa y confirma.') : null,
    el('div', { className: 'junto' }, el('button', { 'aria-pressed': p.pagado, onclick: pon(p, 'pagado') }, 'Pagado'), el('button', { 'aria-pressed': p.entregado, onclick: pon(p, 'entregado') }, 'Entregado'), p.pagado || p.entregado ? null : el('button', { className: 'quita', onclick: pon(p, 'cancela') }, 'Cancelar'))))
    : [el('p', { className: 'pie' }, 'Cuando alguien escriba «quiero 2 donas de chocolate», su pedido aparece aquí.')]));
}
function pintaDudas() {
  $('#dudas').replaceChildren(...(N.dudas.length ? N.dudas.map((d) => { const i = el('input', { placeholder: 'Tu respuesta' }), manda = (respuesta) => { i.blur(); pide('duda', { ...d, respuesta }); }; i.onkeydown = (e) => { if (e.key === 'Enter' && i.value.trim()) manda(i.value); };
    return el('div', { className: 'duda' }, el('span', {}, el('b', {}, d.nombre + ' '), d.texto), el('div', { className: 'junto' }, i, el('button', { onclick: () => i.value.trim() ? manda(i.value) : i.focus() }, 'Decir'), el('button', { 'aria-label': 'Descartar', title: 'Descartar', onclick: () => manda('') }, '✕'))); })
    : [el('p', { className: 'pie' }, 'Aquí queda lo que el programa no supo contestar.')]));
}
function pintaHistorial() {
  $('#historial').replaceChildren(...(N.batallas.length ? N.batallas.map((b) => el('div', { className: 'batalla' }, el('b', { className: b.gano > 0 ? 'gano' : b.gano < 0 ? 'perdio' : '' }, b.gano > 0 ? 'Ganaste' : b.gano < 0 ? 'Perdiste' : 'Empate'), el('span', {}, b.rival || 'Rival'), el('span', {}, `${b.nuestros.toLocaleString('es-PE')} a ${b.suyos.toLocaleString('es-PE')}`)))
    : [el('p', { className: 'pie' }, 'Tu primera batalla con Estrimea PC aparecerá aquí.')]));
}
$('#comercial').onclick = async () => { await ya(); pide('comercial', {}); };
$('#prueba-batalla').onclick = async () => { await ya(); pide('batalla', {}); };
$('#gira').onclick = async () => { await ya(); pide('ruleta', {}); };
$('#copia-cierre').onclick = async () => { const r = await pide('cierre'); if (r) try { await navigator.clipboard.writeText(r.texto); nota('Copiado. Pégalo en WhatsApp.'); } catch { nota('El navegador no dejó copiar'); } };
