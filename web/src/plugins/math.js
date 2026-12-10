// Fórmulas LaTeX como en Obsidian: $en línea$ y $$en bloque$$.
// Aquí solo se reconocen y se guardan como texto; KaTeX las dibuja después (math.js), y solo se
// carga si la nota tiene alguna.
//
// Reglas de $…$ (las de Pandoc, que sigue Obsidian): después del $ inicial no puede ir un espacio,
// antes del $ final tampoco, y después del final no puede ir un dígito. Así "cuesta $5 y $10" no
// es una fórmula. \$ es un $ normal.

export function mathPlugin(md) {
  md.inline.ruler.after('escape', 'math_inline', (state, silent) => {
    const src = state.src;
    const start = state.pos;
    if (src.charCodeAt(start) !== 0x24 /* $ */) return false;

    if (src.charCodeAt(start + 1) === 0x24) {
      // $$…$$ dentro de un párrafo: fórmula en bloque.
      const end = src.indexOf('$$', start + 2);
      if (end < 0 || src.slice(start + 2, end).trim() === '') return false;
      if (!silent) {
        const token = state.push('math_display', 'div', 0);
        token.content = src.slice(start + 2, end).trim();
      }
      state.pos = end + 2;
      return true;
    }

    if (/\s/.test(src[start + 1] ?? ' ')) return false;
    let end = start + 1;
    while ((end = src.indexOf('$', end)) >= 0) {
      if (src[end - 1] === '\\') {
        end++;
        continue;
      }
      if (/\s/.test(src[end - 1]) || /\d/.test(src[end + 1] ?? '')) return false;
      break;
    }
    if (end < 0 || end === start + 1) return false;

    if (!silent) {
      const token = state.push('math_inline', 'span', 0);
      token.content = src.slice(start + 1, end);
    }
    state.pos = end + 1;
    return true;
  });

  // Bloque que empieza con $$ en su propia línea y termina en la línea que acaba con $$.
  // Va antes que las demás reglas de bloque para que una línea "=" o "---" dentro de la fórmula
  // no se lea como encabezado, y puede empezar justo debajo de un párrafo o en una lista.
  md.block.ruler.before('table', 'math_block', (state, startLine, endLine, silent) => {
    if (state.sCount[startLine] - state.blkIndent >= 4) return false;
    const start = state.bMarks[startLine] + state.tShift[startLine];
    const firstLine = state.src.slice(start, state.eMarks[startLine]).trim();
    if (!firstLine.startsWith('$$')) return false;

    let content;
    let line = startLine;
    if (firstLine.length > 4 && firstLine.endsWith('$$')) {
      content = firstLine.slice(2, -2);
    } else {
      const lines = [firstLine.slice(2)];
      let closed = false;
      while (++line < endLine) {
        const text = state.src.slice(state.bMarks[line] + state.tShift[line], state.eMarks[line]);
        const trimmed = text.trimEnd();
        if (trimmed.endsWith('$$')) {
          lines.push(trimmed.slice(0, -2));
          closed = true;
          break;
        }
        lines.push(text);
      }
      if (!closed) return false;
      content = lines.join('\n');
    }
    if (silent) return true;

    const token = state.push('math_block', 'div', 0);
    token.content = content.trim();
    token.map = [startLine, line + 1];
    token.block = true;
    state.line = line + 1;
    return true;
  }, { alt: ['paragraph', 'reference', 'blockquote', 'list'] });

  const escape = md.utils.escapeHtml;
  md.renderer.rules.math_inline = (tokens, index) =>
    `<span class="math math-inline">${escape(tokens[index].content)}</span>`;
  md.renderer.rules.math_display = (tokens, index) =>
    `<span class="math math-block">${escape(tokens[index].content)}</span>`;
  md.renderer.rules.math_block = (tokens, index) =>
    `<div class="math math-block">${escape(tokens[index].content)}</div>\n`;
}
