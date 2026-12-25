#!/usr/bin/env bash
# Crea la llave definitiva a partir de la de pruebas. Se hace una sola vez en la vida de la app.
# Uso: crear_firma.sh carpeta-de-firma   (la carpeta ya debe tener pruebas.keystore)
set -euo pipefail
F=$1; umask 077
[ ! -e "$F/estrimea.p12" ] || { echo "Ya existe una llave en $F. No se reemplaza."; exit 1; }
APKSIGNER=${APKSIGNER:-$(command -v apksigner || ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)}
head -c 24 /dev/urandom | base64 | tr -d '+/=\n' > "$F/clave.txt"
keytool -genkeypair -keystore "$F/estrimea.p12" -storetype PKCS12 -alias estrimea -keyalg RSA -keysize 4096 -validity 18250 \
  -dname "CN=Estrimea" -storepass:file "$F/clave.txt" 2>/dev/null
"$APKSIGNER" rotate --out "$F/cambio.bin" --old-signer --ks "$F/pruebas.keystore" --ks-pass pass:pruebas --key-pass pass:pruebas \
  --new-signer --ks "$F/estrimea.p12" --ks-type PKCS12 --ks-key-alias estrimea --ks-pass "file:$F/clave.txt"
echo "Llave creada en $F"
