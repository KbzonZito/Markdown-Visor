# Markdown Visor — Plan de desarrollo

Visor minimalista para Android que abre `.md` y `.txt` al instante desde **"Abrir con"** o **"Compartir"** y renderiza Markdown con el estilo y la sintaxis de Obsidian.

## 1. Objetivos y no-objetivos

**Objetivos**
- Abrir rápido: de tocar el archivo a ver el contenido renderizado en **< 500 ms** en un móvil medio (archivo típico de < 100 KB).
- Fidelidad con Obsidian: frontmatter como tabla de propiedades, callouts, `[[wikilinks]]`, `#tags`, checkboxes, tablas, Mermaid, LaTeX y código resaltado.
- Una sola interacción de escritura: **marcar o desmarcar checkboxes**, que se guarda en el archivo original.
- Funcionar **100 % offline**: todas las librerías van dentro del APK.

**No-objetivos** (para mantenerlo minimalista)
- No es un editor: no hay edición de texto libre.
- No hay sincronización, plugins de Obsidian, grafo ni búsqueda global en la bóveda.
- No hay cuentas ni telemetría.

## 2. Decisión técnica: WebView + markdown-it (no Markwon)

| Criterio | WebView + markdown-it | Markwon nativo |
|---|---|---|
| Mermaid | Sí, con **Pele** (el renderizador de Mermaid de Obsidian) | No existe; habría que usar una WebView igualmente |
| LaTeX | KaTeX completo | Extensión limitada (JLatexMath, lenta y con menos cobertura) |
| Callouts, wikilinks, tags | Plugins propios sencillos en JS | Plugins propios más costosos (spans, parsers) |
| Aspecto Obsidian | CSS directo (se pueden imitar sus variables) | Hay que recrear estilos con spans |
| Arranque | WebView en frío ~150–300 ms (mitigable) | Más rápido |

**Elegimos WebView + markdown-it.** Mermaid y KaTeX obligan a tener una WebView, así que hacerlo todo en ella da un solo motor de render, un solo CSS y la mayor fidelidad. El coste de arranque se compensa con:
1. Crear la WebView y leer el archivo **en paralelo** (el archivo se lee en un hilo de fondo mientras la WebView carga el HTML base).
2. Que el HTML y el JS sean locales y pequeños. Los diagramas y KaTeX se cargan **solo si el documento los usa** (carga diferida con `import()`). Para los diagramas usamos **Pele** en lugar de mermaid.js: pesa ~730 KB (~270 KB comprimido) frente a ~3 MB, y con `pele/lazy` cada tipo de diagrama se carga por separado.
3. Que el texto plano no pase por markdown-it: va directo a un `<pre>`.
4. Más adelante, un Baseline Profile para acelerar el arranque en frío del código Kotlin.

## 3. Arquitectura

```
Markdown-Visor/
├── app/                  App Android (Kotlin, una sola Activity)
│   └── src/main/assets/viewer/   ← salida compilada de web/ (no se edita a mano)
├── core/                 Lógica pura en Kotlin/JVM (tests sin SDK de Android)
│                         · cambiar checkboxes por número de línea
│                         · resolver wikilinks
│                         · detectar la codificación del texto
├── web/                  Renderizador: markdown-it + plugins, CSS estilo Obsidian
│   ├── src/plugins/      callouts, wikilinks, tags, tasks, frontmatter, …
│   ├── test/             tests con vitest (entrada .md → HTML esperado)
│   └── build.mjs         esbuild → app/src/main/assets/viewer/
├── docs/PLAN.md
└── .github/workflows/    CI: tests de web/ y core/, y compilación del APK
```

### Flujo de apertura

```
Intent (VIEW/SEND) ──► ViewerActivity
                         ├─ [hilo IO] leer URI → bytes → detectar codificación → String
                         └─ [hilo UI] WebView carga https://appassets.androidplatform.net/viewer/index.html
                                       │
                         ambos listos ─┴─► evaluateJavascript("render({text, mode, name, baseDir})")
                                                     │
                         JS ─► markdown-it ─► HTML ─► DOMPurify ─► DOM
                            └─ si hay ```mermaid → import('pele/lazy') ; si hay $…$ → import('katex')
