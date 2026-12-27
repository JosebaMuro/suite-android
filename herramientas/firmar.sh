#!/bin/bash
# Firma con la clave del proyecto los APK de una versión provisional y los manda a publicar. Hace falta mientras la
# clave no esté en los secretos de GitHub (CLAVE_FIRMA_BASE64 y CLAVE_FIRMA_PASSWORD); con ellos, GitHub firma solo.
#
#   herramientas/firmar.sh v2.0.1 suite.jks archivo-con-la-contraseña
#
# Los deja en la rama «firmados». GitHub comprueba allí que llevan la firma de HUELLA_FIRMA y los pone en la versión.
# Con la clave de desarrollo (HUELLA_DESARROLLO) también, pero la versión se queda en provisional: sirve para
# que las provisionales se instalen unas encima de otras mientras se prueba.
set -e
V=$1; CLAVE=$(realpath "$2"); PASS=$(realpath "$3"); R=${REPO:-JosebaMuro/suite-android}
RAIZ=$(git -C "$(dirname "$0")" rev-parse --show-toplevel); H="$(cat "$RAIZ/HUELLA_FIRMA")\|$(cat "$RAIZ/HUELLA_DESARROLLO")"
git -C "$RAIZ" fetch -q origin main; [ "v$(git -C "$RAIZ" show origin/main:VERSION)" = "$V" ] || { echo "main no está en la $V"; exit 1; }
D=$(mktemp -d); cd "$D"
for u in $(gh api "repos/$R/releases/tags/$V" --jq '.assets[].browser_download_url' | grep -v '/Suite-datos-'); do curl -fsSL -O "$u"; done
sha256sum -c SHA256SUMS.txt > /dev/null
for a in *.apk; do
  apksigner sign --ks "$CLAVE" --ks-key-alias suite --ks-pass "file:$PASS" "$a"
  apksigner verify --print-certs "$a" | grep -qi "SHA-256 digest: \($H\)"
done
rm -f *.idsig
sha256sum $(ls | grep -v SHA256SUMS) > SHA256SUMS.txt
W=$(mktemp -d); git -C "$RAIZ" worktree add -q -f -B firmados "$W" origin/main
mkdir "$W/firmados"; cp *.apk SHA256SUMS.txt "$W/firmados/"
git -C "$W" add firmados; git -C "$W" commit -qm "APK de la $V firmados"; git -C "$W" push -qf origin firmados
git -C "$RAIZ" worktree remove --force "$W"
echo "Firmados y enviados. Cuando termine la tarea «Publicar los APK firmados», borra la rama: git push origin --delete firmados"
