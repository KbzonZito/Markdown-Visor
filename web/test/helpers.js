import { JSDOM } from 'jsdom';
import { renderMarkdownDocument } from '../src/render.js';
import { createSanitizer } from '../src/sanitize.js';

export const window = new JSDOM('').window;
const sanitize = createSanitizer(window);

/** Renderiza como en la app (con DOMPurify) y devuelve el HTML. */
export const md = (text) => renderMarkdownDocument(text, sanitize);

/** Renderiza y devuelve un fragmento del DOM para consultarlo con selectores. */
export function dom(text) {
  const container = window.document.createElement('div');
  container.innerHTML = md(text);
  return container;
}
