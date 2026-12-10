import { describe, expect, it } from 'vitest';
import { dom } from './helpers.js';

const boxes = (text) =>
  [...dom(text).querySelectorAll('input.task-list-item-checkbox')].map((box) => ({
    line: Number(box.dataset.line),
    checked: box.checked || box.hasAttribute('checked'),
    task: box.dataset.task ?? null,
  }));

describe('tareas', () => {
  it('marcadas y sin marcar, con su línea (desde 0)', () => {
    expect(boxes('- [ ] uno\n- [x] dos\n- [X] tres')).toEqual([
      { line: 0, checked: false, task: null },
      { line: 1, checked: true, task: null },
      { line: 2, checked: true, task: null },
    ]);
  });

  it('las líneas cuentan el frontmatter', () => {
    expect(boxes('---\na: 1\n---\n\n- [ ] tarea').map((b) => b.line)).toEqual([4]);
  });

  it('listas anidadas, numeradas y dentro de callouts', () => {
    const text = '- [ ] padre\n  - [x] hija\n1. [ ] numerada\n\n> [!todo]\n> - [ ] en callout';
    expect(boxes(text).map((b) => b.line)).toEqual([0, 1, 2, 5]);
  });

  it('estados alternativos', () => {
    expect(boxes('- [/] a medias\n- [-] cancelada')).toEqual([
      { line: 0, checked: true, task: '/' },
      { line: 1, checked: true, task: '-' },
    ]);
  });

  it('quita el marcador del texto y marca la lista', () => {
    const root = dom('- [x] hecho');
    expect(root.querySelector('li').textContent.trim()).toBe('hecho');
    expect(root.querySelector('ul').classList.contains('contains-task-list')).toBe(true);
    expect(root.querySelector('li').classList.contains('is-checked')).toBe(true);
  });

  it('no son tareas: corchetes sin espacio o fuera de listas', () => {
    expect(boxes('- [x]pegado\n- [enlace](https://a.b)\n\n[ ] suelto')).toEqual([]);
  });
});
