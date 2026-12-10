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
- "Ver como texto" / "Ver como Markdown" en el menú.
- Los enlaces externos se abren en el navegador.
- Detecta la codificación (UTF-8, UTF-16 y Windows-1252 para `.txt` antiguos).
- Tema claro y oscuro según el sistema.
