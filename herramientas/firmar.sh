#!/usr/bin/env bash
# Firma un APK con la llave definitiva y deja constancia de que reemplaza a la de pruebas,
# para que se instale encima de las versiones anteriores sin perder datos (desde Android 9).
# Uso: firmar.sh carpeta-de-firma entrada.apk salida.apk
# La carpeta tiene estrimea.p12, clave.txt, pruebas.keystore y cambio.bin. Nunca se sube al repositorio.
set -euo pipefail
F=$1; ENTRA=$2; SALE=$3
APKSIGNER=${APKSIGNER:-$(command -v apksigner || ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)}
# Las versiones nuevas de la herramienta reservan el cambio de llave para Android 13, salvo que se indique otra cosa.
DESDE=(); if "$APKSIGNER" sign --help 2>&1 | grep -q -- --rotation-min-sdk-version; then DESDE=(--rotation-min-sdk-version 28); fi
"$APKSIGNER" sign --min-sdk-version 26 "${DESDE[@]}" --v4-signing-enabled false --lineage "$F/cambio.bin" --out "$SALE" \
  --ks "$F/pruebas.keystore" --ks-pass pass:pruebas --key-pass pass:pruebas \
  --next-signer --ks "$F/estrimea.p12" --ks-type PKCS12 --ks-key-alias estrimea --ks-pass "file:$F/clave.txt" "$ENTRA"
"$APKSIGNER" verify --min-sdk-version 26 "$SALE"
echo "Firmado"
