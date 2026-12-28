#!/usr/bin/env python3
"""Crea los dibujos de la app en res/drawable. Las seis ilustraciones se dibujan aquí; los íconos son
Material Icons (Apache 2.0): npm pack @material-design-icons/svg y pasa la carpeta package/round.

python3 herramientas/dibujos.py [carpeta de iconos] [carpeta para verlos en svg]
"""
import os, re, sys

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res", "drawable")
PIEL, PIEL2, PIEL3, NOCHE, BLANCO, PELO = "#FFD2AE", "#C98F66", "#EDB98A", "#0B0D17", "#FFFFFF", "#2B1B17"
MENTA, ROSA, AZUL, SOL, LILA, NARANJA, CIELO = "#3DE0B0", "#FF4D7E", "#5AA9FF", "#FFC83D", "#B07CFF", "#FF8A3D", "#2FE3F5"


def circ(x, y, r, c): return (f"M{x - r},{y}a{r},{r} 0,1 0,{2 * r} 0a{r},{r} 0,1 0,{-2 * r} 0z", c, None, 0)
def rect(x, y, w, h, r, c, b=None, g=0): return (f"M{x + r},{y}h{w - 2 * r}a{r},{r} 0,0 1,{r} {r}v{h - 2 * r}a{r},{r} 0,0 1,{-r} {r}h{-(w - 2 * r)}a{r},{r} 0,0 1,{-r} {-r}v{-(h - 2 * r)}a{r},{r} 0,0 1,{r} {-r}z", c, b, g)
def f(d, c): return (d, c, None, 0)
def l(d, c, g): return (d, None, c, g)
def celu(x, y, w, h, c): return [rect(x, y, w, h, 9, NOCHE, c, 3), l(f"M{x + w / 2 - 5},{y + 6}h10", c, 2)]


def busto(x, y, s, piel, ropa, pelo=PELO, largo=False, boca=True):
    """Cabeza con centro en x,y y radio 10*s, con hombros."""
    p = [f(f"M{x - 18 * s},{y + 34 * s}C{x - 18 * s},{y + 8 * s} {x + 18 * s},{y + 8 * s} {x + 18 * s},{y + 34 * s}z", ropa)]
    if largo: p.insert(0, f(f"M{x - 12 * s},{y + 16 * s}V{y - 1 * s}C{x - 12 * s},{y - 17 * s} {x + 12 * s},{y - 17 * s} {x + 12 * s},{y - 1 * s}V{y + 16 * s}z", pelo))
    p += [rect(x - 4 * s, y + 6 * s, 8 * s, 8 * s, 2 * s, piel), circ(x, y, 10 * s, piel),
          f(f"M{x - 10.5 * s},{y - 1 * s}C{x - 11 * s},{y - 14 * s} {x + 11 * s},{y - 14 * s} {x + 10.5 * s},{y - 1 * s}C{x + 6 * s},{y - 7 * s} {x - 3 * s},{y - 8 * s} {x - 10.5 * s},{y - 1 * s}z", pelo)]
    if s >= .8: p += [circ(x - 3.6 * s, y + 1 * s, 1.2 * s, NOCHE), circ(x + 3.6 * s, y + 1 * s, 1.2 * s, NOCHE)]
    if boca: p.append(l(f"M{x - 3.4 * s},{y + 4.6 * s}Q{x},{y + 8 * s} {x + 3.4 * s},{y + 4.6 * s}", NOCHE, 1.5 * s) if s < 1.15 else f(f"M{x - 4.6 * s},{y + 3.6 * s}Q{x},{y + 10.5 * s} {x + 4.6 * s},{y + 3.6 * s}z", BLANCO))
    return p


def corazon(x, y, s, c): return f(f"M{x},{y + 7 * s}C{x - 11 * s},{y - 1 * s} {x - 5 * s},{y - 9 * s} {x},{y - 3 * s}C{x + 5 * s},{y - 9 * s} {x + 11 * s},{y - 1 * s} {x},{y + 7 * s}z", c)
def nota(x, y, c): return [l(f"M{x},{y}v-13l10,-3v13", c, 2.4), circ(x - 2.6, y, 3, c), circ(x + 7.4, y - 3, 3, c)]


