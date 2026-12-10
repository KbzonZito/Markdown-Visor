package com.kbzonzito.markdownvisor

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewFeature
import com.kbzonzito.markdownvisor.core.DocumentKind
import com.kbzonzito.markdownvisor.core.TaskToggle
import com.kbzonzito.markdownvisor.core.TextDecoder
import com.kbzonzito.markdownvisor.core.ToggleResult
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import org.json.JSONObject

/**
 * Única pantalla de la app. Lee el archivo en un hilo de fondo mientras la WebView carga el
 * renderizador local, y cuando ambos están listos le pasa el contenido.
 */
class ViewerActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var titleView: TextView

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val assetLoader by lazy {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
    }

    private var startedAt = 0L
    private var pageReady = false
    private var pendingPayload: JSONObject? = null
    private var timingLogged = false
    /** El documento que se está mostrando, para cambiar entre Markdown y texto sin releerlo. */
    private var currentDocument: JSONObject? = null
    /** De dónde se leyó (null si llegó como texto compartido): ahí se guardan los checkboxes. */
    private var currentUri: Uri? = null
    private var currentMime: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        startedAt = SystemClock.elapsedRealtime()
        super.onCreate(savedInstanceState)
        // La lectura empieza antes de crear la WebView, que es lo más lento del arranque.
        open(intent)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_viewer)
        webView = findViewById(R.id.web_view)
        titleView = findViewById(R.id.title)
        findViewById<ImageButton>(R.id.menu_button).setOnClickListener(::showMenu)
        applySystemBars()
        setUpWebView()
    }

    override fun onDestroy() {
        io.shutdownNow()
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }

    // Activity de la plataforma (sin androidx.activity) para mantener la app pequeña.
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == REQUEST_PICK_FILE && resultCode == RESULT_OK && uri != null) {
            startedAt = SystemClock.elapsedRealtime()
            timingLogged = false
            readInBackground { readUri(uri, data.type) }
        }
    }

    // --- Entrada: qué hay que mostrar -------------------------------------------------------

    private fun open(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri == null) deliver(errorPayload(getString(R.string.error_no_file)))
                else readInBackground { readUri(uri, intent.type) }
            }
            Intent.ACTION_SEND -> {
                val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                when {
                    stream != null -> readInBackground { readUri(stream, intent.type) }
                    text != null -> {
                        val name = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                        deliver(documentPayload(text, name, DocumentKind.detect(name, intent.type)))
                    }
                    else -> deliver(errorPayload(getString(R.string.error_no_file)))
                }
            }
            else -> deliver(JSONObject().put("kind", "welcome"))
        }
    }

    private fun readInBackground(read: () -> JSONObject) {
        io.execute {
            val payload = try {
                read()
            } catch (_: SecurityException) {
                errorPayload(getString(R.string.error_no_permission))
            } catch (_: FileNotFoundException) {
                errorPayload(getString(R.string.error_not_found))
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo leer el archivo", e)
                errorPayload(getString(R.string.error_read, e.message ?: e.javaClass.simpleName))
            }
            mainHandler.post { deliver(payload) }
        }
    }

    private fun readUri(uri: Uri, mimeType: String?): JSONObject {
        val name = displayName(uri)
        val bytes = readBytes(uri)
            ?: return errorPayload(getString(R.string.error_too_large, MAX_BYTES / (1024 * 1024)))
        val decoded = TextDecoder.decode(bytes)
        if (decoded.looksBinary) return errorPayload(getString(R.string.error_binary))
        val mime = mimeType ?: runCatching { contentResolver.getType(uri) }.getOrNull()
        return documentPayload(decoded.text, name, DocumentKind.detect(name, mime))
            .put("editable", true)
            .also { mainHandler.post { currentUri = uri; currentMime = mimeType } }
    }

    /** El contenido completo, o null si pasa de [MAX_BYTES]. */
    private fun readBytes(uri: Uri): ByteArray? {
        val stream = contentResolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())
        return stream.use { it.readAtMost(MAX_BYTES) }
    }

    private fun displayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull()?.let { return it }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    // --- Salida: pasar el contenido al renderizador ------------------------------------------

    private fun documentPayload(text: String, name: String?, kind: DocumentKind) = JSONObject()
        .put("kind", "document")
        .put("mode", if (kind == DocumentKind.MARKDOWN) "markdown" else "text")
        .put("name", name ?: "")
        .put("text", text)

    private fun errorPayload(message: String) = JSONObject().put("kind", "error").put("message", message)

    private fun deliver(payload: JSONObject) {
        payload.put("theme", if (isNightMode()) "dark" else "light")
        currentDocument = payload.takeIf { it.optString("kind") == "document" }
        if (::titleView.isInitialized) showTitle(payload) else mainHandler.post { showTitle(payload) }
        if (pageReady) send(payload) else pendingPayload = payload
    }

    // --- Checkboxes: guardar el cambio en el archivo -----------------------------------------

    private sealed interface SaveOutcome {
        class Saved(val newLine: String, val text: String) : SaveOutcome
        data object ReadOnly : SaveOutcome
        data object Outdated : SaveOutcome
        class Failed(val message: String) : SaveOutcome
    }

    /**
     * Vuelve a leer el archivo, comprueba que la línea siga siendo [expectedLine] (si no, alguien lo
     * cambió desde que se abrió), cambia solo el estado de la tarea, lo escribe y lo relee para
     * confirmar que quedó bien. Todo en el hilo de fondo, una escritura a la vez.
     */
    private fun saveTask(line: Int, expectedLine: String, checked: Boolean) {
        val uri = currentUri
        if (uri == null) {
            taskFailed(line)
            return
        }
        io.execute {
            val outcome = try {
                val original = readBytes(uri) ?: throw IllegalStateException("archivo demasiado grande")
                when (val result = TaskToggle.toggle(original, line, expectedLine, checked)) {
                    ToggleResult.LineChanged -> SaveOutcome.Outdated
                    ToggleResult.NotATask -> SaveOutcome.Failed(getString(R.string.save_not_a_task))
                    is ToggleResult.Changed -> {
                        writeBytes(uri, result.bytes, original.size)
                        if (!readBytes(uri).contentEquals(result.bytes)) {
                            SaveOutcome.Failed(getString(R.string.save_not_written))
                        } else {
                            SaveOutcome.Saved(result.newLine, TextDecoder.decode(result.bytes).text)
                        }
                    }
                }
            } catch (_: SecurityException) {
                SaveOutcome.ReadOnly
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo guardar la tarea", e)
                SaveOutcome.Failed(e.message ?: e.javaClass.simpleName)
            }
            mainHandler.post { onSaveOutcome(uri, line, checked, outcome) }
        }
    }

    /**
     * "wt" vacía el archivo antes de escribir. Algunos proveedores no lo aceptan; entonces se usa
     * "w", que es seguro solo si el contenido nuevo mide lo mismo (lo normal: se cambió un byte).
     */
    private fun writeBytes(uri: Uri, bytes: ByteArray, originalSize: Int) {
        val stream = try {
            contentResolver.openOutputStream(uri, "wt")
        } catch (e: SecurityException) {
            throw e
        } catch (e: Exception) {
            if (bytes.size != originalSize) throw e
            contentResolver.openOutputStream(uri, "w")
        } ?: throw FileNotFoundException(uri.toString())
        stream.use { it.write(bytes) }
    }

    private fun onSaveOutcome(uri: Uri, line: Int, checked: Boolean, outcome: SaveOutcome) {
        if (uri != currentUri) return // se abrió otro archivo mientras tanto
        when (outcome) {
            is SaveOutcome.Saved -> {
                currentDocument?.put("text", outcome.text)
                webView.evaluateJavascript(
                    "window.visor.taskSaved($line, ${JSONObject.quote(outcome.newLine)}, $checked)",
                    null,
                )
            }
            SaveOutcome.ReadOnly -> {
                taskFailed(line)
                showReadOnlyDialog()
            }
            SaveOutcome.Outdated -> {
                taskFailed(line)
                Toast.makeText(this, R.string.save_outdated, Toast.LENGTH_LONG).show()
                val mime = currentMime
                readInBackground { readUri(uri, mime).put("keepScroll", true) }
            }
            is SaveOutcome.Failed -> {
                taskFailed(line)
                Toast.makeText(this, getString(R.string.save_failed, outcome.message), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun taskFailed(line: Int) {
        webView.evaluateJavascript("window.visor.taskFailed($line)", null)
    }

    private fun showReadOnlyDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.read_only_title)
            .setMessage(R.string.read_only_message)
            .setPositiveButton(R.string.read_only_open) { _, _ -> pickFileInternal() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showTitle(payload: JSONObject) {
        titleView.text = payload.optString("name").ifEmpty { getString(R.string.app_name) }
    }

    private fun send(payload: JSONObject) {
        webView.evaluateJavascript("window.visor.render($payload)", null)
    }

    /** Lo que llama el JavaScript del renderizador (en un hilo de la WebView, no en el principal). */
    private inner class Bridge {
        @JavascriptInterface
        fun onReady() = mainHandler.post {
            pageReady = true
            pendingPayload?.let(::send)
            pendingPayload = null
        }

        @JavascriptInterface
        fun onRendered() = mainHandler.post {
            if (!timingLogged) {
                timingLogged = true
                Log.i(TAG, "Documento visible en ${SystemClock.elapsedRealtime() - startedAt} ms")
            }
        }

        @JavascriptInterface
        fun pickFile() = mainHandler.post(::pickFileInternal)

        @JavascriptInterface
        fun toggleTask(line: Int, expectedLine: String, checked: Boolean) =
            mainHandler.post { saveTask(line, expectedLine, checked) }
    }

    // --- WebView ------------------------------------------------------------------------------

    private fun setUpWebView() {
        webView.setBackgroundColor(getColor(R.color.background))
        webView.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            domStorageEnabled = false
            setSupportZoom(false)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            // El modo oscuro lo pone nuestro CSS, no el oscurecimiento automático de Chromium.
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, false)
        }
        webView.addJavascriptInterface(Bridge(), "VisorAndroid")
        webView.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                assetLoader.shouldInterceptRequest(request.url)

            // Toda navegación fuera del renderizador se abre en otra app (navegador, correo…).
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.url.host != WebViewAssetLoader.DEFAULT_DOMAIN) openExternally(request.url)
                return true
            }
        }
        webView.loadUrl(VIEWER_URL)
    }

    private fun openExternally(uri: Uri) {
        if (uri.scheme !in setOf("http", "https", "mailto", "tel")) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            // Nada que lo abra: se ignora.
        }
    }

    // --- Interfaz nativa ----------------------------------------------------------------------

    private fun applySystemBars() {
        val dark = isNightMode()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        val root = findViewById<View>(R.id.root)
        val topBar = findViewById<View>(R.id.top_bar)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            topBar.updatePadding(top = bars.top)
            root.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun showMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            currentDocument?.let {
                val toggle = if (it.optString("mode") == "markdown") R.string.menu_view_as_text else R.string.menu_view_as_markdown
                menu.add(0, MENU_TOGGLE_MODE, 0, toggle)
            }
            menu.add(0, MENU_OPEN, 1, R.string.menu_open_file)
            menu.add(0, MENU_VERSION, 2, getString(R.string.menu_version, BuildConfig.VERSION_NAME)).isEnabled = false
            setOnMenuItemClickListener {
                when (it.itemId) {
                    MENU_OPEN -> pickFileInternal()
                    MENU_TOGGLE_MODE -> toggleMode()
                }
                true
            }
            show()
        }
    }

    /** Cambia entre ver el documento renderizado y ver su texto tal cual. */
    private fun toggleMode() {
        val document = currentDocument ?: return
        val mode = if (document.optString("mode") == "markdown") "text" else "markdown"
        deliver(document.put("mode", mode))
    }

    @Suppress("DEPRECATION")
    private fun pickFileInternal() {
        // ACTION_OPEN_DOCUMENT devuelve el archivo con permiso de lectura y de escritura (si el
        // proveedor lo permite), así que los checkboxes se pueden guardar.
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/*", "application/octet-stream"))
        try {
            startActivityForResult(intent, REQUEST_PICK_FILE)
        } catch (_: ActivityNotFoundException) {
            deliver(errorPayload(getString(R.string.error_no_picker)))
        }
    }

    private fun isNightMode(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private companion object {
        const val TAG = "MarkdownVisor"
        const val VIEWER_URL = "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/assets/viewer/index.html"
        const val MAX_BYTES = 10 * 1024 * 1024
        const val REQUEST_PICK_FILE = 1
        const val MENU_OPEN = 1
        const val MENU_VERSION = 2
        const val MENU_TOGGLE_MODE = 3

        /** Lee hasta [limit] bytes; devuelve null si el contenido es más grande. */
        fun InputStream.readAtMost(limit: Int): ByteArray? {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = read(buffer)
                if (read < 0) return out.toByteArray()
                if (out.size() + read > limit) return null
                out.write(buffer, 0, read)
            }
        }
    }
}
