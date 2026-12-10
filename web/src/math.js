// KaTeX: se carga solo si la nota tiene fórmulas. Su CSS y fuentes están en viewer/katex/.
import katex from 'katex';

// Macros compartidas por toda la nota: un \newcommand en una fórmula sirve en las siguientes.
let macros = {};

function loadStylesheet() {
  if (document.querySelector('link[data-katex]')) return;
  const link = document.createElement('link');
  link.rel = 'stylesheet';
  link.href = 'katex/katex.min.css';
  link.dataset.katex = '';
  document.head.append(link);
}

const options = (displayMode) => ({
  displayMode,
  throwOnError: false,
  output: 'htmlAndMathml',
  macros,
  globalGroup: true,
  trust: false,
});

/** Dibuja las fórmulas (.math) de root. Un error se muestra en rojo con el código, sin romper la nota. */
export function renderMath(root) {
  loadStylesheet();
  macros = {};
  for (const element of root.querySelectorAll('.math')) {
    const tex = element.textContent;
    element.dataset.tex = tex;
    katex.render(tex, element, options(element.classList.contains('math-block')));
  }
}

/** Para fórmulas dentro de diagramas (Pele): HTML de la fórmula y su tamaño en píxeles. */
export function mathForDiagrams() {
  loadStylesheet();
  const probe = document.createElement('div');
  probe.style.cssText = 'position:absolute;visibility:hidden;left:-9999px;top:0;white-space:nowrap';
  document.body.append(probe);
  return (tex, size) => {
    const html = katex.renderToString(tex, { ...options(false), macros: {}, globalGroup: false });
    probe.style.fontSize = `${size}px`;
    probe.innerHTML = html;
    const { width, height } = probe.getBoundingClientRect();
    return { html, width: Math.ceil(width), height: Math.ceil(height) };
  };
}
