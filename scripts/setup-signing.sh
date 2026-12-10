#!/usr/bin/env bash
# Sube la llave de firma de Printer Hub a los secretos de GitHub de este repositorio, para que
# todos los APK que compila CI tengan la misma firma y se instalen como actualización del anterior.
# No crea ninguna llave: usa la que ya existe en ~/.config/printer-hub (la de scripts/setup-signing.sh
# de Printer Hub). Requiere `gh` con sesión iniciada.
#
#   scripts/setup-signing.sh [dueño/repo]
set -euo pipefail

REPO="${1:-KbzonZito/Markdown-Visor}"
DIR="$HOME/.config/printer-hub"

if [ ! -f "$DIR/release.p12" ] || [ ! -f "$DIR/signing.env" ]; then
  echo "No está la llave en $DIR (faltan release.p12 o signing.env)." >&2
  echo "Restáurala desde tu respaldo; no crees una nueva o la app instalada no se podrá actualizar." >&2
  exit 1
fi

# shellcheck source=/dev/null
source "$DIR/signing.env"
base64 < "$DIR/release.p12" | gh secret set KEYSTORE_BASE64 -R "$REPO"
gh secret set KEYSTORE_PASSWORD -R "$REPO" --body "$KEYSTORE_PASSWORD"
gh secret set KEY_ALIAS -R "$REPO" --body "$KEY_ALIAS"
echo "Secretos configurados en $REPO. Lanza una compilación nueva con: gh workflow run android.yml -R $REPO"