ILUSTRACIONES = {
    "live_clasico": celu(54, 6, 52, 88, MENTA) + busto(80, 44, 1.2, PIEL, MENTA, largo=True) + [corazon(128, 30, 1.1, ROSA), corazon(139, 52, .7, ROSA), corazon(30, 44, .9, ROSA),
        rect(16, 62, 26, 13, 6, "#24544A"), l("M23,68.5h12", BLANCO, 2.2)],
    "live_batalla": celu(28, 12, 104, 76, ROSA) + [rect(31, 20, 49, 65, 5, "#4A1730"), rect(80, 20, 49, 65, 5, "#17335A")] + busto(55, 48, 1.05, PIEL, ROSA, largo=True) + busto(105, 48, 1.05, PIEL2, AZUL)
        + [f("M84,8L68,50h11l-6,40 20,-50h-12l8,-32z", SOL)],
    "live_podio": celu(24, 12, 112, 76, AZUL) + busto(58, 48, 1.15, PIEL2, AZUL) + sum([[rect(94, y, 36, 20, 4, c)] + [f(f"M103,{y + 20}C103,{y + 9} 121,{y + 9} 121,{y + 20}z", r), circ(112, y + 7.5, 4.8, p)]
        for y, c, r, p in ((20, "#1F4470", MENTA, PIEL), (42.5, "#3A2A66", LILA, PIEL3), (65, "#5A3A14", SOL, PIEL2))], []),
    "live_chupi": busto(76, 38, 1.5, PIEL, SOL) + [l("M99,84L116,62", PIEL, 8), rect(108, 36, 25, 32, 4, "#F0932B"), l("M133,43h6a4,4 0,0 1,4 4v8a4,4 0,0 1,-4 4h-6", BLANCO, 3.4), l("M115,46v15M121,46v15M127,46v15", "#FFD98A", 2.2),
        circ(111, 36, 6, BLANCO), circ(120, 32, 7.5, BLANCO), circ(129, 36, 6, BLANCO),
        f("M22,90V54c0,-5 5,-7 5,-13V24h9v17c0,6 5,8 5,13v36z", "#2E9E63"), rect(25.5, 18, 12, 7, 2, SOL), rect(22, 60, 19, 15, 1, BLANCO), circ(31.5, 67.5, 4, ROSA), l("M14,14l5,6M31.5,6v7M49,14l-5,6", SOL, 2.6)],
    "live_venta": busto(52, 38, 1.35, PIEL3, LILA, largo=True) + [l("M72,80L92,58", PIEL3, 7), l("M105,16a4,4 0,1 1,4 5v4L90,35M109,25L128,35", BLANCO, 2.6),
        f("M96,33l-14,9 6,13 7,-3v32h28V52l7,3 6,-13 -14,-9q-13,8 -26,0z", MENTA), corazon(109, 58, .9, NOCHE), f("M118,66h22a4,4 0,0 1,4 4v12a4,4 0,0 1,-4 4h-22l-9,-10z", SOL), circ(119, 76, 2.4, NOCHE), l("M126,76h11", NOCHE, 3)],
    "live_calle": [f("M0,84h160v16H0z", "#5B3216"), f("M6,84V52h20v32zM134,84V44h20v40z", "#6B3A18"), l("M12,60h3M18,60h3M12,69h3M18,69h3M140,52h3M147,52h3M140,62h3M147,62h3M140,72h3M147,72h3", SOL, 3)]
        + celu(50, 4, 60, 90, NARANJA) + [l("M79,58L90,72 86,86M77,58L66,70 71,86", AZUL, 7), l("M84,87h7M66,87h7", BLANCO, 4), l("M79,38l-1,20", NARANJA, 13), l("M82,38L95,27 92,16M75,39L62,46 60,34", PIEL2, 5)]
        + [circ(80, 24, 8.5, PIEL2), f("M71,23C70,11 90,11 89,23C84,18 77,18 71,23z", PELO), f("M76.5,27q3.5,5 7,0z", BLANCO)] + nota(124, 34, SOL) + nota(30, 42, SOL)
        + [l("M118,58q6,5 0,12M125,54q10,9 0,20", ROSA, 2.6)],
    # Una rockola de las de arco, con sus luces, el disco y los botones de los números.
    "live_rockola": [f("M46,94V42a34,34 0,0 1,68 0v52z", "#1B5C6B"), l("M52,92V42a28,28 0,0 1,56 0v50", CIELO, 3.4), l("M59,90V42a21,21 0,0 1,42 0v48", ROSA, 2.6), f("M63,58V42a17,17 0,0 1,34 0v16z", NOCHE),
        circ(80, 42, 12, "#24242F"), circ(80, 42, 8, "#3A3A4A"), circ(80, 42, 4, SOL), rect(63, 62, 34, 9, 3, BLANCO)] + [circ(68 + 6 * k, 66.5, 1.8, c) for k, c in enumerate((ROSA, NARANJA, SOL, MENTA, AZUL))]
        + [l("M67,77v11M73.5,77v11M80,77v11M86.5,77v11M93,77v11", SOL, 2.4), rect(42, 91, 76, 5, 2, "#0F3B46")] + nota(26, 52, MENTA) + nota(130, 40, SOL) + nota(134, 74, ROSA) + [corazon(24, 76, .8, ROSA)],
}

