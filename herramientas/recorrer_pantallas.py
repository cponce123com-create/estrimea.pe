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


ve("Voces"); foto("voces")
for _ in range(24):
    if not busca("Preparando las voces"): break
    time.sleep(5)
if busca("Preparando las voces"): sys.exit("FALLA las voces no terminaron de prepararse")
v = sh(f"ls {D}/files/voces"); print("Voces en el celular:", v.split())
if "vector_estimator" in v or "voz_7.bin" not in v or "listo_pocket" not in v: sys.exit("FALLA la copia de las voces")
if not busca("Escuchar Camila", ) and not toca("Escuchar Camila", 0, baja=4, obliga=False): sys.exit("FALLA no se usan las voces nuevas")
sube()
foto("voces-listas", True)
for x in ("Nada", "Mucha"): toca(x, 1); toca("Escuchar la emoción", 4)
for x in ("Camila", "Mateo", "Valeria", "Diego", "Lucía", "Bruno", "Daniela", "Renzo"): toca("Escuchar " + x, 7, baja=4)
foto("voz-suena", True); sube()
print("COSTO", [l.split("costo ")[1] for l in adb("logcat", "-d", "-s", "Dicho:I").splitlines() if "costo " in l]); print(sh(f"dumpsys meminfo {APP} | grep -E 'TOTAL PSS|Native Heap' | head -2"))
ve("Sonidos", espera=10); foto("botonera", True)
toca("Cambiar las monedas", 2); foto("montos", True); sh("input keyevent 4"); time.sleep(1)
if busca("¿Desde cuántas monedas?"): sh("input keyevent 4"); time.sleep(1)
botonera("En la calle"); foto("botonera-calle", True)
toca("Todos los regalos", 8, baja=2); foto("regalos", True)
print("REGALOS", [x.get("text") for x in nodos() if "del más barato" in (x.get("text") or "")])
for x in ("1 a 9", "10 a 99", "100 a 999", "1000 o más"):
    if x.startswith("100"): sh("input swipe 900 655 300 655 300"); time.sleep(1)
    toca(x, 4); foto("regalos-" + x.replace(" ", "-"), True); print("REGALOS", x, [y.get("text") for y in nodos() if "del más barato" in (y.get("text") or "")])
sh("input swipe 540 1500 540 500 250"); time.sleep(4); foto("regalos-baja", True); toca("Volver a la botonera", 1)
botonera("Clásico"); toca("Poner audio: Regalos de 50 a 99 monedas", 2, baja=2); foto("nivel-vacio", True); toca("Mi celular", 4); foto("elegir-archivo")
sh("input keyevent 4"); time.sleep(2); cierres(); espera("vuelve si se arrepiente", lambda: busca("Qué suena")); sh("input keyevent 4"); time.sleep(1)
ve("Más"); foto("mas", True)
for x in ("Trivia", "Votación", "Metas", "Respuestas", "Qué se lee", "Efectos", "Batallas", "Potenciadores", "Resumen", "Privacidad"):
    ve("Más", x); foto("mas-" + x.lower().replace(" ", "-"), True); cierres()
sh("input keyevent 4"); time.sleep(1)
if not busca("Mi perfil"): sys.exit("FALLA la flecha no vuelve a Más")
toca("Mi perfil", 1.5); foto("perfil", True)
toca("Exportar mi perfil", 4, baja=8)
if toca("SAVE", 4, obliga=False): foto("exportado"); print(sh("ls -la /sdcard/Download"))
else: sh("input keyevent 4")
cierres()
for x in ("Chupi Stream", "Venta", "En la calle", "Podio", "Batalla", "Clásico"):
    tipo(x); foto("tipo-" + x.lower().replace(" ", "-"), True); toca("Ajustar", 1.5, baja=2); foto("ajustar-" + x.lower().replace(" ", "-"), True)
ve("En vivo")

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
ve("Sonidos", espera=4); foto("botonera-con-audio", True)
toca("Regalos de 100 monedas o más", 3, baja=2); foto("nivel", True); toca("Recortar", 5, baja=1); foto("editor", True)
toca("Acercar", 1); toca("Escuchar el corte", 1); foto("editor-suena"); time.sleep(3)
toca("Guardar", 4, baja=6); foto("guardado")

