// Funciones puras: payload → HTML. No tocan el DOM, así se prueban con vitest.

const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };

export function escapeHtml(text) {
  return String(text).replace(/[&<>"']/g, (char) => ESCAPES[char]);
}

/** Texto plano: tal cual, en un bloque que respeta los saltos de línea y ajusta las líneas largas. */
export function renderPlainText(text) {
  return `<pre class="plain-text">${escapeHtml(text)}</pre>`;
}

/**
 * payload.kind:
 * - "document": { text, mode: "markdown" | "text", name }
 * - "welcome":  pantalla inicial cuando se abre la app sin archivo
 * - "error":    { message }
 */
export function renderPayload(payload) {
  switch (payload.kind) {
    case 'document':
      // Fase 0: Markdown también se muestra como texto; el render llega en la fase 1.
      return renderPlainText(payload.text ?? '');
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
