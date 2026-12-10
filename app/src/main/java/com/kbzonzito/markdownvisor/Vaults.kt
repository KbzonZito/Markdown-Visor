package com.kbzonzito.markdownvisor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import com.kbzonzito.markdownvisor.core.LinkResolver
import com.kbzonzito.markdownvisor.core.StoragePaths
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Una carpeta autorizada por el usuario (normalmente la raíz de una bóveda de Obsidian). */
class Vault(val treeUri: Uri, val rootDocumentId: String, val name: String) {
    /** Identificador corto y estable, para las URLs de las imágenes y el nombre de la caché. */
    val key: String = MessageDigest.getInstance("SHA-1")
        .digest(treeUri.toString().toByteArray())
        .take(6)
        .joinToString("") { "%02x".format(it) }
}

/** Todos los archivos de una bóveda: ruta relativa → document id. */
class VaultIndex(val files: Map<String, String>) {
    private val byLowerPath = files.keys.associateBy { it.lowercase() }
    val resolver = LinkResolver(files.keys)

    fun documentIdFor(relativePath: String): String? = canonicalPath(relativePath)?.let { files[it] }

    /** La ruta tal como está en la bóveda (las mayúsculas pueden diferir en la que nos llega). */
    fun canonicalPath(relativePath: String): String? =
        relativePath.takeIf { it in files } ?: byLowerPath[relativePath.lowercase()]

    fun pathsNamed(name: String): List<String> =
        files.keys.filter { it.substringAfterLast('/').equals(name, ignoreCase = true) }
}

/** Dónde está un archivo dentro de una bóveda. [documentUri] permite leerlo y escribirlo. */
data class Located(val vault: Vault, val relativePath: String, val documentUri: Uri)

/**
 * Carpetas autorizadas (Storage Access Framework). El permiso se guarda con
 * takePersistableUriPermission, así que basta con autorizar cada bóveda una vez.
 */
