package com.kbzonzito.markdownvisor.core

/**
 * Conversión entre rutas de archivo y los "document id" del almacenamiento de Android
 * (ExternalStorageProvider), que tienen la forma "volumen:ruta":
 * - "/storage/emulated/0/Notas/a.md" ↔ "primary:Notas/a.md"
 * - "/storage/1A2B-3C4D/Notas/a.md" ↔ "1A2B-3C4D:Notas/a.md" (tarjeta SD)
 */
object StoragePaths {
    private val PRIMARY = Regex("^/(?:storage/emulated/\\d+|sdcard|mnt/sdcard|storage/self/primary)(/.*)?$")
    private val VOLUME = Regex("^/storage/([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})(/.*)?$")
    private val ABSOLUTE_IN_TEXT =
        Regex("/(?:storage/emulated/\\d+|sdcard|storage/self/primary|storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})/[^?#]+")

    /** Ruta absoluta → document id, o null si no está en un almacenamiento conocido. */
    fun documentIdForPath(path: String): String? {
        PRIMARY.matchEntire(path)?.let { return "primary:" + it.groupValues[1].trim('/') }
        VOLUME.matchEntire(path)?.let { return it.groupValues[1].uppercase() + ":" + it.groupValues[2].trim('/') }
        return null
    }

    /**
     * Muchos gestores de archivos ponen la ruta real dentro de su URI content://, a veces
     * codificada una o dos veces (p. ej. ".../file%3A%2F%2F%2Fstorage%2Femulated%2F0%2Fa.md").
     */
    fun pathInUri(uri: String): String? {
        var text = uri
        repeat(3) {
            ABSOLUTE_IN_TEXT.find(text)?.let { return decodeFully(it.value) }
            val decoded = LinkResolver.percentDecode(text)
            if (decoded == text) return null
            text = decoded
        }
        return null
    }

    private fun decodeFully(text: String): String {
        var current = text
        repeat(3) {
            val decoded = LinkResolver.percentDecode(current)
            if (decoded == current) return current
            current = decoded
        }
        return current
    }

    /**
     * Ruta relativa de [documentId] dentro de la carpeta [treeDocumentId], o null si está fuera.
     * La raíz de un volumen ("primary:") contiene todo el volumen.
     */
    fun relativePath(treeDocumentId: String, documentId: String): String? {
        val root = treeDocumentId.trimEnd('/')
        if (root.endsWith(":")) {
            return documentId.takeIf { it.startsWith(root, ignoreCase = true) }?.substring(root.length)?.ifEmpty { null }
        }
        if (!documentId.startsWith("$root/", ignoreCase = true)) return null
        return documentId.substring(root.length + 1).ifEmpty { null }
    }
}
