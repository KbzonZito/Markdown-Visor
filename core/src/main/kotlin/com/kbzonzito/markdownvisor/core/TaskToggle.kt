package com.kbzonzito.markdownvisor.core

/** Resultado de marcar o desmarcar una tarea. */
sealed interface ToggleResult {
    /** [bytes] es el archivo completo ya modificado; [newLine] la línea cambiada, como texto. */
    class Changed(val bytes: ByteArray, val newLine: String) : ToggleResult

    /** La línea ya no es la que se mostró: el archivo cambió fuera de la app. */
    data object LineChanged : ToggleResult

    /** La línea existe y coincide, pero no es una tarea. */
    data object NotATask : ToggleResult
}

/**
 * Marca o desmarca la tarea de una línea de un archivo Markdown, cambiando solo el carácter entre
 * corchetes: la codificación, el BOM y los finales de línea quedan tal cual.
 *
 * Las líneas se cuentan desde 0 y se separan con LF, CRLF o CR, igual que markdown-it.
 */
object TaskToggle {
    // Sangría, citas o callouts ("> "), viñeta o número, y "[estado]".
    private val TASK = Regex("""^([ \t]*(?:>[ \t]?)*[ \t]*(?:[-*+]|\d{1,9}[.)])[ \t]+\[)([^\]]{1,4}?)(])""")

    fun toggle(original: ByteArray, line: Int, expectedLine: String, checked: Boolean): ToggleResult {
        val decoded = TextDecoder.decode(original)
        val lines = decoded.text.split("\r\n", "\r", "\n")
        if (line !in lines.indices || lines[line] != expectedLine) return ToggleResult.LineChanged

        val newLine = toggleLine(expectedLine, checked) ?: return ToggleResult.NotATask
        val status = if (checked) 'x' else ' '

        val bytes = if (decoded.charset == Charsets.UTF_16LE || decoded.charset == Charsets.UTF_16BE) {
            // UTF-16 no comparte bytes con ASCII: se vuelve a codificar (sin pérdidas en UTF-16).
            val text = replaceLine(decoded.text, line, newLine)
            val bom = if (decoded.charset == Charsets.UTF_16LE) byteArrayOf(-1, -2) else byteArrayOf(-2, -1)
            bom + text.toByteArray(decoded.charset)
        } else {
            // UTF-8 y Windows-1252: se edita el byte del estado directamente, sin recodificar nada.
            val bomLength = if (decoded.hasBom) 3 else 0
            val range = statusByteRange(original, bomLength, line) ?: return ToggleResult.NotATask
            original.copyOfRange(0, range.first) + status.code.toByte() +
                original.copyOfRange(range.last + 1, original.size)
        }
        return ToggleResult.Changed(bytes, newLine)
    }

    /** La línea con la tarea marcada o desmarcada, o null si no es una tarea. */
    fun toggleLine(line: String, checked: Boolean): String? {
        val match = TASK.find(line) ?: return null
        val status = match.groups[2]!!.range
        if (status.last - status.first != 0 && !isOneCharacter(match.groupValues[2])) return null
        return line.replaceRange(status, if (checked) "x" else " ")
    }

    private fun isOneCharacter(text: String) = text.codePointCount(0, text.length) == 1

    /** Posición (en bytes) del estado de la tarea en la línea [line], para UTF-8 y Windows-1252. */
    private fun statusByteRange(bytes: ByteArray, start: Int, line: Int): IntRange? {
        var position = start
        var current = 0
        while (current < line) {
            if (position >= bytes.size) return null
            when (bytes[position]) {
                CR -> {
                    current++
                    position += if (position + 1 < bytes.size && bytes[position + 1] == LF) 2 else 1
                }
                LF -> {
                    current++
                    position++
                }
                else -> position++
            }
        }
        var end = position
        while (end < bytes.size && bytes[end] != CR && bytes[end] != LF) end++
        // ISO-8859-1 convierte cada byte en un carácter: los índices del texto son los de los bytes.
        val lineAsBytes = String(bytes, position, end - position, Charsets.ISO_8859_1)
        val status = TASK.find(lineAsBytes)?.groups?.get(2)?.range ?: return null
        return (position + status.first)..(position + status.last)
    }

    private fun replaceLine(text: String, line: Int, newLine: String): String {
        val breaks = Regex("\r\n|\r|\n").findAll(text).toList()
        val start = if (line == 0) 0 else breaks[line - 1].range.last + 1
        val end = if (line < breaks.size) breaks[line].range.first else text.length
        return text.replaceRange(start, end, newLine)
    }

    private const val CR: Byte = 0x0D
    private const val LF: Byte = 0x0A
}
