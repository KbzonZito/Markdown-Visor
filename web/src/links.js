// Enlaces internos después de mostrar la nota: se le pregunta a Android cuáles existen
// (resolveLinks) y la respuesta (applyResolved) marca los que faltan y da la URL de las imágenes.

const key = (element) => `${element.dataset.link}\n${element.dataset.target}`;

/** Lo que hay que resolver: [{ kind, target }] sin repetir. Los [[#Encabezado]] no hacen falta. */
export function linkRequests(root) {
  const seen = new Map();
  for (const element of root.querySelectorAll('[data-link]')) {
    const { link: kind, target } = element.dataset;
    if (!target || (kind === 'wiki' && target.startsWith('#'))) continue;
    seen.set(key(element), { kind, target });
  }
  return [...seen.values()];
}

/**
 * response: { vault: boolean, results: { "kind\ntarget": { exists, src } } }.
 * Sin carpeta autorizada no se sabe qué existe: los enlaces quedan normales y las imágenes
 * muestran su nombre.
 */
export function applyResolved(root, response) {
  for (const element of root.querySelectorAll('[data-link]')) {
    const result = response.results?.[key(element)];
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
