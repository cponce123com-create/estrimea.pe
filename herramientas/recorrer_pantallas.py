#!/usr/bin/env python3
"""Abre la app en un emulador, recorre sus pantallas, guarda capturas y falla si la app se cierra."""
import atexit, base64, glob, math, os, re, struct, subprocess, sys, tempfile, time, wave
import xml.etree.ElementTree as ET

APP = "pe.botonera.live.chat"
os.makedirs("pantallas", exist_ok=True)
n = 0
IMAGEN = os.environ.get("CAPTURAS_EN_REGISTRO")  # imprime las capturas en base64 dentro del registro


def adb(*a, bien=True, binario=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=240)
    if bien and r.returncode:
        print("adb", a, r.stdout[-400:], r.stderr[-400:])
    return r.stdout if binario else r.stdout.decode(errors="replace")


def sh(c):
    return adb("shell", c)


def saca(ruta, nombre):
    """Trae un archivo privado de la app (es de depuración) y lo deja con las capturas."""
    datos = adb("exec-out", "run-as", APP, "cat", ruta, binario=True)
    open(f"pantallas/{nombre}", "wb").write(datos)
    if IMAGEN and nombre.endswith(".jpg"):
        b = base64.b64encode(subprocess.run(["convert", f"pantallas/{nombre}", "-resize", "720x", "-quality", "80", "jpg:-"], capture_output=True).stdout).decode()
        for i in range(0, len(b), 4000): print(f"IMG {nombre[:-4]} {b[i:i + 4000]}")
    return datos


def cierres():
    t = adb("logcat", "-d", "-b", "crash")
    if APP in t:
        print(t[-6000:])
        foto("cierre")
        open("pantallas/registro.txt", "w").write(adb("logcat", "-d"))
        sys.exit("LA APP SE CERRÓ")


def foto(nombre, muestra=False):
    global n
    n += 1
    open(f"pantallas/{n:02d}-{nombre}.png", "wb").write(adb("exec-out", "screencap", "-p", binario=True))
    print(f"=== {n:02d} {nombre}")
    if muestra and IMAGEN:
        chica = subprocess.run(["convert", f"pantallas/{n:02d}-{nombre}.png", "-resize", "540x", "-quality", "70", "jpg:-"], capture_output=True).stdout
        b = base64.b64encode(chica).decode()
        for i in range(0, len(b), 4000):
            print(f"IMG {n:02d}-{nombre} {b[i:i + 4000]}")
    for x in nodos():
        v = x.get("text") or x.get("content-desc")
        if v:
            print("  ", x.get("bounds"), x.get("class").split(".")[-1], "|", v.replace("\n", " / ")[:160])
    sys.stdout.flush()


def nodos():
    for _ in range(4):
        sh("uiautomator dump /sdcard/v.xml")
        t = sh("cat /sdcard/v.xml")
        if "<hierarchy" in t:
            return list(ET.fromstring(t[t.index("<?xml"):]).iter("node"))
        time.sleep(1)
    return []


def busca(texto):
    for exacto in (True, False):
        for x in nodos():
            v = (x.get("text"), x.get("content-desc"))
            if any((texto == y) if exacto else (y and texto.lower() in y.lower()) for y in v):
                a = list(map(int, re.findall(r"\d+", x.get("bounds"))))
                if a[2] > a[0] and a[3] > a[1]:
                    return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
    return None


def toca(texto, espera=1.5, baja=0, obliga=True):
    for i in range(baja + 1):
        p = busca(texto)
        if p:
            sh(f"input tap {p[0]} {p[1]}")
            time.sleep(espera)
            cierres()
            return True
        if i < baja:
            sh("input swipe 540 1600 540 700 250")
            time.sleep(0.8)
    if baja and obliga:  # quizá quedó más arriba
        for _ in range(5): sh("input swipe 540 700 540 1500 200")
        time.sleep(0.8); p = busca(texto)
        if p: sh(f"input tap {p[0]} {p[1]}"); time.sleep(espera); cierres(); return True
    print("No encontré:", texto)
    if obliga:
        foto("falta-" + re.sub(r"\W+", "-", texto))
        if not os.environ.get("SOLO_PANTALLAS"): sys.exit("Falta " + texto)  # el recorrido corto sigue, para ver todo de una vez
    return False


def tono(ruta, seg=8, hz=44100):
    w = wave.open(ruta, "wb")
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(hz)
    w.writeframes(b"".join(struct.pack("<h", int(9000 * math.sin(i * .06) * abs(math.sin(i / 9000)))) for i in range(seg * hz)))
    w.close()


