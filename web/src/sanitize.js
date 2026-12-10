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
