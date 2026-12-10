// Frontmatter YAML al principio del archivo, como en Obsidian: una línea "---" en la primera
// línea y otra "---" que la cierra. La fase 2 lo convierte en una tabla de propiedades.

const OPEN = /^---[ \t]*\r?\n/;
const CLOSE = /^---[ \t]*$/m;

/**
 * Devuelve { frontmatter, body, bodyLineOffset }. frontmatter es el YAML sin los delimitadores
 * (o null si no hay), y bodyLineOffset cuántas líneas del archivo hay antes de body: sirve para
 * traducir las líneas de markdown-it a las del archivo (checkboxes, fase 4).
 */
export function splitFrontmatter(text) {
  const open = OPEN.exec(text);
  if (!open) return { frontmatter: null, body: text, bodyLineOffset: 0 };
  const rest = text.slice(open[0].length);
  const close = CLOSE.exec(rest);
  if (!close) return { frontmatter: null, body: text, bodyLineOffset: 0 };

  const frontmatter = rest.slice(0, close.index).replace(/\r?\n$/, '');
  let bodyStart = close.index + close[0].length;
  if (rest.startsWith('\r\n', bodyStart)) bodyStart += 2;
  else if (rest[bodyStart] === '\n') bodyStart += 1;

  const consumed = open[0] + rest.slice(0, bodyStart);
  const bodyLineOffset = (consumed.match(/\n/g) ?? []).length;
  return { frontmatter, body: rest.slice(bodyStart), bodyLineOffset };
}
