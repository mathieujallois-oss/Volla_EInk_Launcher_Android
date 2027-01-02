package com.amiigo.harmattan

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import java.io.File
import java.io.FileInputStream

/**
 * JASM (funabab/jasm, Apache-2.0) intégré à Meego Update.
 *
 * Un JAR importé dans la bibliothèque Jeux est servi localement à la
 * WebView sous une origine HTTPS stable : l'émulateur, ses workers et son
 * WebAssembly viennent des assets de l'APK, donc le jeu fonctionne hors
 * ligne et ses sauvegardes restent dans le stockage local de la WebView.
 * Le catalogue, lui, ouvre la bibliothèque JASM en ligne (13 745 jeux de
 * l'Internet Archive) dans la même WebView.
 */
class JasmActivity : Activity() {

    private lateinit var webView: WebView
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var catalogue = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        catalogue = intent.getBooleanExtra(EXTRA_CATALOGUE, false)

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.userAgentString = settings.userAgentString + " MeegoUpdate/JASM"
            webViewClient = LocalJasmClient()
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    view: WebView?,
                    callback: ValueCallback<Array<Uri>>?,
                    params: FileChooserParams?
                ): Boolean {
                    fileChooserCallback?.onReceiveValue(null)
                    fileChooserCallback = callback
                    val chooser = params?.createIntent() ?: Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*")
                    return runCatching {
                        @Suppress("DEPRECATION")
                        startActivityForResult(chooser, REQ_FILE_CHOOSER)
                        true
                    }.getOrElse {
                        fileChooserCallback = null
                        false
                    }
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    // Caméra et micro des jeux J2ME : refusés par défaut, aucun
                    // accès silencieux depuis le lanceur.
                    request?.deny()
                }
            }
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(webView)
        })
        hideSystemBars()

        if (catalogue) {
            webView.loadUrl(CATALOGUE_URL)
        } else {
            val fileName = intent.getStringExtra(EXTRA_FILE).orEmpty()
            val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Jeu Java" }
            if (fileName.isBlank()) {
                Toast.makeText(this, "Jeu Java introuvable", Toast.LENGTH_LONG).show()
                finish()
                return
            }
            val url = Uri.Builder()
                .scheme("https")
                .authority(LOCAL_HOST)
                .path("/index.html")
                .appendQueryParameter("jar", "/games/$fileName")
                .appendQueryParameter("title", title)
                .appendQueryParameter("id", "meego-j2me-" + fileName.hashCode().toUInt().toString(16))
                .build()
                .toString()
            webView.loadUrl(url)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_FILE_CHOOSER) return
        val callback = fileChooserCallback
        fileChooserCallback = null
        if (callback == null) return
        val uris = ArrayList<Uri>()
        if (resultCode == RESULT_OK && data != null) {
            data.data?.let { uris += it }
            data.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) uris += clip.getItemAt(i).uri
            }
        }
        callback.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (catalogue && ::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onPause() {
        if (::webView.isInitialized) webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.onResume()
    }

    override fun onDestroy() {
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = null
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun hideSystemBars() {
        runCatching {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    private inner class LocalJasmClient : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            val uri = request?.url ?: return null
            if (uri.scheme != "https" || uri.host != LOCAL_HOST) return null
            val path = uri.path.orEmpty()
            return when {
                path == "/" || path == "/index.html" ->
                    assetResponse("jasm/index.html", "text/html")
                path == "/jasm.js" ->
                    assetResponse("jasm/jasm.js", "text/javascript")
                path == "/player.css" ->
                    assetResponse("jasm/player.css", "text/css")
                path.startsWith("/files/") -> {
                    val name = path.removePrefix("/files/")
                    if (name.isBlank() || name.contains('/') || name.contains("..")) null
                    else assetResponse("jasm/files/$name", mimeOf(name))
                }
                path.startsWith("/games/") -> gameResponse(path.removePrefix("/games/"))
                else -> null
            }
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            val uri = request?.url ?: return false
            val host = uri.host.orEmpty()
            if (host == LOCAL_HOST || host == "jasm.devfunsho.me" || host.endsWith(".devfunsho.me")) {
                return false
            }
            if (uri.scheme == "http" || uri.scheme == "https") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                return true
            }
            return false
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?
        ) {
            super.onReceivedError(view, request, error)
            if (request?.isForMainFrame == true) {
                Toast.makeText(
                    this@JasmActivity,
                    if (catalogue) "Catalogue JASM inaccessible : vérifie la connexion"
                    else "JASM n'a pas pu démarrer ce jeu",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        private fun assetResponse(assetPath: String, mime: String): WebResourceResponse? =
            runCatching {
                WebResourceResponse(
                    mime,
                    "UTF-8",
                    200,
                    "OK",
                    mapOf(
                        "Cache-Control" to "no-cache",
                        "Access-Control-Allow-Origin" to "*"
                    ),
                    assets.open(assetPath)
                )
            }.getOrNull()

        private fun gameResponse(rawName: String): WebResourceResponse? {
            val name = Uri.decode(rawName)
            if (name.isBlank() || name.contains('/') || name.contains('\\')) return null
            val dir = File(filesDir, "j2me").canonicalFile
            val file = File(dir, name).canonicalFile
            if (file.parentFile != dir || !file.isFile) return null
            return runCatching {
                WebResourceResponse(
                    "application/java-archive",
                    null,
                    200,
                    "OK",
                    mapOf(
                        "Cache-Control" to "no-store",
                        "Access-Control-Allow-Origin" to "*"
                    ),
                    FileInputStream(file)
                )
            }.getOrNull()
        }

        private fun mimeOf(name: String): String = when {
            name.endsWith(".wasm", true) -> "application/wasm"
            name.endsWith(".js", true) -> "text/javascript"
            name.endsWith(".css", true) -> "text/css"
            name.endsWith(".html", true) -> "text/html"
            else -> "application/octet-stream"
        }
    }

    companion object {
        const val EXTRA_FILE = "jasm_file"
        const val EXTRA_TITLE = "jasm_title"
        const val EXTRA_CATALOGUE = "jasm_catalogue"
        private const val LOCAL_HOST = "meego.jasm.local"
        private const val CATALOGUE_URL = "https://jasm.devfunsho.me/"
        private const val REQ_FILE_CHOOSER = 0x92
    }
}
