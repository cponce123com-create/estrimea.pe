#!/usr/bin/env python3
"""Crea los efectos de sonido de la app. Están hechos desde cero con código: no salen de ninguna grabación ajena.

Uso: python3 herramientas/efectos.py [CARPETA_PARA_WAV]      (necesita numpy, scipy y ffmpeg)
"""
import os, subprocess, sys
import numpy as np
from scipy.signal import butter, fftconvolve, sosfilt

HZ = 44100
AQUI = os.path.dirname(os.path.abspath(__file__))
SALE = os.path.join(AQUI, "..", "app", "src", "main", "assets", "efectos")
az = np.random.default_rng(7)

# ---------- Piezas ----------
def t(s): return np.arange(int(s * HZ)) / HZ
def nota(n): return 440 * 2 ** ((n - 69) / 12)
def filtro(x, tipo, f, orden=2): return sosfilt(butter(orden, f, tipo, fs=HZ, output="sos"), x)
def ruido(s): return az.standard_normal(int(s * HZ))
def forma(s, ataque=.005, cae=.0, queda=1., suelta=.05):
    e = np.full(int(s * HZ), queda, float); a, c, r = int(ataque * HZ), int(cae * HZ), int(suelta * HZ)
    if c: e[a:a + c] = np.linspace(1, queda, len(e[a:a + c]))
    if a: e[:a] = np.linspace(0, 1, a)[:len(e)]
    if r: e[-r:] *= np.linspace(1, 0, r)[-len(e):] ** 1.5
    return e
class Mezcla:
    def __init__(self, s): self.x = np.zeros(int(s * HZ))
    def pon(self, cuando, y, v=1.):
        i = int(cuando * HZ); y = y[:max(0, len(self.x) - i)]; self.x[i:i + len(y)] += y * v; return self
def eco(x, s=1.4, mezcla=.22, brillo=5000):
    n = t(s); h = filtro(az.standard_normal(len(n)) * np.exp(-n * 5 / s), "lowpass", brillo); h[:int(.012 * HZ)] = 0
    h /= np.sqrt((h ** 2).sum()); return x + mezcla * fftconvolve(x, h)[:len(x)]
def sierra(f, s, armonicos=24):
    n = t(s); f = np.broadcast_to(np.asarray(f, float), n.shape); fase = 2 * np.pi * np.cumsum(f) / HZ; m = f.max()
    return sum(np.sin(k * fase + k * .3) / k for k in range(1, armonicos + 1) if k * m < 16000)
def metal(n, s, fuerza=1., vibra=5.5):
    x = t(s); f = nota(n) * (1 + .004 * np.sin(2 * np.pi * vibra * x) * np.clip((x - .18) * 4, 0, 1)) * (1 - .025 * np.exp(-x * 45))
    e = forma(s, .022, .09, .8, min(.09, s / 3)); fase = 2 * np.pi * np.cumsum(f) / HZ
    y = sum(np.sin(k * fase) * np.exp(-.16 * (k - 1) * (1.9 - .9 * fuerza * e)) * (1 if k < 6 else .8) for k in range(1, 15) if k * nota(n) < 15000)
    return y * e * .35
def acorde(f, notas, s, **k): return sum(f(n, s, **k) for n in notas) / np.sqrt(len(notas))
def cuerdas(n, s, corte=2600, ataque=.12):
    y = sum(sierra(nota(n) * 2 ** (d / 1200), s, 18) for d in (-9, 2, 11)) / 3
    return filtro(y, "lowpass", corte) * forma(s, ataque, 0, 1, min(.15, s / 3)) * .5
