// Pegamento con Android: recibe el contenido de Kotlin y avisa cuándo está listo y cuándo terminó.
import { renderPayload } from './render.js';

const bridge = window.VisorAndroid;
const content = document.getElementById('content');

function render(payload) {
  document.documentElement.dataset.theme = payload.theme === 'dark' ? 'dark' : 'light';
  document.documentElement.dataset.mode = payload.mode ?? '';
  content.innerHTML = renderPayload(payload);
  window.scrollTo(0, 0);
  // Avisar después de pintar, para medir el tiempo real hasta ver el documento.
  requestAnimationFrame(() => bridge?.onRendered());
}

content.addEventListener('click', (event) => {
  const action = event.target.closest('[data-action]')?.dataset.action;
  if (action === 'pick-file') bridge?.pickFile();
});

window.visor = { render };
bridge?.onReady();
