// Limpia el HTML generado (las notas pueden traer HTML propio) antes de ponerlo en la página.
import createDOMPurify from 'dompurify';

export function createSanitizer(win) {
  const purify = createDOMPurify(win);
  return (html) =>
    purify.sanitize(html, {
      // <style> cambiaría el aspecto de toda la app; los formularios no tienen sentido en un visor.
      FORBID_TAGS: ['style', 'form'],
    });
}

/** Para el SVG de los diagramas: solo SVG, sin scripts ni eventos. Devuelve un fragmento DOM. */
export function createSvgSanitizer(win) {
  const purify = createDOMPurify(win);
  return (svg) =>
    purify.sanitize(svg, {
      USE_PROFILES: { svg: true, svgFilters: true, html: true },
      RETURN_DOM_FRAGMENT: true,
    });
}
