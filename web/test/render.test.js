import { JSDOM } from 'jsdom';
import { describe, expect, it } from 'vitest';
import { escapeHtml, renderMarkdownDocument, renderPayload, renderPlainText } from '../src/render.js';
import { createSanitizer } from '../src/sanitize.js';

const sanitize = createSanitizer(new JSDOM('').window);
const md = (text) => renderMarkdownDocument(text, sanitize);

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

describe('Markdown', () => {
  it('encabezados, énfasis y listas', () => {
    const html = md('# Título\n\n**negrita** y *cursiva*\n\n- uno\n- dos');
    expect(html).toContain('<h1 id="título">Título</h1>');
    expect(html).toContain('<strong>negrita</strong> y <em>cursiva</em>');
    expect(html).toContain('<li>uno</li>');
  });

  it('un salto de línea simple es un salto, como en Obsidian', () => {
    expect(md('línea 1\nlínea 2')).toContain('línea 1<br>\nlínea 2');
  });

  it('tablas', () => {
    const html = md('| a | b |\n|---|:-:|\n| 1 | 2 |');
    expect(html).toContain('<table>');
    expect(html).toContain('<th>a</th>');
    expect(html).toContain('<td style="text-align:center">2</td>');
  });

  it('tachado y resaltado', () => {
    expect(md('~~no~~ ==sí==')).toContain('<s>no</s> <mark>sí</mark>');
  });

  it('URLs sueltas como enlaces', () => {
    expect(md('ver https://obsidian.md')).toContain('<a href="https://obsidian.md">https://obsidian.md</a>');
  });

  it('notas al pie', () => {
    const html = md('Texto[^1]\n\n[^1]: La nota.');
    expect(html).toContain('class="footnote-ref"');
    expect(html).toContain('La nota.');
  });

  it('bloques de código escapados', () => {
    expect(md('```js\nif (a < b) {}\n```')).toContain('<code class="language-js">if (a &lt; b) {}');
  });

  it('permite HTML del autor pero quita lo peligroso', () => {
    const html = md('<b onclick="x()">hola</b>\n\n<script>alert(1)</script>\n\n<style>body{}</style>\n\n[x](javascript:alert(1))');
    expect(html).toContain('<b>hola</b>');
    expect(html).not.toContain('onclick');
    expect(html).not.toContain('<script');
    expect(html).not.toContain('<style');
    expect(html).not.toContain('href="javascript');
  });

  it('el frontmatter se muestra como propiedades, aparte del contenido', () => {
    const html = md('---\ntitle: <Hola>\n---\n# Nota');
    expect(html).toContain('class="metadata-container"');
    expect(html).toContain('title');
    expect(html).toContain('&lt;Hola&gt;');
    expect(html).toContain('<h1 id="nota">Nota</h1>');
    expect(html).not.toContain('<hr>');
  });

  it('los encabezados tienen id para enlazarlos', () => {
    expect(md('## Canción de prueba!')).toContain('<h2 id="canción-de-prueba">Canción de prueba!</h2>');
  });
});

describe('renderPayload', () => {
  it('los .txt se muestran tal cual', () => {
    expect(renderPayload({ kind: 'document', mode: 'text', text: '# Título' })).toBe(
      '<pre class="plain-text"># Título</pre>',
    );
  });

  it('los .md se renderizan', () => {
    expect(renderPayload({ kind: 'document', mode: 'markdown', text: '# Título' }, { sanitize })).toContain(
      '<h1 id="título">Título</h1>',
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
