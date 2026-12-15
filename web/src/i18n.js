// Textos propios del renderizador. La app manda el idioma (payload.lang); por defecto, inglés.
const STRINGS = {
  en: {
    properties: 'Properties',
    empty: 'Empty',
    invalidYaml: 'Invalid YAML',
    diagramError: 'Could not draw the diagram:',
    recents: 'Recent',
    welcome:
      'Open a <code>.md</code> or <code>.txt</code> file from your file manager with ' +
      '<strong>Open with → Markdown Visor</strong>, or share it with the app.',
    openFile: 'Open file…',
  },
  es: {
    properties: 'Propiedades',
    empty: 'Vacío',
    invalidYaml: 'YAML no válido',
    diagramError: 'No se pudo dibujar el diagrama:',
    recents: 'Recientes',
    welcome:
      'Abre un archivo <code>.md</code> o <code>.txt</code> desde tu gestor de archivos con ' +
      '<strong>Abrir con → Markdown Visor</strong>, o compártelo con la app.',
    openFile: 'Abrir archivo…',
  },
};

let current = STRINGS.en;

/** 'es', 'es-CL', 'en-US'… Lo que no está traducido queda en inglés. */
export function setLanguage(lang) {
  current = STRINGS[String(lang ?? '').toLowerCase().split(/[-_]/)[0]] ?? STRINGS.en;
}

export function t(key) {
  return current[key] ?? STRINGS.en[key] ?? key;
}
