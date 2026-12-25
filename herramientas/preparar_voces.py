#!/usr/bin/env python3
"""Descarga el motor y el modelo de voz, que son demasiado grandes para subirlos a GitHub desde la web.

Se ejecuta antes de compilar (el flujo de GitHub ya lo hace):  python3 herramientas/preparar_voces.py
Las versiones son fijas y cada archivo se compara con su huella: si algo cambió, se detiene.
"""
import base64, hashlib, io, json, os, re, sys, tarfile, urllib.request

DESTINO = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main")
HUELLAS = {
    "assets/voces/duration_predictor.onnx": "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db",
    "assets/voces/text_encoder.onnx": "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff",
    "assets/voces/tts.json": "42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09",
    "assets/voces/unicode_indexer.bin": "8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30",
    "assets/voces/vector_estimator.onnx": "20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd",
    "assets/voces/vocoder.onnx": "e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152",
    "jniLibs/arm64-v8a/libonnxruntime.so": "33847ad43bffe204699fd4a27f7f3603452a8cdaf2f9a44983a0bc31ffcf2da1",
    "jniLibs/arm64-v8a/libsherpa-onnx-jni.so": "f8a119221d34a0bd0f855118a512a3dcbd883a8c6b2db832fac589d2ea9efd3f",
    "jniLibs/armeabi-v7a/libonnxruntime.so": "7a8f17a707e52e0ac3a026be319272876d9eae61f4bb19585292772d785f7744",
    "jniLibs/armeabi-v7a/libsherpa-onnx-jni.so": "7067242e3b26f083758521b37de52adb259b15a1e2c1b94546b7936ff22ffdbb",
}
# Solo para probar en el emulador de Android, que usa procesador Intel. No va en el APK de los celulares.
if "--emulador" in sys.argv:
    HUELLAS.update({
        "jniLibs/x86_64/libonnxruntime.so": "087e84297cad64acb823c3d901d6e0cc934e91add7cdb20da802cd1c0bea5c3e",
        "jniLibs/x86_64/libsherpa-onnx-jni.so": "eff096090559b1eb0d830117a31753217a3fd77eb9ad1454152079bd194a50ae",
    })
MODELO = "@3sln/donki-lle-voice-multi"          # Supertonic 3, repartido en tres paquetes
MOTOR = ("@siteed/sherpa-onnx.rn", "3.0.0")     # sherpa-onnx 2.0.4 compilado para Android


def paquete(nombre, version):
    url = f"https://registry.npmjs.org/{nombre}/-/{nombre.split('/')[-1]}-{version}.tgz"
    print("Descargando", nombre, version, flush=True)
    with urllib.request.urlopen(url, timeout=300) as r:
        return tarfile.open(fileobj=io.BytesIO(r.read()), mode="r:gz")


def lee(t, ruta):
    return t.extractfile("package/" + ruta).read()


def guarda(ruta, datos):
    if hashlib.sha256(datos).hexdigest() != HUELLAS[ruta]:
        sys.exit(f"La huella de {ruta} no coincide. No se usa.")
    destino = os.path.join(DESTINO, ruta)
    os.makedirs(os.path.dirname(destino), exist_ok=True)
    with open(destino, "wb") as f:
        f.write(datos)
    print("  listo", ruta, len(datos))


def completo():
    for ruta, huella in HUELLAS.items():
        p = os.path.join(DESTINO, ruta)
        if not os.path.exists(p) or hashlib.sha256(open(p, "rb").read()).hexdigest() != huella:
            return False
    return True


def main():
    if completo():
        print("Las voces ya están preparadas.")
        return
    t = paquete(*MOTOR)
    for ruta in HUELLAS:
        if ruta.startswith("jniLibs/"):
            guarda(ruta, lee(t, "android/src/main/" + ruta))
    partes = {f"{MODELO}{s}@0.1.1": paquete(MODELO + s, "0.1.1") for s in ("", "-2", "-3")}
    indice = lee(partes[MODELO + "@0.1.1"], "voice.js").decode()
    archivos = json.loads(re.search(r"export default (\{.*\});?\s*$", indice, re.S).group(1))["files"]
    for ruta in HUELLAS:
        if ruta.startswith("assets/voces/"):
            datos = b""
            for p in archivos[ruta.split("/")[-1]]["parts"]:
                quien, dentro = re.match(r"(@3sln/[^@]+@0\.1\.1)/(.+)", p).groups()
                js = lee(partes[quien], dentro)
                datos += base64.b64decode(js[js.index(b'"') + 1:js.rindex(b'"')])
            guarda(ruta, datos)


main()
