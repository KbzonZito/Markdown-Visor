import { describe, expect, it } from 'vitest';
import { md } from './helpers.js';

describe('%%comentarios%%', () => {
  it('dentro de una línea', () => {
    expect(md('visible %%oculto%% también')).toContain('<p>visible  también</p>');
  });

  it('en bloque, con líneas en blanco en medio', () => {
    const html = md('antes\n\n%%\nsecreto\n\nmás secreto\n%%\n\ndespués');
    expect(html).not.toContain('secreto');
    expect(html).toContain('<p>antes</p>');
    expect(html).toContain('<p>después</p>');
  });

  it('lo de dentro de un bloque no se interpreta', () => {
    const html = md('%%\n| a | b |\n|---|---|\ntítulo\n===\n%%\nfuera');
    expect(html).not.toContain('<table');
    expect(html).not.toContain('<h1');
    expect(html).toContain('fuera');
  });

  it('en una sola línea propia', () => {
    expect(md('%% nota para mí %%\n\ntexto')).not.toContain('nota para mí');
  });

  it('se respeta dentro de código', () => {
    expect(md('`%%no%%`')).toContain('<code>%%no%%</code>');
    expect(md('```\n%%no%%\n```')).toContain('%%no%%');
  });

  it('sin cierre se muestra tal cual', () => {
    expect(md('100%% seguro')).toContain('100%% seguro');
  });
});
