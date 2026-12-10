// %%Comentarios%% de Obsidian: no se muestran. Pueden ir dentro de una línea o abarcar varias
// (incluso varios párrafos). Dentro de bloques de código se dejan tal cual.

export function commentsPlugin(md) {
  // En línea: "%%...%%" dentro de un párrafo (puede cruzar saltos de línea simples).
  md.inline.ruler.before('emphasis', 'obsidian_comment', (state, silent) => {
    if (!state.src.startsWith('%%', state.pos)) return false;
    const end = state.src.indexOf('%%', state.pos + 2);
    if (end < 0) return false;
    state.pos = end + 2;
    return true;
  });

  // En bloque: una línea que empieza con "%%" y llega hasta la línea que cierra con "%%",
  // aunque haya líneas en blanco en medio. Va antes que las demás reglas de bloque para que lo
  // de dentro (tablas, "===", listas…) no se interprete.
  md.block.ruler.before('table', 'obsidian_comment_block', (state, startLine, endLine, silent) => {
    const start = state.bMarks[startLine] + state.tShift[startLine];
    const firstLine = state.src.slice(start, state.eMarks[startLine]);
    if (!firstLine.startsWith('%%')) return false;

    let line = startLine;
    let closed = firstLine.indexOf('%%', 2) >= 0;
    while (!closed && ++line < endLine) {
      const text = state.src.slice(state.bMarks[line] + state.tShift[line], state.eMarks[line]);
      closed = text.includes('%%');
    }
    if (!closed) return false;
    // Si el comentario cierra a mitad de línea y sigue texto, lo dejamos a la regla en línea.
    const lastText = state.src.slice(state.bMarks[line] + state.tShift[line], state.eMarks[line]);
    const closeAt = line === startLine ? lastText.indexOf('%%', 2) : lastText.indexOf('%%');
    if (lastText.slice(closeAt + 2).trim() !== '') return false;

    // No genera nada: el comentario simplemente desaparece.
    if (!silent) state.line = line + 1;
    return true;
  }, { alt: ['paragraph', 'reference', 'blockquote', 'list'] });
}
