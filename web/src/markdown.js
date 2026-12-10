// Configuración de markdown-it lo más parecida posible a la de Obsidian.
import MarkdownIt from 'markdown-it';
import footnote from 'markdown-it-footnote';
import mark from 'markdown-it-mark';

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
  md.use(footnote).use(mark);
  // Tablas y ~~tachado~~ vienen incluidos en markdown-it.
  return md;
}

let shared;

export function renderMarkdown(text) {
  shared ??= createMarkdown();
  return shared.render(text);
}
