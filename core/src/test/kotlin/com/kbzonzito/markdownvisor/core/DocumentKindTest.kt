package com.kbzonzito.markdownvisor.core

import kotlin.test.Test
import kotlin.test.assertEquals

class DocumentKindTest {
    @Test
    fun `markdown extensions win over the mime type`() {
        assertEquals(DocumentKind.MARKDOWN, DocumentKind.detect("Nota.md", "text/plain"))
        assertEquals(DocumentKind.MARKDOWN, DocumentKind.detect("README.MARKDOWN", "application/octet-stream"))
        assertEquals(DocumentKind.MARKDOWN, DocumentKind.detect("a.b.mdown", null))
    }

    @Test
    fun `other extensions are plain text even with a markdown mime type`() {
        assertEquals(DocumentKind.PLAIN_TEXT, DocumentKind.detect("lista.txt", "text/markdown"))
        assertEquals(DocumentKind.PLAIN_TEXT, DocumentKind.detect("log.csv", null))
    }

    @Test
    fun `without extension the mime type decides`() {
        assertEquals(DocumentKind.MARKDOWN, DocumentKind.detect(null, "text/markdown; charset=utf-8"))
        assertEquals(DocumentKind.MARKDOWN, DocumentKind.detect("Notas", "text/x-markdown"))
        assertEquals(DocumentKind.PLAIN_TEXT, DocumentKind.detect(null, "text/plain"))
        assertEquals(DocumentKind.PLAIN_TEXT, DocumentKind.detect(null, null))
    }

    @Test
    fun `a trailing dot is not an extension`() {
        assertEquals(DocumentKind.MARKDOWN, DocumentKind.detect("raro.", "text/markdown"))
    }
}
