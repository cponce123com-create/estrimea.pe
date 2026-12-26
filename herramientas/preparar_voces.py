#!/usr/bin/env python3
"""Descarga el motor y el modelo de voz, que son demasiado grandes para subirlos a GitHub desde la web.

Se ejecuta antes de compilar (el flujo de GitHub ya lo hace):  python3 herramientas/preparar_voces.py
Las versiones son fijas y cada archivo se compara con su huella: si algo cambió, se detiene.
"""
import hashlib, io, os, subprocess, sys, tarfile, urllib.request

DESTINO = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main")
HUELLAS = {
    "assets/voces/decoder.int8.onnx": "7affe623fe702d645319de1e6f05bea5def3a65920ff0e6135bdef6b4b7b413e",
    "assets/voces/lm_flow.int8.onnx": "ecb677bef7aea0bc8aa4af1c6e9cf1b00fc3a187bb6d7c1c9e8ebca1f3c6d458",
    "assets/voces/lm_main.int8.onnx": "2b35b4726a796566f44d8593c31c36741e2b3665c81d34ed9366dea7fd20daac",
    "assets/voces/text_conditioner.onnx": "717258e197e578b109962d645bc8ec3e17b7723193683d191b2fca3881323177",
    "assets/voces/token_scores.json": "1f79a4269f4715d97a5f9479f494cde5ad105c484ad6b03d09fb5aa3a8ea2c24",
    "assets/voces/vocab.json": "e9d81f1bceecfc1b19c08f44844f7c7f95b1fd1b6f72c7c50a20370d9cd7d1ce",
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
RAMA = "modelo-voz"                             # Pocket TTS en español, guardado en este mismo repositorio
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
    raiz = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    print("Trayendo el modelo de voz", flush=True)
    subprocess.run(["git", "-C", raiz, "fetch", "-q", "--depth", "1", "origin", RAMA], check=True)
    for ruta in HUELLAS:
        if ruta.startswith("assets/voces/"):
            guarda(ruta, subprocess.run(["git", "-C", raiz, "show", "FETCH_HEAD:es/" + ruta.split("/")[-1]], check=True, capture_output=True).stdout)


main()
