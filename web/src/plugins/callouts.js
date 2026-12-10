// Callouts de Obsidian: una cita cuya primera línea es "[!tipo]" con título opcional.
//   > [!warning] Título con **markdown**
//   > Contenido
// "[!tipo]+" se muestra desplegado y "[!tipo]-" plegado (se pueden abrir y cerrar).
import { escapeHtml } from '../escape.js';
import { icon } from '../icons.js';

// Tipo canónico → ícono. Los colores están en style.css (por data-callout).
const TYPES = {
  note: 'pencil',
  abstract: 'clipboard-list',
  info: 'info',
  todo: 'circle-check',
  tip: 'flame',
  success: 'check',
  question: 'circle-help',
  warning: 'triangle-alert',
  failure: 'x',
  danger: 'zap',
  bug: 'bug',
  example: 'list',
  quote: 'quote',
};

const ALIASES = {
  summary: 'abstract',
  tldr: 'abstract',
  hint: 'tip',
  important: 'tip',
  check: 'success',
  done: 'success',
  help: 'question',
  faq: 'question',
  caution: 'warning',
  attention: 'warning',
  fail: 'failure',
  missing: 'failure',
  error: 'danger',
  cite: 'quote',
};

const HEADER = /^\[!([^\]\s|]+)(?:\|[^\]]*)?\]([+-]?)(?:[ \t]+(.*))?$/;

/** Tipo tal como lo escribió el autor → tipo canónico (los desconocidos se ven como "note"). */
export function calloutKind(rawType) {
  const type = rawType.toLowerCase();
  return TYPES[type] ? type : ALIASES[type] ?? 'note';
}

function defaultTitle(rawType) {
  return rawType.charAt(0).toUpperCase() + rawType.slice(1).toLowerCase();
}

export function calloutsPlugin(md) {
  md.core.ruler.after('block', 'obsidian_callouts', (state) => {
    const tokens = state.tokens;
    const stack = [];
    for (let i = 0; i < tokens.length; i++) {
      const token = tokens[i];
      if (token.type === 'blockquote_open') {
        stack.push(convertOpening(state, tokens, i));
        if (stack.at(-1)) i += 2; // saltar el título que acabamos de insertar
      } else if (token.type === 'blockquote_close') {
        const callout = stack.pop();
        if (callout) {
          const close = new state.Token('html_block', '', 0);
          close.content = callout.foldable ? '</div></details>\n' : '</div></div>\n';
          tokens[i] = close;
        }
      }
    }
  });
}

/** Si la cita en tokens[index] es un callout, la reemplaza por su cabecera y devuelve sus datos. */
function convertOpening(state, tokens, index) {
  const [paragraph, inline] = [tokens[index + 1], tokens[index + 2]];
  if (paragraph?.type !== 'paragraph_open' || inline?.type !== 'inline') return null;

  const newline = inline.content.indexOf('\n');
  const firstLine = newline < 0 ? inline.content : inline.content.slice(0, newline);
  const match = HEADER.exec(firstLine.trim());
  if (!match) return null;

  const [, rawType, fold, title] = match;
  const kind = calloutKind(rawType);
  const foldable = fold !== '';
  const dataType = rawType.toLowerCase().replace(/[^\p{L}\p{N}_-]/gu, '');

  const open = new state.Token('html_block', '', 0);
  const attrs = `class="callout" data-callout="${escapeHtml(dataType)}" data-kind="${kind}"`;
  const titleOpen = `<div class="callout-icon">${icon(TYPES[kind])}</div><div class="callout-title-inner">`;
  open.content = foldable
    ? `<details ${attrs}${fold === '+' ? ' open' : ''}><summary class="callout-title">${titleOpen}`
    : `<div ${attrs}><div class="callout-title">${titleOpen}`;
  open.map = tokens[index].map;

  const titleToken = new state.Token('inline', '', 0);
  titleToken.content = title?.trim() || defaultTitle(rawType);
  titleToken.map = inline.map;
  titleToken.children = [];

  const titleClose = new state.Token('html_block', '', 0);
  titleClose.content = foldable
    ? `</div><div class="callout-fold">${icon('chevron-down')}</div></summary><div class="callout-content">\n`
    : '</div></div><div class="callout-content">\n';

  // La primera línea del párrafo era la cabecera: se quita, y si no queda nada, el párrafo entero.
  const replaced = [open, titleToken, titleClose];
  if (newline < 0) {
    tokens.splice(index, 4, ...replaced); // blockquote_open, paragraph_open, inline, paragraph_close
  } else {
    inline.content = inline.content.slice(newline + 1);
    if (inline.map) inline.map = [inline.map[0] + 1, inline.map[1]];
    tokens.splice(index, 1, ...replaced);
  }
  return { foldable };
}