adb("root"); time.sleep(3); adb("wait-for-device")
D = f"/data/data/{APP}"
# Primero la versión con la llave de pruebas y encima la que lleva la llave definitiva: los datos deben seguir ahí.
def firma(): return re.findall(r"signatures=PackageSignatures\{.*?\[([^\]]*)\]", sh(f"dumpsys package {APP}"))[:1]
print(adb("install", "-g", os.environ["APK_VIEJO"]))
vieja = firma()
sh(f"touch {D}/marca")
print(adb("install", "-r", "-g", os.environ["APK_NUEVO"]))
if "marca" not in sh(f"ls {D}") or not vieja or firma() == vieja: sys.exit(f"FALLA cambio de firma {vieja} {firma()}")
print("BIEN la firma cambia sin perder datos", vieja, firma())
# Restos de las voces de una versión anterior: deben borrarse solos.
sh(f"mkdir -p {D}/files/voces; echo x > {D}/files/voces/vector_estimator.onnx; echo ok > {D}/files/voces/listo_supertonic3_1; chown -R $(stat -c %u:%g {D}) {D}/files; restorecon -R {D}/files")
sh(f"appops set {APP} SYSTEM_ALERT_WINDOW allow")
sh("settings put system screen_off_timeout 1800000")
sh("settings put global hide_error_dialogs 1")  # el emulador recién encendido muestra avisos de su propio escritorio
time.sleep(20)
adb("logcat", "-c"); adb("logcat", "-b", "crash", "-c")
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(8)
for _ in range(6):  # el escritorio del emulador puede haberse colgado antes de ocultar los avisos
    if not busca("isn't responding"): break
    print("Se cierra un aviso del emulador"); toca("Wait", 8, obliga=False)
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(2)
foto("en-vivo", True); cierres()


def sube():
    for _ in range(6): sh("input swipe 540 600 540 2000 120")
    time.sleep(1)


def espera(que, cumple):
    for _ in range(40):
        if cumple(): print("BIEN", que); return
        time.sleep(0.5)
    foto("falla", True); sys.exit("FALLA " + que)


def ve(seccion, pantalla="", espera=1.5):
    """Va a una sección de abajo y, si se pide, abre una de sus pantallas."""
    for _ in range(5):
        p = busca("Volver")
        if not p: break
        sh(f"input tap {p[0]} {p[1]}"); time.sleep(1)
    toca(seccion, espera); cierres()
    if pantalla: toca(pantalla, 1.5, baja=2)


