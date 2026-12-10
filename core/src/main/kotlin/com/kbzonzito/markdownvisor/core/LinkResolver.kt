package com.kbzonzito.markdownvisor.core

/**
 * Destino de un wikilink: `[[Carpeta/Nota#Encabezado|alias]]` → path "Carpeta/Nota",
 * subpath "Encabezado". El alias solo sirve para mostrar el enlace y se descarta aquí.
 * `[[#Encabezado]]` tiene path vacío (es la misma nota).
 */
data class WikiTarget(val path: String, val subpath: String?) {
    companion object {
        fun parse(raw: String): WikiTarget {
            val withoutAlias = raw.split('|', limit = 2)[0].replace("\\", "").trim()
            val hash = withoutAlias.indexOf('#')
            return if (hash < 0) {
                WikiTarget(withoutAlias, null)
            } else {
                WikiTarget(withoutAlias.substring(0, hash).trim(), withoutAlias.substring(hash + 1).trim().ifEmpty { null })
            }
        }
    }
}

/**
 * Resuelve enlaces dentro de una bóveda con las reglas de Obsidian. [files] son las rutas de todos
 * los archivos relativas a la raíz de la bóveda, con "/" (p. ej. "Diario/2024-01-01.md").
 */
class LinkResolver(files: Collection<String>) {
    private val byLowerPath: Map<String, String> = files.associateBy { it.lowercase() }
    private val byLowerName: Map<String, List<String>> = files.groupBy { it.substringAfterLast('/').lowercase() }

    /**
     * Wikilink: `[[Nota]]` busca "Nota.md" (o el archivo tal cual si tiene extensión, como
     * `[[foto.png]]`). Sin carpeta: primero en la carpeta de la nota actual, después en cualquier
     * parte (si hay varios, el de ruta más corta). Con carpeta: desde la raíz de la bóveda, desde
     * la carpeta actual o como final de una ruta.
     */
    fun resolveWikilink(path: String, fromNote: String?): String? {
        val clean = path.trim().let { if (it.startsWith("/")) it.trimStart('/') else it }
        if (clean.isEmpty()) return null
        for (candidate in withMarkdownExtension(clean)) {
            find(candidate, fromNote)?.let { return it }
        }
        return null
    }

    /**
     * Enlace Markdown o imagen con ruta relativa: `[x](sub/otra.md)`, `![](img/a.png)`.
     * Primero relativa a la nota actual y después a la raíz de la bóveda. Admite %20 y similares.
     * Si no aparece así, se busca como un wikilink (Obsidian también lo hace).
     */
    fun resolvePath(path: String, fromNote: String?): String? {
        val decoded = percentDecode(path.substringBefore('#').substringBefore('?')).trim()
        if (decoded.isEmpty()) return null
        if (decoded.startsWith("/")) {
            byLowerPath[normalize(decoded.trimStart('/'))?.lowercase()]?.let { return it }
        } else {
            byLowerPath[normalize(join(folderOf(fromNote), decoded))?.lowercase()]?.let { return it }
            byLowerPath[normalize(decoded)?.lowercase()]?.let { return it }
        }
        return resolveWikilink(decoded, fromNote)
    }

    private fun find(path: String, fromNote: String?): String? {
        val lower = path.lowercase()
        if ('/' !in path) {
            val candidates = byLowerName[lower] ?: return null
            val folder = folderOf(fromNote)
            return candidates.firstOrNull { folderOf(it) == folder } ?: candidates.minWithOrNull(SHORTEST)
        }
        val relative = byLowerPath[normalize(join(folderOf(fromNote), path))?.lowercase()]
        // "./" y "../" son explícitamente relativos a la nota actual.
        if (path.startsWith("./") || path.startsWith("../")) return relative
        byLowerPath[normalize(path)?.lowercase()]?.let { return it }
        relative?.let { return it }
        val name = lower.substringAfterLast('/')
        return byLowerName[name]
            ?.filter { it.lowercase().endsWith("/$lower") }
            ?.minWithOrNull(SHORTEST)
    }

    companion object {
        private val SHORTEST = compareBy<String>({ it.count { c -> c == '/' } }, { it.length }, { it })

        /** "Nota" → ["Nota.md", "Nota"]; "foto.png" → ["foto.png", "foto.png.md"]. */
        fun withMarkdownExtension(path: String): List<String> {
            val name = path.substringAfterLast('/')
            val hasExtension = name.contains('.') && name.substringAfterLast('.').length in 1..5 &&
                name.substringAfterLast('.').all { it.isLetterOrDigit() }
            return if (hasExtension) listOf(path, "$path.md") else listOf("$path.md", path)
        }

        fun folderOf(path: String?): String = path?.substringBeforeLast('/', "") ?: ""

        private fun join(folder: String, path: String) = if (folder.isEmpty()) path else "$folder/$path"

        /** Resuelve "." y ".."; null si se sale de la bóveda. */
        fun normalize(path: String): String? {
            val parts = ArrayDeque<String>()
            for (part in path.split('/')) {
                when (part) {
                    "", "." -> Unit
                    ".." -> if (parts.isEmpty()) return null else parts.removeLast()
                    else -> parts.addLast(part)
                }
            }
            return parts.joinToString("/")
        }

        fun percentDecode(text: String): String = try {
            java.net.URLDecoder.decode(text.replace("+", "%2B"), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            text
        }
    }
}