```

### Puente JS ↔ Kotlin (mínimo)

| Dirección | Mensaje | Uso |
|---|---|---|
| Kotlin → JS | `render(payload)` | Contenido, modo (md/txt), tema y ajustes |
| JS → Kotlin | `onReady()` | La página base terminó de cargar |
| JS → Kotlin | `toggleTask(line, expectedText, checked)` | Guardar un checkbox |
| JS → Kotlin | `openLink(target)` | Wikilink, enlace relativo o URL externa |
| JS → Kotlin | `openTag(tag)` | Por ahora, copiar o mostrar el tag (sin búsqueda global) |

### Seguridad de la WebView
- Recursos locales servidos con `WebViewAssetLoader` (sin `file://`). `allowFileAccess` y `allowContentAccess` desactivados.
- `html: true` en markdown-it (Obsidian permite HTML), con **saneado por DOMPurify**.
- `shouldOverrideUrlLoading` intercepta toda navegación: las URL externas se abren en el navegador y los enlaces internos los resuelve Kotlin.
- Imágenes remotas: ajuste con valor por defecto "permitir" y opción de bloquearlas por privacidad.

## 4. Detalles de cada funcionalidad

### 4.1 Intent filters
- `ACTION_VIEW` con `text/markdown`, `text/x-markdown`, `text/plain` y `text/*`, para los esquemas `content` y `file`.
- `ACTION_VIEW` con `application/octet-stream` y un `pathPattern` `.*\.md`: muchos gestores de archivos envían los `.md` con ese MIME. Se valida en el dispositivo si este filtro hace que la app aparezca para demasiados archivos.
- `ACTION_SEND` con `text/*`, que acepta tanto `EXTRA_STREAM` (archivo) como `EXTRA_TEXT` (texto compartido desde otra app).
- El modo se elige por extensión o MIME (`.md`, `.markdown` y `.mdown` → Markdown; el resto → texto). Un botón permite **"Ver como Markdown / Ver como texto"**.

### 4.2 Lectura del archivo
- Se lee con `ContentResolver.openInputStream`. El nombre se obtiene con `OpenableColumns.DISPLAY_NAME`.
- Codificación: UTF-8, con o sin BOM. Si no es UTF-8 válido, se usa Windows-1252 como respaldo (habitual en `.txt` antiguos en español).
- Se conservan los finales de línea (LF o CRLF) para poder reescribir el archivo sin alterarlo.
- Archivos grandes (> 2 MB): en modo texto se renderiza por bloques. En modo Markdown se avisa y se ofrece verlo como texto.

### 4.3 Sintaxis Obsidian (plugins de markdown-it)

