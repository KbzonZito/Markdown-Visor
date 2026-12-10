import { describe, expect, it } from 'vitest';
import { renderProperties } from '../src/properties.js';
import { window } from './helpers.js';

function props(yaml) {
  const container = window.document.createElement('div');
  container.innerHTML = renderProperties(yaml);
  return container;
}

const value = (root, key) => root.querySelector(`[data-property-key="${key}"] .metadata-property-value`);

describe('propiedades', () => {
  it('texto, número, fecha, booleano y vacío', () => {
    const root = props('título: Hola <b>\nnúmero: 3\nfecha: 2024-05-01\nlisto: true\nvacío:');
    expect(value(root, 'título').textContent).toBe('Hola <b>');
    expect(value(root, 'número').textContent).toBe('3');
    expect(value(root, 'fecha').textContent).toBe('2024-05-01');
    expect(value(root, 'listo').querySelector('input[type=checkbox]').hasAttribute('checked')).toBe(true);
    expect(value(root, 'vacío').querySelector('.metadata-empty')).not.toBeNull();
  });

  it('tags como tags, en lista o separados por comas', () => {
    expect([...value(props('tags: [a, "#b"]'), 'tags').querySelectorAll('a.tag')].map((t) => t.textContent)).toEqual(['#a', '#b']);
    expect(value(props('tags: x, y/z'), 'tags').querySelectorAll('a.tag')).toHaveLength(2);
  });

  it('listas y aliases como píldoras', () => {
    expect(value(props('autores:\n  - Ana\n  - Luis'), 'autores').querySelectorAll('.multi-select-pill')).toHaveLength(2);
    expect(value(props('aliases: Otro nombre'), 'aliases').querySelectorAll('.multi-select-pill')).toHaveLength(2);
  });

  it('URLs como enlaces', () => {
    expect(value(props('fuente: https://obsidian.md'), 'fuente').querySelector('a').getAttribute('href')).toBe('https://obsidian.md');
  });

  it('YAML inválido se muestra como código', () => {
    const root = props('a: [sin cerrar');
    expect(root.querySelector('.frontmatter-error')).not.toBeNull();
    expect(root.querySelector('pre.frontmatter').textContent).toBe('a: [sin cerrar');
  });

  it('frontmatter vacío no muestra nada', () => {
    expect(renderProperties('')).toBe('');
  });
});
