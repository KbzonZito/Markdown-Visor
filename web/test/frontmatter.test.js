import { describe, expect, it } from 'vitest';
import { splitFrontmatter } from '../src/frontmatter.js';

describe('splitFrontmatter', () => {
  it('separa el YAML y cuenta las líneas que ocupa', () => {
    const result = splitFrontmatter('---\ntitle: Hola\ntags: [a]\n---\n# Título\n');
    expect(result).toEqual({ frontmatter: 'title: Hola\ntags: [a]', body: '# Título\n', bodyLineOffset: 4 });
  });

  it('funciona con finales de línea CRLF', () => {
    const result = splitFrontmatter('---\r\na: 1\r\n---\r\ntexto');
    expect(result.frontmatter).toBe('a: 1');
    expect(result.body).toBe('texto');
    expect(result.bodyLineOffset).toBe(3);
  });

  it('acepta frontmatter vacío', () => {
    expect(splitFrontmatter('---\n---\nx')).toEqual({ frontmatter: '', body: 'x', bodyLineOffset: 2 });
  });

  it('sin cierre no es frontmatter', () => {
    expect(splitFrontmatter('---\na: 1\nsin cierre').frontmatter).toBeNull();
  });

  it('solo cuenta si está en la primera línea', () => {
    expect(splitFrontmatter('\n---\na: 1\n---\n').frontmatter).toBeNull();
    expect(splitFrontmatter('texto\n---\n').frontmatter).toBeNull();
  });
});
