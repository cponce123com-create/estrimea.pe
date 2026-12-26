#!/usr/bin/env python3
"""Calcula de antemano cómo es cada voz, para que el celular no cargue el codificador (40 MB, y unos 600 MB de memoria al usarlo).

Uso: python3 herramientas/calcular_voces.py CARPETA_DE_LA_RAMA_modelo-voz      (necesita onnx, onnxruntime, numpy y soundfile)
Deja voz_N.bin, que es la salida del codificador, y un encoder.onnx diminuto que solo le devuelve su forma: el motor
cree que le pasan una grabación, pero ya recibe la voz calculada.
"""
import os, sys
import numpy as np, onnx, onnxruntime, soundfile
from onnx import TensorProto as T, helper as h, numpy_helper

desde = sys.argv[1]
destino = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "voces")
s = onnxruntime.InferenceSession(os.path.join(desde, "es", "encoder.onnx"))
for i in range(8):
    x, hz = soundfile.read(os.path.join(desde, "peru", f"voz_{i}.wav"), dtype="float32")
    assert hz == 24000 and len(x) % 1920 == 0
    s.run(None, {"audio": x[None, None]})[0].astype("<f4").tofile(os.path.join(destino, f"voz_{i}.bin"))
g = h.make_graph([h.make_node("Reshape", ["audio", "forma"], ["latents"])], "voz_ya_calculada",
    [h.make_tensor_value_info("audio", T.FLOAT, [1, 1, "n"])], [h.make_tensor_value_info("latents", T.FLOAT, [1, "cuadros", 1024])],
    [numpy_helper.from_array(np.array([1, -1, 1024], dtype="int64"), "forma")])
onnx.save(h.make_model(g, opset_imports=[h.make_opsetid("", 18)], ir_version=9), os.path.join(destino, "encoder.onnx"))
