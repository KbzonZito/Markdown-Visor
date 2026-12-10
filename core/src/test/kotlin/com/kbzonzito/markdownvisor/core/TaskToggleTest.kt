package com.kbzonzito.markdownvisor.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class TaskToggleTest {
    private fun toggle(text: String, line: Int, checked: Boolean, charset: java.nio.charset.Charset = Charsets.UTF_8): String {
        val bytes = text.toByteArray(charset)
        val expected = text.split("\r\n", "\r", "\n")[line]
        val result = TaskToggle.toggle(bytes, line, expected, checked)
        assertIs<ToggleResult.Changed>(result)
        return String(result.bytes, charset)
    }

    @Test
    fun `marks and unmarks only the status character`() {
        assertEquals("# T\n- [x] uno\n- [ ] dos\n", toggle("# T\n- [ ] uno\n- [ ] dos\n", 1, true))
        assertEquals("- [ ] hecho", toggle("- [x] hecho", 0, false))
        assertEquals("- [ ] mayúscula", toggle("- [X] mayúscula", 0, false))
    }

    @Test
    fun `keeps crlf line endings`() {
        assertEquals("a\r\n- [x] b\r\nc\r\n", toggle("a\r\n- [ ] b\r\nc\r\n", 1, true))
    }

    @Test
    fun `counts lone cr as a line break like markdown-it`() {
        assertEquals("a\r- [x] b", toggle("a\r- [ ] b", 1, true))
    }

    @Test
    fun `keeps the utf-8 bom and accented text`() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val original = bom + "ñandú\n- [ ] canción".toByteArray()
        val result = TaskToggle.toggle(original, 1, "- [ ] canción", true)
        assertIs<ToggleResult.Changed>(result)
        assertContentEquals(bom + "ñandú\n- [x] canción".toByteArray(), result.bytes)
        assertEquals("- [x] canción", result.newLine)
    }

    @Test
    fun `windows-1252 bytes are not re-encoded`() {
        val cp1252 = charset("windows-1252")
        // 0x81 no tiene carácter en Windows-1252: recodificar lo perdería.
        val original = "- [ ] año ".toByteArray(cp1252) + byteArrayOf(0x81.toByte())
        val expected = TextDecoder.decode(original).text
        val result = TaskToggle.toggle(original, 0, expected, true)
        assertIs<ToggleResult.Changed>(result)
        assertContentEquals("- [x] año ".toByteArray(cp1252) + byteArrayOf(0x81.toByte()), result.bytes)
    }

    @Test
    fun `utf-16 files are rewritten in utf-16`() {
        val bom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        val original = bom + "a\n- [ ] b".toByteArray(Charsets.UTF_16LE)
        val result = TaskToggle.toggle(original, 1, "- [ ] b", true)
        assertIs<ToggleResult.Changed>(result)
        assertContentEquals(bom + "a\n- [x] b".toByteArray(Charsets.UTF_16LE), result.bytes)
    }

    @Test
    fun `nested, numbered, quoted and callout tasks`() {
        assertEquals("  - [x] hija", toggle("  - [ ] hija", 0, true))
        assertEquals("\t* [x] tab", toggle("\t* [ ] tab", 0, true))
        assertEquals("12. [x] número", toggle("12. [ ] número", 0, true))
        assertEquals("3) [x] paréntesis", toggle("3) [ ] paréntesis", 0, true))
        assertEquals("> - [x] en cita", toggle("> - [ ] en cita", 0, true))
        assertEquals("> > + [x] doble", toggle("> > + [ ] doble", 0, true))
    }

    @Test
    fun `alternate statuses become unchecked or checked`() {
        assertEquals("- [ ] a medias", toggle("- [/] a medias", 0, false))
        assertEquals("- [x] cancelada", toggle("- [-] cancelada", 0, true))
        assertEquals("- [ ] emoji", toggle("- [✓] emoji", 0, false))
    }

    @Test
    fun `refuses when the line changed`() {
        val bytes = "- [ ] uno\n- [ ] dos".toByteArray()
        assertEquals(ToggleResult.LineChanged, TaskToggle.toggle(bytes, 1, "- [ ] otra cosa", true))
        assertEquals(ToggleResult.LineChanged, TaskToggle.toggle(bytes, 5, "- [ ] dos", true))
    }

    @Test
    fun `refuses lines that are not tasks`() {
        val bytes = "texto [ ] suelto\n- [enlace](x)".toByteArray()
        assertEquals(ToggleResult.NotATask, TaskToggle.toggle(bytes, 0, "texto [ ] suelto", true))
        assertEquals(ToggleResult.NotATask, TaskToggle.toggle(bytes, 1, "- [enlace](x)", true))
    }

    @Test
    fun `only the first bracket of the line changes`() {
        assertEquals("- [x] tarea con [ ] más corchetes", toggle("- [ ] tarea con [ ] más corchetes", 0, true))
    }

    @Test
    fun `toggleLine works on text`() {
        assertEquals("- [x] a", TaskToggle.toggleLine("- [ ] a", true))
        assertNull(TaskToggle.toggleLine("- [ab] no", true))
    }
}