def pulso(n, s=.13, corte=1900): return filtro(sierra(nota(n), s, 20) + .5 * sierra(nota(n - 12), s, 20), "lowpass", corte) * np.exp(-t(s) * 16) * forma(s, .004, 0, 1, .02) * .8
def bombo(s=.35, de=130, a=46, cae=9): x = t(s); return np.sin(2 * np.pi * np.cumsum(a + (de - a) * np.exp(-x * 34)) / HZ) * np.exp(-x * cae) * forma(s, .002, 0, 1, .03)
def timbal(n, s=1.): x = t(s); return (np.sin(2 * np.pi * np.cumsum(nota(n) * (1 + .06 * np.exp(-x * 30))) / HZ) + .45 * np.sin(2 * np.pi * nota(n) * 1.5 * x) + .25 * np.sin(2 * np.pi * nota(n) * 1.98 * x)) * np.exp(-x * 4.5) * forma(s, .003, 0, 1, .05) * .6 + np.pad(filtro(ruido(.05), "bandpass", [200, 2000]) * .25 * np.linspace(1, 0, int(.05 * HZ)), (0, len(x) - int(.05 * HZ)))
def platillo(s=2.2, cae=2.4): x = t(s); return filtro(ruido(s), "highpass", 4200) * np.exp(-x * cae) * .35 + filtro(ruido(s), "bandpass", [2200, 5200]) * np.exp(-x * cae * 1.8) * .22
def caja(s=.16): return (filtro(ruido(s), "bandpass", [900, 7500]) * np.exp(-t(s) * 26) * .5 + np.sin(2 * np.pi * 190 * t(s)) * np.exp(-t(s) * 34) * .4)
def palma(): 
    s = .12; x = filtro(ruido(s), "bandpass", [az.uniform(700, 1100), az.uniform(2300, 3900)]) * np.exp(-t(s) * az.uniform(38, 70)); return x * az.uniform(.3, 1)
def campana(f, s=1.6, cae=3., duro=1.):
    x = t(s); return sum(a * np.sin(2 * np.pi * f * r * x) * np.exp(-x * cae * c) for r, a, c in ((1, 1, 1), (2.0, .5 * duro, 1.5), (2.76, .42 * duro, 2.1), (5.4, .22 * duro, 3.6), (8.93, .1 * duro, 6))) * forma(s, .002, 0, 1, .1) * .5
def marimba(n, s=.6): x = t(s); f = nota(n); return (np.sin(2 * np.pi * f * x) * np.exp(-x * 7) + .35 * np.sin(2 * np.pi * f * 3.93 * x) * np.exp(-x * 22) + .1 * np.sin(2 * np.pi * f * 9.2 * x) * np.exp(-x * 45)) * forma(s, .002, 0, 1, .05) * .7
def gente(s, sube=.3, baja=1.):
    """Un público que celebra: muchas voces cortas mezcladas con aire."""
    y = np.zeros(int(s * HZ))
    for _ in range(int(34 * s)):
        d = az.uniform(.35, 1.); x = t(d); f = az.uniform(170, 520) * (1 + az.uniform(-.12, .3) * x / d + .02 * np.sin(2 * np.pi * 6 * x + az.uniform(0, 6)))
        v = sierra(f, d, 14); v = filtro(v, "bandpass", [az.uniform(500, 800), az.uniform(1500, 2800)]) * forma(d, .12, 0, 1, .2)
        i = int(az.uniform(0, max(.01, s - d)) * HZ); y[i:i + len(v)] += v[:len(y) - i] * az.uniform(.2, 1)
    y = y * .16 + filtro(ruido(s), "bandpass", [600, 3200]) * .07; return y * forma(s, sube, 0, 1, baja)
def aplauso(s): 
    m = Mezcla(s); [m.pon(az.uniform(0, s - .13), palma(), .28) for _ in range(int(s * 95))]; return m.x * forma(s, .25, 0, 1, s * .45)
