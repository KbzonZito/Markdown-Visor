---
title: Sintaxis de Obsidian
tags: [visor, obsidian/prueba]
aliases: [Prueba de sintaxis]
fecha: 2026-12-10
publicado: false
fuente: https://obsidian.md
estado:
---
# Sintaxis de Obsidian

Etiquetas en el texto: #idea, #proyecto/visor y #canción. No son tags: C# ni #2024.
Un comentario oculto: %%esto no se ve%% (aquí había un comentario).

%%
Un bloque de comentario
que tampoco se ve.
%%

## Callouts

> [!note]
> Callout por defecto, con **markdown** dentro.

> [!tip] Consejo con título propio
> Las notas cortas se leen mejor.

> [!warning]- Plegado (toca para abrir)
> Contenido oculto hasta que lo abras.

> [!success]+ Desplegado
> - Primer punto
> - Segundo punto

> [!question] Anidados
> Pregunta exterior
> > [!danger] Callout interior
> > Peligro adentro.

> [!bug] Error
> Algo falló.

> [!example] Ejemplo
> Así se usa.

> [!receta] Tipo desconocido
> Se ve como una nota.

> [!quote] Cita
> El mejor momento para tomar notas era ayer.

## Tareas

- [ ] Pendiente
- [x] Hecha
- [/] A medias
- [-] Cancelada
- [ ] Con subtareas
  - [x] Subtarea hecha
  - [ ] Subtarea pendiente

## Código

```kotlin
// Abre el archivo en segundo plano
fun open(uri: Uri): String = contentResolver.openInputStream(uri)!!.use {
    it.readBytes().decodeToString()
}
```

```python
def saludo(nombre: str) -> str:
    return f"Hola, {nombre}"  # comentario
```

```json
{ "nombre": "Markdown Visor", "fase": 2, "lista": true }
```
