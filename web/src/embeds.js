// ![[Nota]] y ![[Nota#Sección]]: la nota (o solo esa sección) dentro de la actual, como en Obsidian.
import { escapeHtml } from './escape.js';
import { splitFrontmatter } from './frontmatter.js';
import { headingSlug, renderMarkdown } from './markdown.js';

const HEADING = /^(#{1,6})[ \t]+(.*?)[ \t]*#*[ \t]*$/;
const FENCE = /^[ \t]{0,3}(`{3,}|~{3,})/;

/**
 * La sección que empieza en el encabezado [heading] y termina en el siguiente encabezado del mismo
 * nivel o superior. null si no existe. Ignora lo que parece encabezado dentro de bloques de código.
 */
export function extractSection(markdown, heading) {
  const lines = markdown.split(/\r\n|\r|\n/);
  const wanted = headingSlug(heading);
  let fence = null;
  let start = -1;
  let level = 0;
  for (let i = 0; i < lines.length; i++) {
    const fenceMatch = FENCE.exec(lines[i]);
    if (fenceMatch) {
      if (!fence) fence = fenceMatch[1][0];
      else if (fenceMatch[1][0] === fence) fence = null;
      continue;
    }
    if (fence) continue;
    const match = HEADING.exec(lines[i]);
    if (!match) continue;
    if (start < 0) {
      if (headingSlug(match[2]) === wanted) {
        start = i;
        level = match[1].length;
      }
    } else if (match[1].length <= level) {
      return lines.slice(start, i).join('\n');
    }
  }
  return start < 0 ? null : lines.slice(start).join('\n');
}

/** HTML de la nota incrustada: sin propiedades y con las casillas desactivadas (son de otro archivo). */
export function renderEmbed(target, markdown, sanitize = (html) => html) {
  const [path, ...rest] = target.split('#');
  const heading = rest.join('#').trim();
  const { body } = splitFrontmatter(markdown);
  const section = heading && !heading.startsWith('^') ? extractSection(body, heading) : null;
  const html = sanitize(renderMarkdown(section ?? body)).replace(
    /<input([^>]*class="task-list-item-checkbox"[^>]*)>/g,
    (input, attrs) => `<input${attrs.replace(/\sdata-line="[^"]*"/, '')} disabled>`,
  );
  const title = escapeHtml(path.trim().split('/').pop().replace(/\.md$/i, '') + (heading ? ` > ${heading}` : ''));
  return (
    `<div class="markdown-embed"><div class="markdown-embed-title">` +
    `<a class="internal-link" data-link="wiki" data-target="${escapeHtml(target)}" href="#">${title}</a></div>` +
    `<div class="markdown-embed-content markdown">${html}</div></div>`
  );
}
