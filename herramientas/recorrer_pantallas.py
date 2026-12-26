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
    print("No encontré:", texto)
    if obliga:
        foto("falta-" + re.sub(r"\W+", "-", texto))
        sys.exit("Falta " + texto)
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
foto("live"); cierres()

toca("Voces"); foto("voces")
for _ in range(24):
    if not busca("Preparándolas"):
        break
    time.sleep(5)
foto("voces-listas", True)
for x in ("Triste", "Emocionada", "Con risa"): toca(x, 5, baja=2)
foto("emociones", True); toca("Configurar", 1, baja=3); foto("nube-pasos", True); sh("input swipe 540 1700 540 700 300"); time.sleep(1); foto("nube-llave", True)
toca("Escuchar Camila", 8, baja=4); foto("voz-suena")
sh("input swipe 540 500 540 2000 150"); sh("input swipe 540 500 540 2000 150"); sh("input swipe 540 500 540 2000 150"); time.sleep(1)

toca("Regalos", 15); foto("regalos")
toca("Poner audio: De 50 a 99 monedas", 4); foto("elegir-archivo")
sh("input keyevent 4"); time.sleep(2); cierres(); foto("editor-vacio")
sh("input keyevent 4"); time.sleep(1)

toca("Informes"); foto("informes")
sh("input swipe 540 1700 540 500 300"); time.sleep(1); foto("informes-2")
sh("input swipe 540 500 540 1900 200"); sh("input swipe 540 500 540 1900 200"); time.sleep(1)
toca("Voz: ", 2); foto("informes-voz"); sh("input keyevent 4"); time.sleep(1)
toca("Ajustes"); foto("ajustes")
toca("Exportar mi perfil", 4, baja=8); foto("exportar")
if toca("SAVE", 4, obliga=False) or toca("GUARDAR", 4, obliga=False):
    foto("exportado")
    print(sh("ls -la /sdcard/Download /sdcard/Documents"))
else:
    sh("input keyevent 4")
cierres()

# Un regalo con audio ya puesto, para abrir el editor con su dibujo.
sh(f"am force-stop {APP}")
with tempfile.TemporaryDirectory() as d:
    tono(d + "/a.wav")
    adb("push", d + "/a.wav", "/data/local/tmp/a.wav")
    open(d + "/p.xml", "w").write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n<string name=\"s_-100\">1500&#9;5200&#9;100&#9;1&#9;Cumbia de prueba</string>\n</map>\n")
    adb("push", d + "/p.xml", "/data/local/tmp/p.xml")
sh(f"mkdir -p {D}/files/regalos {D}/shared_prefs; cp /data/local/tmp/a.wav {D}/files/regalos/-100.wav; cp /data/local/tmp/a.wav {D}/files/regalos/-100.original; "
   f"cp /data/local/tmp/p.xml {D}/shared_prefs/sonidos_regalos.xml; chown -R $(stat -c %u:%g {D}) {D}/files {D}/shared_prefs; restorecon -R {D}")
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(6)
toca("Regalos", 4); foto("regalos-con-audio")
toca("De 100 monedas para arriba", 5); foto("editor")
toca("Acercar", 1); toca("Escuchar el corte", 1); foto("editor-suena"); time.sleep(3)
toca("Guardar", 4, baja=6); foto("guardado")

