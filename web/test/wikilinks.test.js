import { describe, expect, it } from 'vitest';
import { applyResolved, linkRequests } from '../src/links.js';
import { splitWikilink, wikilinkLabel } from '../src/plugins/wikilinks.js';
import { dom } from './helpers.js';

const links = (text) =>
  [...dom(text).querySelectorAll('[data-link]')].map((e) => ({
    tag: e.tagName.toLowerCase(),
    kind: e.dataset.link,
    target: e.dataset.target,
    text: e.textContent,
  }));

describe('wikilinks', () => {
  it('enlace simple, con alias y con encabezado', () => {
    expect(links('[[Nota]] [[Nota|otro nombre]] [[Nota#Parte]] [[#Arriba]]')).toEqual([
      { tag: 'a', kind: 'wiki', target: 'Nota', text: 'Nota' },
      { tag: 'a', kind: 'wiki', target: 'Nota', text: 'otro nombre' },
      { tag: 'a', kind: 'wiki', target: 'Nota#Parte', text: 'Nota > Parte' },
      { tag: 'a', kind: 'wiki', target: '#Arriba', text: 'Arriba' },
    ]);
  });

  it('dentro de tablas con \\|', () => {
    const root = dom('| a |\n|---|\n| [[Nota\\|alias]] |');
    const link = root.querySelector('td a');
    expect(link.dataset.target).toBe('Nota');
    expect(link.textContent).toBe('alias');
  });

  it('embeds de imágenes con tamaño, y de notas', () => {
    const root = dom('![[foto.png|300]] ![[img/b.jpg|200x100]] ![[Otra nota]]');
    const [a, b] = root.querySelectorAll('img');
    expect(a.dataset.target).toBe('foto.png');
    expect(a.getAttribute('width')).toBe('300');
    expect(a.hasAttribute('src')).toBe(false);
    expect(b.getAttribute('height')).toBe('100');
    expect(root.querySelector('a.internal-embed').dataset.target).toBe('Otra nota');
  });

  it('no dentro de código', () => {
    expect(links('`[[Nota]]`')).toEqual([]);
  });

  it('el texto se escapa', () => {
    expect(dom('[[<b>x</b>]]').querySelector('a').textContent).toBe('<b>x</b>');
  });

  it('splitWikilink y wikilinkLabel', () => {
    expect(splitWikilink('A#B|c')).toEqual({ target: 'A#B', alias: 'c' });
    expect(wikilinkLabel('Carpeta/Nota.md#X')).toBe('Carpeta/Nota > X');
  });
});

describe('enlaces e imágenes relativos', () => {
  it('se marcan como internos; las URLs y anclas no', () => {
    expect(links('[uno](otra%20nota.md) [web](https://a.b) [ancla](#x) ![img](img/a.png) ![web](https://a.b/c.png)')).toEqual([
      { tag: 'a', kind: 'path', target: 'otra%20nota.md', text: 'uno' },
      { tag: 'img', kind: 'path', target: 'img/a.png', text: '' },
    ]);
  });

  it('la imagen relativa no tiene src hasta que se resuelve', () => {
    expect(dom('![x](a.png)').querySelector('img').hasAttribute('src')).toBe(false);
  });
});

describe('resolución', () => {
  it('pide cada enlace una vez y no los de la misma nota', () => {
    expect(linkRequests(dom('[[A]] [[A|otro]] [[#Arriba]] ![[f.png]]'))).toEqual([
      { kind: 'wiki', target: 'A' },
      { kind: 'wiki', target: 'f.png' },
    ]);
  });

  it('marca los que no existen y pone la URL de las imágenes', () => {
    const root = dom('[[A]] [[B]] ![[f.png]] ![[g.png]]');
    applyResolved(root, {
      vault: true,
      results: {
        'wiki\nA': { exists: true },
        'wiki\nB': { exists: false },
        'wiki\nf.png': { exists: true, src: '/vault/k/f.png' },
        'wiki\ng.png': { exists: false },
      },
    });
    const [a, b] = root.querySelectorAll('a');
    expect(a.classList.contains('is-unresolved')).toBe(false);
    expect(b.classList.contains('is-unresolved')).toBe(true);
    const [f, g] = root.querySelectorAll('img');
    expect(f.getAttribute('src')).toBe('/vault/k/f.png');
    expect(g.classList.contains('is-unresolved')).toBe(true);
  });

  it('sin carpeta autorizada las imágenes quedan como no disponibles', () => {
    const root = dom('![[f.png]] [[A]]');
    applyResolved(root, { vault: false, results: {} });
    expect(root.querySelector('img').classList.contains('embed-unavailable')).toBe(true);
    expect(root.querySelector('a').classList.contains('is-unresolved')).toBe(false);
  });
});
