import { describe, expect, it } from 'vitest';
import { dom } from './helpers.js';

describe('callouts', () => {
  it('tipo, título por defecto, ícono y contenido', () => {
    const root = dom('> [!note]\n> Contenido **importante**');
    const callout = root.querySelector('div.callout');
    expect(callout.dataset.callout).toBe('note');
    expect(callout.dataset.kind).toBe('note');
    expect(callout.querySelector('.callout-title-inner').textContent).toBe('Note');
    expect(callout.querySelector('.callout-icon svg')).not.toBeNull();
    expect(callout.querySelector('.callout-content strong').textContent).toBe('importante');
    expect(root.querySelector('blockquote')).toBeNull();
  });

  it('título propio con markdown', () => {
    const root = dom('> [!tip] Un *buen* consejo\n> Texto');
    expect(root.querySelector('.callout-title-inner').innerHTML).toBe('Un <em>buen</em> consejo');
    expect(root.querySelector('.callout-content').textContent.trim()).toBe('Texto');
  });

  it('solo título, sin contenido', () => {
    const root = dom('> [!info] Solo título');
    expect(root.querySelector('.callout-title-inner').textContent).toBe('Solo título');
    expect(root.querySelector('.callout-content').textContent.trim()).toBe('');
  });

  it('alias e ignorar mayúsculas', () => {
    expect(dom('> [!FAQ]\n> x').querySelector('.callout').dataset.kind).toBe('question');
    expect(dom('> [!tldr]\n> x').querySelector('.callout').dataset.kind).toBe('abstract');
    expect(dom('> [!Error]\n> x').querySelector('.callout').dataset.kind).toBe('danger');
  });

  it('los tipos desconocidos se ven como note pero conservan su nombre', () => {
    const callout = dom('> [!receta] Pan\n> Harina').querySelector('.callout');
    expect(callout.dataset.kind).toBe('note');
    expect(callout.dataset.callout).toBe('receta');
  });

  it('metadatos después de | no cambian el tipo', () => {
    expect(dom('> [!warning|ancho] T\n> x').querySelector('.callout').dataset.kind).toBe('warning');
  });

  it('plegables: + abierto, - cerrado', () => {
    const open = dom('> [!example]+ Abierto\n> x').querySelector('details.callout');
    expect(open.hasAttribute('open')).toBe(true);
    expect(open.querySelector('summary.callout-title')).not.toBeNull();
    const closed = dom('> [!example]- Cerrado\n> x').querySelector('details.callout');
    expect(closed.hasAttribute('open')).toBe(false);
  });

  it('anidados', () => {
    const root = dom('> [!note] Afuera\n> texto\n> > [!warning] Adentro\n> > peligro');
    const outer = root.querySelector('.callout[data-kind="note"]');
    const inner = outer.querySelector('.callout-content .callout[data-kind="warning"]');
    expect(inner.querySelector('.callout-content').textContent.trim()).toBe('peligro');
  });

  it('con listas y código dentro', () => {
    const root = dom('> [!todo]\n> - uno\n> - dos\n>\n> ```js\n> x()\n> ```');
    expect(root.querySelectorAll('.callout-content li')).toHaveLength(2);
    expect(root.querySelector('.callout-content pre code')).not.toBeNull();
  });

  it('una cita normal sigue siendo cita', () => {
    const root = dom('> Solo una cita\n> [!note] no al principio');
    expect(root.querySelector('blockquote')).not.toBeNull();
    expect(root.querySelector('.callout')).toBeNull();
  });
});