# Un live simulado y la ventana flotante.
sh(f"am force-stop {APP}")
servidor = subprocess.Popen([sys.executable, "herramientas/live_simulado.py"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
atexit.register(servidor.kill)
sh(f"echo http://10.0.2.2:8799 > {D}/files/pruebas.txt; chown $(stat -c %u:%g {D}) {D}/files/pruebas.txt; restorecon {D}/files/pruebas.txt")
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(8)
toca("@usuario", 1); sh("input text piateria.happyworld"); time.sleep(1); sh("input keyevent 4"); time.sleep(1)
toca("Leer este chat", 14); foto("live-conectado", True)
sh("input keyevent 3"); time.sleep(3); foto("burbuja", True)
sh("input tap 981 620"); time.sleep(4); foto("panel", True); cierres()
sh("input tap 540 1085")  # repetir el último mensaje: se resalta mientras suena
for i in range(5):
    time.sleep(0.5); foto(f"suena-{i}", True)
Y = 1380
sh(f"input tap 150 {Y}"); time.sleep(2); foto("panel-pausa", True); sh(f"input tap 150 {Y}"); time.sleep(1)
sh(f"input tap 773 {Y}"); time.sleep(5); foto("vuelve-cuenta", True); cierres()
if not busca("Usuario de TikTok"): sys.exit("El botón Cuenta no abrió la app")
sh("input keyevent 4"); sh("input keyevent 3"); time.sleep(2)
sh("input tap 981 620"); time.sleep(3); sh(f"input tap 929 {Y}"); time.sleep(5); foto("vuelve-ajustes", True); cierres()
if not busca("Qué se lee"): sys.exit("El botón Ajustes no abrió la app")


# Arrastrar la burbuja: ocultar abajo, volver, moverla de lado y cerrar arriba.
def servicio(): return "ServicioFlotante" in sh(f"dumpsys activity services {APP}")
def ventanas(): return len(re.findall(r"Window #\d+ Window\{\S+ \S+ " + re.escape(APP) + r"\}", sh("dumpsys window windows")))
def dedo(que, x, y): sh(f"input motionevent {que} {x} {y}"); time.sleep(0.15)
def espera(que, cumple):
    for _ in range(40):
        if cumple(): print("BIEN", que); return
        time.sleep(0.5)
    foto("falla", True); sys.exit("FALLA " + que)


def arrastra(y, nombre, x=540):
    dedo("DOWN", 981, 620); dedo("MOVE", 900, 700); dedo("MOVE", 700, 900); time.sleep(0.8); foto(nombre + "-1", True)
    dedo("MOVE", x, (y + 900) // 2); dedo("MOVE", x, y); time.sleep(0.5); foto(nombre + "-2", True)
    dedo("UP", x, y); time.sleep(0.7); foto(nombre + "-3", True); cierres()


sh("input keyevent 3"); time.sleep(6); foto("burbuja-clara", True)
espera("burbuja visible", lambda: ventanas() == 1)
arrastra(2150, "ocultar")
espera("sin burbuja", lambda: ventanas() == 0)
espera("sigue leyendo", servicio)
print(re.findall(r'"[^"]+" -> ', sh("dumpsys notification --noredact | grep -A40 'pkg=" + APP + "' | grep ' -> '")))
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(2); sh("input keyevent 3"); time.sleep(1)
espera("la burbuja vuelve", lambda: ventanas() == 1)
arrastra(30, "cerrar")
espera("sin burbuja", lambda: ventanas() == 0)
espera("servicio cerrado", lambda: not servicio())
espera("fuera de recientes", lambda: APP not in sh("dumpsys activity recents | grep 'Recent #'"))
espera("sin notificación", lambda: f"pkg={APP}" not in sh("dumpsys notification --noredact | sed -n '/Notification List/,/mAlertList/p'"))
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(3); toca("Leer este chat", 8); sh("input keyevent 3"); time.sleep(2)
espera("abre de nuevo después de cerrar", lambda: servicio() and ventanas() == 1)
sh("input swipe 981 620 150 1200 900"); time.sleep(2); foto("burbuja-izquierda", True)


# Una llamada, y después el celular cierra la app a la fuerza.
def titulo():
    t = sh("dumpsys notification --noredact")
    m = re.search(r"NotificationRecord\([^\n]*pkg=" + re.escape(APP) + r".*?android\.title=String \(([^)]*)\)", t, re.S)
    return m[1] if m else ""


espera("leyendo antes de la llamada", lambda: titulo() == "Leyendo el chat")
adb("emu", "gsm", "call", "5551234"); espera("calla al timbrar", lambda: titulo() == "En llamada")
adb("emu", "gsm", "accept", "5551234"); time.sleep(4); espera("calla durante la llamada", lambda: titulo() == "En llamada"); foto("en-llamada", True)
adb("emu", "gsm", "cancel", "5551234"); espera("sigue al colgar", lambda: titulo() == "Leyendo el chat")
sh("input keyevent 3"); time.sleep(3)
pid = sh(f"pidof {APP}").strip()
sh(f"kill -9 {pid}"); time.sleep(6)
for _ in range(5):
    if sh(f"pidof {APP}").strip(): break
    time.sleep(5)
espera("revive sola", lambda: sh(f"pidof {APP}").strip() not in ("", pid) and servicio() and ventanas() == 1)
espera("vuelve a leer", lambda: titulo() == "Leyendo el chat")
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(4)
toca("Tu celular cortó la lectura", 1, baja=3); foto("aviso-corte", True)
toca("Permitir que siga activa", 3, baja=2); foto("permiso-bateria", True)
toca("Allow", 3)
espera("sin límite de batería", lambda: APP in sh("dumpsys deviceidle whitelist"))
foto("bateria-lista", True)
sh("input swipe 540 600 540 2000 200"); sh("input swipe 540 600 540 2000 200"); time.sleep(1)
toca("Ajustes", 2); toca("Durante el live", 1, baja=5); foto("ajustes-live", True)
toca("Ver qué pasa con los datos", 2, baja=14); foto("privacidad", True); cierres()
sh(f"am force-stop {APP}")

# Batalla, votación y trivia con el live simulado.
def orden(t):
    open("/tmp/orden", "w").write(t)
    for _ in range(20):
        if not os.path.exists("/tmp/orden"): return
        time.sleep(0.5)
    sys.exit("FALLA el live simulado no respondió")


DICHO = "/tmp/dicho"
def sube():
    for _ in range(7): sh("input swipe 540 600 540 2000 120")
    time.sleep(1)


def abre_seccion(n):
    """Abre una sección de la pestaña Juegos, si estaba cerrada, y la deja a la vista."""
    sube()
    for _ in range(14):
        p = busca(f"{n}, cerrado")
        if p or busca(f"{n}, abierto"): break
        sh("input swipe 540 1600 540 900 300"); time.sleep(0.8)
    if p: sh(f"input tap {p[0]} {p[1]}"); time.sleep(1)
    p = busca(f"{n}, abierto")
    if not p: sys.exit(f"FALLA no se abrió la sección {n}")
    if p[1] > 700: sh(f"input swipe 540 {p[1]} 540 520 900"); time.sleep(1)
    cierres()
def sin_teclado():
    """«Atrás» cierra el teclado, pero si no está abierto cierra la app."""
    time.sleep(1)
    if "mInputShown=true" in sh("dumpsys input_method"): sh("input keyevent 4"); time.sleep(1)
def dijo(t): return os.path.exists(DICHO) and t in open(DICHO).read()


sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
# Voces por internet, con un Azure de mentira: primero una llave mala y después la buena.
toca("Voces", 2); toca("Configurar", 1, baja=4); toca("Llave de Azure", 1, baja=3); sh("input text " + "z" * 32); sin_teclado(); time.sleep(1)
toca("Comprobar y guardar", 2, baja=3); espera("rechaza una llave mala", lambda: busca("Azure no reconoce")); foto("nube-mala", True)
toca("Llave de Azure", 1); sh("input keyevent 123"); [sh("input keyevent " + " ".join(["67"] * 16)) for _ in range(3)]; sh("input text " + "k" * 32); sin_teclado(); time.sleep(1)
toca("Comprobar y guardar", 4, baja=3); sh("input swipe 540 1700 540 900 400"); time.sleep(1); espera("acepta la llave buena", lambda: busca("Este mes llevas") or busca("Perú")); foto("nube-lista", True)
toca("Escuchar Dalia", 4, baja=5); foto("nube-voces", True); espera("Dalia suena por internet", lambda: dijo("soy Dalia")); cierres()
if "k" * 32 in sh(f"cat {D}/files/*.txt"): sys.exit("FALLA la llave quedó en un archivo")
sh("input swipe 540 500 540 2000 150"); sh("input swipe 540 500 540 2000 150"); sh("input swipe 540 500 540 2000 150"); time.sleep(1)
toca("Live", 1); toca("Leer este chat", 12, baja=2)
espera("lee el chat por internet", lambda: dijo("Comentario número") or dijo("saludos desde La Merced"))
espera("pone la emoción", lambda: dijo('style="cheerful"') or dijo('style="excited"') or dijo('pitch="+'))
sube(); toca("Juegos", 2); foto("juegos", True)
# Respuestas automáticas, tipos de live, brindis, sorteo y apartados.
abre_seccion("Respuestas automáticas"); foto("respuestas", True)
toca("Respuesta: ¿De dónde eres? ¿Dónde estás?", 1, baja=2); sh("input text Tarma"); sin_teclado()
orden("chat|leysi|de donde eres"); espera("contesta de dónde es", lambda: dijo("Nos encontramos en Tarma"))
orden("chat|suki|que buen live"); espera("dice live en inglés", lambda: dijo("que buen laiv"))
sube(); toca("Live", 2); sube(); toca("Chupi Stream", 1, baja=3); foto("tipos", True); toca("Configurarlo", 2, baja=2); foto("chupi", True)
toca("Brindis", 1); espera("brinda", lambda: dijo("Salud"))
toca("Sorteo", 2); orden("chat|suki|yo"); espera("anota en el sorteo", lambda: busca("1 anotado")); foto("sorteo", True)
sh("input keyevent 3"); time.sleep(1.5); sh("input tap 97 1210"); time.sleep(3); sh(f"input tap 462 {Y}"); time.sleep(2); foto("panel-chupi", True)
sh(f"input tap 617 {Y}"); time.sleep(2); foto("panel-resumen", True); cierres()
sh(f"input tap 773 {Y}"); time.sleep(4); sin_teclado()
toca("Informes", 2); sh("input swipe 540 1800 540 300 200"); time.sleep(1); sh("input swipe 540 1800 540 300 200"); time.sleep(1); espera("el tablero de informes", lambda: busca("Viéndote ahora") or busca("Monedas")); foto("tablero", True)
sube(); toca("Regalos", 3); toca("Audios: Chupi Stream", 2, obliga=False); foto("regalos-chupi", True)
toca("Live", 2); sube(); toca("Venta", 1, baja=3); toca("Configurarlo", 2, baja=2); toca("Nuevo producto", 1); orden("chat|leysi|mio"); espera("aparta el producto", lambda: dijo("¡Apartado!")); foto("venta", True)
toca("Live", 2); sube(); toca("En la calle", 1, baja=3); toca("Configurarlo", 2, baja=2); foto("calle", True); toca("Ruleta", 1); espera("gira la ruleta", lambda: dijo("Gira la ruleta"))
toca("Live", 2); sube(); toca("Clásico", 1, baja=3); toca("Juegos", 2)
if dijo("monedas"): sys.exit("FALLA dijo las monedas en voz alta")
abre_seccion("Batallas")
orden("abre"); espera("empieza la batalla", lambda: busca("Empate 0 a 0")); time.sleep(2)
orden("chat|leysi|1"); orden("chat|pedro.a|2"); orden("marca|1500|400")
espera("marcador en la app", lambda: busca("Ganando 1")); foto("juegos-batalla", True)
orden("usa|2|5|111|Rosa"); espera("dice los guantes", lambda: dijo("usó los guantes"))
orden("usa|6|9|222|Zed"); time.sleep(3); toca("Juegos", 1)
abre_seccion("Potenciadores"); toca("Nombre: Multiplica los puntos de los regalos", 1, baja=2); sh("input text los%sguantazos"); sin_teclado(); time.sleep(1); foto("potenciadores-nombre", True)
orden("usa|2|5|222|Zed"); espera("dice el nombre nuevo", lambda: dijo("El otro lado usó los guantazos"))
open("/tmp/sin-cupo", "w").close(); orden("chat|leysi|Se acabó el cupo"); time.sleep(6); cierres(); toca("Voces", 2); foto("nube-sin-cupo", True); toca("Juegos", 1); os.remove("/tmp/sin-cupo")
for _ in range(5): sh("input swipe 540 500 540 2000 150")
time.sleep(1)
sh("input keyevent 3"); time.sleep(1.5); sh("input tap 97 1210"); time.sleep(3)  # la burbuja quedó a la izquierda
foto("panel-batalla", True)
sh(f"input tap 462 {Y}"); time.sleep(2); foto("panel-jugar", True)
orden("cierra"); time.sleep(3); foto("panel-final", True)
sh(f"input tap 773 {Y}"); time.sleep(4); toca("Juegos", 2); abre_seccion("Batallas"); foto("juegos-trivia", True)
espera("guarda la batalla", lambda: busca("ganaste 1"))
abre_seccion("Trivia"); toca("Una pregunta", 2, baja=2)
banco = dict(x.split(" = ", 1) for x in open("app/src/main/assets/trivia.txt", encoding="utf8").read().splitlines() if " = " in x and x[0] != "#")
hecha = [t for x in nodos() for t in banco if t in (x.get("text") or "")]
if not hecha: sys.exit("FALLA la trivia no está en marcha")
orden("chat|leysi|" + banco[hecha[0]].split(",")[0].strip())
espera("la trivia tiene ganador", lambda: any("Leysi" in t and t.rstrip().endswith("2") for t in ((x.get("text") or "") for x in nodos())))  # uno por la predicción y otro por la respuesta; foto("trivia-ganada", True)
abre_seccion("Votación"); toca("Empezar la votación", 2, baja=3); foto("juegos-votacion", True)
orden("chat|leysi|1"); orden("chat|suki|bailar"); espera("cuenta los votos", lambda: busca("1. bailar: 2")); cierres()
abre_seccion("Sonidos"); toca("Cuando ganamos", 3, baja=4); foto("sonido-batalla", True); sh("input keyevent 4")
if "batallas.txt" not in sh(f"ls {D}/files"): sys.exit("FALLA no guardó el registro de la batalla")
print("BIEN registro de la batalla", sh(f"wc -l {D}/files/batallas.txt"))
sh(f"am force-stop {APP}")

# Audios de fábrica: suena el de la app, se quita, vuelve, se cambia por uno propio y se exporta.
def lista_rosa():
    sh(f"am force-stop {APP}"); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
    toca("Regalos", 4); toca("Buscar regalo", 1); sh("input text Rosa"); time.sleep(1); sh("input keyevent 4"); time.sleep(2)


ROSA = "1 moneda · Fanfarria de prueba"
lista_rosa(); foto("fabrica-lista", True)
toca(ROSA, 5); foto("fabrica-editor", True)
espera("dice que viene con la app", lambda: busca("Viene con Estrimea"))
toca("Escuchar el corte", 1); cierres(); time.sleep(3)
toca("Quitar el audio", 2, baja=6); espera("queda sin audio", lambda: busca("Sin audio")); foto("fabrica-quitado", True)
toca("Volver al audio de Estrimea", 4, baja=6); espera("vuelve el de la app", lambda: busca("Viene con Estrimea"))
toca("Final −1 s", 1, baja=4); toca("Guardar", 4, baja=6); cierres()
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
toca("Regalos", 4); foto("audios-tuyos", True)
sh("rm -f /sdcard/Download/Audios*")
sh("input swipe 540 1600 540 900 400"); time.sleep(1)
toca("Exportar mis audios", 4, baja=2); toca("SAVE", 1); foto("audios-avance", True)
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

sh(f"am start -W -n {APP}/.PuertaActivity"); time.sleep(4); foto("puerta", True); cierres()
sh("input swipe 540 1700 540 500 300"); time.sleep(1); foto("puerta-2")
open("pantallas/registro.txt", "w").write(adb("logcat", "-d", "--pid", sh(f"pidof {APP}").strip() or "0"))
cierres()
print("Recorrido completo sin cierres")
