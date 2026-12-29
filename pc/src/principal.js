import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { isSea } from 'node:sea';
import { Datos } from './datos.js';
import { Cerebro } from './cerebro.js';
import { Live, Puntos, limpiaUsuario, bajaRegalos } from './live.js';
import { Servidor, buscaNombre, json, SUBIBLES } from './servidor.js';
import { Voz, trabajaVoz, NOMBRES } from './voz.js';
import { leeOpciones, leeCombos, leeVarios, centimos, monto, RUBROS, hay } from './tienda.js';

export const VERSION = '0.2';
const PUERTOS = [21500, 21501, 21502, 21503];
const M = process.env;
const BASE = M.ESTRIMEA_BASE || path.join(path.dirname(process.execPath), 'programa');
const CARPETA = M.ESTRIMEA_DATOS || path.join(M.APPDATA || path.join(os.homedir(), '.config'), 'Estrimea PC');
if (M.ESTRIMEA_PRUEBA) Object.assign(Puntos, JSON.parse(M.ESTRIMEA_PRUEBA));

const abreEnNavegador = (u) => { if (M.ESTRIMEA_CALLADA) return; try { (process.platform === 'win32' ? spawn('rundll32', ['url.dll,FileProtocolHandler', u], { detached: true, stdio: 'ignore' }) : spawn('xdg-open', [u], { detached: true, stdio: 'ignore' })).on('error', () => {}).unref(); } catch { /* la dirección ya está escrita en la ventana */ } };
const yaEsta = (p) => new Promise((r) => { const q = http.get({ host: '127.0.0.1', port: p, path: '/api/hola', timeout: 1500 }, (x) => { let t = ''; x.on('data', (d) => t += d); x.on('end', () => { try { r(JSON.parse(t).estrimea === true); } catch { r(false); } }); }); q.on('error', () => r(false)); q.on('timeout', () => { q.destroy(); r(false); }); });

