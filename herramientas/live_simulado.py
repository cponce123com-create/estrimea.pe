#!/usr/bin/env python3
"""Imita los servicios de TikTok con un live inventado, para probar la app en el emulador."""
import base64, hashlib, json, os, struct, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PUERTO = 8799
SALA = "7300000000000000001"
YO = 111
ORDEN = "/tmp/orden"  # la prueba escribe aquí qué debe pasar en el live


def var(n):
    s = b""
    while n > 127:
        s += bytes([n & 127 | 128]); n >>= 7
    return s + bytes([n])


def c(campo, v):
    if isinstance(v, int):
        return var(campo << 3) + var(v)
    if isinstance(v, str):
        v = v.encode()
    return var(campo << 3 | 2) + var(len(v)) + v


def foto(n): return f"https://picsum.photos/id/{n}/100/100.jpg"


GENTE = {k: c(1, i + 10) + c(3, n) + (c(9, c(1, foto(f))) if f else b"") + c(38, k) for i, (k, n, f) in enumerate([
    ("leysi", "Leysi 💗", 64), ("pedro.a", "Pedro Armando", 91), ("yova", "☘️🔑 YOVA 🔑", 0), ("geral", "Geral Eche", 177),
    ("nombre.largo", "Una persona con un nombre larguísimo de verdad", 338), ("suki", "suki", 0)])}


def chat(q, t): return "WebcastChatMessage", c(2, GENTE[q]) + c(3, t)
def entra(q): return "WebcastMemberMessage", c(2, GENTE[q])
def regalo(q, n, nombre, m): return "WebcastGiftMessage", c(2, n) + c(5, 1) + c(7, GENTE[q]) + c(9, 1) + c(15, c(5, n) + c(11, 1) + c(12, m) + c(16, nombre))
def bandos(nuestros, suyos, inicio, estado=1):
    """El marcador de una batalla de cinco minutos contra @rival.pe."""
    marco = c(1, 9001) + c(2, inicio * 1000) + c(3, 300) + c(5, estado) + c(10, (inicio + 300) * 1000)
    comun = c(1, c(4, int(time.time() * 1000))) + c(2, 9001)
    lado = lambda quien, puntos, nombre: c(1, quien) + c(2, c(1, c(1, 12) + c(2, puntos) + c(3, nombre)) + c(2, puntos))
    return marco, comun, lado(YO, nuestros, "Geral Eche"), lado(222, suyos, "Otra persona")


def abre(inicio):
    marco, comun, _, _ = bandos(0, 0, inicio)
    gente = b"".join(c(10, c(1, i) + c(2, c(1, c(1, i) + c(2, n) + c(4, u)))) for i, u, n in ((YO, "piateria.happyworld", "Piatería"), (222, "rival.pe", "Los Rivales")))
    return "WebcastLinkMicBattle", comun + c(3, marco) + c(4, 4) + gente


def marca(a, b, inicio):
    marco, comun, x, y = bandos(a, b, inicio)
    return "WebcastLinkMicArmies", comun + c(3, x) + c(3, y) + c(7, 1) + c(18, marco)


def cierra(inicio):
    marco, comun, _, _ = bandos(0, 0, inicio, 2)
    return "WebcastLinkMicBattle", comun + c(3, marco) + c(4, 5) + c(5, c(1, 222) + c(2, c(1, 222) + c(2, 1)))+ c(5, c(1, YO) + c(2, c(1, YO)))


def potenciador(tipo, campo, quien, nombre):
    """Alguien usa un potenciador. [campo] es donde TikTok pone los datos de cada tipo."""
    return "WebcastLinkMicBattleItemCard", c(1, c(4, int(time.time() * 1000))) + c(2, 9001) + c(3, tipo) + c(campo, c(1, c(4, c(1, c(1, quien) + c(2, nombre))) + c(8, 5)) + c(2, quien))


VOCES = [{"ShortName": i, "LocalName": n, "Gender": g, "Locale": i[:5], "StyleList": e, "Status": "GA"} for i, n, g, e in (
    ("es-ES-AlvaroNeural", "Álvaro", "Male", []), ("es-MX-DaliaNeural", "Dalia", "Female", ["cheerful", "sad", "whispering"]), ("es-MX-JorgeNeural", "Jorge", "Male", ["cheerful", "excited", "sad"]),
    ("es-PE-CamilaNeural", "Camila", "Female", []), ("es-PE-AlexNeural", "Alex", "Male", []), ("es-MX-Ximena:DragonHDLatestNeural", "Ximena", "Female", []))]
LLAVE = "k" * 32  # la llave del Azure de mentira
DICHO = "/tmp/dicho"  # cada pedido de voz queda aquí, para que la prueba lo revise


