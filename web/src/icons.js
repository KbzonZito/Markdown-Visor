// Íconos de Lucide (licencia ISC, los mismos que usa Obsidian) como SVG en línea.
import {
  Bug,
  Check,
  ChevronDown,
  CircleCheck,
  CircleHelp,
  ClipboardList,
  Flame,
  Info,
  List,
  Pencil,
  Quote,
  TriangleAlert,
  X,
  Zap,
} from 'lucide';

const ICONS = {
  bug: Bug,
  check: Check,
  'chevron-down': ChevronDown,
  'circle-check': CircleCheck,
  'circle-help': CircleHelp,
  'clipboard-list': ClipboardList,
  flame: Flame,
  info: Info,
  list: List,
  pencil: Pencil,
  quote: Quote,
  'triangle-alert': TriangleAlert,
  x: X,
  zap: Zap,
};

const cache = new Map();

export function icon(name) {
  if (!cache.has(name)) {
    const children = (ICONS[name] ?? []).map(
      ([tag, attrs]) => `<${tag} ${Object.entries(attrs).map(([k, v]) => `${k}="${v}"`).join(' ')}/>`,
    );
    cache.set(
      name,
      '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" ' +
        `stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="svg-icon" aria-hidden="true">${children.join('')}</svg>`,
    );
  }
  return cache.get(name);
}
