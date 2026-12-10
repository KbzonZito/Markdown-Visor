package com.kbzonzito.markdownvisor

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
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
import com.kbzonzito.markdownvisor.core.LinkResolver
import com.kbzonzito.markdownvisor.core.TaskToggle
import com.kbzonzito.markdownvisor.core.TextDecoder
import com.kbzonzito.markdownvisor.core.ToggleResult
import com.kbzonzito.markdownvisor.core.WikiTarget
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

/**
 * Única pantalla de la app. Lee el archivo en un hilo de fondo mientras la WebView carga el
 * renderizador local, y cuando ambos están listos le pasa el contenido.
 *
 * Todo lo que toca archivos va por [io], un solo hilo: lecturas, escrituras de checkboxes y
 * resolución de enlaces se hacen en orden, sin pisarse.
 */
class ViewerActivity : Activity() {

    /** De dónde viene lo que se muestra. [located]: su lugar en una bóveda autorizada, si se sabe. */
    private data class Source(val uri: Uri, val mime: String?, val located: Located?) {
        /** Para escribir: la URI de la bóveda tiene permiso de escritura aunque la original no. */
        val writableUri: Uri get() = located?.documentUri ?: uri
    }

    private data class HistoryEntry(val source: Source, val scrollY: Int)

    private data class PendingLink(val kind: String, val target: String, val scrollY: Int)

    private lateinit var webView: WebView
    private lateinit var titleView: TextView

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val vaults by lazy { Vaults(this) }
    private val assetLoader by lazy {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .addPathHandler("/vault/", VaultFiles())
            .build()
    }

    private var startedAt = 0L
    private var pageReady = false
    private var pendingPayload: JSONObject? = null
    private var timingLogged = false

    /** El documento que se está mostrando, para cambiar entre Markdown y texto sin releerlo. */
    private var currentDocument: JSONObject? = null

    /** Se escribe solo desde [io]; null si se muestra texto compartido o nada. */
    @Volatile
    private var source: Source? = null

    /** Para no recorrer la bóveda más de una vez por nota cuando faltan enlaces. Solo en [io]. */
    private var rebuiltFor: Uri? = null

