import { describe, expect, it } from 'vitest';
import { escapeHtml, renderPayload, renderPlainText } from '../src/render.js';

describe('escapeHtml', () => {
  it('escapa los caracteres especiales de HTML', () => {
    expect(escapeHtml(`<a href="x">'&'</a>`)).toBe('&lt;a href=&quot;x&quot;&gt;&#39;&amp;&#39;&lt;/a&gt;');
  });
});

describe('renderPlainText', () => {
  it('conserva el texto y no interpreta HTML', () => {
    expect(renderPlainText('hola\n<script>alert(1)</script>')).toBe(
      '<pre class="plain-text">hola\n&lt;script&gt;alert(1)&lt;/script&gt;</pre>',
    );
  });
});

describe('renderPayload', () => {
  it('muestra los documentos como texto en la fase 0', () => {
    expect(renderPayload({ kind: 'document', mode: 'markdown', text: '# Título' })).toBe(
      '<pre class="plain-text"># Título</pre>',
    );
  });

  it('la bienvenida tiene el botón para abrir un archivo', () => {
    expect(renderPayload({ kind: 'welcome' })).toContain('data-action="pick-file"');
  });

  it('escapa el mensaje de error', () => {
    expect(renderPayload({ kind: 'error', message: '<b>x</b>' })).toContain('&lt;b&gt;x&lt;/b&gt;');
  });

  it('un tipo desconocido no muestra nada', () => {
    expect(renderPayload({ kind: 'otro' })).toBe('');
  });
});