ICONOS = dict(ic_brindis="sports_bar", ic_pedido="music_note", ic_compartir="share", ic_aplauso="favorite", ic_tema="forum", ic_turno="timer", ic_producto="sell", ic_anuncio="campaign", ic_elige="how_to_vote",
              ic_ruleta="casino", ic_sorteo="redeem", ic_trivia="quiz", ic_respuestas="question_answer", ic_metas="flag", ic_batalla="bolt", ic_potenciador="sports_mma", ic_resumen="bar_chart", ic_filtros="hearing",
              ic_perfil="person", ic_candado="lock", ic_sonidos="graphic_eq", ic_vivo="podcasts", ic_voces="mic", ic_apps="apps", ic_cerrar="close", ic_moneda="paid", ic_editar="edit", ic_app="home", ic_lupa="search", ic_parar="stop",
              ic_silencio="volume_off", ic_actualizar="refresh", ic_efectos="music_video", ic_votacion="poll",
              ic_borrar="delete", ic_reloj="hourglass_bottom", ic_sube="trending_up", ic_baja="trending_down", ic_copa="emoji_events", ic_triste="sentiment_dissatisfied", ic_empate="handshake", ic_tiempo="more_time",
              ic_fuego="whatshot", ic_grabar="fiber_manual_record", ic_cortar="content_cut", ic_carpeta="folder_open", ic_listo="check_circle",
              ic_tienda="storefront", ic_pedidos="receipt_long", ic_duda="contact_support", ic_oferta="local_offer", ic_ropa="checkroom", ic_comida="restaurant", ic_belleza="spa", ic_caja="inventory_2", ic_pago="payments",
              ic_comercial="record_voice_over", ic_mapa="place", ic_neblina="cloud", ic_mano="front_hand", ic_envio="local_shipping", ic_mostrar="present_to_all", ic_menos="remove", ic_foto="add_a_photo", ic_cartel="storefront", ic_cola="queue_music", ic_rockola="library_music")


def xml(w, h, partes, ancho, alto):
    s = f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{ancho}dp" android:height="{alto}dp" android:viewportWidth="{w}" android:viewportHeight="{h}">\n'
    for d, c, b, g in partes:
        s += f'    <path android:pathData="{d}"' + (f' android:fillColor="{c}"' if c else "") + (f' android:strokeColor="{b}" android:strokeWidth="{g}" android:strokeLineCap="round" android:strokeLineJoin="round"' if b else "") + "/>\n"
    return s + "</vector>\n"


def svg(w, h, partes):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w * 3}" height="{h * 3}" viewBox="0 0 {w} {h}">' + "".join(
        f'<path d="{d}" fill="{c or "none"}"' + (f' stroke="{b}" stroke-width="{g}" stroke-linecap="round" stroke-linejoin="round"' if b else "") + "/>" for d, c, b, g in partes) + "</svg>"


def corto(p): return [(re.sub(r"\d+\.\d{3,}", lambda m: f"{float(m[0]):.2f}", d), c, b, round(g, 2)) for d, c, b, g in p]


for n, p in ILUSTRACIONES.items():
    open(os.path.join(RES, n + ".xml"), "w").write(xml(160, 100, corto(p), 160, 100))
    if len(sys.argv) > 2: open(os.path.join(sys.argv[2], n + ".svg"), "w").write(svg(160, 100, corto(p)))
if len(sys.argv) > 1:
    for n, o in ICONOS.items():
        t = open(os.path.join(sys.argv[1], o + ".svg")).read()
        p = [(d, "#FFFFFFFF", None, 0) for d in re.findall(r'<path[^>]*?\bd="([^"]+)"', t) if d.replace(" ", "") != "M0,0h24v24H0V0z"]
        p += [(circ(float(a), float(b), float(c), "")[0], "#FFFFFFFF", None, 0) for a, b, c in re.findall(r'<circle cx="([\d.]+)" cy="([\d.]+)" r="([\d.]+)"', t)]
        p += [(rect(float(x), float(y), float(w), float(h), 0, "")[0], "#FFFFFFFF", None, 0) for w, h, x, y in re.findall(r'<rect width="([\d.]+)" height="([\d.]+)" x="([\d.]+)" y="([\d.]+)"', t)]
        assert p, o
        open(os.path.join(RES, n + ".xml"), "w").write(xml(24, 24, p, 24, 24))