export async function empieza() {
  const puertos = M.ESTRIMEA_PUERTO ? [Number(M.ESTRIMEA_PUERTO)] : PUERTOS;
  // Si ya está abierto, solo se muestra el panel: dos a la vez se pelearían por el mismo live.
  for (const p of puertos) if (await yaEsta(p)) { console.log('Estrimea PC ya estaba abierto.'); abreEnNavegador(`http://127.0.0.1:${p}/`); return null; }

  const datos = new Datos(CARPETA), voz = new Voz();
  let live = null, fase = { fase: 'apagado', texto: '' }, regalos = datos.lee('regalos.json') ?? [], bajando = false, intento = 0, falla = '';
  const efectos = fs.readFileSync(path.join(BASE, 'efectos', 'lista.txt'), 'utf8').split('\n').map((l) => l.trim().split('\t')).filter((p) => p.length >= 2).map(([id, nombre]) => ({ id, nombre }));

  const archivos = () => fs.readdirSync(datos.archivos).filter((n) => !n.endsWith('.subiendo')).sort((a, b) => a.localeCompare(b)).map((n) => ({ nombre: n, video: SUBIBLES.video.includes(n.split('.').pop().toLowerCase()) }));
  const estado = () => ({ t: 'estado', version: VERSION, ...fase, ajustes: { ...datos.v, llave: datos.v.llave ? '●●●●' : '' }, enlaces: servidor.enlaces(), pantallas: servidor.pantallas(), sonando: servidor.conSonido(), voz: { estado: voz.estado, motivo: voz.motivo }, archivos: archivos(), efectos, falla, voces: NOMBRES });
  const avisa = () => { servidor.alPanel(estado()); servidor.emite({ t: 'sonando', n: servidor.conSonido(), envivo: cerebro.envivo }); };
  /** El catálogo, los pedidos y las batallas: lo que cambia durante el live y solo ve quien transmite. */
  const negocio = () => { const { v, oferta } = cerebro.tienda; return { t: 'negocio', negocio: v.negocio, vende: v.vende, rubro: v.rubro, enPantalla: v.enPantalla, oferta: oferta.hasta > 0 ? { id: oferta.id, precio: oferta.precio, queda: Math.max(0, oferta.hasta - Date.now()) } : null,
    productos: v.productos.map((p) => ({ ...p, hay: hay(p), combosTexto: p.combos.map((c) => c.cadaUno ? `desde ${c.cuantos} a ${monto(c.precio)}` : `${c.cuantos} por ${monto(c.precio)}`).join(', ') })), pedidos: v.pedidos.slice(-120).reverse(), dudas: v.dudas.slice(-12).reverse(), batallas: cerebro.batallas.slice(0, 30) }; };
  let pendiente = null;
  const avisaNegocio = () => { if (!pendiente) pendiente = setTimeout(() => { pendiente = null; servidor.alPanel(negocio()); }, 60); };

  async function actualizaRegalos(sala) {
    if (bajando || (regalos.length > 50 && Date.now() - (datos.lee('regalos-fecha.json')?.al ?? 0) < 86_400_000)) return;
    // Si TikTok no la entrega, se vuelve a pedir recién al minuto.
    if (Date.now() - intento < 60_000) return;
    bajando = true; intento = Date.now();
    const l = await bajaRegalos(sala);
    bajando = false;
    if (l.length) { regalos = l; datos.guarda('regalos.json', l); datos.guarda('regalos-fecha.json', { al: Date.now() }); servidor.emite({ t: 'regalos' }); }
  }
  function desconecta() { live?.termina(); live = null; cerebro.envivo = false; fase = { fase: 'apagado', texto: '' }; }

  const servidor = new Servidor({
    web: path.join(BASE, 'web'), efectos: path.join(BASE, 'efectos'), letras: path.join(BASE, 'letras'), archivos: datos.archivos,
    async voz(id) { const d = cerebro.toma(id); return d ? await (d.wav ??= voz.di(d.texto, d.voz)) : null; },
    alEntrar(c) { if (c.panel) { c.e.envia(JSON.stringify(estado())); c.e.envia(JSON.stringify(negocio())); } c.e.envia(JSON.stringify(cerebro.estadoProducto())); c.e.envia(JSON.stringify(cerebro.estadoBatalla())); c.e.envia(JSON.stringify({ t: 'cuentas', meta: cerebro.meta(), ranking: cerebro.ranking(), chat: { activo: datos.v.chat.activo }, publico: cerebro.s.publico })); },
    alAviso(c, m) { if (c.capa && m.t === 'falla' && typeof m.nombre === 'string') { falla = m.nombre.slice(0, 200); avisa(); } },
    alContar: () => avisa(),
    api: {
      'GET /api/hola': () => ({ estrimea: true, version: VERSION }),
      'GET /api/regalos': () => { actualizaRegalos(cerebro.s.sala); return { regalos, bajando }; },
      'POST /api/ajustes': async (p) => { const n = await json(p); if (n.llave === '●●●●') delete n.llave; datos.cambia(n); if (n.meta) cerebro.s.objetivo = 0; falla = ''; avisa(); cerebro.muestra(); if (n.venta) cerebro.producto(); if (n.batalla) cerebro.batalla(); },
      'POST /api/conecta': async (p) => {
        const u = limpiaUsuario((await json(p)).usuario ?? '');
        if (!u) throw new Error('Escribe tu usuario de TikTok.');
        desconecta(); datos.cambia({ usuario: u });
        cerebro.usa({ usuario: u });
        live = new Live(u, datos.v.llave, {
          cuenta(c) { cerebro.usa(c); },
          fase(f, t) { fase = { fase: f, texto: t }; cerebro.envivo = f === 'envivo'; console.log(' ', t); avisa(); },
          sala(id) { cerebro.sala(id); actualizaRegalos(id); },
          evento(e) { cerebro.evento(e); },
        });
        live.empieza();
      },
      'POST /api/desconecta': () => { desconecta(); avisa(); },
      'POST /api/reinicia': () => cerebro.reinicia(),
      'POST /api/prueba': async (p) => {
        const { id } = await json(p), a = datos.v.alertas.find((x) => x.id === id);
        if (!a) throw new Error('Esa alerta ya no existe.');
        const cual = a.tipo === 'regalo' ? { id: a.regaloId, nombre: a.regaloNombre, monedas: a.monedas, imagen: a.regaloImagen }
          : regalos.find((r) => r.monedas === a.desde && r.imagen) ?? regalos.find((r) => r.monedas >= a.desde && r.imagen) ?? { id: '0', nombre: 'Rosa', monedas: a.desde, imagen: '' };
        const e = a.tipo === 'nivel' || a.tipo === 'regalo' ? { tipo: 'regalo', regalo: cual.nombre, regaloId: cual.id, cantidad: 1, monedas: cual.monedas, imagen: cual.imagen } : { tipo: a.tipo };
        cerebro.evento({ ...e, usuario: datos.v.usuario || 'estrimea', nombre: 'Prueba', foto: '', alerta: a }, true);
      },
      'POST /api/archivo': async (p, q) => { const n = await servidor.recibe(p, q.get('nombre') ?? '', datos.archivos); falla = ''; avisa(); return { nombre: n }; },
      'POST /api/borra': async (p) => { const { nombre } = await json(p); if (!archivos().some((a) => a.nombre === nombre)) throw new Error('Ese archivo ya no existe.'); fs.rmSync(path.join(datos.archivos, nombre)); for (const p of cerebro.tienda.v.productos) if (p.foto === nombre) p.foto = ''; cerebro.tienda.guarda(); datos.cambia({ alertas: datos.v.alertas.map((a) => ({ ...a, medio: a.medio === nombre ? '' : a.medio, sonido: a.sonido === 'archivo:' + nombre ? '' : a.sonido })) }); avisa(); },
      'POST /api/ruleta': () => ({ sale: cerebro.gira() }),
      'POST /api/batalla': () => pruebaBatalla(),
      'POST /api/negocio': async (p) => { const n = await json(p), v = cerebro.tienda.v; for (const k of ['negocio', 'vende']) if (typeof n[k] === 'string') v[k] = corta(n[k], 80); if (Object.hasOwn(RUBROS, n.rubro)) v.rubro = n.rubro; cerebro.tienda.guarda(); },
      'POST /api/producto': async (p) => ({ id: ponProducto(await json(p)) }),
      'POST /api/varios': async (p) => { const l = leeVarios(String((await json(p)).texto ?? '').slice(0, 20000)); if (!l.length) throw new Error('Escribe un producto por línea, por ejemplo: Blusas 25'); for (const x of l) nuevoProducto(x); cerebro.tienda.guarda(); return { cuantos: l.length }; },
      'POST /api/quita': async (p) => { const { id } = await json(p), v = cerebro.tienda.v; v.productos = v.productos.filter((x) => x.id !== id); if (v.enPantalla === id) v.enPantalla = 0; cerebro.tienda.guarda(); },
      'POST /api/muestra': async (p) => { const { id } = await json(p), x = cerebro.tienda.producto(id); if (!x) { cerebro.tienda.esconde(); return; } cerebro.di(cerebro.tienda.muestra(x), { sonido: 'brillo' }); },
      'POST /api/oferta': async (p) => {
        const n = await json(p), t = cerebro.tienda, x = t.producto(n.id), precio = centimos(String(n.precio ?? '')), min = Math.min(60, Math.max(1, Math.round(Number(n.minutos)) || 5));
        if (n.corta) t.cortaOferta(); else { if (!x || !hay(x)) throw new Error('Ese producto está agotado.'); if (!precio) throw new Error('Escribe el precio de la oferta.'); const d = t.ofrece(x, precio, min, Date.now()); t.v.enPantalla = x.id; cerebro.di(d, { sonido: 'bocina' }); }
        cerebro.producto(); avisaNegocio();
      },
      'POST /api/comercial': () => { if (!cerebro.comercial()) throw new Error('Agrega al menos un producto.'); },
      'POST /api/pedido': async (p) => {
        const { usuario, hora, que } = await json(p), t = cerebro.tienda, x = t.v.pedidos.find((y) => y.usuario === usuario && y.hora === hora);
        if (!x) throw new Error('Ese pedido ya no está.');
        if (que === 'cancela') t.cambia(x, null); else if (que === 'entregado') t.cambia(x, { entregado: !x.entregado });
        else if (que === 'pagado') { const paga = !x.pagado; t.cambia(x, { pagado: paga, avisado: false }); if (paga && cerebro.envivo) cerebro.di(`¡Pago confirmado! Gracias por tu compra, ${x.nombre}.`); }
      },
      'GET /api/cierre': () => ({ texto: cerebro.tienda.cierre() }),
      'POST /api/borra-pedidos': () => cerebro.tienda.borraPedidos(),
      'POST /api/duda': async (p) => { const d = await json(p), t = cerebro.tienda; t.v.dudas = t.v.dudas.filter((x) => !(x.usuario === d.usuario && x.hora === d.hora)); t.guarda(); if (typeof d.respuesta === 'string' && d.respuesta.trim()) cerebro.di(`${d.nombre}, sobre tu pregunta: ${corta(d.respuesta, 200)}`); },
      'POST /api/cierra': () => { setTimeout(() => cierra(), 200); },
    },
  });
  const cerebro = new Cerebro(datos, (m) => servidor.emite(m), () => avisaNegocio());

  const corta = (t, n) => String(t ?? '').replace(/[\u0000-\u001f|~]/g, ' ').trim().slice(0, n), cuantos = (v) => v === '' || v === null || v === undefined || !Number.isFinite(Number(v)) ? -1 : Math.min(9999, Math.max(-1, Math.round(Number(v))));
  function nuevoProducto(x) { const l = cerebro.tienda.v.productos; if (l.length >= 200) throw new Error('El catálogo llega hasta 200 productos.'); const p = { ...x, id: Math.max(0, ...l.map((y) => y.id)) + 1 }; l.push(p); return p; }
  /** Guarda un producto. Los campos de stock que no llegan se quedan como están: mientras se edita pueden entrar pedidos. */
  function ponProducto(n) {
    const nombre = corta(n.nombre, 60); if (!/\p{L}/u.test(nombre)) throw new Error('Escribe el nombre del producto.');
    let p = cerebro.tienda.producto(n.id);
    if (!p) p = nuevoProducto({ nombre, precio: 0, opciones: [], fuera: false, stock: -1, combos: [], foto: '' });
    p.nombre = nombre; p.precio = centimos(String(n.precio ?? '')); p.fuera = !!n.fuera; p.combos = leeCombos(String(n.combos ?? ''));
    if (n.foto !== undefined) p.foto = !n.foto || archivos().some((a) => a.nombre === n.foto) ? String(n.foto) : p.foto;
    if (n.stock !== undefined) p.stock = cuantos(n.stock);
    if (typeof n.opciones === 'string') p.opciones = leeOpciones(n.opciones, p.opciones);
    for (const [k, v] of Object.entries(n.stocks ?? {})) { const o = p.opciones.find((x) => x.nombre === k); if (o) o.stock = cuantos(v); }
    cerebro.tienda.guarda();
    return p.id;
  }
  /** Una batalla de mentira de quince segundos, para ver cómo queda en pantalla sin estar en una. */
  let ensayo = null;
  function pruebaBatalla() {
    if (ensayo || cerebro.narrador.activa) return;
    let s = 0, n = 0, r = 0;
    const da = (activa) => servidor.emite({ ...cerebro.estadoBatalla(), activa, rival: 'Rival de prueba', nuestros: n, suyos: r, queda: (15 - s) * 1000, figura: n ? 'Prueba' : '' });
    cerebro.di('¡Empieza la batalla contra Rival de prueba! ¡Todos a dar taps!', { sonido: 'fanfarria', extra: { que: 'empieza' } }); da(true);
    ensayo = setInterval(() => {
      s++; n += Math.round(Math.random() * 90); r += Math.round(Math.random() * 80); if (s === 6) r += 300; if (s === 11) n += 700;
      if (s < 15) { da(true); return; }
      clearInterval(ensayo); ensayo = null; da(false);
      cerebro.di('¡Ganamos la batalla! La figura fue Prueba.', { sonido: 'victoria', extra: { que: 'termina', gano: 1, marcador: [n, r] } });
    }, 1000);
  }

  let cerrando = false;
  const cierra = () => { if (cerrando) return; cerrando = true; live?.termina(); voz.cierra(); cerebro.cierra(); servidor.cierra(); process.exit(0); };
  process.on('SIGINT', cierra); process.on('SIGTERM', cierra); process.on('SIGHUP', cierra);

  await servidor.abre(puertos);
  if (M.ESTRIMEA_CORTO !== '0') await servidor.abreCorto(M.ESTRIMEA_CORTO ? Number(M.ESTRIMEA_CORTO) : 80);
  console.log(`\n  Estrimea PC ${VERSION}\n\n  Panel: ${servidor.direccion}\n  Deja esta ventana abierta mientras transmites. Al cerrarla, las alertas se apagan.\n`);
  abreEnNavegador(servidor.direccion + '/');

  cerebro.late();
  const busca = async () => { const antes = servidor.nombre; servidor.nombre = await buscaNombre(); if (servidor.nombre !== antes) avisa(); setTimeout(busca, servidor.nombre ? 600_000 : 15_000).unref(); };
  busca();
  voz.arranca(isSea() ? [process.execPath] : [process.execPath, process.argv[1]], BASE, avisa);
  return { servidor, cerebro, datos, cierra };
}

process.on('uncaughtException', (e) => console.error('Error inesperado:', e));
process.on('unhandledRejection', (e) => console.error('Error inesperado:', e));
if (M.ESTRIMEA_VOZ) trabajaVoz(M.ESTRIMEA_VOZ);
else empieza().then((x) => { if (!x) process.exit(0); }).catch((e) => { console.error('\n  No se pudo abrir Estrimea PC:', e.message, '\n'); setTimeout(() => process.exit(1), 15000); });