    /** Notas anteriores, para volver con Atrás. Solo en el hilo principal. */
    private val history = ArrayDeque<HistoryEntry>()
    private var pendingLink: PendingLink? = null
    private var backCallback: Any? = null
    private var backRegistered = false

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
        if (resultCode != RESULT_OK || uri == null) {
            if (requestCode == REQUEST_PICK_VAULT) pendingLink = null
            return
        }
        when (requestCode) {
            REQUEST_PICK_FILE -> {
                history.clear()
                updateBackHandling()
                restartTiming()
                load(Source(uri, data.type, null))
            }
            REQUEST_PICK_VAULT -> onVaultPicked(uri)
        }
    }

    // --- Entrada: qué hay que mostrar -------------------------------------------------------

    private fun open(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri == null) showWithoutSource(errorPayload(getString(R.string.error_no_file)))
                else load(Source(uri, intent.type, null))
            }
            Intent.ACTION_SEND -> {
                val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                when {
                    stream != null -> load(Source(stream, intent.type, null))
                    text != null -> {
                        val name = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                        showWithoutSource(documentPayload(text, name, DocumentKind.detect(name, intent.type)))
                    }
                    else -> showWithoutSource(errorPayload(getString(R.string.error_no_file)))
                }
            }
            else -> showWithoutSource(JSONObject().put("kind", "welcome"))
        }
    }

    private fun showWithoutSource(payload: JSONObject) {
        io.execute { source = null }
        deliver(payload)
    }

    /**
     * Lee [target] en segundo plano y lo muestra. [extras] añade datos al payload (posición,
     * encabezado…). Después, si no se sabe en qué bóveda está, se busca (sin retrasar la vista).
     */
    private fun load(target: Source, extras: (JSONObject) -> Unit = {}) {
        io.execute {
            var bytes: ByteArray? = null
            var name: String? = null
            val payload = try {
                name = displayName(target.uri)
                bytes = readBytes(target.uri)
                documentFor(bytes, name, target.mime ?: runCatching { contentResolver.getType(target.uri) }.getOrNull())
            } catch (_: SecurityException) {
                errorPayload(getString(R.string.error_no_permission))
            } catch (_: FileNotFoundException) {
                errorPayload(getString(R.string.error_not_found))
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo leer el archivo", e)
                errorPayload(getString(R.string.error_read, e.message ?: e.javaClass.simpleName))
            }
            val isDocument = payload.optString("kind") == "document"
            if (isDocument) extras(payload.put("editable", true))
            source = if (isDocument) target else null
            rebuiltFor = null
            mainHandler.post { deliver(payload) }

            val content = bytes
            if (isDocument && target.located == null && content != null) {
                val located = runCatching { vaults.locate(target.uri, name, content) }
                    .onFailure { Log.w(TAG, "No se pudo buscar la bóveda", it) }
                    .getOrNull()
                if (located != null && source === target) source = target.copy(located = located)
            }
        }
    }

    private fun documentFor(bytes: ByteArray?, name: String?, mime: String?): JSONObject {
        if (bytes == null) return errorPayload(getString(R.string.error_too_large, MAX_BYTES / (1024 * 1024)))
        val decoded = TextDecoder.decode(bytes)
        if (decoded.looksBinary) return errorPayload(getString(R.string.error_binary))
        return documentPayload(decoded.text, name, DocumentKind.detect(name, mime))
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

    private fun restartTiming() {
        startedAt = SystemClock.elapsedRealtime()
        timingLogged = false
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

    private fun showTitle(payload: JSONObject) {
        titleView.text = payload.optString("name").ifEmpty { getString(R.string.app_name) }
    }

    private fun send(payload: JSONObject) {
        webView.evaluateJavascript("window.visor.render($payload)", null)
    }

    private fun js(script: String) {
        if (::webView.isInitialized) webView.evaluateJavascript(script, null)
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
     * confirmar que quedó bien. Si el archivo está en una bóveda autorizada, se escribe a través
     * de ella (que tiene permiso de escritura aunque la app que lo abrió no lo diera).
     */
    private fun saveTask(line: Int, expectedLine: String, checked: Boolean) {
        io.execute {
            val current = source
            if (current == null) {
                mainHandler.post { taskFailed(line) }
                return@execute
            }
            val uri = current.writableUri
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
            mainHandler.post { onSaveOutcome(current, line, checked, outcome) }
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

    private fun onSaveOutcome(saved: Source, line: Int, checked: Boolean, outcome: SaveOutcome) {
        if (source?.uri != saved.uri) return // se abrió otra nota mientras tanto
        when (outcome) {
            is SaveOutcome.Saved -> {
                currentDocument?.put("text", outcome.text)
                js("window.visor.taskSaved($line, ${JSONObject.quote(outcome.newLine)}, $checked)")
            }
            SaveOutcome.ReadOnly -> {
                taskFailed(line)
                showReadOnlyDialog()
            }
            SaveOutcome.Outdated -> {
                taskFailed(line)
                Toast.makeText(this, R.string.save_outdated, Toast.LENGTH_LONG).show()
                load(saved) { it.put("keepScroll", true) }
            }
            is SaveOutcome.Failed -> {
                taskFailed(line)
                Toast.makeText(this, getString(R.string.save_failed, outcome.message), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun taskFailed(line: Int) = js("window.visor.taskFailed($line)")

    private fun showReadOnlyDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.read_only_title)
            .setMessage(R.string.read_only_message)
            .setPositiveButton(R.string.vault_choose) { _, _ -> pickVault() }
            .setNeutralButton(R.string.read_only_open) { _, _ -> pickFileInternal() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // --- Enlaces internos ---------------------------------------------------------------------

    private fun resolve(index: VaultIndex, kind: String, target: String, from: String): String? =
        if (kind == "wiki") {
            index.resolver.resolveWikilink(WikiTarget.parse(target).path, from)
        } else {
            index.resolver.resolvePath(target, from)
        }

    /** El renderizador pregunta qué enlaces existen y de dónde cargar las imágenes. */
    private fun resolveLinks(json: String) {
        io.execute {
            val current = source ?: return@execute
            val located = current.located
            val response = JSONObject().put("vault", located != null)
            val results = JSONObject()
            if (located != null) {
                val requests = runCatching { JSONArray(json) }.getOrNull() ?: JSONArray()
                var index = vaults.index(located.vault)
                var resolved = resolveAll(index, requests, located.relativePath)
                // Si falta algo, puede ser un archivo nuevo: se recorre la bóveda otra vez (una vez).
                if (resolved.values.any { it == null } && rebuiltFor != current.uri) {
                    rebuiltFor = current.uri
                    index = vaults.rebuild(located.vault)
                    resolved = resolveAll(index, requests, located.relativePath)
                }
                for ((key, path) in resolved) {
                    val result = JSONObject().put("exists", path != null)
                    if (path != null && isImage(path)) {
                        result.put("src", "/vault/${located.vault.key}/${Uri.encode(path, "/")}")
                    }
                    results.put(key, result)
                }
            }
            response.put("results", results)
            mainHandler.post {
                if (source?.uri == current.uri) js("window.visor.linksResolved($response)")
            }
        }
    }

    private fun resolveAll(index: VaultIndex, requests: JSONArray, from: String): Map<String, String?> {
        val resolved = LinkedHashMap<String, String?>()
        for (i in 0 until requests.length()) {
            val request = requests.optJSONObject(i) ?: continue
            val kind = request.optString("kind")
            val target = request.optString("target")
            resolved["$kind\n$target"] = resolve(index, kind, target, from)
        }
        return resolved
    }

    /** Tocar un enlace interno: abrir la nota (guardando esta en el historial) u otro archivo. */
    private fun openLink(kind: String, target: String, scrollY: Int) {
        io.execute {
            val current = source
            val located = current?.located
            if (current == null || located == null) {
                mainHandler.post {
                    pendingLink = PendingLink(kind, target, scrollY)
                    askForVault()
                }
                return@execute
            }
            var index = vaults.index(located.vault)
            var path = resolve(index, kind, target, located.relativePath)
            if (path == null) {
                index = vaults.rebuild(located.vault)
                path = resolve(index, kind, target, located.relativePath)
            }
            val found: String? = path
            val id = found?.let { index.documentIdFor(it) }
            if (found == null || id == null) {
                val name = if (kind == "wiki") WikiTarget.parse(target).path else LinkResolver.percentDecode(target)
                mainHandler.post { Toast.makeText(this, getString(R.string.link_missing, name), Toast.LENGTH_SHORT).show() }
                return@execute
            }
            val uri = vaults.documentUri(located.vault, id)
            val anchor = if (kind == "wiki") {
                WikiTarget.parse(target).subpath
            } else {
                LinkResolver.percentDecode(target.substringAfter('#', "")).ifEmpty { null }
            }
            mainHandler.post {
                if (opensInViewer(found)) {
                    history.addLast(HistoryEntry(current, scrollY))
                    updateBackHandling()
                    restartTiming()
                    load(Source(uri, null, Located(located.vault, found, uri))) { payload ->
                        anchor?.takeUnless { it.startsWith("^") }?.let { payload.put("anchor", it) }
                    }
                } else {
                    openWithOtherApp(uri, found)
                }
            }
        }
    }

    private fun opensInViewer(path: String): Boolean {
        val extension = path.substringAfterLast('.', "").lowercase()
        return DocumentKind.detect(path, null) == DocumentKind.MARKDOWN || extension == "txt"
    }

    private fun openWithOtherApp(uri: Uri, path: String) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeFor(path))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_to_open, Toast.LENGTH_SHORT).show()
        }
    }

    // --- Atrás: volver a la nota anterior -----------------------------------------------------

    private fun goBack() {
        val entry = history.removeLastOrNull() ?: return
        updateBackHandling()
        restartTiming()
        load(entry.source) { it.put("scrollTo", entry.scrollY) }
    }

    /**
     * Desde Android 13 el botón Atrás se intercepta registrando un callback (y solo mientras haya
     * historial, para que la animación de volver al gestor de archivos siga funcionando).
     */
    private fun updateBackHandling() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) updateBackCallback()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun updateBackCallback() {
        val callback = backCallback as? OnBackInvokedCallback
            ?: OnBackInvokedCallback { goBack() }.also { backCallback = it }
        if (history.isNotEmpty() && !backRegistered) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            backRegistered = true
        } else if (history.isEmpty() && backRegistered) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
            backRegistered = false
        }
    }

    @Deprecated("Solo se usa hasta Android 12; después, OnBackInvokedCallback")
    override fun onBackPressed() {
        if (history.isNotEmpty()) {
            goBack()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    // --- Carpetas autorizadas -----------------------------------------------------------------

    private fun askForVault() {
        val message = if (vaults.all().isEmpty()) R.string.vault_needed_first else R.string.vault_needed_other
        AlertDialog.Builder(this)
            .setTitle(R.string.vault_needed_title)
            .setMessage(message)
            .setPositiveButton(R.string.vault_choose) { _, _ -> pickVault() }
            .setNegativeButton(android.R.string.cancel) { _, _ -> pendingLink = null }
            .setOnCancelListener { pendingLink = null }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun pickVault() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
        // Abrir el selector cerca de la nota actual, si es del almacenamiento del teléfono.
        source?.uri?.takeIf { it.authority == "com.android.externalstorage.documents" }?.let {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, it)
        }
        try {
            startActivityForResult(intent, REQUEST_PICK_VAULT)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.error_no_picker, Toast.LENGTH_SHORT).show()
        }
    }

    /** Tras autorizar una carpeta: buscar en ella la nota actual y seguir con el enlace pendiente. */
    private fun onVaultPicked(treeUri: Uri) {
        io.execute {
            val added = runCatching { vaults.add(treeUri) }
                .onFailure { Log.w(TAG, "No se pudo autorizar la carpeta", it) }
                .getOrNull()
            val current = source
            if (added != null && current != null && current.located == null) {
                val located = runCatching {
                    val bytes = readBytes(current.uri) ?: return@runCatching null
                    vaults.locate(current.uri, displayName(current.uri), bytes)
                }.getOrNull()
                if (located != null && source === current) source = current.copy(located = located)
            }
            rebuiltFor = null
            val nowLocated = source?.located != null
            mainHandler.post {
                if (added == null) {
                    Toast.makeText(this, R.string.vault_failed, Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, getString(R.string.vault_added, added.name), Toast.LENGTH_SHORT).show()
                }
                val link = pendingLink
                pendingLink = null
                if (link != null) {
                    if (nowLocated) openLink(link.kind, link.target, link.scrollY)
                    else if (added != null) Toast.makeText(this, R.string.vault_not_containing, Toast.LENGTH_LONG).show()
                }
                js("window.visor.refreshLinks()")
            }
        }
    }

    private fun showVaults() {
        val list = vaults.all()
        AlertDialog.Builder(this)
            .setTitle(R.string.vaults_title)
            .apply {
                if (list.isEmpty()) {
                    setMessage(R.string.vaults_empty)
                } else {
                    setItems(list.map { it.name }.toTypedArray()) { _, which -> confirmRemoveVault(list[which]) }
                }
            }
            .setPositiveButton(R.string.vaults_add) { _, _ -> pickVault() }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    private fun confirmRemoveVault(vault: Vault) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.vault_remove_title, vault.name))
            .setMessage(R.string.vault_remove_message)
            .setPositiveButton(R.string.vault_remove) { _, _ ->
                io.execute {
                    vaults.remove(vault)
                    val current = source
                    if (current?.located?.vault?.key == vault.key) source = current.copy(located = null)
                    mainHandler.post { js("window.visor.refreshLinks()") }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Sirve a la WebView los archivos de las bóvedas: /vault/<clave>/<ruta relativa>. */
    private inner class VaultFiles : WebViewAssetLoader.PathHandler {
        override fun handle(path: String): WebResourceResponse? {
            val vault = vaults.byKey(path.substringBefore('/')) ?: return null
            val relative = path.substringAfter('/', "")
            return try {
                val id = vaults.index(vault).documentIdFor(relative) ?: return null
                val stream = contentResolver.openInputStream(vaults.documentUri(vault, id)) ?: return null
                WebResourceResponse(mimeFor(relative), null, stream)
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo servir $relative", e)
                null
            }
        }
    }

    // --- Puente con el JavaScript ---------------------------------------------------------------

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

        @JavascriptInterface
        fun resolveLinks(json: String) = mainHandler.post { this@ViewerActivity.resolveLinks(json) }

        @JavascriptInterface
        fun openLink(kind: String, target: String, scrollY: Int) =
            mainHandler.post { this@ViewerActivity.openLink(kind, target, scrollY) }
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
            menu.add(0, MENU_VAULTS, 2, R.string.menu_vaults)
            menu.add(0, MENU_VERSION, 3, getString(R.string.menu_version, BuildConfig.VERSION_NAME)).isEnabled = false
            setOnMenuItemClickListener {
                when (it.itemId) {
                    MENU_OPEN -> pickFileInternal()
                    MENU_TOGGLE_MODE -> toggleMode()
                    MENU_VAULTS -> showVaults()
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
        const val REQUEST_PICK_VAULT = 2
        const val MENU_OPEN = 1
        const val MENU_VERSION = 2
        const val MENU_TOGGLE_MODE = 3
        const val MENU_VAULTS = 4

        private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "avif")

        fun isImage(path: String) = path.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

        fun mimeFor(path: String): String {
            val extension = path.substringAfterLast('.', "").lowercase()
            return when (extension) {
                "svg" -> "image/svg+xml"
                "md", "markdown" -> "text/markdown"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
            }
        }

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
