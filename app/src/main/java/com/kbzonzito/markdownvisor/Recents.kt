package com.kbzonzito.markdownvisor

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * Archivos abiertos hace poco. Solo se guardan los que la app puede volver a abrir más tarde:
 * los de una bóveda autorizada o los elegidos con "Abrir archivo…" (con permiso persistente).
 * Lo que llega con "Abrir con" o "Compartir" trae un permiso temporal y no se guarda.
 */
class Recents(context: Context) {

    /** [vaultKey] y [relativePath]: dónde está en la bóveda, para seguir sus enlaces al reabrirlo. */
    data class Entry(
        val uri: Uri,
        val name: String,
        val detail: String?,
        val vaultKey: String?,
        val relativePath: String?,
    )

    private val prefs = context.applicationContext.getSharedPreferences("recents", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<Entry> {
        val array = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val uri = item.optString("uri").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            Entry(
                Uri.parse(uri),
                item.optString("name"),
                item.optString("detail").ifEmpty { null },
                item.optString("vault").ifEmpty { null },
                item.optString("path").ifEmpty { null },
            )
        }
    }

    /** Lo pone el primero (quitando la entrada anterior del mismo archivo). */
    @Synchronized
    fun add(entry: Entry) {
        val same = { other: Entry ->
            other.uri == entry.uri ||
                (entry.vaultKey != null && other.vaultKey == entry.vaultKey && other.relativePath == entry.relativePath)
        }
        save(listOf(entry) + all().filterNot(same))
    }

    @Synchronized
    fun remove(uri: Uri) {
        val list = all()
        if (list.any { it.uri == uri }) save(list.filterNot { it.uri == uri })
    }

    /** Al quitar una carpeta autorizada, sus archivos ya no se pueden reabrir. */
    @Synchronized
    fun removeVault(vaultKey: String) = save(all().filterNot { it.vaultKey == vaultKey })

    private fun save(list: List<Entry>) {
        val array = JSONArray()
        for (entry in list.take(MAX)) {
            array.put(
                JSONObject()
                    .put("uri", entry.uri.toString())
                    .put("name", entry.name)
                    .put("detail", entry.detail ?: "")
                    .put("vault", entry.vaultKey ?: "")
                    .put("path", entry.relativePath ?: ""),
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "list"
        const val MAX = 15
    }
}
