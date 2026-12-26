"""Prueba Pocket TTS en español con grabaciones de voluntarios latinos. Deja las muestras en el registro."""
import base64, csv, glob, io, json, os, subprocess, sys, time, urllib.request, zipfile
import numpy as np, soundfile as sf
from huggingface_hub import HfApi, snapshot_download

REPO = "sunpebble/voices"
print("ARCHIVOS", [(s.rfilename, s.size) for s in HfApi().model_info(REPO, files_metadata=True).siblings if s.rfilename.startswith("es/") or "/" not in s.rfilename])
base = snapshot_download(REPO, allow_patterns=["es/*", "es/**", "*.md", "LICENSE*"])
for f in glob.glob(base + "/*.md") + glob.glob(base + "/es/*.md"): print("LEEME", f, open(f).read()[:6000])
E_ = base + "/es/"
for r, _, fs in os.walk(E_): print("DIR", r[len(base):], fs)

def baja(u, d):
    for h in ("https://openslr.trmal.net/resources/73/", "https://us.openslr.org/resources/73/", "https://www.openslr.org/resources/73/"):
        try:
            print("bajando", h + u, flush=True); subprocess.run(["curl", "-sSfL", "--max-time", "500", "-o", d, h + u], check=True); return True
        except Exception as e: print("no", e)
    return False

voces = {}
for sexo in ("female", "male"):
    if not baja(f"es_pe_{sexo}.zip", f"/tmp/{sexo}.zip") or not baja(f"line_index_{sexo}.tsv", f"/tmp/{sexo}.tsv"): continue
    texto = {r[0].strip(): r[1].strip() for r in csv.reader(open(f"/tmp/{sexo}.tsv", encoding="utf8"), delimiter="\t") if len(r) > 1}
    z = zipfile.ZipFile(f"/tmp/{sexo}.zip"); por = {}
    for n in z.namelist():
        if n.endswith(".wav"):
            i = os.path.basename(n)[:-4]; por.setdefault("_".join(i.split("_")[:2]), []).append((n, i))
    print(sexo, {k: len(v) for k, v in por.items()})
    for k, v in sorted(por.items()):
        cand = []
        for n, i in v[:120]:
            x, hz = sf.read(io.BytesIO(z.read(n)))
            if x.ndim > 1: x = x.mean(1)
            d = len(x) / hz; m = np.abs(x); ruido = np.percentile(m, 10); voz = np.percentile(m, 95)
            if 5 <= d <= 11 and voz > .02: cand.append((20 * np.log10(voz / max(ruido, 1e-6)), i, x, hz))
        if cand:
            cand.sort(key=lambda c: -c[0]); snr, i, x, hz = cand[0]; voces[k] = (x.astype("float32"), hz, texto.get(i, ""), snr); print("REF", k, i, round(len(x) / hz, 1), "s", round(snr), "dB", texto.get(i, ""))
for f in glob.glob(E_ + "**/*.wav", recursive=True):
    x, hz = sf.read(f, dtype="float32"); voces["inc_" + os.path.basename(f)[:-4]] = (x if x.ndim == 1 else x.mean(1), hz, "", 0)

import sherpa_onnx
def halla(p): return (glob.glob(E_ + p) + glob.glob(E_ + "**/" + p, recursive=True) + [""])[0]
print("sherpa", sherpa_onnx.__version__)
cfg = sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(pocket=sherpa_onnx.OfflineTtsPocketModelConfig(
    lm_flow=halla("lm_flow*.onnx"), lm_main=halla("lm_main*.onnx"), encoder=halla("encoder*.onnx"), decoder=halla("decoder*.onnx"),
    text_conditioner=halla("text_conditioner*.onnx"), vocab_json=halla("vocab.json"), token_scores_json=halla("token_scores.json")), num_threads=2, provider="cpu"))
tts = sherpa_onnx.OfflineTts(cfg)
FRASES = {"a": "Rosa dice: ¡qué bonito está tu live, muchas felicidades!", "b": "¡Vamos, Carlos! ¡Cinco minutos más y ganamos la batalla!", "c": "Hoy fue un día difícil, la extraño muchísimo.", "d": "¿A qué hora empieza el concierto en la plaza?"}
os.makedirs("/tmp/m", exist_ok=True)
def sale(n, x, hz):
    sf.write(f"/tmp/m/{n}.wav", x, hz); subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", f"/tmp/m/{n}.wav", "-ac", "1", "-b:a", "48k", f"/tmp/m/{n}.mp3"], check=True)
    b = base64.b64encode(open(f"/tmp/m/{n}.mp3", "rb").read()).decode()
    for i in range(0, len(b), 3000): print("AUD", n, b[i:i + 3000])
if not any(True for _ in [0] if subprocess.run(["which", "ffmpeg"], capture_output=True).returncode == 0): subprocess.run("sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg", shell=True)
for k, (x, hz, t, s) in sorted(voces.items()):
    sale("ref_" + k, x, hz)
    for f, t in FRASES.items():
        g = sherpa_onnx.GenerationConfig(); g.reference_audio = x; g.reference_sample_rate = hz; g.num_steps = 4; g.speed = 1.0
        a0 = time.time(); a = tts.generate(t, g); d = len(a.samples) / a.sample_rate
        print("GEN", k, f, "dura %.2f tarda %.2f rtf %.2f" % (d, time.time() - a0, (time.time() - a0) / max(d, .01)), flush=True)
        sale(f"{k}_{f}", np.array(a.samples, dtype="float32"), a.sample_rate)
