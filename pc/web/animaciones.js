/* Animaciones propias de Estrimea, dibujadas en el momento y con fondo transparente. */
const Animaciones = (() => {
  const TAU = Math.PI * 2, az = (a, b) => a + Math.random() * (b - a), uno = (l) => l[Math.random() * l.length | 0];
  const FIESTA = ['#3DE0B0', '#FFC35C', '#FF4D7E', '#5AA9FF', '#B07CFF', '#F3F4F8'];
  const forma = {
    corazon(c, r) { c.beginPath(); c.moveTo(0, r * .9); c.bezierCurveTo(-r * 1.5, -r * .1, -r * .8, -r * 1.1, 0, -r * .35); c.bezierCurveTo(r * .8, -r * 1.1, r * 1.5, -r * .1, 0, r * .9); c.fill(); },
    petalo(c, r) { c.beginPath(); c.moveTo(0, -r); c.bezierCurveTo(r * 1.1, -r * .7, r * .8, r * .7, 0, r); c.bezierCurveTo(-r * .8, r * .7, -r * 1.1, -r * .7, 0, -r); c.fill(); },
    papel(c, r) { c.fillRect(-r * .6, -r, r * 1.2, r * 2); },
    estrella(c, r) { c.beginPath(); for (let i = 0; i < 10; i++) { const a = i * TAU / 10 - Math.PI / 2, k = i % 2 ? r * .45 : r; c.lineTo(Math.cos(a) * k, Math.sin(a) * k); } c.closePath(); c.fill(); },
    moneda(c, r, p) { const k = Math.abs(Math.cos(p.g)); c.beginPath(); c.ellipse(0, 0, Math.max(r * k, r * .12), r, 0, 0, TAU); c.fill(); c.fillStyle = '#FFE7A8'; c.beginPath(); c.ellipse(0, 0, Math.max(r * .62 * k, .5), r * .62, 0, 0, TAU); c.fill(); },
    punto(c, r) { c.beginPath(); c.arc(0, 0, r, 0, TAU); c.fill(); },
  };
  let lienzo, c, W = 1080, H = 1920, E = 1, lista = [], emisores = [], corona = null, cuadro = 0, antes = 0;

  function mide() { const k = Math.min(1, 1080 / Math.min(innerWidth, innerHeight)); W = lienzo.width = Math.max(1, Math.round(innerWidth * k)); H = lienzo.height = Math.max(1, Math.round(innerHeight * k)); E = Math.min(W, H) / 1080; }
  const nace = (o) => { if (lista.length < 500) lista.push({ x: 0, y: 0, vx: 0, vy: 0, g: az(0, TAU), vg: 0, r: 20 * E, vida: 3, edad: 0, peso: 0, vaiven: 0, color: '#fff', f: 'punto', ...o }); };
  const cada = (seg, dura, f) => emisores.push({ seg, dura, f, t: 0, resta: 0 });
  const explota = (x, y, n, fuerza, colores, f = 'punto', r = 9) => { for (let i = 0; i < n; i++) { const a = az(0, TAU), v = fuerza * E * az(.35, 1); nace({ x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, vg: az(-6, 6), r: r * E * az(.6, 1.3), color: uno(colores), f, vida: az(.9, 1.9), peso: 420 * E, freno: 1.5 }); } };

  /** Una mancha de luz por color, dibujada una sola vez. */
  const brasas = [];
  function brasa(i) {
    if (brasas[i]) return brasas[i];
    const l = brasas[i] = document.createElement('canvas'), g = (l.width = l.height = 128, l.getContext('2d')), d = g.createRadialGradient(64, 64, 2, 64, 64, 64);
    const [a, b] = [['255,238,170', '255,176,46'], ['255,176,46', '255,98,16'], ['255,98,16', '178,20,20']][i];
    d.addColorStop(0, `rgba(${a},1)`); d.addColorStop(.45, `rgba(${b},.6)`); d.addColorStop(1, `rgba(${b},0)`);
    g.fillStyle = d; g.fillRect(0, 0, 128, 128);
    return l;
  }

  const obra = {
    corazones: (s) => cada(.07, s - 1.5, () => nace({ f: 'corazon', x: az(0, W), y: H + 40 * E, vy: -az(480, 900) * E, vaiven: az(40, 110) * E, r: az(22, 58) * E, color: uno(['#FF4D7E', '#FF7AC6', '#FF2E63', '#FFB0D0']), vida: 3.2, g: az(-.3, .3) })),
    petalos: (s) => cada(.06, s - 1.5, () => nace({ f: 'petalo', x: az(-.1 * W, W), y: -40 * E, vy: az(320, 620) * E, vx: az(20, 160) * E, vaiven: az(60, 150) * E, vg: az(-2.5, 2.5), r: az(20, 42) * E, color: uno(['#E8174B', '#FF4D7E', '#C70039', '#FF8FAB']), vida: 5 })),
    confeti(s) { const t = () => { for (const l of [0, 1]) for (let i = 0; i < 45; i++) nace({ f: 'papel', x: l * W, y: H * .62, vx: (l ? -1 : 1) * az(200, 1250) * E, vy: -az(700, 1900) * E, vg: az(-9, 9), r: az(9, 19) * E, color: uno(FIESTA), vida: 4, peso: 1500 * E, freno: .7 }); }; t(); cada(1.5, s - 2.5, t); },
    estrellas(s) { explota(W / 2, H * .38, 60, 1200, ['#FFC35C', '#FFE7A8', '#F3F4F8'], 'estrella', 30); cada(.035, s - 1.2, () => nace({ f: 'estrella', x: az(0, W), y: az(.08, .7) * H, vg: az(-2, 2), r: az(12, 40) * E, color: uno(['#FFC35C', '#FFE7A8', '#5AA9FF', '#F3F4F8']), vida: az(.7, 1.3), brilla: 1 })); },
    fuego(s) { cada(.007, s - .9, () => { const x = az(-.03, 1.03) * W, orilla = Math.abs(x / W - .5) * 2; nace({ x, y: H + 60 * E, vy: -az(420, 820 + 620 * orilla) * E, vaiven: 55 * E, r: az(80, 190) * E, vida: az(.7, 1.3), fuego: 1 }); }); cada(.05, s - .9, () => nace({ x: az(0, W), y: H * az(.75, 1), vy: -az(500, 1100) * E, vaiven: az(60, 160) * E, r: az(4, 9) * E, color: uno(['#FFD36A', '#FF9A3D']), vida: az(.9, 1.7) })); },
    fuegos: (s) => cada(.42, s - 1.8, () => { const x = az(.12, .88) * W, y = az(.1, .5) * H; nace({ x, y: H, vy: (y - H) / .55, r: 8 * E, color: '#FFE7A8', vida: .55, alFinal: () => explota(x, y, 46, az(700, 1050), [uno(FIESTA), uno(FIESTA), '#F3F4F8'], 'punto', 10) }); }),
    corona(s) { corona = { t: 0, s }; explota(W / 2, H * .2, 70, 1300, ['#FFC35C', '#FFE7A8', '#F3F4F8'], 'estrella', 24); cada(.035, s - 1.8, () => nace({ f: 'moneda', x: az(0, W), y: -50 * E, vy: az(700, 1200) * E, vg: az(4, 11), r: az(22, 44) * E, color: '#F0A92B', vida: 4, sinGiro: 1 })); cada(.9, s - 2, () => explota(az(.1, .9) * W, az(.1, .5) * H, 34, 800, FIESTA)); },
    ninguna() {},
  };
  function pintaCorona(dt) {
    corona.t += dt;
    const { t, s } = corona, a = Math.min(1, t * 3) * Math.min(1, Math.max(0, (s - t) * 2)), k = (t < .5 ? 1 + Math.sin(t * Math.PI * 2) * .25 : 1) * E;
    if (t > s) { corona = null; return; }
    c.save(); c.translate(W / 2, H * .235 + Math.sin(t * 2.4) * 10 * E); c.globalAlpha = a;
    c.save(); c.rotate(t * .5); for (let i = 0; i < 12; i++) { c.rotate(TAU / 12); c.fillStyle = 'rgba(255,195,92,.16)'; c.beginPath(); c.moveTo(0, 0); c.lineTo(-46 * k, -430 * k); c.lineTo(46 * k, -430 * k); c.fill(); } c.restore();
    c.scale(k, k); c.lineJoin = 'round'; c.lineWidth = 16; c.strokeStyle = '#0B0D17'; c.fillStyle = '#FFC35C';
    c.beginPath(); c.moveTo(-150, 70); c.lineTo(-180, -70); c.lineTo(-85, 0); c.lineTo(0, -125); c.lineTo(85, 0); c.lineTo(180, -70); c.lineTo(150, 70); c.closePath(); c.stroke(); c.fill();
    c.fillStyle = '#F0A92B'; c.fillRect(-150, 44, 300, 30);
    for (const [x, y, q] of [[-180, -82, '#FF4D7E'], [0, -140, '#3DE0B0'], [180, -82, '#FF4D7E']]) { c.beginPath(); c.arc(x, y, 21, 0, TAU); c.stroke(); c.fillStyle = q; c.fill(); }
    c.restore();
  }
  function pinta(ahora) {
    const dt = Math.min(.05, (ahora - antes) / 1000 || .016); antes = ahora;
    c.clearRect(0, 0, W, H);
    for (const e of emisores) { e.t += dt; e.resta -= dt; while (e.resta <= 0 && e.t < e.dura) { e.f(); e.resta += e.seg; } }
    emisores = emisores.filter((e) => e.t < e.dura);
    if (corona) pintaCorona(dt);
    const mueren = [];
    for (const p of lista) {
      p.edad += dt; if (p.edad >= p.vida) { mueren.push(p); continue; }
      const q = p.edad / p.vida;
      if (p.freno) { const f = Math.exp(-p.freno * dt); p.vx *= f; p.vy *= f; }
      p.vy += p.peso * dt; p.x += p.vx * dt + Math.cos(p.edad * 3 + p.r) * p.vaiven * dt; p.y += p.vy * dt; p.g += p.vg * dt;
      c.save(); c.translate(p.x, p.y);
      if (p.fuego) { const r = p.r * (1 - q * .72); c.globalAlpha = .8 * (1 - q) * Math.min(1, q * 9); c.drawImage(brasa(q < .22 ? 0 : q < .55 ? 1 : 2), -r, -r * 1.35, r * 2, r * 2.7); }
      else { c.globalAlpha = p.brilla ? Math.sin(q * Math.PI) : Math.min(1, (1 - q) * 3); if (!p.sinGiro) c.rotate(p.g); c.fillStyle = p.color; forma[p.f](c, p.brilla ? p.r * Math.sin(q * Math.PI) : p.r, p); }
      c.restore();
    }
    if (mueren.length) { lista = lista.filter((p) => p.edad < p.vida); for (const p of mueren) p.alFinal?.(); }
    if (lista.length || emisores.length || corona) cuadro = requestAnimationFrame(pinta); else { cuadro = 0; c.clearRect(0, 0, W, H); }
  }
  return {
    monta(l) { lienzo = l; c = l.getContext('2d'); mide(); addEventListener('resize', mide); },
    lanza(n, s) { (obra[n] ?? obra.ninguna)(Math.max(2, s)); if (!cuadro) { antes = performance.now(); cuadro = requestAnimationFrame(pinta); } },
  };
})();
