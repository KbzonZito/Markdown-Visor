import { describe, expect, it } from 'vitest';
import { md } from './helpers.js';

describe('diagramas', () => {
  it('los bloques mermaid quedan marcados para Pele, con el código escapado', () => {
    expect(md('```mermaid\ngraph TD\nA-->B\n```')).toContain(
      '<pre><code class="language-mermaid">graph TD\nA--&gt;B\n</code></pre>',
    );
  });
});