| Elemento | Implementación |
|---|---|
| Frontmatter YAML | Se separa antes de parsear y se lee con `js-yaml`. Se muestra como **tabla de propiedades** con listas como "chips", `tags` como tags, fechas y booleanos como checkbox de solo lectura. Si el YAML es inválido, se muestra como bloque de código. |
| Callouts | Plugin propio para `> [!tipo] Título`, con los 13 tipos de Obsidian y sus alias (note, abstract/summary/tldr, info, todo, tip/hint/important, success/check/done, question/help/faq, warning/caution/attention, failure/fail/missing, danger/error, bug, example, quote/cite). Los callouts plegables `[!tipo]+` y `[!tipo]-` usan `<details>`. Los tipos desconocidos se muestran como `note`. Admiten anidamiento. |
| `[[wikilinks]]` | Plugin propio para `[[Nota]]`, `[[Nota\|alias]]`, `[[Nota#Encabezado]]` y `[[#Encabezado]]`. Los enlaces a notas que no existen se muestran atenuados, como en Obsidian. |
| Embeds | `![[imagen.png]]` y `![[imagen.png\|300]]` (con ancho). `![[Nota]]` se muestra al principio como enlace con una tarjeta, y en la fase 6 opcionalmente se incrusta la nota. |
| `#tags` | Plugin propio. No se activa dentro de código, enlaces ni encabezados (`# Título`). Admite tags anidados (`#a/b`). |
| Checkboxes | Plugin propio basado en `token.map`: cada checkbox lleva `data-line` con su línea en el archivo original, sumando la longitud del frontmatter. Admite `[ ]`, `[x]` y `[X]`; los estados alternativos (`[/]`, `[-]`, `[>]`) se muestran con estilo pero no se cambian. |
| Tablas, tachado, autolinks | Incluidos en markdown-it (GFM) |
| `==resaltado==` | `markdown-it-mark` |
| Notas al pie | `markdown-it-footnote` |
| `%%comentarios%%` | Plugin propio que los oculta |
| Anclas de encabezados | `markdown-it-anchor`, para que funcionen `[[#Encabezado]]` y el índice |
| Código | `highlight.js` (núcleo y unos 30 lenguajes comunes), con tema claro y oscuro |
| Mermaid | Bloques ```` ```mermaid ```` renderizados con **[Pele](https://github.com/obsidianmd/pele)** (MIT, del equipo de Obsidian, el mismo motor que usa Obsidian). Soporta todos los tipos de diagrama de Mermaid 12.1, es síncrono y no tiene dependencias. Con `pele/lazy` solo se descarga el módulo del tipo de diagrama usado. Los colores salen de variables CSS (`--pele-*`) enlazadas a las del tema, así que el cambio claro/oscuro no obliga a volver a renderizar. Incluye zoom y desplazamiento para diagramas anchos. El SVG pasa por DOMPurify (opción `sanitize`). Si hay un error, se muestra el error y el código fuente. |
| LaTeX | `$…$` y `$$…$$` con KaTeX y `markdown-it-texmath` o un plugin equivalente. KaTeX y sus fuentes solo se cargan si el documento contiene `$`. |

### 4.4 Checkboxes que guardan el cambio
1. El usuario toca el checkbox y JS llama a `toggleTask(line, expectedLineText, checked)`.
2. Kotlin (`core`) vuelve a leer el archivo y comprueba que **la línea `line` sigue siendo `expectedLineText`**. Así se evita sobrescribir si el archivo cambió fuera de la app (por ejemplo, por la sincronización de Obsidian).
3. Solo se cambia el carácter dentro de `[ ]` de esa línea. Se conservan la codificación, el BOM y los finales de línea.
4. Se escribe con `openOutputStream(uri, "wt")`. Si el proveedor no da permiso de escritura (frecuente con `ACTION_VIEW`, que solo concede lectura):
   - Si el archivo está dentro de una carpeta ya autorizada (ver 4.5), se escribe a través de esa carpeta.
   - Si no, se revierte el checkbox y aparece un aviso: *"Este archivo es de solo lectura. Autoriza su carpeta para poder guardar."*, con un botón que abre el selector de carpeta.
5. Si la comprobación falla, se recarga el archivo y se avisa al usuario.

### 4.5 Wikilinks navegables: acceso a la carpeta
**La limitación de Android:** con "Abrir con" la app recibe un `content://` con permiso **solo para ese archivo**, no para los demás archivos de la carpeta. Por eso:
- **Carpetas autorizadas (SAF):** con `ACTION_OPEN_DOCUMENT_TREE` el usuario elige su bóveda una vez y el permiso se guarda con `takePersistableUriPermission`. Se pueden registrar varias bóvedas.
- **Relacionar el archivo abierto con una bóveda:** si el URI viene de `ExternalStorageProvider` (`primary:Notas/Vault/x.md`), se compara su document ID con el de las carpetas autorizadas. Si no se puede relacionar, al tocar el primer wikilink se pide autorizar la carpeta, una sola vez.
- **Resolución (regla de Obsidian):** primero la ruta exacta si el enlace la incluye; si no, la misma carpeta que la nota actual; si no, el archivo con ese nombre en cualquier lugar de la bóveda (y si hay varios, el de ruta más corta). Se mantiene un índice nombre → URI en memoria, construido en segundo plano y guardado en caché por bóveda.
- **Navegación:** pila interna de historial. El botón Atrás vuelve a la nota anterior, conservando la posición de scroll.
- **Imágenes locales:** `![[img.png]]` y `![](img/a.png)` se sirven a la WebView desde un `PathHandler` de `WebViewAssetLoader` (`/vault/…`) que lee de SAF.
- *Alternativa descartada por ahora:* el permiso `MANAGE_EXTERNAL_STORAGE` (acceso a todos los archivos). Es más cómodo, pero Google Play lo restringe. Se puede añadir como opción si la app solo se instala desde el APK.

