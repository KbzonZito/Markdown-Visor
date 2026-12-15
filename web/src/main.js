// Pegamento con Android: recibe el contenido de Kotlin y avisa cuándo está listo y cuándo terminó.
import { setLanguage } from './i18n.js';
import { renderEmbed } from './embeds.js';
import { applyResolved, linkRequests } from './links.js';
import { headingSlug } from './markdown.js';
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
  setLanguage(payload.lang);
  document.documentElement.lang = payload.lang || 'en';
  document.documentElement.dataset.mode = payload.mode ?? '';
  document.documentElement.classList.toggle('proportional-text', payload.monospace === false);
  const scroll = window.scrollY;
  content.innerHTML = renderPayload(payload, { sanitize });
  lines = payload.kind === 'document' && payload.editable ? splitLines(payload.text ?? '') : null;
  scrollAfterRender(payload, scroll);
  requestLinks();
  // Avisar después de pintar, para medir el tiempo real hasta ver el documento.
  requestAnimationFrame(() => bridge?.onRendered());
  enhance();
}

/** Posición tras mostrar: la guardada (Atrás), la misma (recarga), un encabezado o arriba. */
function scrollAfterRender(payload, previous) {
  if (typeof payload.scrollTo === 'number') window.scrollTo(0, payload.scrollTo);
  else if (payload.keepScroll) window.scrollTo(0, previous);
  else if (payload.anchor && scrollToHeading(payload.anchor)) return;
  else window.scrollTo(0, 0);
}

function scrollToHeading(heading) {
  const element = document.getElementById(headingSlug(heading));
  element?.scrollIntoView({ block: 'start' });
  return !!element;
}

/** Pide a Android que resuelva los enlaces internos (solo si la nota viene de un archivo). */
function requestLinks() {
  if (!lines || !bridge?.resolveLinks) return;
  const requests = linkRequests(content);
  if (requests.length) bridge.resolveLinks(JSON.stringify(requests));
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
  if (action === 'open-recent') {
    bridge?.openRecent(Number(event.target.closest('[data-index]').dataset.index));
    return;
  }
  // Enlaces internos: [[Nota]], [x](otra.md), ![[Nota]].
  const internal = event.target.closest('a[data-link]');
  if (internal) {
    event.preventDefault();
    const { link: kind, target } = internal.dataset;
    if (kind === 'wiki' && target.startsWith('#')) scrollToHeading(target.slice(1));
    else bridge?.openLink(kind, target, Math.round(window.scrollY));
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

function linksResolved(response) {
  applyResolved(content, response, (target, markdown) => renderEmbed(target, markdown, sanitize));
  enhance();
}

window.visor = { render, taskSaved, taskFailed, linksResolved, refreshLinks: requestLinks };
bridge?.onReady();
