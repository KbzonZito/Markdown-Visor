# Changelog

Cambios de Markdown Visor. Las versiones siguen [versionado semántico](https://semver.org/lang/es/):
lo nuevo sube el número menor y los arreglos suben el de parche.

## [Sin publicar]

## [1.1.0] - 2026-12-15

### Añadido
- La app está en inglés y en español: sigue el idioma del teléfono (español en cualquier
  variante, inglés en el resto). Desde Android 13 se puede elegir solo para esta app en
  Ajustes del sistema → Apps → Markdown Visor → Idioma.

## [1.0.0] - 2026-12-13

### Añadido
- Abre archivos `.md` y `.txt` desde "Abrir con" y desde "Compartir" (archivo o texto), y desde
  "Abrir archivo…" dentro de la app.
- Muestra el Markdown con formato al estilo de Obsidian: encabezados, listas, citas, tablas,
  ~~tachado~~, ==resaltado==, enlaces (también URLs sueltas), notas al pie, bloques de código,
  imágenes y HTML (sin scripts). Un salto de línea simple se respeta, como en Obsidian.
- Sintaxis de Obsidian:
  - El frontmatter se muestra como tabla de propiedades (tags, listas, casillas, enlaces).
  - Callouts con sus 13 tipos y alias, título propio, plegables (`[!tipo]-` / `[!tipo]+`) y anidados.
  - `#tags` (también anidados, como `#proyecto/visor`).
  - Listas de tareas con casillas, incluidos estados como `[/]` y `[-]`.
  - `%%comentarios%%` ocultos.
  - Colores en los bloques de código de unos 30 lenguajes.
- Diagramas Mermaid dibujados con Pele (el motor de Obsidian), con los colores del tema y zoom
  en los diagramas anchos. Si un diagrama tiene un error, se muestra el mensaje y su código.
- Fórmulas LaTeX con KaTeX: `$en línea$` y `$$en bloque$$` (también dentro de diagramas).
  Los precios como "$5 y $10" no se confunden con fórmulas.
- Pele, KaTeX y el resaltado de código solo se cargan si la nota los necesita.
- Las casillas de las tareas se pueden marcar y el cambio se guarda en el archivo. Solo cambia
  ese carácter: la codificación y los finales de línea quedan igual. Si el archivo cambió fuera
  de la app (por ejemplo, al sincronizar Obsidian), no se sobrescribe: se vuelve a cargar.
  Si la app que lo abrió no da permiso de escritura, se avisa y se puede abrir con
  "Abrir archivo…".
- Carpetas autorizadas: se autoriza la carpeta de la bóveda una sola vez (menú → Carpetas
  autorizadas, o cuando la app lo pide al tocar un enlace).
- `[[Wikilinks]]` navegables (con alias, `#encabezados` y rutas), enlaces Markdown relativos y
  `![[embeds]]`. Los que no existen se ven atenuados. El botón Atrás vuelve a la nota anterior,
  en la misma posición. Los archivos que no son notas (PDF…) se abren con otra app.
- Imágenes de la bóveda: `![[foto.png|300]]` y `![](adjuntos/foto.png)`.
- Si el archivo abierto está dentro de una carpeta autorizada, las tareas se guardan a través de
  ella aunque la app que lo abrió solo diera permiso de lectura.
- "Ver como texto" / "Ver como Markdown" en el menú.
- Los enlaces externos se abren en el navegador.
- Detecta la codificación (UTF-8, UTF-16 y Windows-1252 para `.txt` antiguos).
- Tema claro, oscuro o como el sistema (menú → Ajustes).
- `![[Nota]]` y `![[Nota#Sección]]` muestran la nota (o esa sección) dentro de la actual.
- Buscar en la nota, con contador y saltos entre coincidencias.
- Recientes: en la pantalla de inicio y en el menú. Guarda las notas de carpetas autorizadas y
  los archivos abiertos con "Abrir archivo…" (lo que llega con "Abrir con" trae un permiso
  temporal y no se puede volver a abrir más tarde).
- Ajustes: tamaño del texto (encima del tamaño de letra del sistema), bloquear las imágenes de
  internet y letra normal o monoespaciada para el texto plano.
- Si la nota cambia fuera de la app (por ejemplo, en Obsidian), se recarga al volver,
  en la misma posición.
- Los Markdown de más de 2 MB se abren como texto, para que abran rápido.
- APK más pequeño (R8) y arranque más rápido (perfil de arranque precompilado).