### 4.6 Aspecto
- CSS inspirado en el tema por defecto de Obsidian, con variables equivalentes (`--background-primary`, `--text-normal`, `--interactive-accent`, …). Los estilos son propios, sin copiar los suyos.
- Modo claro y oscuro según el sistema, con opción de forzar uno. Tamaño de letra ajustable con pellizco o desde los ajustes.
- Interfaz nativa mínima: una barra superior con el nombre del archivo y un menú (buscar en la página, ver como texto, compartir, abrir con otra app, ajustes).

## 5. Fases de implementación

Cada fase termina con algo instalable y probado.

### Fase 0 — Esqueleto y CI ✔︎ (hecha)
- Proyecto Gradle (Kotlin, AGP actual, `minSdk 26`, `targetSdk 35`) con los módulos `app`, `core` y `web`.
- `ViewerActivity` con los intent filters, que lee el archivo y lo muestra **como texto plano** en la WebView.
- GitHub Actions que pasa los tests de `web/` (vitest) y de `core/` (JUnit) y compila el **APK release firmado con la llave de siempre** (ver sección 8). Cada push a `main` deja el APK como artefacto, y cada etiqueta `v*` publica una Release.
- `scripts/setup-signing.sh` para subir la llave a los secretos de este repositorio, y `scripts/build-apk.sh` para compilar en local con la misma firma.
- ✅ **Listo cuando:** desde un gestor de archivos, "Abrir con → Markdown Visor" abre un `.md` o un `.txt` y muestra su contenido.

### Fase 1 — Render Markdown básico y rápido ✔︎ (hecha)
- Bundle de `web/` con markdown-it, DOMPurify, tablas, tachado, autolinks, resaltado y notas al pie.
- CSS estilo Obsidian claro/oscuro. Lectura en paralelo con el arranque de la WebView.
- Detección de codificación, `ACTION_SEND` (archivo y texto) y conmutador md/txt.
- Enlaces externos al navegador. Medición del tiempo hasta el primer render (log y objetivo de < 500 ms).
- ✅ **Listo cuando:** un README típico se ve bien y abre en menos de medio segundo.

### Fase 2 — Sintaxis Obsidian ✔︎ (hecha)
- Frontmatter como tabla de propiedades, callouts (con plegado), `#tags`, `%%comentarios%%`, anclas de encabezados, resaltado de código y checkboxes **visuales** (todavía sin guardar).
- Tests de vitest por plugin, con casos límite: tag en encabezado, `#` dentro de código, callouts anidados.
- ✅ **Listo cuando:** una nota de prueba con toda la sintaxis se ve igual en lo esencial que en Obsidian.

### Fase 3 — Mermaid (Pele) y LaTeX ✔︎ (hecha)
- Carga diferida de Pele (`pele/lazy`, un módulo por tipo de diagrama) y de KaTeX.
- Variables `--pele-*` enlazadas al tema claro/oscuro, zoom en diagramas anchos y errores mostrados dentro del documento.
- Fórmulas dentro de los diagramas: el `MathResolver` de Pele se conecta a KaTeX.
- ✅ **Listo cuando:** un documento sin diagramas ni fórmulas no carga esas librerías, y uno con ellas las muestra bien.

### Fase 4 — Checkboxes que guardan ✔︎ (hecha)
- `core`: función pura `toggleTask(text, line, expected, checked)` con tests (CRLF, BOM, tareas en callouts y listas anidadas, desfase por frontmatter).
- Escritura con comprobación previa, manejo de archivos de solo lectura y aviso para autorizar la carpeta.
- ✅ **Listo cuando:** al marcar una tarea, el cambio se ve en Obsidian, y un archivo modificado por fuera no se sobrescribe.

### Fase 5 — Carpetas, wikilinks e imágenes locales ✔︎ (hecha)
- Gestión de carpetas autorizadas (SAF), índice de archivos, resolución de wikilinks (`core`, con tests), pila de navegación y embeds de imágenes.
- ✅ **Listo cuando:** dentro de una bóveda real se puede navegar de nota en nota con wikilinks y volver atrás.

