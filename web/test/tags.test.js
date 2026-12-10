import { describe, expect, it } from 'vitest';
import { dom } from './helpers.js';

const tags = (text) => [...dom(text).querySelectorAll('a.tag')].map((a) => a.dataset.tag);

describe('#tags', () => {
  it('en texto y al principio de línea', () => {
    expect(tags('#inicio y luego #otro.')).toEqual(['inicio', 'otro']);
  });

  it('tags anidados, con tildes, guiones y guion bajo', () => {
    expect(tags('#proyecto/visor #canción #a-b_c')).toEqual(['proyecto/visor', 'canción', 'a-b_c']);
  });

  it('no son tags: encabezados, números, C#, anclas de URL ni código', () => {
    expect(tags('# Encabezado')).toEqual([]);
    expect(tags('#2024 y #1/2')).toEqual([]);
    expect(tags('Programo en C# y voy a https://x.com/#ancla')).toEqual([]);
    expect(tags('`#codigo`\n\n```\n#bloque\n```')).toEqual([]);
  });

  it('un tag con números y letras sí vale', () => {
    expect(tags('#2024-notas')).toEqual(['2024-notas']);
  });

  it('se muestra con #', () => {
    expect(dom('#idea').querySelector('a.tag').textContent).toBe('#idea');
  });
});
