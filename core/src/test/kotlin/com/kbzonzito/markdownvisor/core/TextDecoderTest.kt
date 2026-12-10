package com.kbzonzito.markdownvisor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextDecoderTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun `plain utf-8`() {
        val result = TextDecoder.decode("Canción ñandú ✓\n".toByteArray(Charsets.UTF_8))
        assertEquals("Canción ñandú ✓\n", result.text)
        assertEquals(Charsets.UTF_8, result.charset)
        assertFalse(result.hasBom)
        assertFalse(result.looksBinary)
    }

    @Test
    fun `utf-8 bom is removed and remembered`() {
        val result = TextDecoder.decode(bytes(0xEF, 0xBB, 0xBF) + "# Hola".toByteArray())
        assertEquals("# Hola", result.text)
        assertTrue(result.hasBom)
        assertEquals(Charsets.UTF_8, result.charset)
    }

    @Test
    fun `invalid utf-8 falls back to windows-1252`() {
        // "Canción" en Windows-1252: la ó es 0xF3, que no es UTF-8 válido.
        val result = TextDecoder.decode("Canción".toByteArray(charset("windows-1252")))
        assertEquals("Canción", result.text)
        assertEquals(charset("windows-1252"), result.charset)
    }

    @Test
    fun `utf-16 with bom`() {
        val le = TextDecoder.decode(bytes(0xFF, 0xFE) + "año".toByteArray(Charsets.UTF_16LE))
        assertEquals("año", le.text)
        assertEquals(Charsets.UTF_16LE, le.charset)
        assertFalse(le.looksBinary)
        val be = TextDecoder.decode(bytes(0xFE, 0xFF) + "año".toByteArray(Charsets.UTF_16BE))
        assertEquals("año", be.text)
    }

    @Test
    fun `line endings are kept and detected`() {
        assertEquals(LineEnding.CRLF, TextDecoder.decode("a\r\nb\r\n".toByteArray()).lineEnding)
        assertEquals("a\r\nb\r\n", TextDecoder.decode("a\r\nb\r\n".toByteArray()).text)
        assertEquals(LineEnding.LF, TextDecoder.decode("a\nb".toByteArray()).lineEnding)
        assertEquals(LineEnding.CR, TextDecoder.decode("a\rb".toByteArray()).lineEnding)
        assertEquals(LineEnding.LF, TextDecoder.decode("sin saltos".toByteArray()).lineEnding)
    }

    @Test
    fun `nul bytes mean binary`() {
        assertTrue(TextDecoder.decode(bytes(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00)).looksBinary)
    }

    @Test
    fun `empty input`() {
        val result = TextDecoder.decode(ByteArray(0))
        assertEquals("", result.text)
        assertFalse(result.looksBinary)
    }
}
