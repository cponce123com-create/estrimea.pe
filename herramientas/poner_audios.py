#!/usr/bin/env python3
"""Pone los audios exportados desde la app («Regalos > Exportar mis audios») como audios de fábrica.

Uso: python3 herramientas/poner_audios.py "Audios Estrimea 2026-12-25.zip" [carpeta]
Suma a los que ya hay, reemplaza los repetidos y saca los que se quitaron en la app. Del archivo solo usa los audios
y cómo se dice cada regalo. También acepta un perfil completo; en ese caso necesita ffmpeg.
"""
import os, re, struct, subprocess, sys, tempfile, zipfile
from urllib.parse import unquote_plus

AQUI = os.path.dirname(os.path.abspath(__file__))
DESTINO = os.path.join(AQUI, "..", "app", "src", "main", "assets", "regalos")
CABEZA = "# número, nombre, monedas, cómo se dice, milisegundos (0: sin audio), agradece, título"


def duracion(m4a):
    """Milisegundos, según la cabecera mvhd."""
    i = m4a.index(b"mvhd") + 4
    if m4a[i] == 1:
        escala, dura = struct.unpack(">IQ", m4a[i + 20:i + 32])
    else:
        escala, dura = struct.unpack(">II", m4a[i + 12:i + 20])
    return round(dura * 1000 / escala)


def a_m4a(wav):
    with tempfile.TemporaryDirectory() as d:
        open(d + "/a.wav", "wb").write(wav)
        subprocess.run(["ffmpeg", "-v", "error", "-i", d + "/a.wav", "-ac", "1", "-c:a", "aac", "-b:a", "128k", d + "/a.m4a"], check=True)
        return open(d + "/a.m4a", "rb").read()


def titulo(t, id, regalo):
    """Los videos bajados de TikTok se llaman como la cuenta y la fecha: se cambia por el nombre del regalo."""
    t = limpio(t)
    if not t or re.fullmatch(r".* \d{4}-\d\d-\d\d \d\d-\d\d-\d\d", t):
        return "Audio de " + (regalo or {"-50": "50 a 99 monedas", "-100": "100 monedas para arriba"}.get(id, "regalo"))
    return limpio(re.sub(r"\((MP3|M4A)[^)]*\)|\[MEGA\]", "", t))


def limpio(t): return re.sub(r"\s+", " ", t).strip()


def main(origen, destino=DESTINO):
    os.makedirs(destino, exist_ok=True)
    ruta = os.path.join(destino, "lista.txt")
    lista = {}
    if os.path.exists(ruta):
        for l in open(ruta, encoding="utf-8").read().split("\n"):
            c = l.split("\t")
            if len(c) == 7 and re.fullmatch(r"-?\d+", c[0]):
                lista[c[0]] = c
    z = zipfile.ZipFile(origen)
    lineas = z.read("perfil.txt").decode().split("\n")
    if not lineas[0].startswith("estrimea-perfil "):
        sys.exit("Ese archivo no es de Estrimea.")
    r, regalos = {}, {}
    for l in lineas[1:]:
        c = l.split("\t")
        if len(c) == 4 and c[0] == "r":
            r[c[2]] = unquote_plus(c[3])
        elif len(c) == 4 and c[0] == "c":
            monedas, nombre = unquote_plus(c[3]).split("\t", 1)
            regalos[c[2]] = (limpio(nombre), monedas)
    nombres = set(z.namelist())
    for id in sorted({k[2:] for k in r if re.fullmatch(r"[snq]_-?\d{1,18}", k)}, key=int):
        nombre, monedas = regalos.get(id, tuple(lista[id][1:3]) if id in lista else ("", "0"))
        c = lista.get(id, [id, nombre, monedas, "", "0", "1", ""])
        c[1], c[2] = nombre, monedas
        if "n_" + id in r:
            c[3] = limpio(r["n_" + id])
        archivo = os.path.join(destino, id + ".m4a")
        s = r.get("s_" + id, "").split("\t")
        if len(s) >= 5:
            if f"audios/{id}.m4a" in nombres:
                datos = z.read(f"audios/{id}.m4a")
            elif f"audios/{id}.wav" in nombres:
                datos = a_m4a(z.read(f"audios/{id}.wav"))
            else:
                print("Sin su archivo, se deja fuera:", id, nombre)
                continue
            open(archivo, "wb").write(datos)
            c[4], c[5], c[6] = str(duracion(datos)), s[3], titulo(s[4], id, nombre)
        elif "q_" + id in r:
            c[4], c[5], c[6] = "0", "1", ""
            if os.path.exists(archivo):
                os.remove(archivo)
        if c[4] == "0" and not c[3]:
            lista.pop(id, None)
            continue
        lista[id] = c
        print(f"{id}\t{c[1] or 'por precio'} ({c[2]})\t{c[6] or 'sin audio'}\t{int(c[4]) / 1000:.1f} s" + (f"\tse dice «{c[3]}»" if c[3] else ""))
    with open(ruta, "w", encoding="utf-8") as f:
        f.write("\n".join([CABEZA] + ["\t".join(lista[k]) for k in sorted(lista, key=int)]) + "\n")
    peso = sum(os.path.getsize(os.path.join(destino, x)) for x in os.listdir(destino))
    print(f"{sum(c[4] != '0' for c in lista.values())} audios de fábrica, {peso / 1e6:.1f} MB")


if len(sys.argv) < 2:
    sys.exit(__doc__)
main(*sys.argv[1:3])
