// Funciones puras: payload → HTML. No tocan el DOM, así se prueban con vitest.
import { escapeHtml } from './escape.js';
import { splitFrontmatter } from './frontmatter.js';
import { renderMarkdown } from './markdown.js';
import { renderProperties } from './properties.js';

export { escapeHtml };

/** Texto plano: tal cual, en un bloque que respeta los saltos de línea y ajusta las líneas largas. */
export function renderPlainText(text) {
  return `<pre class="plain-text">${escapeHtml(text)}</pre>`;
}

/**
 * Markdown → HTML. sanitize se aplica solo a lo que genera markdown-it (que puede traer HTML
 * del autor); la tabla de propiedades la escapamos nosotros.
 */
export function renderMarkdownDocument(text, sanitize = (html) => html) {
  const { frontmatter, body, bodyLineOffset } = splitFrontmatter(text);
  const properties = frontmatter === null ? '' : renderProperties(frontmatter);
  const html = renderMarkdown(body, { lineOffset: bodyLineOffset });
  return `${properties}<article class="markdown">${sanitize(html)}</article>`;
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
