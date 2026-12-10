package com.kbzonzito.markdownvisor.core

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Fin de línea dominante del archivo, para reescribirlo sin alterarlo. */
enum class LineEnding(val chars: String) {
    LF("\n"),
    CRLF("\r\n"),
    CR("\r"),
}

/**
 * Texto ya decodificado. [text] no incluye el BOM y conserva los finales de línea originales.
 * [looksBinary] indica que el contenido probablemente no es texto (tiene bytes nulos).
 */
data class DecodedText(
    val text: String,
    val charset: Charset,
    val hasBom: Boolean,
    val lineEnding: LineEnding,
    val looksBinary: Boolean,
)

object TextDecoder {
    private val UTF_8 = Charsets.UTF_8
    private val WINDOWS_1252: Charset = Charset.forName("windows-1252")

    /**
     * UTF-8 (con o sin BOM) o UTF-16 con BOM. Si los bytes no son UTF-8 válido se usa
     * Windows-1252, habitual en `.txt` antiguos en español.
     */
    fun decode(bytes: ByteArray): DecodedText {
        val (charset, bomLength) = when {
            bytes.startsWith(0xEF, 0xBB, 0xBF) -> UTF_8 to 3
            bytes.startsWith(0xFF, 0xFE) -> Charsets.UTF_16LE to 2
            bytes.startsWith(0xFE, 0xFF) -> Charsets.UTF_16BE to 2
            else -> null to 0
        }
        val body = ByteBuffer.wrap(bytes, bomLength, bytes.size - bomLength)
        val text: String
        val used: Charset
        if (charset != null) {
            text = charset.decode(body).toString()
            used = charset
        } else {
            val strict = decodeStrictUtf8(body.duplicate())
            if (strict != null) {
                text = strict
                used = UTF_8
            } else {
                text = WINDOWS_1252.decode(body).toString()
                used = WINDOWS_1252
            }
        }
        // En UTF-16 los bytes nulos son normales; en el texto decodificado no deberían aparecer.
        val looksBinary = text.indexOf('\u0000') >= 0
        return DecodedText(text, used, bomLength > 0, detectLineEnding(text), looksBinary)
    }

    fun detectLineEnding(text: String): LineEnding {
        val index = text.indexOfFirst { it == '\n' || it == '\r' }
        return when {
            index < 0 -> LineEnding.LF
            text[index] == '\n' -> LineEnding.LF
            index + 1 < text.length && text[index + 1] == '\n' -> LineEnding.CRLF
            else -> LineEnding.CR
        }
    }

    private fun decodeStrictUtf8(buffer: ByteBuffer): String? = try {
        UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(buffer)
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun ByteArray.startsWith(vararg prefix: Int): Boolean =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it].toByte() }
}
