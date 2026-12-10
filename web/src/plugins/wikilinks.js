// [[Wikilinks]] y ![[embeds]] de Obsidian, y enlaces/imágenes Markdown con ruta relativa.
//
// Aquí solo se marcan con data-link ("wiki" o "path") y data-target; Android los resuelve
// dentro de la carpeta autorizada (links.js) y dice cuáles existen y de dónde cargar las imágenes.
//   [[Nota]]  [[Nota|alias]]  [[Nota#Encabezado]]  [[#Encabezado]]
//   ![[foto.png]]  ![[foto.png|300]]  ![[foto.png|300x200]]  ![[Otra nota]]

const IMAGE = /\.(png|jpe?g|gif|webp|svg|bmp|avif)$/i;
const SCHEME = /^[a-z][a-z0-9+.-]*:/i;

export const isImagePath = (path) => IMAGE.test(path.split('#')[0].split('|')[0].trim());

/** Una ruta relativa dentro de la bóveda (no una URL, ni un ancla de la misma nota). */
export const isRelativePath = (href) => !!href && !SCHEME.test(href) && !href.startsWith('#') && !href.startsWith('//');

/** "Nota#Encabezado|alias" → { target: "Nota#Encabezado", alias: "alias" }. "\|" separa (en tablas). */
export function splitWikilink(inner) {
  const match = /\\?\|/.exec(inner);
  if (!match) return { target: inner.trim(), alias: null };
  return { target: inner.slice(0, match.index).trim(), alias: inner.slice(match.index + match[0].length).trim() };
}

/** Texto visible de [[Nota#Encabezado]] sin alias: "Nota > Encabezado". */
export function wikilinkLabel(target) {
  if (target.startsWith('#')) return target.slice(1).replace(/^\^/, '');
  const [path, ...rest] = target.split('#');
  const name = path.replace(/\.md$/i, '');
  return rest.length ? `${name} > ${rest.join(' > ')}` : name;
}

export function wikilinksPlugin(md) {
  const escape = md.utils.escapeHtml;

  md.inline.ruler.before('link', 'wikilink', (state, silent) => {
    const src = state.src;
    let pos = state.pos;
    const embed = src.charCodeAt(pos) === 0x21; /* ! */
    if (embed) pos++;
    if (!src.startsWith('[[', pos)) return false;
    const end = src.indexOf(']]', pos + 2);
    if (end < 0) return false;
    const inner = src.slice(pos + 2, end);
    if (!inner.trim() || inner.includes('[[') || inner.includes('\n')) return false;

    if (!silent) {
      const token = state.push('wikilink', '', 0);
      token.meta = { ...splitWikilink(inner), embed };
    }
    state.pos = end + 2;
    return true;
  });

  md.renderer.rules.wikilink = (tokens, index) => {
    const { target, alias, embed } = tokens[index].meta;
    const data = `data-link="wiki" data-target="${escape(target)}"`;
    if (embed && isImagePath(target)) {
      const size = /^(\d+)(?:x(\d+))?$/.exec(alias ?? '');
      const dimensions = size ? ` width="${size[1]}"${size[2] ? ` height="${size[2]}"` : ''}` : '';
      const alt = size ? target.split('/').pop() : alias ?? target.split('/').pop();
      return `<img class="internal-embed image-embed" ${data} alt="${escape(alt)}"${dimensions}>`;
    }
    const label = escape(alias || wikilinkLabel(target));
    if (embed) return `<a class="internal-link internal-embed" ${data} data-embed="note" href="#">${label}</a>`;
    return `<a class="internal-link" ${data} href="#">${label}</a>`;
  };

  // [texto](otra%20nota.md): enlace interno.
  const linkOpen = md.renderer.rules.link_open ?? ((tokens, i, options, env, self) => self.renderToken(tokens, i, options));
  md.renderer.rules.link_open = (tokens, index, options, env, self) => {
    const token = tokens[index];
    const href = token.attrGet('href');
    if (isRelativePath(href)) {
      token.attrSet('href', '#');
      token.attrSet('data-link', 'path');
      token.attrSet('data-target', href);
      token.attrJoin('class', 'internal-link');
    }
    return linkOpen(tokens, index, options, env, self);
  };

  // ![](img/foto.png): imagen de la bóveda. Sin src hasta que Android diga de dónde cargarla.
  const image = md.renderer.rules.image;
  md.renderer.rules.image = (tokens, index, options, env, self) => {
    const token = tokens[index];
    const src = token.attrGet('src');
    if (isRelativePath(src)) {
      token.attrs = token.attrs.filter(([name]) => name !== 'src');
      token.attrSet('data-link', 'path');
      token.attrSet('data-target', src);
      token.attrJoin('class', 'internal-embed image-embed');
    }
    return image(tokens, index, options, env, self);
  };
}
