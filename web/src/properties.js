// Frontmatter YAML → tabla de propiedades, como el panel "Propiedades" de Obsidian.
import { t } from './i18n.js';
import { load } from 'js-yaml';
import { escapeHtml } from './escape.js';

const TAG_KEYS = new Set(['tags', 'tag']);
const LIST_KEYS = new Set(['aliases', 'alias', 'cssclasses', 'cssclass']);
const URL = /^https?:\/\/\S+$/;

/** HTML de la tabla. Si el YAML no es válido (o no es un mapa) se muestra como código. */
export function renderProperties(yaml) {
  if (yaml.trim() === '') return '';
  let data;
  try {
    data = load(yaml);
  } catch {
    return rawBlock(yaml, t('invalidYaml'));
  }
  if (data === null || data === undefined) return '';
  if (typeof data !== 'object' || Array.isArray(data)) return rawBlock(yaml);

  const rows = Object.entries(data)
    .map(
      ([key, value]) =>
        `<div class="metadata-property" data-property-key="${escapeHtml(key)}">` +
        `<div class="metadata-property-key">${escapeHtml(key)}</div>` +
        `<div class="metadata-property-value">${renderValue(key.toLowerCase(), value)}</div></div>`,
    )
    .join('');
  if (!rows) return '';
  return (
    `<details class="metadata-container" open><summary class="metadata-properties-heading">${t('properties')}</summary>` +
    `<div class="metadata-properties">${rows}</div></details>\n`
  );
}

function renderValue(key, value) {
  if (value === null || value === undefined || value === '') return `<span class="metadata-empty">${t('empty')}</span>`;
  if (TAG_KEYS.has(key)) {
    return pills(toList(value).map((tag) => String(tag).replace(/^#/, '')), (tag) => `<a class="tag" data-tag="${escapeHtml(tag)}">#${escapeHtml(tag)}</a>`);
  }
  if (Array.isArray(value) || LIST_KEYS.has(key)) {
    return pills(toList(value), (item) => `<span class="multi-select-pill">${renderScalar(item)}</span>`);
  }
  if (typeof value === 'boolean') {
    return `<input type="checkbox" class="metadata-checkbox" disabled${value ? ' checked' : ''}>`;
  }
  return renderScalar(value);
}

function renderScalar(value) {
  if (value !== null && typeof value === 'object') {
    return `<code>${escapeHtml(JSON.stringify(value))}</code>`;
  }
  const text = String(value);
  if (URL.test(text)) return `<a href="${escapeHtml(text)}">${escapeHtml(text)}</a>`;
  return escapeHtml(text);
}

/** Obsidian acepta "tags: a, b" además de listas YAML. */
function toList(value) {
  if (Array.isArray(value)) return value.filter((item) => item !== null && item !== '');
  if (typeof value === 'string') return value.split(/[,\s]+/).filter(Boolean);
  return [value];
}

function pills(items, render) {
  return `<div class="multi-select-container">${items.map(render).join('')}</div>`;
}

function rawBlock(yaml, note) {
  const title = note ? `<div class="frontmatter-error">${escapeHtml(note)}</div>` : '';
  return `${title}<pre class="frontmatter"><code>${escapeHtml(yaml)}</code></pre>\n`;
}
