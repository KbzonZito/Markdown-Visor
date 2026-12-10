// Pegamento con Android: recibe el contenido de Kotlin y avisa cuándo está listo y cuándo terminó.
import { renderPayload } from './render.js';
import { createSanitizer, createSvgSanitizer } from './sanitize.js';

const bridge = window.VisorAndroid;
const content = document.getElementById('content');
const sanitize = createSanitizer(window);

// Líneas del archivo tal como se mostraron: al marcar una tarea se envían a Android para que
// compruebe que el archivo no cambió. null si el documento no se puede guardar.
let lines = null;

function render(payload) {
  document.documentElement.dataset.theme = payload.theme === 'dark' ? 'dark' : 'light';
  document.documentElement.dataset.mode = payload.mode ?? '';
  const scroll = window.scrollY;
  content.innerHTML = renderPayload(payload, { sanitize });
  lines = payload.kind === 'document' && payload.editable ? splitLines(payload.text ?? '') : null;
  window.scrollTo(0, payload.keepScroll ? scroll : 0);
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
  if (event.target.matches('input[type="checkbox"]')) {
    onCheckbox(event);
    return;
  }
  const link = event.target.closest('a[href^="#"]');
  if (link) {
    event.preventDefault();
    const id = decodeURIComponent(link.getAttribute('href').slice(1));
    document.getElementById(id)?.scrollIntoView({ block: 'start' });
  }
});

/** Igual que markdown-it: LF, CRLF o CR. */
function splitLines(text) {
  return text.split(/\r\n|\r|\n/);
}

/**
 * Tocar una tarea: el checkbox cambia en seguida y queda bloqueado hasta que Android confirme
 * que se guardó (taskSaved) o no (taskFailed, que lo devuelve a como estaba).
 */
function onCheckbox(event) {
  const box = event.target;
  const line = Number(box.dataset.line);
  if (!box.classList.contains('task-list-item-checkbox') || !lines || !(line in lines) || !bridge) {
    event.preventDefault();
    return;
  }
  box.disabled = true;
  bridge.toggleTask(line, lines[line], box.checked);
}

function checkboxesOf(line) {
  return content.querySelectorAll(`input.task-list-item-checkbox[data-line="${line}"]`);
}

function taskSaved(line, newLine, checked) {
  if (lines) lines[line] = newLine;
  for (const box of checkboxesOf(line)) {
    box.disabled = false;
    box.checked = checked;
    box.removeAttribute('data-task');
    const item = box.closest('.task-list-item');
    item?.classList.toggle('is-checked', checked);
    item?.setAttribute('data-task', checked ? 'x' : '');
  }
}

function taskFailed(line) {
  for (const box of checkboxesOf(line)) {
    box.disabled = false;
    box.checked = !box.checked;
  }
}

window.visor = { render, taskSaved, taskFailed };
bridge?.onReady();
