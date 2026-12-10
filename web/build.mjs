// Compila el renderizador en app/src/main/assets/viewer/ (carpeta generada, no se edita a mano).
import { build } from 'esbuild';
import { cp, mkdir, rm } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';

const here = (path) => fileURLToPath(new URL(path, import.meta.url));
const outdir = here('../app/src/main/assets/viewer/');

await rm(outdir, { recursive: true, force: true });
await mkdir(outdir, { recursive: true });

await build({
  entryPoints: [here('src/main.js')],
  outdir,
  bundle: true,
  // ESM con división en trozos: Pele y KaTeX se cargarán con import() solo si hacen falta.
  format: 'esm',
  splitting: true,
  minify: true,
  target: ['chrome100'],
  legalComments: 'none',
  logLevel: 'warning',
});

await cp(here('src/index.html'), `${outdir}index.html`);
// KaTeX: su CSS y solo las fuentes woff2 (las que usa la WebView).
await mkdir(`${outdir}katex`, { recursive: true });
await cp(here('node_modules/katex/dist/katex.min.css'), `${outdir}katex/katex.min.css`);
await cp(here('node_modules/katex/dist/fonts'), `${outdir}katex/fonts`, {
  recursive: true,
  filter: (path) => !/\.(woff|ttf)$/.test(path),
});
await cp(here('src/style.css'), `${outdir}style.css`);
