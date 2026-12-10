// Listas de tareas: "- [ ]" y "- [x]", más los estados alternativos que usan muchos temas de
// Obsidian ("[/]", "[-]", "[>]", "[!]"…), que se muestran con estilo propio.
// Cada checkbox lleva data-line con su número de línea (desde 0) en el archivo original, contando
// el frontmatter, para poder guardar el cambio (fase 4).

const MARKER = /^\[(.)\](?=[ \t]|$)[ \t]?/;

export function tasksPlugin(md) {
  md.core.ruler.after('inline', 'obsidian_tasks', (state) => {
    const tokens = state.tokens;
    const lineOffset = state.env?.lineOffset ?? 0;
    for (let i = 2; i < tokens.length; i++) {
      const inline = tokens[i];
      if (
        inline.type !== 'inline' ||
        tokens[i - 1].type !== 'paragraph_open' ||
        tokens[i - 2].type !== 'list_item_open'
      ) {
        continue;
      }
      const first = inline.children?.[0];
      const match = first?.type === 'text' ? MARKER.exec(first.content) : null;
      if (!match) continue;

      const status = match[1];
      const checked = status !== ' ';
      const item = tokens[i - 2];
      item.attrJoin('class', 'task-list-item');
      if (checked) item.attrJoin('class', 'is-checked');
      item.attrSet('data-task', status === ' ' ? '' : status);

      const line = item.map ? item.map[0] + lineOffset : -1;
      const checkbox = new state.Token('html_inline', '', 0);
      const alternative = checked && status !== 'x' && status !== 'X';
      checkbox.content =
        `<input type="checkbox" class="task-list-item-checkbox" data-line="${line}"` +
        `${alternative ? ` data-task="${md.utils.escapeHtml(status)}"` : ''}${checked ? ' checked' : ''}> `;
      first.content = first.content.slice(match[0].length);
      inline.children.unshift(checkbox);

      // La lista que contiene tareas se marca para quitarle las viñetas.
      for (let j = i - 3; j >= 0; j--) {
        if (tokens[j].type === 'bullet_list_open' || tokens[j].type === 'ordered_list_open') {
          if (tokens[j].level === item.level - 1) {
            tokens[j].attrJoin('class', 'contains-task-list');
            break;
          }
        }
      }
    }
  });
}
