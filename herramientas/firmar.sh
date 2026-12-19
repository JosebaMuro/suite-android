#!/bin/bash
# Firma con tu clave los APK de una versión ya publicada y los sustituye. Hace falta mientras la clave no esté
# en los secretos de GitHub (CLAVE_FIRMA_BASE64 y CLAVE_FIRMA_PASSWORD); con ellos, GitHub firma solo.
#
#   herramientas/firmar.sh v2.0.1 suite.jks archivo-con-la-contraseña
set -e
V=$1; CLAVE=$(realpath "$2"); PASS=$(realpath "$3"); R=${REPO:-JosebaMuro/suite-android}
D=$(mktemp -d); cd "$D"
for u in $(gh api "repos/$R/releases/tags/$V" --jq '.assets[].browser_download_url'); do curl -fsSL -O "$u"; done
sha256sum -c SHA256SUMS.txt > /dev/null
for a in *.apk; do
  apksigner sign --ks "$CLAVE" --ks-key-alias suite --ks-pass "file:$PASS" --key-pass "file:$PASS" "$a"
  apksigner verify "$a"
done
rm -f *.idsig
apksigner verify --print-certs *Agente.apk | grep "SHA-256"
sha256sum $(ls | grep -v SHA256SUMS) > SHA256SUMS.txt
gh release upload "$V" *.apk SHA256SUMS.txt --clobber -R "$R"
gh api -X PATCH "repos/$R/releases/$(gh api "repos/$R/releases/tags/$V" --jq .id)" -F prerelease=false -f make_latest=true --jq '.html_url'