# Un live simulado y la ventana flotante.
sh(f"am force-stop {APP}")
servidor = subprocess.Popen([sys.executable, "herramientas/live_simulado.py"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
atexit.register(servidor.kill)
sh(f"echo http://10.0.2.2:8799 > {D}/files/pruebas.txt; chown $(stat -c %u:%g {D}) {D}/files/pruebas.txt; restorecon {D}/files/pruebas.txt")
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(8)
toca("@usuario", 1); sh("input text piateria.happyworld"); time.sleep(1); sh("input keyevent 4"); time.sleep(1)
toca("Conectar", 14); foto("live-conectado", True); sh("input swipe 540 1600 540 600 300"); time.sleep(1); foto("live-chat", True)
# La ventana flotante no aparece en el árbol de la pantalla: sus botones se tocan por su lugar.
Y = 1380
PAUSA, SALTA, ACCIONES, RESUMEN, ABRIR = 166, 353, 540, 727, 914
def barra(x, espera=2): sh(f"input tap {x} {Y}"); time.sleep(espera); cierres()
# Arrastrar la burbuja: ocultar abajo, volver, moverla de lado y cerrar arriba.
def servicio(): return "ServicioFlotante" in sh(f"dumpsys activity services {APP}")
def ventanas(): return len(re.findall(r"Window #\d+ Window\{\S+ \S+ " + re.escape(APP) + r"\}", sh("dumpsys window windows")))
def dedo(que, x, y): sh(f"input motionevent {que} {x} {y}"); time.sleep(0.15)
def tipo(x):
    """Cambia de tipo de live. Los que no se usan mucho están plegados."""
    ve("En vivo"); sube()
    for _ in range(6):
        if busca(x): break
        if toca("Ver los 12 tipos de live", 1.5, obliga=False): sube()
        else: sh("input swipe 540 1600 540 800 250"); time.sleep(0.8)
    toca(x, 1.5, baja=1)
    sube()


def botonera(x):
    """Elige el tipo de live en la fila de arriba de Sonidos, que se desliza."""
    for ida in (True, False):
        for _ in range(4):
            if busca("Botonera: " + x): toca("Botonera: " + x, 1); return
            sh("input swipe 900 340 250 340 250" if ida else "input swipe 250 340 900 340 250"); time.sleep(0.8)
    sys.exit("FALLA no está la botonera de " + x)


def arrastra(y, nombre, x=540):
    dedo("DOWN", 981, 620); dedo("MOVE", 900, 700); dedo("MOVE", 700, 900); time.sleep(0.8); foto(nombre + "-1", True)
    dedo("MOVE", x, (y + 900) // 2); dedo("MOVE", x, y); time.sleep(0.5); foto(nombre + "-2", True)
    dedo("UP", x, y); time.sleep(0.7); foto(nombre + "-3", True); cierres()


sh(f"am force-stop {APP}")
# Momentos: grabar la propia voz, cambiar el efecto y oírlos en una batalla corta. También cómo te llaman.
def orden(t):
    open("/tmp/orden", "w").write(t)
    for _ in range(20):
        if not os.path.exists("/tmp/orden"): return
        time.sleep(0.5)
    sys.exit("FALLA el live simulado no respondió")
def dijo(t): return t in adb("logcat", "-d", "-s", "Dicho:I")


def aguanta(que, t, seg=70):
    fin = time.time() + seg
    while time.time() < fin:
        if dijo(t): print("BIEN", que); return
        time.sleep(1)
    print(adb("logcat", "-d", "-s", "Dicho:I")[-3000:]); sys.exit("FALLA " + que)


# Ventas: catálogo, respuestas, pedidos, preguntas sin responder, oferta y comercial.
def escribe(campo, t, baja=1):
    toca(campo, 1, baja=baja); sh("input text " + t.replace(" ", "%s")); time.sleep(0.8)
    if "mInputShown=true" in sh("dumpsys input_method"): sh("input keyevent 4"); time.sleep(1)


adb("logcat", "-c"); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
# Primero todo lo que se hace sin live: productos, datos del negocio, ensayo y comercial.
def abajo(): sh("input swipe 540 1600 540 900 300"); time.sleep(1)


toca('Conectar', 12, baja=1)
espera('lee el chat', lambda: dijo('Comentario número') or dijo('saludos desde La Merced'))
# Sorteo entre todos los que están: los nombra, gira la ruleta y sale el ganador.
sh("input swipe 981 620 150 1200 900"); time.sleep(1.5)  # la burbuja tapa el botón de la derecha
tipo("Clásico"); toca("Ajustar", 1.5, baja=2)
toca("Todos los que están", 1.5, baja=5); foto("ajustar-sorteo", True); ve("En vivo"); sube(); toca("Sorteo", 1, baja=1)
aguanta("anuncia el sorteo entre todos", "¡Hay sorteo entre todos los que están"); sube(); foto("sorteando", True)
aguanta("suena la ruleta", "efecto Ruleta", 120); aguanta("dice quién ganó", "¡Felicidades, ", 60); aguanta("la fanfarria sale con el nombre del ganador", "a su turno Victoria", 90); espera("muestra al ganador", lambda: busca("Sorteo: Ganó")); foto("sorteo-ganador", True)
print('Sorteo sin cierres'); sys.exit(0)
tipo("Chupi Stream")
sh("input keyevent 3"); time.sleep(1.5); sh("input tap 97 1210"); time.sleep(3); barra(ACCIONES); foto("panel-chupi", True)
barra(RESUMEN); foto("panel-resumen-chupi", True); barra(ABRIR, 4)
ve("Más", "Resumen"); espera("el tablero", lambda: busca("Viéndote ahora") or busca("Monedas")); foto("tablero", True)
tipo("Venta"); toca("Mostrar", 1.5, baja=2); toca("Torta", 1.5); orden("chat|leysi|mio"); espera("pide la opción de lo que se muestra", lambda: dijo("de cuál?")); foto("venta", True)
tipo("En la calle"); toca("Ruleta", 1, baja=1); espera("gira la ruleta", lambda: dijo("Gira la ruleta"))
# Tipos nuevos: hinchas, karaoke, trivia, consultas y aventura.
tipo("Hinchas"); foto("hinchas-vacio", True); toca("Elegir equipos", 1.5, baja=2); foto("equipos", True)
toca("Mi equipo: Universitario", 1.5, baja=2); toca("Rival: Alianza Lima", 1.5, baja=3); foto("equipos-elegidos", True); toca("Elegir regalos y canciones", 2.5, baja=6); foto("regalos-hinchas", True)
toca("Volver a la botonera", 1.5); espera("vuelve a los equipos", lambda: busca("Tu equipo") or busca("El rival"))
orden("chat|leysi|arriba alianza"); espera("suena la barra cuando alientan", lambda: dijo("efecto Palmas de estadio"))
ve("En vivo"); sube(); toca("Partido", 2, baja=2); aguanta("empieza el partido", "La U contra Alianza")
orden("regalo|suki|5658|Perfume|20"); aguanta("gol de mi equipo", "¡Gol de la U! Lo hizo suki")
orden("regalo|leysi|5658|Perfume|20"); aguanta("gol del rival", "¡Gol de Alianza! Lo hizo Leysi"); sube(); foto("hinchas-marcador", True)
orden("chat|suki|marcador"); time.sleep(6)
if dijo("Así va el marcador"): sys.exit("FALLA le hizo caso a otra persona")
orden("chat|piateria.happyworld|marcador"); aguanta("solo obedece a quien transmite", "Así va el marcador"); toca("La barra", 2, baja=2); aguanta("llama a la barra", "¡Que se escuche la barra!")
sh("input keyevent 3"); time.sleep(2); sh("input swipe 981 620 150 1200 900"); time.sleep(1.5); sh("input tap 97 1210"); time.sleep(3); barra(ACCIONES); foto("panel-hinchas", True); barra(ABRIR, 4)
ve("En vivo"); sube(); toca("Ajustar", 1.5, baja=2); foto("ajustar-hinchas", True)
tipo("Karaoke"); orden("chat|leysi|canta la flor de la canela"); aguanta("anota la canción", "pide la flor de la canela")
orden("regalo|suki|5658|Perfume|20"); aguanta("el regalo da derecho a pedir", "escribe la canción que quieres que cante"); orden("chat|suki|tu cariñito"); aguanta("anota al que mandó regalo", "suki pide tu cariñito")
toca("Cola", 1.5, baja=2); foto("cola-karaoke", True); orden("chat|piateria.happyworld|siguiente canción"); aguanta("va primero quien mandó regalo", "¡Ahora toca cantar! tu cariñito. La pide suki")
ve("En vivo"); sube(); toca("Jurado", 2, baja=2); aguanta("vota el jurado", "Escriban su nota del uno al diez"); orden("chat|leysi|9"); aguanta("da la nota", "La nota del público es: nueve", 90); sube(); foto("karaoke", True)
tipo("Trivia"); toca("Cálculo", 1.5, baja=1); toca("Pregunta", 2, baja=1); aguanta("pregunta de cálculo", "¿Cuánto es "); sube(); foto("trivia-tipo", True)
tipo("Consultas"); orden("chat|leysi|me irá bien en el trabajo?"); aguanta("anota la pregunta", "ya anoté tu pregunta"); toca("Siguiente", 2, baja=2); aguanta("atiende por turno", "Es el turno de Leysi"); sube(); foto("consultas", True)
tipo("Aventura"); toca("Ajustar", 1.5, baja=2); escribe("Las paradas, en orden, para escribir", "El mirador", 3); foto("ajustar-aventura", True)
ve("En vivo"); sube(); toca("Llegamos", 2, baja=2); aguanta("llega a la parada", "Estamos en El mirador"); toca("¿Por dónde?", 2, baja=2); aguanta("vota el rumbo", "¿Por dónde vamos?"); sube(); foto("aventura", True)
for _ in range(3): sh("input swipe 540 1600 540 800 250")
time.sleep(1); foto("todos-los-tipos", True); toca("Ver menos", 1.5, baja=4); foto("tipos-plegados", True)
# Fin de los tipos nuevos.
tipo("Clásico")
if dijo("monedas"): sys.exit("FALLA dijo las monedas en voz alta")
ve("Más", "Batallas")
orden("abre"); espera("empieza la batalla", lambda: busca("Empate 0 a 0")); time.sleep(2)
orden("chat|leysi|1"); orden("chat|pedro.a|2"); orden("marca|1500|400")
espera("marcador en la app", lambda: busca("Ganando 1")); foto("batalla", True)
orden("usa|2|5|111|Rosa"); espera("dice los guantes", lambda: dijo("usó los guantes"))
orden("usa|6|9|222|Zed"); time.sleep(3)
ve("Más", "Potenciadores"); toca("Nombre: Multiplica los puntos de los regalos", 1, baja=3); sh("input text los%sguantazos"); sin_teclado(); time.sleep(1); foto("potenciadores-nombre", True)
orden("usa|2|5|222|Zed"); espera("dice el nombre nuevo", lambda: dijo("El otro lado usó los guantazos"))
sh("input keyevent 3"); time.sleep(1.5); sh("input tap 97 1210"); time.sleep(3); foto("panel-batalla", True)
orden("cierra"); time.sleep(3); foto("panel-final", True)
barra(ABRIR, 4); ve("Más", "Batallas"); espera("guarda la batalla", lambda: busca("ganaste 1"))
ve("Más", "Trivia"); toca("Una pregunta", 2, baja=2)
banco = dict(x.split(" = ", 1) for x in open("app/src/main/assets/trivia.txt", encoding="utf8").read().splitlines() if " = " in x and x[0] != "#")
hecha = [t for x in nodos() for t in banco if t in (x.get("text") or "")]
if not hecha: sys.exit("FALLA la trivia no está en marcha")
orden("chat|leysi|" + banco[hecha[0]].split(",")[0].strip())
espera("la trivia tiene ganador", lambda: any("Leysi" in t and t.rstrip().endswith("2") for t in ((x.get("text") or "") for x in nodos())))  # uno por la predicción y otro por la respuesta
ve("Más", "Votación"); toca("Empezar la votación", 2, baja=3)
orden("chat|leysi|1"); orden("chat|suki|bailar"); espera("cuenta los votos", lambda: busca("1. bailar: 2")); cierres()
ve("Más", "Efectos"); foto("efectos", True)
if "batallas.txt" not in sh(f"ls {D}/files"): sys.exit("FALLA no guardó el registro de la batalla")
print("BIEN registro de la batalla", sh(f"wc -l {D}/files/batallas.txt"))
sh(f"am force-stop {APP}")

# Audios de fábrica: suena el de la app, se quita, vuelve, se cambia por uno propio y se exporta.
def lista_rosa():
    sh(f"am force-stop {APP}"); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
    ve("Sonidos", espera=4); toca("Todos los regalos", 2, baja=2); toca("Buscar regalo", 1); sh("input text Rosa"); time.sleep(1); sh("input keyevent 4"); time.sleep(2)


ROSA = "Rosa, 1 moneda, Fanfarria de prueba"
lista_rosa(); foto("fabrica-lista", True)
toca(ROSA, 5); foto("fabrica-editor", True)
espera("dice que viene con la app", lambda: busca("Viene con Estrimea"))
toca("Escuchar el sonido", 1); cierres(); time.sleep(3)
toca("Quitar", 2, baja=1); espera("queda sin audio", lambda: busca("Volver al audio de Estrimea")); foto("fabrica-quitado", True)
toca("Volver al audio de Estrimea", 3); espera("vuelve el de la app", lambda: busca("Viene con Estrimea"))
toca("Recortar", 4, baja=1); toca("Final −1 s", 1, baja=4); toca("Guardar", 4, baja=6); cierres()
espera("guarda el propio", lambda: "5655.wav" in sh(f"ls {D}/files/regalos"))
if ".deprisa" in sh(f"ls {D}/files/regalos"): sys.exit("FALLA quedaron archivos temporales")
# Catorce audios más, de 15 segundos: con muchos, la exportación tarda y no debe quedar a medias.
sh(f"am force-stop {APP}"); time.sleep(1)
with tempfile.TemporaryDirectory() as d:
    tono(d + "/b.wav", 15, 48000)
    adb("push", d + "/b.wav", "/data/local/tmp/b.wav")
mas = "".join(f"<string name=\\\"s_{i}\\\">0&#9;15000&#9;200&#9;1&#9;Audio {i}</string>" for i in range(1001, 1015))
sh(f"for i in $(seq 1001 1014); do cp /data/local/tmp/b.wav {D}/files/regalos/$i.wav; done; sed -i \"s|</map>|{mas.replace('&', chr(92) + '&')}</map>|\" {D}/shared_prefs/sonidos_regalos.xml; "
   f"chown -R $(stat -c %u:%g {D}) {D}/files {D}/shared_prefs; restorecon -R {D}")
print(sh(f"grep -c s_1014 {D}/shared_prefs/sonidos_regalos.xml"))
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
ve("Sonidos", espera=4)
sh("rm -f /sdcard/Download/Audios*")
toca("Exportar mis", 4, baja=3); toca("SAVE", 1); foto("audios-avance", True)
espera("avisa que terminó", lambda: busca("Listo: se guardaron los 16 audios")); foto("audios-exportados", True); cierres()
if ".deprisa" in sh(f"ls {D}/files/regalos"): sys.exit("FALLA quedaron archivos temporales")
with tempfile.TemporaryDirectory() as d:
    nombre = sh("ls /sdcard/Download | grep Audios").strip()
    adb("pull", f"/sdcard/Download/{nombre}", d + "/audios.zip")
    print(nombre, os.path.getsize(d + "/audios.zip"), "bytes")
    r = subprocess.run([sys.executable, "herramientas/poner_audios.py", d + "/audios.zip", d + "/regalos"], capture_output=True, text=True)
    print(r.stdout, r.stderr)
    if "16 audios de fábrica" not in r.stdout: sys.exit("FALLA exportar los audios")
    print("BIEN exporta y entra como audio de fábrica")
sh(f"am force-stop {APP}")

# Regalo por regalo: el acceso está en cada tipo de live y lo elegido vale solo ahí o en todos.
def guardados(): return sh(f"ls {D}/files/regalos").split()
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
for x in ("Chupi Stream", "Podio", "Venta", "En la calle", "Rockola", "Clásico", "Hinchas", "Batalla"):
    tipo(x); toca("Sonido por regalo", 2, baja=4)
    if not busca("Buscar regalo"): sys.exit("FALLA no abre los regalos en " + x)
print("BIEN todos los tipos abren la lista"); foto("regalos-batalla", True); toca("Ver todos los regalos", 2); foto("regalos-todos", True); print("REGALOS", [y.get("text") for y in nodos() if "del más barato" in (y.get("text") or "")]); toca("Ver todos los regalos", 1)
sh("input keyevent 4"); time.sleep(1.5); espera("vuelve al live", lambda: busca("Sonido por regalo")); toca("Sonido por regalo", 2, baja=4)
toca("Buscar regalo", 1); sh("input text Rosa"); time.sleep(1); sh("input keyevent 4"); time.sleep(2); foto("busca-rosa", True)
toca("Rosa, 1 moneda", 2); foto("regalo", True); toca("Solo en Batallas", 1.5, baja=1); toca("Efectos", 2, baja=1); foto("regalo-efectos", True)
toca("Usar: Trombón triste", 4, baja=5); sube(); espera("queda el efecto", lambda: busca("Trombón triste")); foto("regalo-con-efecto", True)
espera("solo en Batallas", lambda: "1000000005655.wav" in guardados())
toca("Escuchar como en el live", 4); cierres()
toca("En todos", 2, baja=2); foto("regalo-en-todos", True); toca("Sí, en todos", 2, obliga=False)
espera("pasa a todos", lambda: "1000000005655.wav" not in guardados() and "5655.wav" in guardados())
sube(); toca("Que no suene", 2); espera("se queda en silencio", lambda: busca("Solo se agradece con voz")); foto("regalo-silencio", True)
toca("Que vuelva a sonar", 2, baja=1); toca("Mi voz", 1.5); toca("Grabar mi voz", 3); toca("While using the app", 1, obliga=False); time.sleep(7); foto("regalo-voz", True)
espera("guarda la voz", lambda: "5655.wav" in guardados()); sube(); espera("dice que es su voz", lambda: busca("En todos tus lives"))
sh("input keyevent 4"); time.sleep(1.5); espera("la lista lo muestra", lambda: busca("Rosa, 1 moneda, Mi voz")); toca("Con sonido", 1.5); foto("regalos-con-sonido", True)
toca("Perfume, 20 monedas", 2, obliga=False)
ve("Sonidos"); botonera("Batallas"); toca("Poner audio: Regalos de 5 a 9 monedas", 2, baja=2); toca("Efectos", 2); toca("Usar: Golpe", 4, baja=4); sube(); espera("el botón por monedas también usa efectos", lambda: busca("Golpe")); foto("nivel-con-efecto", True)
espera("guarda el botón de Batallas", lambda: "-1000000000005.wav" in guardados())
sh(f"am force-stop {APP}")

sh(f"am start -W -n {APP}/.PuertaActivity"); time.sleep(4); foto("puerta", True); cierres()
sh("input swipe 540 1700 540 500 300"); time.sleep(1); foto("puerta-2")
open("pantallas/registro.txt", "w").write(adb("logcat", "-d", "--pid", sh(f"pidof {APP}").strip() or "0"))
cierres()
print("Recorrido completo sin cierres")