class Vaults(context: Context) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver
    private val prefs = app.getSharedPreferences("vaults", Context.MODE_PRIVATE)
    private val indexes = ConcurrentHashMap<String, VaultIndex>()
    private val refreshed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val refresher = Executors.newSingleThreadExecutor()

    @Volatile
    private var cached: List<Vault>? = null

    fun all(): List<Vault> = cached ?: load().also { cached = it }

    fun byKey(key: String): Vault? = all().firstOrNull { it.key == key }

    private fun load(): List<Vault> {
        val granted = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toSet()
        return prefs.getStringSet(KEY_TREES, emptySet()).orEmpty()
            .map(Uri::parse)
            .filter { it in granted }
            .mapNotNull { runCatching { vaultFor(it) }.getOrNull() }
            .sortedBy { it.name.lowercase() }
    }

    fun add(treeUri: Uri): Vault {
        resolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        val trees = prefs.getStringSet(KEY_TREES, emptySet()).orEmpty() + treeUri.toString()
        prefs.edit().putStringSet(KEY_TREES, trees).apply()
        cached = null
        return vaultFor(treeUri)
    }

    fun remove(vault: Vault) {
        runCatching {
            resolver.releasePersistableUriPermission(
                vault.treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        val trees = prefs.getStringSet(KEY_TREES, emptySet()).orEmpty() - vault.treeUri.toString()
        prefs.edit().putStringSet(KEY_TREES, trees).apply()
        indexes.remove(vault.key)
        cacheFile(vault).delete()
        cached = null
    }

    private fun vaultFor(treeUri: Uri): Vault {
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        val name = runCatching {
            resolver.query(rootUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull() ?: rootId.substringAfterLast('/').substringAfterLast(':').ifEmpty { rootId }
        return Vault(treeUri, rootId, name)
    }

    fun documentUri(vault: Vault, documentId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(vault.treeUri, documentId)

    // --- Índice de archivos -------------------------------------------------------------------

    /**
     * El índice de la bóveda: el de memoria, o el de la caché en disco, o uno nuevo. La primera vez
     * en cada proceso se reconstruye en segundo plano para notar archivos nuevos o movidos.
     */
    fun index(vault: Vault): VaultIndex {
        indexes[vault.key]?.let { scheduleRefresh(vault); return it }
        val fromDisk = readCache(vault)
        if (fromDisk != null) {
            indexes[vault.key] = fromDisk
            scheduleRefresh(vault)
            return fromDisk
        }
        refreshed += vault.key
        return rebuild(vault)
    }

    /** Recorre la bóveda de nuevo (por ejemplo, si un enlace no aparece). */
    fun rebuild(vault: Vault): VaultIndex {
        val index = VaultIndex(walk(vault))
        indexes[vault.key] = index
        writeCache(vault, index)
        return index
    }

    private fun scheduleRefresh(vault: Vault) {
        if (refreshed.add(vault.key)) refresher.execute { runCatching { rebuild(vault) } }
    }

    /** Recorrido en anchura. Se saltan las carpetas y archivos ocultos (.obsidian, .trash, .git…). */
    private fun walk(vault: Vault): Map<String, String> {
        val files = LinkedHashMap<String, String>()
        val folders = ArrayDeque<Pair<String, String>>()
        folders.addLast(vault.rootDocumentId to "")
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        while (folders.isNotEmpty() && files.size < MAX_FILES) {
            val (folderId, folderPath) = folders.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(vault.treeUri, folderId)
            try {
                resolver.query(children, columns, null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        if (name.startsWith(".")) continue
                        val path = if (folderPath.isEmpty()) name else "$folderPath/$name"
                        if (cursor.getString(2) == Document.MIME_TYPE_DIR) folders.addLast(id to path) else files[path] = id
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo leer la carpeta $folderPath", e)
            }
        }
        return files
    }

    private fun cacheFile(vault: Vault) = File(app.cacheDir, "vault-${vault.key}.tsv")

    private fun readCache(vault: Vault): VaultIndex? = runCatching {
        val file = cacheFile(vault)
        if (!file.exists()) return null
        val files = LinkedHashMap<String, String>()
        file.forEachLine { line ->
            val tab = line.indexOf('\t')
            if (tab > 0) files[line.substring(0, tab)] = line.substring(tab + 1)
        }
        VaultIndex(files)
    }.getOrNull()

    private fun writeCache(vault: Vault, index: VaultIndex) {
        runCatching {
            val temp = File(app.cacheDir, "vault-${vault.key}.tmp")
            temp.bufferedWriter().use { out ->
                for ((path, id) in index.files) {
                    if ('\n' !in path && '\t' !in path && '\n' !in id) out.append(path).append('\t').append(id).append('\n')
                }
            }
            temp.renameTo(cacheFile(vault))
        }
    }

    // --- ¿En qué bóveda está un archivo abierto desde otra app? -------------------------------

    /**
     * Busca [uri] dentro de las bóvedas: primero por su ruta (si el proveedor la revela), y si no,
     * por nombre y contenido idéntico a [bytes].
     */
    fun locate(uri: Uri, displayName: String?, bytes: ByteArray): Located? {
        val vaults = all()
        if (vaults.isEmpty()) return null

        documentIdOf(uri)?.let { documentId ->
            for (vault in vaults) {
                if (vault.treeUri.authority != EXTERNAL_STORAGE) continue
                val relative = StoragePaths.relativePath(vault.rootDocumentId, documentId) ?: continue
                var index = index(vault)
                if (index.canonicalPath(relative) == null) index = rebuild(vault)
                val path = index.canonicalPath(relative) ?: continue
                return Located(vault, path, documentUri(vault, index.files.getValue(path)))
            }
        }

        val name = displayName ?: return null
        for (vault in vaults) {
            val index = index(vault)
            for (path in index.pathsNamed(name).take(MAX_CONTENT_CHECKS)) {
                val id = index.files[path] ?: continue
                val candidate = documentUri(vault, id)
                val same = runCatching {
                    resolver.openInputStream(candidate)?.use { it.readBytes() }?.contentEquals(bytes)
                }.getOrNull() == true
                if (same) return Located(vault, path, candidate)
            }
        }
        return null
    }

    /** Document id al estilo "primary:Carpeta/archivo.md", si se puede averiguar. */
    private fun documentIdOf(uri: Uri): String? {
        if (uri.authority == EXTERNAL_STORAGE && DocumentsContract.isDocumentUri(app, uri)) {
            return DocumentsContract.getDocumentId(uri)
        }
        val path = when (uri.scheme) {
            "file" -> uri.path
            else -> dataColumn(uri) ?: StoragePaths.pathInUri(uri.toString())
        }
        return path?.let(StoragePaths::documentIdForPath)
    }

    /** La columna _data (ruta real) que aún ofrecen algunos gestores de archivos. */
    @Suppress("DEPRECATION")
    private fun dataColumn(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.startsWith("/") }

    private companion object {
        const val TAG = "MarkdownVisor"
        const val KEY_TREES = "trees"
        const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
        const val MAX_FILES = 50_000
        const val MAX_CONTENT_CHECKS = 5
    }
}