### Fase 6 — Pulido y publicación — pulido ✔︎ (hecho); falta publicar la v1.0.0
- Ajustes: tema, tamaño de letra, imágenes remotas y fuente monoespaciada para `.txt`.
- Buscar en la página (`findAllAsync`), lista de archivos recientes, embeds de notas `![[Nota]]` y archivos grandes.
- Accesibilidad (TalkBack, contraste), R8/minify, Baseline Profile e icono definitivo.
- ✅ **Listo cuando:** la v1.0.0 está publicada en Releases, pesa menos de 8 MB y cumple el objetivo de arranque.

## 6. Estrategia de pruebas
- **web/**: vitest con fixtures `.md` → HTML; es lo que más cambia y se ejecuta sin Android.
- **core/**: JUnit en la JVM: checkboxes, resolución de wikilinks y codificación.
- **app/**: pruebas manuales en el dispositivo con una "bóveda de pruebas" en `samples/` que cubre toda la sintaxis. Más adelante, algún test instrumentado del flujo de intents.

## 7. Entorno de compilación
- Este contenedor tiene Java 21, Gradle y Node, y llega a Maven Central y a Google Maven, pero **no a `dl.google.com`**, de donde se descarga el SDK de Android. Aquí se pueden ejecutar los tests de `web/` y `core/`, pero no compilar el APK.
- El APK se compila y se firma en **GitHub Actions** (con los secretos de la llave) o en el Mac con `scripts/build-apk.sh`. Si hiciera falta compilar también aquí, habría que permitir `dl.google.com` en la red de este entorno.

## 8. Firma, versiones y releases (igual que el resto de las apps)

Para que cada versión se instale **encima** de la anterior al descargarla de GitHub, sin desinstalar ni perder ajustes ni carpetas autorizadas, Android exige tres cosas:

1. **El mismo `applicationId`**: `com.kbzonzito.markdownvisor`, que no cambia nunca aunque cambie el nombre visible.
2. **La misma firma**: la llave de siempre (`release.p12` en `~/.config/…` del Mac). Se usa el mismo esquema que Printer Hub y Bookloft:
   - Secretos del repositorio `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD` y `KEY_ALIAS`, que se suben una vez con `scripts/setup-signing.sh` (que usa `gh secret set`). El script **reutiliza la llave existente** y solo crea una nueva si no la encuentra.
   - En CI se restaura en `$RUNNER_TEMP/release.p12` y Gradle la lee de `KEYSTORE_PATH`. Si faltan los secretos, se compila igual con la llave debug y aparece un aviso: *"este APK no actualiza la app instalada"*.
   - `scripts/build-apk.sh` compila en el Mac con la misma llave y lo instala con `adb` si hay un teléfono conectado.
3. **Un `versionCode` mayor**: la versión vive en un solo lugar (`version.properties`, `MAJOR.MINOR.PATCH`) y `versionCode = mayor·10000 + menor·100 + parche`. Las compilaciones que no son release se marcan con `VERSION_SUFFIX` (`-dev.<run>` en CI, `-test.<commit>` en local).

**Releases:** la etiqueta `vX.Y.Z` tiene que coincidir con `version.properties` (CI lo comprueba). CI publica la Release con `markdown-visor-X.Y.Z.apk` y la parte correspondiente del `CHANGELOG.md`.

## 9. Decisiones abiertas (con valor por defecto)
| Tema | Por defecto | Alternativa |
|---|---|---|
| Nombre de la app / paquete | "Markdown Visor" / `com.kbzonzito.markdownvisor` (mismo estilo que `com.kbzonzito.printerhub`) | Otro nombre |
| `minSdk` | 26 (Android 8.0, ~97 % de dispositivos) | 24 |
| Distribución | APK propio (y Play Store más adelante) | Solo Play Store → descartar `MANAGE_EXTERNAL_STORAGE` |
| Imágenes remotas | Permitidas | Bloqueadas por defecto |
| Interfaz nativa | Views clásicas (APK pequeño) | Jetpack Compose |
