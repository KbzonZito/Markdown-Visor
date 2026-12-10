// Pegamento con Android: recibe el contenido de Kotlin y avisa cuándo está listo y cuándo terminó.
import { renderPayload } from './render.js';
import { createSanitizer, createSvgSanitizer } from './sanitize.js';

const bridge = window.VisorAndroid;
const content = document.getElementById('content');
const sanitize = createSanitizer(window);

function render(payload) {
  document.documentElement.dataset.theme = payload.theme === 'dark' ? 'dark' : 'light';
  document.documentElement.dataset.mode = payload.mode ?? '';
  content.innerHTML = renderPayload(payload, { sanitize });
  window.scrollTo(0, 0);
  // Avisar después de pintar, para medir el tiempo real hasta ver el documento.
  requestAnimationFrame(() => bridge?.onRendered());
  enhance();
}

/** Lo que se carga después de mostrar el documento, solo si hace falta. */
function enhance() {
  if (content.querySelector('pre > code.language-mermaid')) {
    import('./diagrams.js').then(({ renderDiagrams }) => renderDiagrams(content, createSvgSanitizer(window)));
  }
  if (content.querySelector('.math')) {
    import('./math.js').then(({ renderMath }) => renderMath(content));
  }
  if (content.querySelector('pre > code[class*="language-"]:not(.language-mermaid)')) {
    import('./highlight.js').then(({ highlightAll }) => highlightAll(content));
  }
}

content.addEventListener('click', (event) => {
  const action = event.target.closest('[data-action]')?.dataset.action;
  if (action === 'pick-file') {
    bridge?.pickFile();
    return;
  }
  // Enlaces dentro del documento (notas al pie, índice): se desplaza aquí mismo.
  // El resto de enlaces los decide Android (los externos se abren en el navegador).
  // Fase 2: los checkboxes se ven pero aún no se guardan (fase 4).
  if (event.target.matches('input[type="checkbox"]')) {
    event.preventDefault();
    return;
  }
  const link = event.target.closest('a[href^="#"]');
  if (link) {
    event.preventDefault();
    const id = decodeURIComponent(link.getAttribute('href').slice(1));
    document.getElementById(id)?.scrollIntoView({ block: 'start' });
  }
});

window.visor = { render };
bridge?.onReady();
