// Enlaces internos después de mostrar la nota: se le pregunta a Android cuáles existen
// (resolveLinks) y la respuesta (applyResolved) marca los que faltan y da la URL de las imágenes.

const key = (element) => `${element.dataset.link}\n${element.dataset.target}`;

/**
 * Lo que hay que resolver: [{ kind, target, embed? }] sin repetir. Los [[#Encabezado]] no hacen
 * falta, ni lo que está dentro de una nota incrustada (se resolvió al incrustarla).
 * embed: true pide además el contenido de la nota, para ![[Nota]].
 */
export function linkRequests(root) {
  const seen = new Map();
  for (const element of root.querySelectorAll('[data-link]')) {
    const { link: kind, target } = element.dataset;
    if (!target || (kind === 'wiki' && target.startsWith('#'))) continue;
    if (element.closest('.markdown-embed-content')) continue;
    const request = seen.get(key(element)) ?? { kind, target };
    if (element.dataset.embed === 'note') request.embed = true;
    seen.set(key(element), request);
  }
  return [...seen.values()];
}

/**
 * response: { vault: boolean, results: { "kind\ntarget": { exists, src } } }.
 * Sin carpeta autorizada no se sabe qué existe: los enlaces quedan normales y las imágenes
 * muestran su nombre.
 */
export function applyResolved(root, response, renderEmbed) {
  for (const element of root.querySelectorAll('[data-link]')) {
    if (element.closest('.markdown-embed-content')) continue;
    const result = response.results?.[key(element)];
    if (element.dataset.embed === 'note' && typeof result?.markdown === 'string' && renderEmbed) {
      embedNote(element, renderEmbed(element.dataset.target, result.markdown));
      continue;
    }
    if (element.tagName === 'IMG') {
      if (result?.src) {
        element.src = result.src;
        element.classList.remove('is-unresolved', 'embed-unavailable');
      } else {
        element.classList.add(response.vault ? 'is-unresolved' : 'embed-unavailable');
      }
    } else if (result) {
      element.classList.toggle('is-unresolved', !result.exists);
    }
  }
}

/** Cambia el enlace ![[Nota]] por la nota. Si era lo único de su párrafo, reemplaza el párrafo. */
function embedNote(link, html) {
  const template = link.ownerDocument.createElement('template');
  template.innerHTML = html;
  const paragraph = link.parentElement;
  const alone = paragraph?.tagName === 'P' && paragraph.textContent.trim() === link.textContent.trim();
  (alone ? paragraph : link).replaceWith(template.content);
}