def soplo(s, f0, f1, ancho=.5, pico=.6):
    n = int(s * HZ); y = np.zeros(n); r = ruido(s); b = 1024
    for i in range(0, n, b // 2):
        k = i / n; f = f0 * (f1 / f0) ** k; q = r[i:i + b]
        if len(q) < 64: break
        F = np.fft.rfft(q * np.hanning(len(q))); fr = np.fft.rfftfreq(len(q), 1 / HZ); F *= np.exp(-(np.log((fr + 1) / f) / ancho) ** 2); y[i:i + len(q)] += np.fft.irfft(F, len(q))
    k = np.arange(n) / n; return y * np.where(k < pico, k / pico, (1 - k) / (1 - pico)) ** 1.4 * 1.6

def parlantito(x):
    """El parlante de un celular casi no da graves: se agregan armónicos para que igual se escuchen."""
    x = x / np.abs(x).max(); return .8 * x + .75 * filtro(np.tanh(6 * filtro(x, "lowpass", 260)), "bandpass", [380, 2600]) + .5 * filtro(x, "highpass", 500)

# ---------- Efectos ----------
def fanfarria():
    m = Mezcla(4.2); c = .145
    for i in range(3): m.pon(i * c, acorde(metal, (60, 64, 67), .12), .75)
    m.pon(3 * c, acorde(metal, (64, 67, 72), .5), 1).pon(3 * c + .52, acorde(metal, (62, 67, 71), .15), .8).pon(3 * c + .69, acorde(metal, (65, 69, 74), .15), .8)
    m.pon(3 * c + .87, acorde(metal, (60, 67, 72, 76), 1.9, fuerza=1.15), 1.15).pon(3 * c + .87, metal(79, 1.9), .5)
    for k in (0, 3 * c, 3 * c + .87): m.pon(k, timbal(48 if k else 43), .8)
    for i in range(7): m.pon(3 * c + .87 + .26 + i * .075, timbal(43, .4), .22 + .05 * i)
    m.pon(3 * c + .87, platillo(), .8).pon(3 * c + .4, gente(3.1, .7, 1.1), .55); return eco(m.x)
def cumbia():
    m = Mezcla(5.9); b = 60 / 98
    for p in range(8):  # güira, bombo y contratiempo
        i = p * b
        for k, v in ((0, .8), (.5, .4), (.75, .55)): m.pon(i + k * b, filtro(ruido(.09 if k else .16), "highpass", 5200) * forma(.09 if k else .16, .012, 0, 1, .05), v * .3)
        m.pon(i, bombo(.28), .7); m.pon(i + .5 * b, caja(.09), .28)
        for k, n in ((.5, 340), (.75, 260)): x = t(.16); m.pon(i + k * b, np.sin(2 * np.pi * n * (1 + .1 * np.exp(-x * 40)) * x) * np.exp(-x * 22), .3)
    for p, (r, q) in enumerate(((45, 52), (45, 52), (50, 57), (52, 56))):
        for k, n in ((0, r), (1, r + 12 if p % 2 else q), (1.5, q)): x = t(.32); m.pon((p * 2 + k) * b, (np.sin(2 * np.pi * nota(n) * x) + .35 * np.sin(4 * np.pi * nota(n) * x)) * np.exp(-x * 5) * forma(.32, .005, 0, 1, .04), .55)
    def acordeon(n, s): return filtro(sierra(nota(n), s, 16) + sierra(nota(n) * 1.007, s, 16), "bandpass", [350, 4200]) * forma(s, .025, 0, 1, .05) * .3
    for k, n, d in ((0, 76, .5), (.5, 72, .25), (.75, 74, .25), (1, 76, .75), (2, 77, .5), (2.5, 76, .25), (2.75, 74, .25), (3, 72, .75), (4, 74, .5), (4.5, 77, .25), (4.75, 81, .25), (5, 79, .5), (5.5, 77, .5), (6, 76, .5), (6.5, 71, .25), (6.75, 74, .25), (7, 69, 1.4)): m.pon(k * b, acordeon(n, d * b + .02) + .5 * acordeon(n - 5 if n in (77, 74) else n - 4, d * b + .02), .85)
    m.pon(7 * b, platillo(1.2, 4), .4).pon(0, gente(1.6, .1, 1.), .35); return eco(m.x, .7, .12)
def pelea():
    m = Mezcla(3.6)
    for k in (0, .24, .48): m.pon(k, campana(1180, 2.4, 2.1, 1.5) + .4 * campana(1190, 2.4, 2.3), .9)
    m.pon(.35, gente(3.2, .5, 1.3), .9); return eco(m.x, 1.2, .18)
def suspenso():
    total = 34.; m = Mezcla(total + 1.6); fin = 33.; T = 0.; i = 0; base = [38, 38, 39, 38, 38, 41, 39, 38]
    while T < fin - .02:  # bajo insistente que se acelera y sube
        k = T / fin; sube = 0 if T < 9 else 1 if T < 17 else 3 if T < 25 else 5
        m.pon(T, pulso(base[i % 8] + sube, .16, 1300 + 2600 * k), .5 + .4 * k)
        if T > 17: m.pon(T, pulso(base[i % 8] + sube + 12, .12, 2600), .22 + .25 * k)
        if i % 4 == 0: m.pon(T, bombo(.3, 110, 42), .55 + .35 * k)
        T += .25 - .105 * k ** 1.3; i += 1
    for s in range(1, 33):  # el reloj, y un latido debajo
        m.pon(s, filtro(ruido(.03), "bandpass", [2300 if s % 2 else 1700, 5200]) * np.linspace(1, 0, int(.03 * HZ)) ** 2, .5 + .012 * s)
        if s >= 23: m.pon(s, campana(880 if s < 30 else 1320, .3, 14), .22 + .02 * (s - 23))
    for a, b, notas in ((0, 9.4, (50, 57)), (9, 17.4, (51, 58, 63)), (17, 25.4, (53, 60, 65, 68)), (25, 33, (55, 62, 67, 68, 74))):  # colchón que se va cerrando
        s = b - a; y = sum(cuerdas(n, s, 1300 + a * 70, 1.2) for n in notas) / len(notas) ** .5; tiembla = 1 - (.15 + a * .012) * (1 + np.sin(2 * np.pi * (7 + a * .15) * t(s))) / 2
        m.pon(a, y * tiembla * np.linspace(.55, 1, len(y)), .5 + a * .012)
    x = t(8); sirena = sierra(nota(74) * 2 ** (x / 8 * 12 / 12), 8, 10); m.pon(25, filtro(sirena, "bandpass", [600, 5000]) * (x / 8) ** 2, .12)
    T = 27.
    while T < fin - .03: k = (T - 27) / 6; m.pon(T, caja(.1), .1 + .5 * k ** 1.5); T += .062
    m.pon(fin - 2.2, soplo(2.2, 300, 6000, .5, .97), .5)
    m.pon(fin, bombo(1.5, 170, 34, 2.6), 1.2).pon(fin, platillo(2.2, 2.2), .8).pon(fin, acorde(metal, (38, 45, 50, 56), 1.2), .9); return eco(m.x, 1.8, .2, 3800)
def latidos():
    m = Mezcla(12.); T = .1
    while T < 11.4: k = T / 12; m.pon(T, bombo(.32, 95, 44), .8 + .3 * k).pon(T + .17 - .04 * k, bombo(.36, 78, 38), .6 + .3 * k); T += .92 - .44 * k
    m.pon(0, cuerdas(38, 12, 700, 3) * np.linspace(.2, 1, 12 * HZ), .4); return eco(m.x, 1., .12, 1800)
def cuenta():
    m = Mezcla(11.2)
    for s in range(11): f = 740 if s < 10 else 1480; d = .14 if s < 10 else .9; x = t(d); m.pon(s, (np.sin(2 * np.pi * f * x) + .3 * np.sin(4 * np.pi * f * x) + .15 * np.sin(6 * np.pi * f * x)) * forma(d, .004, 0, 1, .05), .5 + .03 * s).pon(s, bombo(.25), .5)
    return eco(m.x, .6, .1)
def victoria():
    m = Mezcla(5.4); g = ((0, (60, 64, 67), .14), (.17, (60, 64, 67), .14), (.34, (60, 64, 67), .14), (.51, (65, 69, 72), .42), (.96, (62, 67, 71), .42), (1.41, (67, 71, 74), .2), (1.63, (64, 72, 76), .2), (1.86, (67, 72, 76, 79), 2.3))
    for k, n, s in g: m.pon(k, acorde(metal, n, s, fuerza=1.1), 1.).pon(k, timbal(n[0] - 24, .5), .5)
    m.pon(1.86, platillo(2.6, 1.8), .9).pon(1.86, timbal(36, 1.5), .9); [m.pon(1.86 + .1 * i, marimba(84 + (0, 4, 7, 12, 16, 19, 24)[i % 7]), .28) for i in range(14)]
    m.pon(1.5, gente(3.9, .5, 1.6), .9).pon(1.9, aplauso(3.4), .7); return eco(m.x)
def trombon():
    m = Mezcla(3.9)
    for i, (k, n, s) in enumerate(((0, 58, .42), (.5, 57, .42), (1., 56, .42), (1.5, 55, 1.9))):
        x = t(s); vib = .012 * np.sin(2 * np.pi * 5.2 * x) * np.clip(x * 2, 0, 1) if i == 3 else 0; f = nota(n) * (1 + vib - (.05 * (x / s) ** 2 if i == 3 else 0)); y = sierra(f, s, 20)
        wah = .5 - .5 * np.cos(2 * np.pi * np.minimum(x / (.4 if i < 3 else .55), 1)) if i < 3 else .55 + .45 * np.sin(2 * np.pi * 2.6 * x + 1)
        y = filtro(y, "lowpass", 550) * (1 - wah) + filtro(y, "lowpass", 1700) * wah; m.pon(k, y * forma(s, .04, 0, 1, .12), .75)
    return eco(m.x, .9, .14)
def golpe():
    m = Mezcla(1.7); m.pon(0, soplo(.22, 700, 2600, .6, .9), .5)
    m.pon(.2, bombo(.7, 210, 40, 5), 1.3).pon(.2, filtro(ruido(.12), "bandpass", [300, 3800]) * np.exp(-t(.12) * 34), .8).pon(.2, filtro(ruido(.5), "lowpass", 700) * np.exp(-t(.5) * 9), .5).pon(.26, campana(1180, 1.4, 2.6, 1.5), .5); return eco(m.x, .8, .18)
def viento(): m = Mezcla(3.); m.pon(0, soplo(2.8, 260, 950, .45, .45)).pon(.4, soplo(2.2, 900, 380, .25, .5), .8).pon(.2, sum(cuerdas(n, 2.6, 900, .8) for n in (52, 58, 61)) / 3, .5); return eco(m.x, 1.8, .35)
def reloj():
    m = Mezcla(2.9)
    for i in range(6): m.pon(i * .4, filtro(ruido(.04), "bandpass", [2600 if i % 2 else 1700, 6500]) * np.linspace(1, 0, int(.04 * HZ)) ** 2, 1.1).pon(i * .4, campana(1900 if i % 2 else 1400, .12, 30), .5)
    m.pon(2.38, campana(1568, .5, 6), .6).pon(2.46, campana(2093, .44, 6), .6); return eco(m.x, .5, .1)
def alarma():
    x = t(2.4); f = 720 + 330 * np.sign(np.sin(2 * np.pi * 2.1 * x)); y = filtro(sierra(f, 2.4, 9), "bandpass", [500, 4500]) * forma(2.4, .01, 0, 1, .2) * .55; return eco(Mezcla(2.6).pon(0, y).x, .7, .15)
def jingle():
    m = Mezcla(3.1); b = .15
    for i, n in enumerate((72, 76, 79, 84, 83, 79, 81, 84, 88)): m.pon(i * b + (.1 if i > 7 else 0), marimba(n, .9) + .4 * marimba(n - 12, .9), .8)
    for i in range(10): m.pon(i * b, filtro(ruido(.05), "highpass", 6500) * np.exp(-t(.05) * 60), .18)
    [m.pon(1.3, marimba(n, 1.5), .4) for n in (60, 64, 67)]; return eco(m.x, 1., .2)
def aplausos(): return eco(Mezcla(4.2).pon(0, aplauso(4.1), 1.1).pon(0, gente(3.4, .3, 1.8), .7).x, .8, .15)
def ruleta():
    m = Mezcla(4.); T = 0; d = .045
    while T < 2.9: m.pon(T, filtro(ruido(.02), "bandpass", [1800, 6000]) * np.linspace(1, 0, int(.02 * HZ)) ** 2, .8).pon(T, campana(2100, .05, 60), .4); T += d; d *= 1.085
    m.pon(3.02, campana(1318, .9, 4), .8).pon(3.12, campana(1976, .85, 4), .7); return eco(m.x, .5, .1)
def redoble():
    m = Mezcla(4.6); T = 0
    while T < 2.3: m.pon(T, caja(.1), .16 + .5 * (T / 2.3) ** 1.4 + .05 * (int(T / .055) % 2)); T += .055
    m.pon(2.42, acorde(metal, (62, 67, 71), .16), .9).pon(2.62, acorde(metal, (64, 67, 72, 76), 1.5, fuerza=1.15), 1.1).pon(2.62, platillo(1.9), .8).pon(2.62, timbal(36), .8); return eco(m.x, 1.1, .18)
def registradora():
    m = Mezcla(1.9); m.pon(0, filtro(ruido(.07), "bandpass", [900, 5000]) * np.exp(-t(.07) * 40), .9).pon(.09, filtro(ruido(.05), "bandpass", [600, 3000]) * np.exp(-t(.05) * 50), .7)
    m.pon(.2, campana(2093, 1.5, 3.4), .8).pon(.28, campana(2637, 1.5, 3.4), .7); [m.pon(.35 + az.uniform(0, .45), campana(az.uniform(3200, 5200), .2, 20), .16) for _ in range(12)]; return eco(m.x, .6, .12)
def brillo():
    m = Mezcla(2.8); [m.pon(i * .075, campana(nota(n), 1.6, 3.2, .6), .42) for i, n in enumerate((72, 76, 79, 84, 88, 91, 96, 100, 103))]; m.pon(0, soplo(1.3, 2500, 9000, .3, .7), .25); return eco(m.x, 1.6, .3)
def acierto(): return eco(Mezcla(1.3).pon(0, campana(nota(79), .5, 6, .5) + .5 * marimba(79, .5), .9).pon(.13, campana(nota(84), 1.1, 4, .5) + .5 * marimba(84, 1.1)).x, .7, .16)
def error(): m = Mezcla(1.1); [m.pon(k, filtro(sierra(155, s, 16) + sierra(165, s, 16), "lowpass", 1800) * forma(s, .005, 0, 1, .04), .5) for k, s in ((0, .2), (.28, .6))]; return eco(m.x, .4, .08)
def copas():
    m = Mezcla(2.3); [m.pon(k, campana(f, 1.6, 4.5, 1.4), v) for k, f, v in ((0, 2350, .7), (.012, 2820, .6), (.05, 3140, .35))]; m.pon(.25, filtro(ruido(1.9), "highpass", 5500) * np.exp(-t(1.9) * 2) * forma(1.9, .2, 0, 1, .4), .14)
    [m.pon(.4 + az.uniform(0, 1.3), campana(az.uniform(1200, 2600), .06, 60), .12) for _ in range(26)]; return eco(m.x, .7, .16)
def subida(): m = Mezcla(1.9); m.pon(0, soplo(.6, 500, 5500, .5, .9), .7); [m.pon(.42 + i * .07, acorde(metal, n, .1 if i < 2 else .7), .9) for i, n in enumerate(((60, 64), (64, 67), (67, 72, 76)))]; m.pon(.56, platillo(1.2, 4), .5); return eco(m.x, .9, .18)
def alerta(): m = Mezcla(1.8); [m.pon(k, acorde(metal, n, s), .95) for k, n, s in ((0, (63, 66, 69), .16), (.22, (60, 63, 66), .16), (.44, (57, 60, 63), .7))]; m.pon(.44, bombo(.6, 140, 38, 5), .9); return eco(m.x, .9, .18)
def bocina():
    m = Mezcla(2.1)
    for k, s in ((0, .16), (.24, .16), (.48, 1.2)): x = t(s); g = 1 - .05 * np.exp(-x * 22) - (.1 * np.clip((x - s + .2) / .2, 0, 1) if s > 1 else 0); m.pon(k, filtro(sum(sierra(f * g, s, 22) for f in (466, 554, 698)), "bandpass", [380, 5200]) * forma(s, .008, 0, 1, .05), .4)
    return eco(m.x, .9, .16)

def gentio(s, f0=170, f1=420, n=60, v=.12):
    """Una tribuna que canta la misma nota, cada voz un poco corrida."""
    y = np.zeros(int(s * HZ))
    for _ in range(n):
        d = s * az.uniform(.8, .98); x = t(d); f = az.choice([f0, f0 * 1.5, f0 * 2]) * az.uniform(.97, 1.03) * (1 + .012 * np.sin(2 * np.pi * az.uniform(4, 6) * x))
        w = filtro(sierra(f, d, 12), "bandpass", [450, az.uniform(1500, 2600)]) * forma(d, .06, 0, 1, .12); i = int(az.uniform(0, s - d) * HZ); y[i:i + len(w)] += w[:len(y) - i]
    return y * v
def hinchada(golpes, notas, s):
    """Bombos, palmas y la tribuna con las notas que se le den: (cuándo, nota, cuánto)."""
    m = Mezcla(s)
    for k, v in golpes: m.pon(k, parlantito(bombo(.4, 120, 48, 7)) * .5, v).pon(k, sum(np.pad(palma(), (int(az.uniform(0, .02) * HZ), 1500))[:int(.12 * HZ)] for _ in range(14)) / 3.5, v * .5)
    for k, n, d in notas: m.pon(k, gentio(d, nota(n)), 1.)
    m.pon(0, gente(s, .3, .8), .22); return eco(m.x, 1.6, .25, 3500)
def barra():
    b = .42; g = [(i * b, .9 if i % 4 in (0, 2) else .55) for i in range(16)] + [(i * b + b / 2, .5) for i in range(3, 16, 4)]
    return hinchada(sorted(g), [(i * b, n, d * b) for i, n, d in ((0, 55, 1.6), (2, 55, .9), (3, 57, .9), (4, 59, 1.7), (6, 57, 1.7), (8, 55, 1.6), (10, 57, .9), (11, 59, .9), (12, 60, 1.7), (14, 59, 1.8))], 16 * b + .8)
def palmas():
    b = .2; return hinchada([(k * b, 1. if k in (0, 2) else .8) for k in (0, 2, 4, 5, 6, 8, 9, 10, 11, 13, 14)], [], 3.9)
def silbatina():
    s = 3.2; y = np.zeros(int(s * HZ))
    for _ in range(26):
        d = az.uniform(.5, 1.3); x = t(d); f = az.uniform(1900, 3300) * (1 + .09 * np.sin(np.pi * x / d) + .01 * np.sin(2 * np.pi * 7 * x)); i = int(az.uniform(0, s - d) * HZ); w = np.sin(2 * np.pi * np.cumsum(f) / HZ) * forma(d, .05, 0, 1, .15) * az.uniform(.2, 1); y[i:i + len(w)] += w
    return eco(y * .1 + gentio(s, 105, n=40, v=.1) * forma(s, .4, 0, 1, .8) + filtro(ruido(s), "bandpass", [400, 1800]) * .05 * forma(s, .4, 0, 1, .8), 1.3, .2, 5000)
def gol():
    s = 6.; m = Mezcla(s); m.pon(.05, gentio(4.6, 196, n=90, v=.13) * np.linspace(.7, 1, int(4.6 * HZ)), 1.1).pon(.1, gente(5.6, .15, 2.), 1.3)
    for k in (0, .3, .6, .9): m.pon(k, platillo(1.6), .35)
    for i in range(12): m.pon(1.2 + i * .3, parlantito(bombo(.35, 120, 48, 8)) * .5, .7)
    x = t(1.5); m.pon(.5, filtro(sum(sierra(f, 1.5, 16) for f in (311, 370, 466)), "bandpass", [300, 4000]) * forma(1.5, .05, 0, 1, .3), .11); return eco(m.x, 1.6, .22)
def pitazo():
    m = Mezcla(2.6)
    for k, d in ((0, .28), (.38, .9)): x = t(d); m.pon(k, (np.sin(2 * np.pi * 2850 * x + 6 * np.sin(2 * np.pi * 31 * x)) + .5 * np.sin(2 * np.pi * 3050 * x + 5 * np.sin(2 * np.pi * 31 * x))) * forma(d, .015, 0, 1, .06) + filtro(ruido(d), "bandpass", [2300, 5000]) * .12 * forma(d, .02, 0, 1, .06), .5)
    m.pon(.7, gente(1.9, .3, .9), .6); return eco(m.x, .9, .14)

LISTA = [("fanfarria", "Fanfarria alegre"), ("cumbia", "Cumbia de arranque"), ("pelea", "Campana de pelea"), ("suspenso", "Música de suspenso"), ("latidos", "Latidos"), ("cuenta", "Cuenta regresiva"),
    ("victoria", "Victoria"), ("trombon", "Trombón triste"), ("subida", "Remontada"), ("alerta", "Peligro"), ("golpe", "Golpe"), ("viento", "Viento"), ("reloj", "Reloj"), ("alarma", "Sirena"), ("bocina", "Bocina de fiesta"),
    ("aplausos", "Aplausos"), ("redoble", "Redoble"), ("ruleta", "Ruleta"), ("jingle", "Musiquita"), ("brillo", "Brillo"), ("acierto", "Acierto"), ("error", "Error"), ("registradora", "Caja registradora"), ("copas", "Copas"), ("barra", "Barra con bombos"), ("palmas", "Palmas de estadio"), ("silbatina", "Silbatina"), ("gol", "¡Gol!"), ("pitazo", "Pitazo")]

if __name__ == "__main__":
    os.makedirs(SALE, exist_ok=True); lineas = []
    for archivo, titulo in LISTA:
        x = globals()[archivo](); x = filtro(x, "highpass", 28)
        if archivo in ("suspenso", "latidos", "golpe"): x = parlantito(x)
        fuerte = np.sqrt(np.mean(np.sort(x ** 2)[-int(len(x) * .6):])); x = x * (.17 / fuerte); x = np.tanh(x * 1.05) * .93
        k = int(.03 * HZ); x[-k:] *= np.linspace(1, 0, k); crudo = (x * 32767).astype("<i2").tobytes()
        entra = ["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-"]
        subprocess.run(entra + ["-c:a", "aac", "-b:a", "96k", "-map_metadata", "-1", "-fflags", "+bitexact", os.path.join(SALE, archivo + ".m4a")], input=crudo, check=True)
        if len(sys.argv) > 1: subprocess.run(entra + [os.path.join(sys.argv[1], archivo + ".wav")], input=crudo, check=True)
        lineas.append(f"{archivo}\t{titulo}\t{len(x) * 1000 // HZ}"); print(archivo, round(len(x) / HZ, 1), "s, pico %.2f" % np.abs(x).max(), flush=True)
    open(os.path.join(SALE, "lista.txt"), "w", encoding="utf8").write("\n".join(lineas) + "\n")
