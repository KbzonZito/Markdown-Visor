# Markdown Visor

Visor minimalista de Markdown y texto plano para Android. Abre `.md` y `.txt` al instante desde
**Abrir con** o **Compartir** y los muestra con el estilo de Obsidian.

> En desarrollo. Plan y fases en [docs/PLAN.md](docs/PLAN.md).

## Instalar

Descarga el APK de la última versión en [Releases](https://github.com/KbzonZito/Markdown-Visor/releases)
y ábrelo en el teléfono. Las versiones nuevas se instalan encima de la anterior.

## Desarrollo

| Carpeta | Qué hay |
|---|---|
| `app/` | App Android (Kotlin, una sola pantalla con una WebView) |
| `core/` | Lógica pura en Kotlin (codificación, tipo de documento…); se prueba sin el SDK de Android |
| `web/` | Renderizador (JavaScript); se compila en `app/src/main/assets/viewer/` en cada build |

```sh
(cd web && npm ci && npm test)       # tests del renderizador
./gradlew -PcoreOnly :core:test      # tests de core (no necesita el SDK de Android)
scripts/build-apk.sh                 # APK de prueba firmado, en builds/ (lo instala si hay un teléfono)
```

### Firma

Los APK se firman con la llave de Printer Hub (`~/.config/printer-hub`) para que cada versión se
instale encima de la anterior. Para que GitHub Actions también la use, una sola vez:

```sh
scripts/setup-signing.sh
```

Sube la llave a los secretos `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD` y `KEY_ALIAS` del repositorio.

### Publicar una versión

Anota los cambios en `CHANGELOG.md` bajo `[Sin publicar]` y ejecuta `scripts/release.sh X.Y.Z` desde
`main`. GitHub Actions compila el APK firmado y crea la release.
