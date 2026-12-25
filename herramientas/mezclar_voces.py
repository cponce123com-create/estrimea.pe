# Crea 14 voces nuevas mezclando de a dos las 10 de Supertonic 3 (mujer con mujer, hombre con hombre).
import numpy as np, struct, sys
ent, sal = sys.argv[1], sys.argv[2]
b = open(ent, 'rb').read(); n, a, c, d, e, g = struct.unpack('<6q', b[:48])
assert n == 10, 'archivo de voces inesperado'
f = np.frombuffer(b[48:], '<f4'); T = a * c
estilo, ritmo = f[:n*T].reshape(n, T), f[n*T:].reshape(n, e*g)
PARES = [(0,3),(1,4),(2,3),(0,4),(1,2),(2,4),(1,3), (5,7),(6,8),(7,9),(5,9),(6,7),(5,8),(7,8)]
E = [estilo] + [(estilo[i]+estilo[j])[None]/2 for i, j in PARES]
R = [ritmo] + [(ritmo[i]+ritmo[j])[None]/2 for i, j in PARES]
E, R = np.concatenate(E), np.concatenate(R)
open(sal, 'wb').write(struct.pack('<6q', len(E), a, c, len(E), e, g) + E.astype('<f4').tobytes() + R.astype('<f4').tobytes())
print(len(E), 'voces')
