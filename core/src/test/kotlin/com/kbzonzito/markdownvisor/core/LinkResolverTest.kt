package com.kbzonzito.markdownvisor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LinkResolverTest {
    private val resolver = LinkResolver(
        listOf(
            "Inicio.md",
            "Proyectos/Visor.md",
            "Proyectos/Ideas.md",
            "Archivo/Ideas.md",
            "Archivo/Viejo/Proyectos/Visor.md",
            "Diario/2024/2024-01-01.md",
            "adjuntos/foto.png",
            "Proyectos/img/diagrama.png",
            "Nota con espacios.md",
            "Papers/doc.pdf",
        ),
    )

    @Test
    fun `parses targets`() {
        assertEquals(WikiTarget("Nota", null), WikiTarget.parse("Nota"))
        assertEquals(WikiTarget("Nota", "Encabezado"), WikiTarget.parse("Nota#Encabezado|alias"))
        assertEquals(WikiTarget("", "Arriba"), WikiTarget.parse("#Arriba"))
        assertEquals(WikiTarget("Nota", null), WikiTarget.parse("Nota\\|alias en tabla"))
    }

    @Test
    fun `name only, case insensitive, anywhere`() {
        assertEquals("Inicio.md", resolver.resolveWikilink("inicio", null))
        assertEquals("Diario/2024/2024-01-01.md", resolver.resolveWikilink("2024-01-01", "Inicio.md"))
        assertEquals("Nota con espacios.md", resolver.resolveWikilink("Nota con espacios", null))
    }

    @Test
    fun `same folder wins, then the shortest path`() {
        assertEquals("Archivo/Ideas.md", resolver.resolveWikilink("Ideas", "Archivo/Otra.md"))
        assertEquals("Proyectos/Ideas.md", resolver.resolveWikilink("Ideas", "Proyectos/Visor.md"))
        assertEquals("Proyectos/Visor.md", resolver.resolveWikilink("Visor", "Inicio.md"))
    }

    @Test
    fun `with folders`() {
        assertEquals("Proyectos/Visor.md", resolver.resolveWikilink("Proyectos/Visor", "Diario/2024/2024-01-01.md"))
        assertEquals("Archivo/Viejo/Proyectos/Visor.md", resolver.resolveWikilink("Viejo/Proyectos/Visor", null))
        // Desde la raíz primero, aunque haya una coincidencia más cerca de la nota actual.
        assertEquals("Proyectos/Visor.md", resolver.resolveWikilink("Proyectos/Visor", "Archivo/Viejo/x.md"))
        assertEquals("Archivo/Viejo/Proyectos/Visor.md", resolver.resolveWikilink("./Proyectos/Visor", "Archivo/Viejo/x.md"))
    }

    @Test
    fun `attachments keep their extension`() {
        assertEquals("adjuntos/foto.png", resolver.resolveWikilink("foto.png", "Proyectos/Visor.md"))
        assertEquals("Papers/doc.pdf", resolver.resolveWikilink("doc.pdf", null))
    }

    @Test
    fun `missing notes are null`() {
        assertNull(resolver.resolveWikilink("No existe", null))
        assertNull(resolver.resolveWikilink("", null))
    }

    @Test
    fun `relative markdown paths`() {
        assertEquals("Proyectos/img/diagrama.png", resolver.resolvePath("img/diagrama.png", "Proyectos/Visor.md"))
        assertEquals("Proyectos/Ideas.md", resolver.resolvePath("./Ideas.md", "Proyectos/Visor.md"))
        assertEquals("Inicio.md", resolver.resolvePath("../Inicio.md", "Proyectos/Visor.md"))
        assertEquals("Nota con espacios.md", resolver.resolvePath("Nota%20con%20espacios.md", null))
        assertEquals("adjuntos/foto.png", resolver.resolvePath("/adjuntos/foto.png", "Proyectos/Visor.md"))
        assertEquals("Proyectos/Visor.md", resolver.resolvePath("Visor.md#Arriba", "Proyectos/Ideas.md"))
    }

    @Test
    fun `relative paths fall back to wikilink resolution`() {
        assertEquals("adjuntos/foto.png", resolver.resolvePath("foto.png", "Proyectos/Visor.md"))
        assertNull(resolver.resolvePath("../../fuera.md", "Inicio.md"))
    }

    @Test
    fun `normalize`() {
        assertEquals("a/c", LinkResolver.normalize("a/./b/../c"))
        assertNull(LinkResolver.normalize("../x"))
    }
}
