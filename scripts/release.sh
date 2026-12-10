#!/usr/bin/env bash
# Publica una versión probada: fija la versión, pone fecha a su sección del CHANGELOG, hace
# commit, etiqueta y sube. GitHub Actions compila el APK firmado y crea la release.
#
#   scripts/release.sh 0.2.0
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:?Uso: scripts/release.sh MAJOR.MINOR.PATCH}"
[[ "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Versión inválida: $VERSION" >&2; exit 1; }
[ "$(git branch --show-current)" = main ] || { echo "Hay que estar en main" >&2; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "Hay cambios sin commitear" >&2; exit 1; }
git rev-parse "v$VERSION" >/dev/null 2>&1 && { echo "La versión v$VERSION ya existe" >&2; exit 1; }

# La sección [Sin publicar] pasa a ser la nota de esta versión.
NOTES=$(awk '/^## \[Sin publicar\]/{p=1; next} /^## /{p=0} p' CHANGELOG.md | grep -v '^\s*$' || true)
[ -n "$NOTES" ] || { echo "CHANGELOG.md no tiene nada en [Sin publicar]" >&2; exit 1; }

sed -i.bak -E "s/^version=.*/version=$VERSION/" version.properties && rm version.properties.bak
TODAY=$(date +%Y-%m-%d)
awk -v v="$VERSION" -v d="$TODAY" '
  /^## \[Sin publicar\]/ { print; print ""; print "## [" v "] - " d; next }
  { print }
' CHANGELOG.md > CHANGELOG.tmp && mv CHANGELOG.tmp CHANGELOG.md

git add version.properties CHANGELOG.md
git commit -m "Release v$VERSION"
git tag -a "v$VERSION" -m "Markdown Visor $VERSION"
git push origin main "v$VERSION"
echo "Publicado v$VERSION. GitHub Actions creará la release con el APK en unos minutos."