def publico(n): return "WebcastRoomUserSeqMessage", c(3, n) + c(7, n * 9)


GUION = [publico(1234), chat("leysi", "Hola a todos, saludos desde La Merced"), regalo("yova", 5655, "Rosa", 1), chat("pedro.a", "@Leysi buenas noches, qué bonita canción"),
         chat("nombre.largo", "Este es un comentario bastante largo para ver cómo se acomoda en varias líneas dentro de la ventana flotante"),
         regalo("geral", 777, "Guantes de boxeo", 299), chat("suki", "Pon otra canción por favor"), ("WebcastSocialMessage", c(1, c(8, c(1, "pm_main_follow_message"))) + c(2, GENTE["pedro.a"]))]


class M(BaseHTTPRequestHandler):
    inicio = 0
    protocol_version = "HTTP/1.1"

    def log_message(self, f, *a): print("servidor", f % a, flush=True)

    def da(self, b, tipo="application/json", **h):
        self.send_response(200)
        for k, v in {"Content-Type": tipo, "Content-Length": len(b), **h}.items():
            self.send_header(k.replace("_", "-"), str(v))
        self.end_headers(); self.wfile.write(b)

    def do_GET(self):
        if self.headers.get("Upgrade", "").lower() == "websocket":
            return self.ws()
        if self.path == "/cognitiveservices/voices/list":
            return self.da(json.dumps(VOCES).encode()) if self.headers.get("Ocp-Apim-Subscription-Key") == LLAVE else self.send_error(401)
        if self.path.startswith("/api-live"):
            return self.da(json.dumps({"data": {"user": {"id": str(YO), "avatarMedium": foto(1027), "roomId": SALA}, "liveRoom": {"startTime": int(time.time()) - 900, "status": 2}}, "statusCode": 0}).encode())
        if self.path.startswith("/webcast/gift"):
            return self.da(json.dumps({"data": {"gifts": [{"id": 5655, "name": "Rosa", "diamond_count": 1}, {"id": 777, "name": "Guantes de boxeo", "diamond_count": 299}]}}).encode())
        if "/connect" in self.path:
            return self.da(c(2, "c1") + c(5, "e1") + c(10, f"ws://10.0.2.2:{PUERTO}/ws"), "application/protobuf", x_set_tt_cookie="ttwid=abc; Path=/", x_room_id=SALA)
        self.send_error(404)

    def do_POST(self):
        cuerpo = self.rfile.read(int(self.headers.get("Content-Length") or 0)).decode()
        if self.path != "/cognitiveservices/v1" or self.headers.get("Ocp-Apim-Subscription-Key") != LLAVE or os.path.exists("/tmp/sin-cupo"):
            return self.send_error(429 if os.path.exists("/tmp/sin-cupo") else 401)
        with open(DICHO, "a") as f: f.write(cuerpo.replace("\n", " ") + "\n")
        self.da(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "voz_de_prueba.mp3"), "rb").read(), "audio/mpeg")

    def ws(self):
        k = base64.b64encode(hashlib.sha1((self.headers["Sec-WebSocket-Key"] + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()
        self.wfile.write(f"HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: {k}\r\n\r\n".encode())
        self.close_connection = True
        n = 0
        try:
            while True:
                metodo, cuerpo = GUION[n] if n < len(GUION) else (chat(list(GENTE)[n % 6], f"Comentario número {n}") if n % 5 == 1 else publico(1200 + n))
                orden = ""
                if os.path.exists(ORDEN):
                    orden = open(ORDEN).read().strip(); os.remove(ORDEN)
                if orden:
                    que, *x = orden.split("|")
                    if que == "abre":
                        M.inicio = int(time.time())
                    metodo, cuerpo = {"abre": lambda: abre(M.inicio), "marca": lambda: marca(int(x[0]), int(x[1]), M.inicio), "cierra": lambda: cierra(M.inicio), "usa": lambda: potenciador(int(x[0]), int(x[1]), int(x[2]), x[3]),
                                      "chat": lambda: chat(x[0], x[1])}[que]()
                n += 1
                d = c(2, 1) + c(6, "pb") + c(7, "msg") + c(8, c(1, c(1, metodo) + c(2, cuerpo) + c(3, 7000000000000000000 + n)))
                self.wfile.write(b"\x82" + (bytes([len(d)]) if len(d) < 126 else b"\x7e" + struct.pack(">H", len(d))) + d)
                self.wfile.flush(); time.sleep(0.3 if n < len(GUION) else 1)
        except OSError:
            pass


ThreadingHTTPServer(("0.0.0.0", PUERTO), M).serve_forever()
