import { afterEach, describe, expect, it } from 'vitest';
import { setLanguage, t } from '../src/i18n.js';
import { renderProperties } from '../src/properties.js';
import { renderPayload } from '../src/render.js';

afterEach(() => setLanguage('en'));

describe('idioma', () => {
  it('inglés por defecto y con idiomas sin traducir', () => {
    setLanguage(undefined);
    expect(t('recents')).toBe('Recent');
    setLanguage('fr-FR');
    expect(t('openFile')).toBe('Open file…');
  });

  it('español con cualquier variante', () => {
    setLanguage('es-CL');
    expect(t('recents')).toBe('Recientes');
  });

  it('la bienvenida y las propiedades siguen el idioma', () => {
    const welcome = { kind: 'welcome', recents: [{ name: 'a.md' }] };
    expect(renderPayload(welcome)).toContain('Open file…');
    setLanguage('es');
    expect(renderPayload(welcome)).toContain('Abrir archivo…');
    expect(renderPayload(welcome)).toContain('Recientes');
    expect(renderProperties('a:\n')).toContain('Vacío');
    expect(renderProperties('a:\n')).toContain('Propiedades');
  });
});
