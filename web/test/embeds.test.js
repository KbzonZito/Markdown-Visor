import { describe, expect, it } from 'vitest';
import { extractSection, renderEmbed } from '../src/embeds.js';
import { applyResolved, linkRequests } from '../src/links.js';
import { dom, window } from './helpers.js';

const note = '---\ntags: [x]\n---\n# Título\nIntro\n## Parte A\nTexto A\n```\n# no es encabezado\n```\n### Sub\nMás A\n## Parte B\nTexto B\n';

describe('extractSection', () => {
  it('hasta el siguiente encabezado del mismo nivel, ignorando código', () => {
    expect(extractSection(note, 'Parte A')).toBe('## Parte A\nTexto A\n```\n# no es encabezado\n```\n### Sub\nMás A');
  });

  it('la última sección llega hasta el final', () => {
    expect(extractSection(note, 'parte b')).toBe('## Parte B\nTexto B\n');
  });

  it('null si no existe', () => {
    expect(extractSection(note, 'Nada')).toBeNull();
  });
});

describe('renderEmbed', () => {
  it('sin propiedades, con título y casillas desactivadas', () => {
    const html = renderEmbed('Carpeta/Nota', '---\na: 1\n---\n- [ ] tarea');
    expect(html).not.toContain('metadata');
    expect(html).toContain('>Nota</a>');
    expect(html).toContain('disabled');
    expect(html).not.toContain('data-line');
  });

  it('solo la sección pedida', () => {
    const html = renderEmbed('Nota#Parte B', note);
    expect(html).toContain('Texto B');
    expect(html).not.toContain('Texto A');
    expect(html).toContain('Nota &gt; Parte B');
  });
});

describe('embeds en la nota', () => {
  it('pide el contenido de las notas incrustadas', () => {
    expect(linkRequests(dom('![[Otra]] [[Otra]] [[Link]]'))).toEqual([
      { kind: 'wiki', target: 'Otra', embed: true },
      { kind: 'wiki', target: 'Link' },
    ]);
  });

  it('reemplaza el párrafo por la nota incrustada y no vuelve a pedir lo de dentro', () => {
    const root = dom('Antes\n\n![[Otra]]\n\nDespués');
    applyResolved(root, { vault: true, results: { 'wiki\nOtra': { exists: true, markdown: 'Hola [[Tercera]]' } } }, (t, m) =>
      renderEmbed(t, m),
    );
    const embed = root.querySelector('.markdown-embed');
    expect(embed.parentElement.tagName).not.toBe('P');
    expect(embed.querySelector('.markdown-embed-content').textContent).toContain('Hola');
    expect(linkRequests(root)).toEqual([{ kind: 'wiki', target: 'Otra' }]);
  });
});
