import http from 'node:http';
import { gzipSync } from 'node:zlib';
import { Escribe, Proto } from '../src/proto.js';
import { atiende } from '../src/enchufe.js';

/** Un TikTok y un servicio de firma de mentira, para probar todo el camino sin internet. */
export async function abreTikTok() {
  const t = { vivo: true, conexiones: 0, codigoFirma: 200, llegaron: [], enchufe: null, alAbrir: () => {}, id: 1n };
  const s = http.createServer((a, b) => {
    const u = new URL(a.url, 'http://x');
    if (u.pathname === '/api-live/user/room/') {
      if (u.searchParams.get('uniqueId') === 'nadie') return b.end('{"statusCode":19881007,"message":"user_not_found"}');
      return b.end(JSON.stringify({ statusCode: 0, data: { user: { id: '11', nickname: 'Carlos Ponce', roomId: t.vivo ? '7500000000000000123' : '' , uniqueId: 'x' }, liveRoom: { status: t.vivo ? 2 : 4, startTime: 1 } } }));
    }
    if (u.pathname.startsWith('/webcast/rooms/')) {
      t.conexiones++;
      if (t.codigoFirma !== 200) { b.writeHead(t.codigoFirma); return b.end(); }
      b.setHeader('x-set-tt-cookie', 'ttwid=1%7Cabc; Path=/'); b.setHeader('x-room-id', '7500000000000000123');
      return b.end(new Escribe().texto(2, 'cursor1').texto(5, 'extra1').bytes(7, new Escribe().texto(1, 'wrss').texto(2, 'a/b+c').listo()).texto(10, `ws://127.0.0.1:${s.address().port}/im`).listo());
    }
    if (u.pathname === '/webcast/gift/list/') return b.end('{"data":{"gifts":[{"id":5655,"name":"Rosa","diamond_count":1,"icon":{"url_list":["https://x.test/rosa.webp"]}},{"id":7934567890123456789,"name":"León","diamond_count":29999,"icon":{"url_list":["https://x.test/leon.webp"]}}]}}');
    b.writeHead(404).end();
  });
  s.on('upgrade', (a, b, c) => {
    t.pedido = a; t.enchufe = atiende(a, b, c);
    t.enchufe.alLlegar = (d) => { const p = new Proto(d); while (p.sigue()) if (p.campo === 7) t.llegaron.push(p.texto()); else p.salta(); };
    t.alAbrir();
  });
  await new Promise((r) => s.listen(0, '127.0.0.1', r));
  t.puntos = Object.fromEntries(['tiktok', 'firma', 'chat'].map((k) => [k, `http://127.0.0.1:${s.address().port}`]));
  const persona = (u, n, f) => { const p = new Escribe().numero(1, 99n).texto(3, n); if (f) p.bytes(9, new Escribe().texto(1, f).listo()); return p.texto(38, u).listo(); };
  t.manda = (l, { comprime = true } = {}) => {
    const p = new Escribe();
    for (const [m, c, id] of l) p.bytes(1, new Escribe().texto(1, m).bytes(2, c).numero(3, id ?? t.id++).listo());
    const cuerpo = p.texto(5, 'extra2').numero(9, 1).listo();
    t.enchufe.envia(new Escribe().numero(2, 77).texto(6, 'pb').texto(7, 'msg').bytes(8, comprime ? gzipSync(cuerpo) : cuerpo).listo());
  };
  t.chat = (u, n, x, id) => ['WebcastChatMessage', new Escribe().bytes(2, persona(u, n)).texto(3, x).listo(), id];
  t.regalo = (u, n, r, monedas, veces = 1, { racha = false, termina = true, id = 5655n, foto } = {}) => ['WebcastGiftMessage', new Escribe().numero(2, id).numero(5, veces).bytes(7, persona(u, n, foto)).numero(9, termina ? 1 : 0).bytes(15, new Escribe().numero(5, id).numero(11, racha ? 1 : 0).numero(12, monedas).texto(16, r).listo()).listo()];
  t.sigue = (u, n) => ['WebcastSocialMessage', new Escribe().bytes(1, new Escribe().bytes(8, new Escribe().texto(1, 'pm_main_follow_message_viewer_2').listo()).listo()).bytes(2, persona(u, n)).listo()];
  t.taps = (u, n, total) => ['WebcastLikeMessage', new Escribe().numero(2, n).numero(3, total).bytes(5, persona(u, u)).listo()];
  const sub = (f) => { const p = new Escribe(); f(p); return p.listo(); };
  const quien = (i, n, u) => sub((e) => e.numero(1, i).bytes(2, sub((f) => f.bytes(1, sub((g) => g.numero(1, i).texto(2, n).texto(4, u))))));
  const lado = (i, n, apoyos = []) => sub((e) => e.numero(1, i).bytes(2, sub((l) => { for (const [a, nombre, x] of apoyos) l.bytes(1, sub((z) => z.numero(1, a).numero(2, x).texto(3, nombre))); l.numero(2, n).texto(3, String(i)); })));
  const reloj = (ini, dura, estado) => sub((m) => m.numero(2, ini).numero(3, dura).numero(5, estado));
  t.empiezaBatalla = (id, dura = 300) => ['WebcastLinkMicBattle', sub((q) => q.numero(2, id).bytes(3, reloj(Date.now(), dura, 1)).numero(4, 4).bytes(10, quien(11, 'Carlos Ponce', 'carlos.live')).bytes(10, quien(21, 'La Rival', 'la.rival')))];
  t.marcador = (id, n, r, apoyos) => ['WebcastLinkMicArmies', sub((q) => q.numero(2, id).bytes(3, lado(11, n, apoyos)).bytes(3, lado(21, r)))];
  t.acabaBatalla = (id, n, r) => ['WebcastLinkMicBattle', sub((q) => q.numero(2, id).bytes(3, reloj(Date.now() - 1000, 1, 2)).numero(4, 5).bytes(9, lado(11, n)).bytes(9, lado(21, r)))];
  t.termina = () => ['WebcastControlMessage', new Escribe().numero(2, 3).listo()];
  t.cierra = () => { t.enchufe?.cierra(); s.close(); s.closeAllConnections(); };
  return t;
}
