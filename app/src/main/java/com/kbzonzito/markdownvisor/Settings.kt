package com.kbzonzito.markdownvisor

import android.content.Context
import android.content.res.Configuration

/** Ajustes de la app, en SharedPreferences. Se leen al vuelo: son pocos y baratos. */
class Settings(context: Context) {

    enum class Theme { SYSTEM, LIGHT, DARK }

    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme: Theme
        get() = runCatching { Theme.valueOf(prefs.getString(KEY_THEME, null) ?: "") }.getOrDefault(Theme.SYSTEM)
        set(value) = prefs.edit().putString(KEY_THEME, value.name).apply()

    /** Tamaño del texto en %, encima del tamaño de letra del sistema. */
    var textScale: Int
        get() = prefs.getInt(KEY_TEXT_SCALE, 100).coerceIn(TEXT_SCALES.first(), TEXT_SCALES.last())
        set(value) = prefs.edit().putInt(KEY_TEXT_SCALE, value).apply()

    /** Cargar imágenes de internet (![](https://…)). Si no, solo las de la bóveda. */
    var remoteImages: Boolean
        get() = prefs.getBoolean(KEY_REMOTE_IMAGES, true)
        set(value) = prefs.edit().putBoolean(KEY_REMOTE_IMAGES, value).apply()

    /** El texto plano con letra monoespaciada (como un editor) o proporcional (como un libro). */
    var monospace: Boolean
        get() = prefs.getBoolean(KEY_MONOSPACE, true)
        set(value) = prefs.edit().putBoolean(KEY_MONOSPACE, value).apply()

    /** [base] con el modo claro/oscuro elegido (o el del sistema). */
    fun uiModeFor(base: Int): Int {
        val night = when (theme) {
            Theme.SYSTEM -> return base
            Theme.LIGHT -> Configuration.UI_MODE_NIGHT_NO
            Theme.DARK -> Configuration.UI_MODE_NIGHT_YES
        }
        return (base and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    }

    companion object {
        val TEXT_SCALES = listOf(80, 90, 100, 115, 130, 150, 175)
        private const val KEY_THEME = "theme"
        private const val KEY_TEXT_SCALE = "text_scale"
        private const val KEY_REMOTE_IMAGES = "remote_images"
        private const val KEY_MONOSPACE = "monospace"
    }
}
