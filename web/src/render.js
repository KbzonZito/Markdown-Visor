// Funciones puras: payload → HTML. No tocan el DOM, así se prueban con vitest.
import { splitFrontmatter } from './frontmatter.js';
import { renderMarkdown } from './markdown.js';

const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };

export function escapeHtml(text) {
  return String(text).replace(/[&<>"']/g, (char) => ESCAPES[char]);
}

/** Texto plano: tal cual, en un bloque que respeta los saltos de línea y ajusta las líneas largas. */
export function renderPlainText(text) {
  return `<pre class="plain-text">${escapeHtml(text)}</pre>`;
}

/**
 * Markdown → HTML. sanitize se aplica solo a lo que genera markdown-it (que puede traer HTML
 * del autor); el frontmatter lo escapamos nosotros.
 */
export function renderMarkdownDocument(text, sanitize = (html) => html) {
  const { frontmatter, body } = splitFrontmatter(text);
  // Fase 1: el frontmatter se muestra como bloque; la tabla de propiedades llega en la fase 2.
  const properties =
    frontmatter === null
      ? ''
      : `<pre class="frontmatter"><code>${escapeHtml(frontmatter)}</code></pre>\n`;
  return `${properties}<article class="markdown">${sanitize(renderMarkdown(body))}</article>`;
}

/**
 * payload.kind:
 * - "document": { text, mode: "markdown" | "text", name }
 * - "welcome":  pantalla inicial cuando se abre la app sin archivo
 * - "error":    { message }
 */
export function renderPayload(payload, { sanitize } = {}) {
  switch (payload.kind) {
    case 'document':
      return payload.mode === 'markdown'
        ? renderMarkdownDocument(payload.text ?? '', sanitize)
        : renderPlainText(payload.text ?? '');
    case 'welcome':
      return `<section class="welcome">
  <h1>Markdown Visor</h1>
  <p>Abre un archivo <code>.md</code> o <code>.txt</code> desde tu gestor de archivos con
  <strong>Abrir con → Markdown Visor</strong>, o compártelo con la app.</p>
  <button type="button" data-action="pick-file">Abrir archivo…</button>
</section>`;
    case 'error':
      return `<section class="error"><h1>No se pudo abrir</h1><p>${escapeHtml(payload.message ?? '')}</p></section>`;
    default:
      return '';
  }
}