# Un live simulado y la ventana flotante.
sh(f"am force-stop {APP}")
servidor = subprocess.Popen([sys.executable, "herramientas/live_simulado.py"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
atexit.register(servidor.kill)
sh(f"echo http://10.0.2.2:8799 > {D}/files/pruebas.txt; chown $(stat -c %u:%g {D}) {D}/files/pruebas.txt; restorecon {D}/files/pruebas.txt")
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(8)
toca("@usuario", 1); sh("input text piateria.happyworld"); time.sleep(1); sh("input keyevent 4"); time.sleep(1)
toca("Conectar", 14); foto("live-conectado", True); sh("input swipe 540 1600 540 600 300"); time.sleep(1); foto("live-chat", True)
sh("input keyevent 3"); time.sleep(3); foto("burbuja", True)
sh("input tap 981 620"); time.sleep(4); foto("panel", True); cierres()
sh("input tap 540 1085")  # repetir el último mensaje: se resalta mientras suena
for i in range(5):
    time.sleep(0.5); foto(f"suena-{i}", True)
# La ventana flotante no aparece en el árbol de la pantalla: sus botones se tocan por su lugar.
Y = 1380
PAUSA, SALTA, ACCIONES, RESUMEN, ABRIR = 166, 353, 540, 727, 914
def barra(x, espera=2): sh(f"input tap {x} {Y}"); time.sleep(espera); cierres()
barra(PAUSA); foto("panel-pausa", True); barra(PAUSA, 1)
barra(ACCIONES); foto("panel-acciones", True); barra(ACCIONES, 1)
barra(RESUMEN); foto("panel-resumen", True); barra(RESUMEN, 1)
barra(ABRIR, 5); foto("vuelve-app", True)
if not busca("Desconectar"): sys.exit("FALLA el botón Abrir app no abrió la app")
if os.environ.get("SOLO_PANTALLAS"): print("Recorrido corto sin cierres"); sys.exit(0)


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
sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(3); toca("Conectar", 8); sh("input keyevent 3"); time.sleep(2)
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


adb("logcat", "-c"); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
ve("En vivo"); sube(); foto("te-llaman", True); toca("Cómo quieres que te llamen", 1); sh("input text Carlitos"); time.sleep(1)
if "mInputShown=true" in sh("dumpsys input_method"): sh("input keyevent 4"); time.sleep(1)
ve("Más", "Efectos"); foto("efectos-iconos", True); toca("Últimos 30 segundos", 3, baja=3); foto("momento", True)
toca("Grabar mi voz", 3); foto("pide-microfono", True); toca("While using the app", 1, obliga=False); foto("grabando", True); time.sleep(6); foto("grabado", True)
if "-10202.wav" not in sh(f"ls {D}/files/regalos"): sys.exit("FALLA no guardó la voz: " + sh(f"ls {D}/files/regalos"))
toca("Cambiar", 2, baja=2); foto("biblioteca", True); toca("Usar: Latidos", 3, baja=3); foto("con-latidos", True)
toca("Cambiar", 2, baja=2); toca("Usar: Música de suspenso", 3, baja=3); foto("con-suspenso", True); sh("input keyevent 4"); time.sleep(2); foto("efectos-con-voz", True)
ve("En vivo"); sube(); toca("Conectar", 12, baja=1)
orden("chat|leysi|@piateria.happyworld hola"); aguanta("te llama por tu apodo", "le responde a Carlitos")
orden("abre|66"); aguanta("suena la fanfarria", "efecto Fanfarria alegre"); orden("marca|300|900"); orden("marca|1800|900"); time.sleep(12); orden("marca|1900|2500"); foto("batalla-corta", True)
aguanta("suena el suspenso", "efecto Música de suspenso"); aguanta("suena tu voz", "voz grabada -10202", 5); time.sleep(6); foto("recta-final", True); orden("cierra"); aguanta("suena el final", "La figura", 25)
print("DICHO", [x.split("Dicho")[1][3:110] for x in adb("logcat", "-d", "-s", "Dicho:I").splitlines()[-40:] if "Dicho" in x])
sh(f"am force-stop {APP}")
if os.environ.get("SOLO_MOMENTOS"): print("Momentos sin cierres"); sys.exit(0)

# Ventas: catálogo, respuestas, pedidos, preguntas sin responder, oferta y comercial.
def escribe(campo, t, baja=1):
    toca(campo, 1, baja=baja); sh("input text " + t.replace(" ", "%s")); time.sleep(0.8)
    if "mInputShown=true" in sh("dumpsys input_method"): sh("input keyevent 4"); time.sleep(1)


adb("logcat", "-c"); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
# Primero todo lo que se hace sin live: productos, datos del negocio, ensayo y comercial.
def abajo(): sh("input swipe 540 1600 540 900 300"); time.sleep(1)


ve("En vivo"); sube(); toca("Venta", 1.5); abajo(); foto("venta-inicio", True)
toca("Empezar", 1.5, baja=1); foto("negocio-inicio", True); toca("Comida", 1); escribe("Nombre del negocio", "Dulce Prueba", 0); escribe("Qué vendes", "postres hechos en casa", 0); foto("negocio-lleno", True)
if busca("WhatsApp"): sys.exit("FALLA pide demasiado la primera vez")
toca("Seguir con mis productos", 1.5, baja=1); foto("sin-productos", True); toca("Agregar producto", 1.5); foto("producto", True)
escribe("Marcianos", "Marcianos", 0); escribe("1.50", "1"); escribe("maracuyá, mango, papaya", "mango, papaya, fresa"); escribe("¿Cuántos tienes?", "5"); foto("producto-lleno", True)
toca("Guardar y agregar otro", 1.5, baja=1); espera("queda listo para otro producto", lambda: busca("Marcianos") and not busca("mango, papaya, fresa")); foto("producto-otro", True)
ve("En vivo"); toca("Catálogo", 1.5, baja=2); toca("Agregar varios de una vez", 1.5, baja=1); toca("Lista de productos", 1)
sh("input text Torta%s35:%sgrande%s40,chica"); sh("input keyevent 66"); sh("input text Chicha%s2.50")
MAS = ["Gaseosa", "Agua", "Galletas", "Helado", "Empanada", "Pan"]
for i, x in enumerate(MAS): sh("input keyevent 66"); sh(f"input text {x}%s{3 if i < 3 else i + 3}")
time.sleep(1); foto("varios", True)
if "mInputShown=true" in sh("dumpsys input_method"): sh("input keyevent 4"); time.sleep(1)
toca("Agregar", 1.5, baja=1); foto("catalogo", True)
toca("Editar Torta", 1.5, baja=1); escribe("Cuántos: chica", "2"); escribe("3 por 10, desde 12 a 8", "2 por 60"); foto("stock-por-opcion", True); toca("Guardar", 1.5, baja=1)
if not busca("quedan 2") or not busca("Combo: 2 por 60"): sys.exit("FALLA no guardó el stock por opción o el combo")
foto("catalogo-combo", True)
if not toca("Chicha", 0.5, baja=3, obliga=False): sys.exit("FALLA no agregó la lista")
ve("En vivo"); abajo(); foto("venta-lista", True); toca("Mi negocio", 1.5, baja=1); escribe("WhatsApp del negocio", "987654321"); escribe("San Ramón, Chanchamayo", "Tarma"); toca("Yape", 0.8); toca("Efectivo", 0.8); toca("A todo el Perú", 0.8, baja=1); foto("negocio", True)
if not busca("Puedes pagar con Yape o efectivo"): sys.exit("FALLA las formas de pago")
toca("Listo, ver mi catálogo", 8, baja=3); foto("cartel-sin-fotos", True); espera("arma el catálogo", lambda: busca("Página 1 del catálogo"))
# Fotos: el logo y un producto, con el selector de Android.
for x in ("marcianos.jpg", "logo.png"): adb("push", f"herramientas/fotos_prueba/{x}", f"/sdcard/Pictures/{x}"); time.sleep(1); sh("content call --uri content://media/ --method scan_volume --arg external_primary"); time.sleep(3)
def elige(cual):
    """Las fotos salen de la más nueva a la más vieja."""
    v = [x for x in nodos() if "taken on" in (x.get("content-desc") or "").lower()]
    if len(v) <= cual: foto("sin-selector", True); sys.exit("FALLA no salió el selector de fotos")
    a = list(map(int, re.findall(r"\d+", v[cual].get("bounds")))); sh(f"input tap {(a[0] + a[2]) // 2} {(a[1] + a[3]) // 2}"); time.sleep(4)
ve("En vivo"); toca("Mi negocio", 1.5, baja=2); toca("Logo, agregar", 4); foto("elige-foto", True); elige(0); espera("pone el logo", lambda: busca("Logo, cambiar"))
ve("En vivo"); toca("Catálogo", 1.5, baja=2); toca("Foto de Marcianos, agregar", 4); elige(1); espera("pone la foto del producto", lambda: busca("Foto de Marcianos, cambiar")); foto("catalogo-con-foto", True)
ve("En vivo"); toca("Carteles para compartir", 8, baja=2); toca("Color Rosado", 6); foto("cartel", True)
toca("Enviar imagen", 8); foto("enviar-imagen", True); sh("input keyevent 4"); time.sleep(2)
l = sorted(x for x in sh(f"run-as {APP} ls cache/catalogos").splitlines() if x.strip()); print("catálogo", l)
if not l or not l[0].startswith("Catalogo Dulce Prueba") or not l[0].endswith(".jpg"): sys.exit("FALLA las imágenes del catálogo")
for i, x in enumerate(l): saca("cache/catalogos/" + x.strip(), f"catalogo-{i + 1}.jpg")
toca("Enviar PDF", 8); foto("enviar-pdf", True); sh("input keyevent 4"); time.sleep(2)
if not saca("cache/catalogos/Catalogo Dulce Prueba.pdf", "catalogo.pdf").startswith(b"%PDF"): sys.exit("FALLA el PDF")
print("PDF", os.path.getsize("pantallas/catalogo.pdf"), subprocess.run("pdftoppm -v; pdfinfo pantallas/catalogo.pdf", shell=True, capture_output=True, text=True).stdout)
toca("Guardar en mi galería", 5, baja=9); espera("guarda en la galería", lambda: "Catalogo Dulce Prueba" in sh("ls /sdcard/Pictures/Estrimea"))
# Los otros dos carteles: la oferta y el aviso del live.
sube(); toca("Oferta", 6); escribe("Precio de oferta", "0.60", 0); escribe("Hasta cuándo", "Solo por hoy", 0); time.sleep(4); espera("arma el cartel de oferta", lambda: busca("Cartel de oferta")); foto("cartel-oferta", True)
toca("Enviar imagen", 8, baja=1); sh("input keyevent 4"); time.sleep(2); saca("cache/catalogos/Oferta Dulce Prueba.jpg", "oferta.jpg")
sube(); toca("Hoy en vivo", 5); toca("¿A qué hora?", 2); foto("elige-hora", True); toca("OK", 5); espera("pone la hora", lambda: busca("A las 8:00 p. m."))
toca("Mañana", 3); toca("Otro día", 2); toca("Next month", 2); toca("15", 1); foto("elige-dia", True); toca("OK", 5); foto("cartel-vivo", True); espera("escribe la fecha", lambda: busca("15 de enero")); toca("Mañana", 5); espera("arma el aviso del live", lambda: busca("Cartel del live"))
toca("Enviar imagen", 8, baja=1); sh("input keyevent 4"); time.sleep(2); saca("cache/catalogos/En vivo Dulce Prueba.jpg", "en-vivo.jpg")
toca("Hecho con Estrimea", 5, baja=4); foto("cartel-sin-firma", True); toca("Hecho con Estrimea", 3, baja=1)
ve("En vivo"); toca("Probar", 1.5, baja=2); toca("¿Qué tienes?", 4); espera("ensaya la lista", lambda: busca("Tenemos marcianos")); foto("probar", True)
toca("¿Cómo pago?", 3); espera("ensaya el pago", lambda: busca("Puedes pagar con Yape o efectivo")); toca("Quiero 2 marcianos de mango", 3); espera("ensaya un pedido", lambda: busca("Anotado, Rosa: dos marcianos de mango"))
escribe("Mensaje de prueba", "como se llama tu tienda?", 0); toca("Enviar", 3); espera("dice cómo se llama", lambda: busca("Esto es Dulce Prueba. Vendemos postres hechos en casa."))
escribe("Mensaje de prueba", "aceptan visa?", 0); toca("Enviar", 2); foto("probar-no-sabe", True); espera("avisa lo que no sabe", lambda: busca("No sabría contestar"))
ve("En vivo"); abajo(); toca("Comercial", 4, baja=1); foto("comercial-sin-live", True)
if busca("Primero"): sys.exit("FALLA el comercial no se puede escuchar sin live")
toca("Pedidos", 1.5, baja=1); foto("sin-pedidos", True)
if busca("Rosa"): sys.exit("FALLA el ensayo anotó un pedido de verdad")
ve("En vivo"); sube(); toca("Conectar", 14, baja=1)
orden("chat|leysi|que sabores tienes?"); aguanta("dice los sabores", "Tenemos marcianos")
orden("chat|suki|quiero 2 de mango"); aguanta("anota el pedido", "Anotado, suki: dos marcianos de mango. Son dos soles. ¡Solo quedan tres marcianos!")
if dijo("suki dice: quiero 2 de mango"): sys.exit("FALLA leyó el pedido además de anotarlo")
orden("chat|leysi|@piateria.happyworld hay de papaya?"); aguanta("contesta con arroba", "Sí, hay marcianos de papaya, a un sol")
orden("chat|leysi|aceptan visa?"); time.sleep(3); sh("input swipe 540 1600 540 900 300"); time.sleep(1); foto("venta-en-vivo", True)
toca("Preguntas", 1.5, baja=1); foto("preguntas", True); toca("Enseñar", 1.5); escribe("Escribe la respuesta", "Solo Yape y Plin", 0); foto("ensenar", True); toca("Guardar", 1.5); aguanta("contesta lo enseñado", "sobre tu pregunta: Solo Yape y Plin", 20)
time.sleep(31); orden("chat|suki|aceptan visa?"); aguanta("aprendió la respuesta", "Hola, suki. Solo Yape y Plin", 20)
ve("En vivo"); toca("Catálogo", 1.5, baja=2); foto("catalogo-stock", True)
if not busca("Quedan 3"): sys.exit("FALLA no descontó el stock")
orden("chat|leysi|quiero 4 de papaya"); aguanta("avisa que no alcanza", "Lo siento, Leysi. Solo quedan tres marcianos.", 30)
ve("En vivo"); toca("Mostrar", 1.5, baja=2); foto("mostrar", True); toca("Chicha", 2, baja=2); foto("mostrando", True); aguanta("anuncia lo que muestra", "¡Miren! Chicha a dos soles cincuenta. Para pedir, escriban: mío.", 30)
orden("chat|suki|cuanto cuesta?"); aguanta("el precio es de lo que se muestra", "Ahora mostramos chicha a dos soles cincuenta", 30)
orden("chat|leysi|mio"); aguanta("«mío» es lo que se muestra", "Anotado, Leysi: una chicha.", 30)
orden("chat|leysi|cuanto es mi pedido"); aguanta("dice cuánto va el pedido", "Llevas una chicha. Son dos soles cincuenta.", 30)
ve("En vivo"); toca("Pedidos", 1.5, baja=2); toca("Pagado, no", 1.5, obliga=False); foto("pedidos", True)
toca("Cierre de ventas", 1.5); foto("cierre", True); toca("Enviar la lista completa", 3); foto("cierre-enviar", True); sh("input keyevent 4"); time.sleep(1.5)
orden("chat|suki|quiero una torta chica"); aguanta("ofrece completar el combo", "Con una más, las dos te salen a sesenta soles.", 40)
orden("chat|leysi|quiero 2 tortas chicas"); aguanta("respeta el stock de cada opción", "Solo queda una torta chica.", 40)
orden("chat|suki|Ya te yapeé"); aguanta("anota el aviso de pago", "Gracias, suki. Revisamos tu pago", 40)
ve("En vivo"); toca("Pedidos", 1.5, baja=2); foto("por-confirmar", True); toca("Confirmar el pago de suki", 2); aguanta("agradece el pago confirmado", "¡Pago confirmado! Gracias por tu compra, suki.", 40); foto("confirmado", True)
ve("En vivo"); toca("Oferta", 1.5, baja=2); foto("oferta", True); toca("Lanzar la oferta", 2, baja=1); aguanta("lanza la oferta", "Oferta relámpago! Marcianos a sesenta céntimos", 20); foto("oferta-en-marcha", True)
ve("En vivo"); foto("oferta-arriba", True); sh("input swipe 540 1600 540 700 300"); time.sleep(1); toca("Comercial", 2, baja=2); aguanta("suena el comercial", "efecto Musiquita", 20)
faltan = [x for x in MAS + ["Marcianos", "Torta", "Chicha"] if x.lower() not in adb("logcat", "-d", "-s", "Dicho:I").lower().split("aprovechen! esto es")[-1].split("miren todo lo que hay")[-1]]
if faltan: sys.exit("FALLA el comercial no nombró: " + ", ".join(faltan))
print("BIEN el comercial nombra todos los productos")
sh("input keyevent 3"); time.sleep(3); sh("input swipe 981 620 150 1200 900"); time.sleep(1.5); sh("input tap 97 1210"); time.sleep(3); barra(ACCIONES); foto("panel-venta", True); sh("input tap 648 830"); time.sleep(2); foto("panel-mostrar", True); sh("input tap 290 900"); time.sleep(3); foto("panel-mostrando", True); barra(RESUMEN); foto("panel-venta-resumen", True)
print("DICHO", [x.split("Dicho")[1][3:200] for x in adb("logcat", "-d", "-s", "Dicho:I").splitlines() if "Dicho" in x and "costo" not in x and "Comentario" not in x][-40:])
sh(f"am force-stop {APP}")
if os.environ.get("SOLO_VENTAS"): print("Ventas sin cierres"); sys.exit(0)

# Rockola: elegir los MP3, probarlos, pedir con un regalo, la cola y poner una a mano.
CAN = "herramientas/canciones_prueba"
if not sh("ls /sdcard/Download").count("Luna"):
    for x in sorted(os.listdir(CAN)): adb("push", f"{CAN}/{x}", f"/sdcard/Download/{x}")
    sh("content call --uri content://media/ --method scan_volume --arg external_primary"); time.sleep(3)
adb("logcat", "-c"); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
tipo("Rockola"); abajo(); foto("rockola-vacia", True)
toca("Elegir mis canciones", 5, baja=1); foto("elegir-mp3", True)
p = busca("Luna llena") or busca("Luna")
if not p: toca("Show roots", 2, obliga=False); foto("raices", True); toca("Downloads", 3, obliga=False); p = busca("Luna")
if not p: foto("sin-archivos", True); sys.exit("FALLA el explorador no muestra las canciones")
sh(f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 900"); time.sleep(1.5)
for x in ("Rio_abajo", "AUD-2025", "roto"): toca(x, 1, baja=1)
foto("marcadas", True)
toca("Select" if busca("Select") else "Open", 6)
espera("copia las canciones y limpia los nombres", lambda: busca("Los Tonos - Luna llena") and busca("Las Ondas - Rio abajo") and busca("Trio Prueba - Cerro azul")); foto("canciones", True)
def sonando(): return "state:started" in "".join(l for l in sh("dumpsys audio").splitlines() if "type:android.media.MediaPlayer" in l and "state:started" in l)
toca("Trio Prueba - Cerro azul", 3); espera("se escucha sin live", sonando); foto("escuchando", True); toca("Trio Prueba - Cerro azul", 2); espera("se calla al tocarla otra vez", lambda: not sonando())
def cual(t):
    """El número que le tocó: el orden lo pone el explorador."""
    return next(i for i in range(1, 4) if busca(f"{i}. {t}"))

rio, cerro = cual("Las Ondas - Rio abajo"), cual("Trio Prueba - Cerro azul"); LETRAS = ["", "uno", "dos", "tres"]
toca("Editar Los Tonos", 1.5); foto("editar-cancion", True); toca("Cancelar", 1)
ve("En vivo"); abajo(); foto("rockola-lista", True); toca("Ajustar", 1.5, baja=1); foto("rockola-ajustar", True)
ve("En vivo"); sube(); toca("Conectar", 14, baja=1)
UNO = "del uno al tres."
orden("regalo|suki|5658|Perfume|20"); aguanta("agradece y explica cómo pedir", "suki, escribe el número de tu canción, " + UNO)
if not dijo("suki regaló un Perfume. ¡Muchas gracias! suki, escribe"): sys.exit("FALLA el orden de las gracias")
orden(f"chat|suki|la {rio} porfa"); aguanta("suena la que pidió", f"Ahora suena la {LETRAS[rio]}, Las Ondas, Rio abajo. La pidió suki.", 30); espera("sale música", sonando)
orden("regalo|leysi|5879|Rosquilla|30"); time.sleep(2); orden("chat|leysi|luna llena"); aguanta("pide por el nombre y queda en la cola", "Los Tonos, Luna llena. Es la siguiente.", 30)
ve("En vivo"); foto("rockola-en-vivo", True); toca("Cola", 1.5, baja=1); foto("cola", True)
sh("input keyevent 3"); time.sleep(2); sh("input swipe 981 620 150 1200 900"); time.sleep(1.5); sh("input tap 97 1210"); time.sleep(3); barra(ACCIONES); foto("panel-rockola", True)
aguanta("al terminar empieza la otra", "Los Tonos, Luna llena. La pidió Leysi.", 100); aguanta("avisa que se acabó la cola", "Se acabó la cola. ¿Quién pide la siguiente? Envía un Perfume o una Rosquilla.", 60)
barra(ABRIR, 4); ve("En vivo"); toca("Canciones", 1.5, baja=2); toca("Trio Prueba - Cerro azul", 3); aguanta("quien transmite pone una", "Ahora suena Trio Prueba, Cerro azul.", 20); espera("sale música", sonando)
ve("En vivo"); toca("Pausar canción", 2, baja=2); espera("pausa la música", lambda: not sonando()); toca("Seguir canción", 2, baja=2); espera("sigue la música", sonando); toca("Siguiente", 2, baja=2); espera("la salta", lambda: not sonando())
toca("Invitar", 2, baja=2); aguanta("invita a pedir", "¡La rockola está abierta! Para pedir una canción, envía un Perfume o una Rosquilla", 20)
print("DICHO", [x.split("Dicho")[1][3:200] for x in adb("logcat", "-d", "-s", "Dicho:I").splitlines() if "Dicho" in x and "costo" not in x and "Comentario" not in x][-30:])
sh(f"am force-stop {APP}")
if os.environ.get("SOLO_ROCKOLA"): print("Rockola sin cierres"); sys.exit(0)

# Batalla, votación y trivia con el live simulado.


def sin_teclado():
    """«Atrás» cierra el teclado, pero si no está abierto cierra la app."""
    time.sleep(1)
    if "mInputShown=true" in sh("dumpsys input_method"): sh("input keyevent 4"); time.sleep(1)


sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(5)
toca("Conectar", 12, baja=1)
espera("lee el chat", lambda: dijo("Comentario número") or dijo("saludos desde La Merced"))
# Respuestas automáticas, tipos de live, brindis, sorteo y apartados.
ve("Más", "Respuestas"); toca("Respuesta: ¿De dónde eres? ¿Dónde estás?", 1, baja=2); sh("input text Tarma"); sin_teclado()
orden("chat|leysi|de donde eres"); espera("contesta de dónde es", lambda: dijo("Nos encontramos en Tarma"))
orden("chat|suki|que buen live"); espera("dice live en inglés", lambda: dijo("que buen laiv"))
tipo("Chupi Stream"); toca("Brindis", 1, baja=1); espera("brinda", lambda: dijo("Salud"))
toca("Ajustar", 1.5, baja=2); toca("Los que escriban", 1.5, baja=5); ve("En vivo"); sube()
toca("Sorteo", 2, baja=1); orden("chat|suki|yo"); espera("anota en el sorteo", lambda: busca("1 anotado")); foto("sorteo", True)
# Sorteo entre todos los que están: los nombra, gira la ruleta y sale el ganador.
sh("input swipe 981 620 150 1200 900"); time.sleep(1.5)  # la burbuja tapa el botón de la derecha
tipo("Clásico"); toca("Ajustar", 1.5, baja=2)
toca("Todos los que están", 1.5, baja=5); foto("ajustar-sorteo", True); ve("En vivo"); sube(); toca("Sorteo", 1, baja=1)
aguanta("anuncia el sorteo entre todos", "¡Hay sorteo entre todos los que están"); sube(); foto("sorteando", True)
aguanta("suena la ruleta", "efecto Ruleta", 120); aguanta("dice quién ganó", "¡Felicidades, ", 60); aguanta("la fanfarria sale con el nombre del ganador", "a su turno Victoria", 90); espera("muestra al ganador", lambda: busca("Sorteo: Ganó")); foto("sorteo-ganador", True)
# Fin del sorteo.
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
