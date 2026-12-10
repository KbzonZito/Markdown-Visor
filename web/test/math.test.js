import { describe, expect, it } from 'vitest';
import { md } from './helpers.js';

const inline = (tex) => `<span class="math math-inline">${tex}</span>`;

describe('fórmulas', () => {
  it('en línea', () => {
    expect(md('La energía $E = mc^2$ es famosa')).toContain(inline('E = mc^2'));
  });

  it('el contenido no se interpreta como markdown', () => {
    expect(md('$a_1 * b_2 * c$')).toContain(inline('a_1 * b_2 * c'));
  });

  it('precios no son fórmulas', () => {
    const html = md('Cuesta $5 y $10, o $ 3 $');
    expect(html).not.toContain('class="math');
  });

  it('\\$ es un dólar normal', () => {
    expect(md('\\$x\\$')).not.toContain('class="math');
  });

  it('en bloque, en varias líneas', () => {
    expect(md('$$\n\\int_0^1 x\\,dx\n= \\frac12\n$$')).toContain(
      '<div class="math math-block">\\int_0^1 x\\,dx\n= \\frac12</div>',
    );
  });

  it('en bloque, en una línea, y $$ dentro de un párrafo', () => {
    expect(md('$$x^2$$')).toContain('<div class="math math-block">x^2</div>');
    expect(md('Mira: $$y = 2$$ listo')).toContain('<span class="math math-block">y = 2</span>');
  });

  it('una línea "=" o "---" dentro del bloque no es un encabezado', () => {
    const html = md('$$\na\n=\nb\n---\n$$');
    expect(html).toContain('<div class="math math-block">a\n=\nb\n---</div>');
    expect(html).not.toContain('<h1');
  });

  it('un bloque justo debajo de un párrafo', () => {
    expect(md('Texto:\n$$\nx\n$$')).toContain('<div class="math math-block">x</div>');
  });

  it('se escapa el HTML', () => {
    expect(md('$a < b$')).toContain(inline('a &lt; b'));
  });

  it('no dentro de código', () => {
    expect(md('`$x$`')).toContain('<code>$x$</code>');
  });

  it('un bloque sin cierre no es fórmula', () => {
    expect(md('$$\nsin cerrar')).not.toContain('math-block');
  });
});
