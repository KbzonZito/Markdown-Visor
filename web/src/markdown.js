// Configuración de markdown-it lo más parecida posible a la de Obsidian.
import MarkdownIt from 'markdown-it';
import anchor from 'markdown-it-anchor';
import footnote from 'markdown-it-footnote';
import mark from 'markdown-it-mark';
import { calloutsPlugin } from './plugins/callouts.js';
import { commentsPlugin } from './plugins/comments.js';
import { mathPlugin } from './plugins/math.js';
import { tagsPlugin } from './plugins/tags.js';
import { tasksPlugin } from './plugins/tasks.js';
import { wikilinksPlugin } from './plugins/wikilinks.js';

/**
 * Id de un encabezado: el texto en minúsculas, con guiones en vez de espacios y sin signos.
 * Conserva tildes y otros alfabetos para que los enlaces "#Canción" sigan funcionando.
 */
export function headingSlug(text) {
  return String(text)
    .trim()
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\p{M}\s_-]/gu, '')
    .replace(/\s+/g, '-');
}

export function createMarkdown() {
  const md = new MarkdownIt({
    // Obsidian permite HTML dentro de las notas; el resultado pasa por DOMPurify (sanitize.js).
    html: true,
    // URLs sueltas como enlaces, igual que Obsidian.
    linkify: true,
    // Obsidian muestra un salto de línea simple como salto (su ajuste "Strict line breaks"
    // viene desactivado).
    breaks: true,
    // Sin comillas tipográficas: Obsidian deja el texto tal cual.
    typographer: false,
  });
  // Tablas y ~~tachado~~ vienen incluidos en markdown-it.
  md.use(footnote)
    .use(mark)
    .use(commentsPlugin)
    .use(mathPlugin)
    .use(wikilinksPlugin)
    .use(calloutsPlugin)
    .use(tagsPlugin)
    .use(tasksPlugin)
    .use(anchor, { slugify: headingSlug, tabIndex: false });
  return md;
}

let shared;

/** lineOffset: líneas del archivo antes de text (el frontmatter), para los checkboxes. */
export function renderMarkdown(text, { lineOffset = 0 } = {}) {
  shared ??= createMarkdown();
  return shared.render(text, { lineOffset });
}
