// Pegamento con Android: recibe el contenido de Kotlin y avisa cuándo está listo y cuándo terminó.
import { renderPayload } from './render.js';
import { createSanitizer } from './sanitize.js';

const bridge = window.VisorAndroid;
const content = document.getElementById('content');
const sanitize = createSanitizer(window);

function render(payload) {
  document.documentElement.dataset.theme = payload.theme === 'dark' ? 'dark' : 'light';
  document.documentElement.dataset.mode = payload.mode ?? '';
  content.innerHTML = renderPayload(payload, { sanitize });
  if (!payload.keepScroll) window.scrollTo(0, 0);
  // Avisar después de pintar, para medir el tiempo real hasta ver el documento.
  requestAnimationFrame(() => bridge?.onRendered());
}

content.addEventListener('click', (event) => {
  const action = event.target.closest('[data-action]')?.dataset.action;
  if (action === 'pick-file') {
    bridge?.pickFile();
    return;
  }
  // Enlaces dentro del documento (notas al pie, índice): se desplaza aquí mismo.
  // El resto de enlaces los decide Android (los externos se abren en el navegador).
  const link = event.target.closest('a[href^="#"]');
  if (link) {
    event.preventDefault();
    const id = decodeURIComponent(link.getAttribute('href').slice(1));
    document.getElementById(id)?.scrollIntoView({ block: 'start' });
  }
});

window.visor = { render };
bridge?.onReady();
