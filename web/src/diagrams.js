// Diagramas Mermaid con Pele, el motor de Obsidian. Se carga solo si la nota tiene bloques
// ```mermaid, y Pele a su vez descarga solo el código de cada tipo de diagrama usado.
import { t } from './i18n.js';
import { mountAsync } from 'pele/lazy';
import { escapeHtml } from './escape.js';

/**
 * Cambia los bloques ```mermaid de root por diagramas. sanitizeSvg limpia el SVG (DOMPurify).
 * Si un diagrama tiene $$fórmulas$$, se usan con KaTeX.
 */
export async function renderDiagrams(root, sanitizeSvg) {
  const blocks = [...root.querySelectorAll('pre > code.language-mermaid')];
  if (blocks.length === 0) return;

  let math;
  if (blocks.some((code) => code.textContent.includes('$$'))) {
    const { mathForDiagrams } = await import('./math.js');
    math = mathForDiagrams();
  }

  await Promise.all(
    blocks.map(async (code) => {
      const source = code.textContent;
      const container = document.createElement('div');
      container.className = 'mermaid-diagram';
      code.parentElement.replaceWith(container);
      try {
        const mounted = await mountAsync(container, source, {
          zoom: 'auto',
          sanitize: sanitizeSvg,
          links: false,
          ...(math ? { math } : {}),
        });
        if (mounted.error) showError(container, source, mounted.error);
      } catch (error) {
        showError(container, source, error);
      }
    }),
  );
}

function showError(container, source, error) {
  container.className = 'mermaid-error';
  container.innerHTML =
    `<div class="mermaid-error-message">${t('diagramError')} ${escapeHtml(error?.message ?? String(error))}</div>` +
    `<pre><code>${escapeHtml(source)}</code></pre>`;
}
