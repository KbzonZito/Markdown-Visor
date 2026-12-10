// #tags de Obsidian: letras, números, "_", "-" y "/" (tags anidados como #proyecto/visor),
// con al menos un carácter que no sea número (#2024 no es un tag). Tiene que ir al principio
// del texto o después de un espacio, así que no se confunde con "C#" ni con URL#ancla.
// Como es una regla en línea, no se aplica dentro de código ni en los "# Encabezados".

const TAG = /^#([\p{L}\p{N}\p{M}_\-/]+)/u;

export function tagsPlugin(md) {
  md.inline.ruler.push('obsidian_tag', (state, silent) => {
    if (state.src.charCodeAt(state.pos) !== 0x23 /* # */) return false;
    if (state.pos > 0 && !/\s/u.test(state.src[state.pos - 1])) return false;
    const match = TAG.exec(state.src.slice(state.pos));
    if (!match) return false;
    const name = match[1].replace(/\/+$/, '');
    if (!name || /^[\p{N}/]+$/u.test(name)) return false;

    if (!silent) {
      const token = state.push('obsidian_tag', '', 0);
      token.content = name;
    }
    state.pos += name.length + 1;
    return true;
  });

  md.renderer.rules.obsidian_tag = (tokens, index) => {
    const name = md.utils.escapeHtml(tokens[index].content);
    return `<a class="tag" data-tag="${name}">#${name}</a>`;
  };
}
