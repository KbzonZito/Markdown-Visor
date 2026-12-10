# Diagramas y fórmulas

## Mermaid (Pele)

```mermaid
flowchart LR
  A[Archivo .md] -->|Abrir con| B(Markdown Visor)
  B --> C{¿Tiene diagramas?}
  C -->|Sí| D[Carga Pele]
  C -->|No| E[Listo]
  D --> E
```

```mermaid
sequenceDiagram
  participant G as Gestor de archivos
  participant V as Visor
  G->>V: Intent VIEW
  V-->>G: Muestra la nota
```

```mermaid
pie title Tiempo de la semana
  "Trabajo" : 40
  "Lectura" : 25
  "Notas" : 35
```

```mermaid
esto no es un diagrama válido
```

## LaTeX (KaTeX)

La energía es $E = mc^2$ y la suma de Gauss es $\sum_{i=1}^{n} i = \frac{n(n+1)}{2}$.
Esto cuesta $5 y aquello $10 (no son fórmulas).

$$
\int_{-\infty}^{\infty} e^{-x^2}\,dx = \sqrt{\pi}
$$

$$
\begin{pmatrix} a & b \\ c & d \end{pmatrix}
\begin{pmatrix} x \\ y \end{pmatrix}
=
\begin{pmatrix} ax + by \\ cx + dy \end{pmatrix}
$$

Fórmula con error: $\frac{1}{$.
