#!/usr/bin/env bash
# Compila un APK de prueba en el Mac, firmado con la misma llave que las releases de GitHub,
# para que se instale encima de la app del teléfono. No sube nada a ningún sitio.
#
#   scripts/build-apk.sh           compila, y lo instala por USB o Wi-Fi si hay un teléfono conectado
#   scripts/build-apk.sh --serve   además lo sirve en la red local para descargarlo desde el teléfono
set -euo pipefail
cd "$(dirname "$0")/.."

export JAVA_HOME="${JAVA_HOME:-$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-$(brew --prefix)/share/android-commandlinetools}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

KEYDIR="$HOME/.config/printer-hub"
if [ -f "$KEYDIR/release.p12" ]; then
  # shellcheck source=/dev/null
  source "$KEYDIR/signing.env"
  export KEYSTORE_PATH="$KEYDIR/release.p12" KEYSTORE_PASSWORD KEY_ALIAS
else
  echo "Aviso: no está la llave en $KEYDIR; el APK no se podrá instalar encima de la app." >&2
fi

VERSION=$(grep '^version=' version.properties | cut -d= -f2)
SUFFIX="-test.$(git rev-parse --short HEAD)"
[ -n "$(git status --porcelain)" ] && SUFFIX="$SUFFIX-wip"
export VERSION_SUFFIX="$SUFFIX"

(cd web && npm ci --silent && npm test --silent)
./gradlew :core:test assembleRelease --quiet

mkdir -p builds
APK="builds/markdown-visor-$VERSION$SUFFIX.apk"
cp app/build/outputs/apk/release/app-release.apk "$APK"
echo
echo "APK de prueba: $APK"

if command -v adb >/dev/null && adb get-state >/dev/null 2>&1; then
  echo "Instalando en el teléfono conectado…"
  adb install -r "$APK"
fi

if [ "${1:-}" = "--serve" ]; then
  IP=$(ipconfig getifaddr en0 || ipconfig getifaddr en1)
  echo "Ábrelo desde el teléfono (misma Wi-Fi): http://$IP:8765/$(basename "$APK")"
  echo "Ctrl+C para parar."
  cd builds && python3 -m http.server 8765 --bind "$IP"
fi
