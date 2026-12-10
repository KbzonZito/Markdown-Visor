# Changelog

Cambios de Markdown Visor. Las versiones siguen [versionado semántico](https://semver.org/lang/es/):
lo nuevo sube el número menor y los arreglos suben el de parche.

## [Sin publicar]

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
  - Listas de tareas con casillas, incluidos estados como `[/]` y `[-]` (aún no se guardan al tocarlas).
  - `%%comentarios%%` ocultos.
  - Colores en los bloques de código de unos 30 lenguajes.
- "Ver como texto" / "Ver como Markdown" en el menú.
- Los enlaces externos se abren en el navegador.
- Detecta la codificación (UTF-8, UTF-16 y Windows-1252 para `.txt` antiguos).
- Tema claro y oscuro según el sistema.
