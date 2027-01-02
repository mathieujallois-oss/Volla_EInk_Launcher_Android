package com.amiigo.harmattan

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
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
    private var gameTitle = "Jeu Java"
    private var maskEnabled = true
    private var cataloguePlaying = false
    private var catalogueUrl = CATALOGUE_URL
    private var catalogueLabel = "Catalogue JASM"
    private val isJasmCatalogue: Boolean get() = catalogueUrl.contains("devfunsho.me")
    private val dpadState = BooleanArray(4)

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        catalogue = intent.getBooleanExtra(EXTRA_CATALOGUE, false)
        catalogueUrl = intent.getStringExtra(EXTRA_URL).orEmpty().ifBlank { CATALOGUE_URL }
        catalogueLabel = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "Catalogue JASM" }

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
            if (catalogue && isJasmCatalogue) addJavascriptInterface(CatalogueBridge(), "MeegoJasm")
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
        gameTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Jeu Java" }
        buildLayout()
        hideSystemBars()

        if (catalogue) {
            webView.loadUrl(catalogueUrl)
        } else {
            val fileName = intent.getStringExtra(EXTRA_FILE).orEmpty()
            val title = gameTitle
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

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::webView.isInitialized) buildLayout()
    }

    /**
     * Masque Game Boy noir OLED autour du jeu Java : même cadre, même croix
     * et mêmes boutons que la console Game Boy de Jeux. Croix = directions,
     * A = OK (fire), B = retour (touche douce droite), SELECT = menu
     * (touche douce gauche), START = pause. Le bouton Clavier réaffiche le
     * clavier téléphone JASM pour les jeux qui exigent les chiffres.
     * Le catalogue reste plein écran, sans masque, pour naviguer.
     */
    private fun buildLayout() {
        (webView.parent as? ViewGroup)?.removeView(webView)
        if (catalogue && !cataloguePlaying) {
            // Navigation du catalogue plein écran ; le masque Game Boy
            // apparaît tout seul dès qu'un jeu démarre (voir le pont JS).
            val browse = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.BLACK)
                setPadding(dp(10), dp(8), dp(10), 0)
            }
            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            fun barButton(label: String, action: () -> Unit): Button = Button(this).apply {
                text = label
                textSize = 14f
                isAllCaps = false
                setTextColor(Color.parseColor("#CCCCCC"))
                setBackgroundColor(Color.TRANSPARENT)
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener { action() }
            }
            bar.addView(barButton("☰ Jeux") { finish() })
            bar.addView(TextView(this).apply {
                text = catalogueLabel
                textSize = 14f
                setTextColor(Color.parseColor("#8A8A8A"))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            if (isJasmCatalogue) {
                lateinit var autoButton: Button
                autoButton = barButton(if (maskEnabled) "Masque auto ✓" else "Masque auto") {
                    maskEnabled = !maskEnabled
                    autoButton.text = if (maskEnabled) "Masque auto ✓" else "Masque auto"
                }
                bar.addView(autoButton)
            }
            browse.addView(bar)
            webView.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            browse.addView(webView)
            setContentView(browse)
            hideSystemBars()
            return
        }

        val landscape = resources.displayMetrics.widthPixels > resources.displayMetrics.heightPixels
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }

        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun tool(label: String, action: () -> Unit): Button = Button(this).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.parseColor("#CCCCCC"))
            setBackgroundColor(Color.TRANSPARENT)
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { action() }
        }
        tools.addView(tool(if (catalogue) "☰ Catalogue" else "☰ Jeux") {
            if (catalogue && webView.canGoBack()) webView.goBack() else finish()
        })
        tools.addView(TextView(this).apply {
            text = gameTitle
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#8A8A8A"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        lateinit var maskButton: Button
        maskButton = tool(if (maskEnabled) "Clavier" else "Masque") {
            maskEnabled = !maskEnabled
            maskButton.text = if (maskEnabled) "Clavier" else "Masque"
            webView.evaluateJavascript(
                "window.meegoJasmKeypad && window.meegoJasmKeypad(${!maskEnabled})", null
            )
            buildLayout()
        }
        tools.addView(maskButton)
        root.addView(tools)

        val screenFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#101010"))
                setStroke(dp(1), Color.parseColor("#2A2A2A"))
            }
        }
        webView.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        screenFrame.addView(webView)
        screenFrame.addView(TextView(this).apply {
            text = "●  GAME BOY · JAVA"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.18f
            setTextColor(Color.parseColor("#7A7A7A"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        })

        if (!maskEnabled) {
            root.addView(screenFrame, LinearLayout.LayoutParams(-1, 0, 1f))
            setContentView(root)
            hideSystemBars()
            return
        }

        val dpad = GameBoyDpadView(this).apply {
            applyStyle(Color.parseColor("#1C1C1C"), Color.parseColor("#3A3A3A"), Color.parseColor("#8E1F4F"))
            onDirectionChanged = { up, down, left, right ->
                val next = booleanArrayOf(up, down, left, right)
                val keys = arrayOf("up", "down", "left", "right")
                for (i in keys.indices) {
                    if (next[i] != dpadState[i]) sendKey(keys[i], next[i])
                    dpadState[i] = next[i]
                }
            }
        }
        val abBox = FrameLayout(this)
        abBox.addView(roundButton("B", "softr"), FrameLayout.LayoutParams(dp(76), dp(76)).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            leftMargin = dp(18)
            bottomMargin = dp(18)
        })
        abBox.addView(roundButton("A", "fire"), FrameLayout.LayoutParams(dp(76), dp(76)).apply {
            gravity = Gravity.TOP or Gravity.END
            rightMargin = dp(10)
            topMargin = dp(18)
        })

        val pills = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(2))
        }
        pills.addView(pillButton("SELECT", "softl"))
        pills.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(42), 1) })
        pills.addView(Button(this).apply {
            text = "START"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
            isAllCaps = false
            setTextColor(Color.parseColor("#AAAAAA"))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#222222"))
                setStroke(dp(1), Color.parseColor("#3A3A3A"))
            }
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(18), dp(2), dp(18), dp(2))
            rotation = -18f
            layoutParams = LinearLayout.LayoutParams(dp(96), dp(30))
            setOnClickListener {
                performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                webView.evaluateJavascript(
                    "window.meegoJasmPauseToggle && window.meegoJasmPauseToggle()", null
                )
            }
        })

        if (landscape) {
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            dpad.layoutParams = LinearLayout.LayoutParams(dp(190), dp(190))
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(dpad)
            }, LinearLayout.LayoutParams(dp(210), -1))
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(screenFrame, LinearLayout.LayoutParams(-1, 0, 1f))
                addView(pills)
            }, LinearLayout.LayoutParams(0, -1, 1f))
            abBox.layoutParams = LinearLayout.LayoutParams(dp(190), dp(190))
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(abBox)
            }, LinearLayout.LayoutParams(dp(210), -1))
            root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            root.addView(screenFrame, LinearLayout.LayoutParams(-1, 0, 1.15f))
            val controls = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(14), dp(6), 0)
            }
            dpad.layoutParams = LinearLayout.LayoutParams(0, dp(168), 1f)
            abBox.layoutParams = LinearLayout.LayoutParams(0, dp(168), 1f)
            controls.addView(dpad)
            controls.addView(abBox)
            root.addView(controls, LinearLayout.LayoutParams(-1, 0, 1f))
            root.addView(pills)
            root.addView(TextView(this).apply {
                text = "A OK · B retour · SELECT menu · START pause"
                textSize = 12f
                setTextColor(Color.parseColor("#666666"))
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            })
            root.addView(TextView(this).apply {
                text = "╱╱╱╱╱╱"
                textSize = 16f
                setTextColor(Color.parseColor("#333333"))
                gravity = Gravity.END
                setPadding(0, 0, dp(18), 0)
            })
        }
        setContentView(root)
        hideSystemBars()
    }

    private fun sendKey(key: String, down: Boolean) {
        if (!::webView.isInitialized) return
        webView.evaluateJavascript(
            "window.meegoJasmKey && window.meegoJasmKey('$key', $down)", null
        )
    }

    private fun roundButton(label: String, key: String): Button = Button(this).apply {
        text = label
        textSize = 24f
        typeface = Typeface.DEFAULT_BOLD
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#8E1F4F"))
            setStroke(dp(2), Color.parseColor("#5E1233"))
        }
        setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sendKey(key, true)
                    v.alpha = 0.65f
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    sendKey(key, false)
                    v.alpha = 1f
                }
            }
            true
        }
    }

    private fun pillButton(label: String, key: String): Button = Button(this).apply {
        text = label
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.12f
        isAllCaps = false
        setTextColor(Color.parseColor("#AAAAAA"))
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(Color.parseColor("#222222"))
            setStroke(dp(1), Color.parseColor("#3A3A3A"))
        }
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(18), dp(2), dp(18), dp(2))
        rotation = -18f
        layoutParams = LinearLayout.LayoutParams(dp(96), dp(30))
        setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sendKey(key, true)
                    v.alpha = 0.6f
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    sendKey(key, false)
                    v.alpha = 1f
                }
            }
            true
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

    /** Pont catalogue -> natif : un jeu vient de démarrer ou de se fermer. */
    private inner class CatalogueBridge {
        @JavascriptInterface
        fun gameState(playing: Boolean, title: String) {
            runOnUiThread {
                if (title.isNotBlank()) gameTitle = title
                if (playing != cataloguePlaying) {
                    cataloguePlaying = playing
                    buildLayout()
                    if (playing) injectCatalogueBridge()
                }
            }
        }
    }

    /**
     * Sur le site du catalogue, guette l'élément lecteur JASM : dès qu'un
     * jeu tourne, expose les mêmes fonctions que la page locale (touches,
     * clavier, pause) pour que le masque Game Boy natif le pilote, et
     * prévient le natif pour afficher ou retirer le masque.
     */
    private fun injectCatalogueBridge() {
        if (!catalogue || !isJasmCatalogue || !::webView.isInitialized) return
        val mask = maskEnabled
        webView.evaluateJavascript(
            """
            (function() {
              if (window.__meegoJasmWatch) return;
              window.__meegoJasmWatch = true;
              var wasPlaying = false;
              function player() { return document.querySelector('jasm-player'); }
              window.meegoJasmKey = function(key, down) {
                var p = player(); if (!p) return;
                try { if (down) p.hold(key); else p.release(key); } catch (e) {}
              };
              window.meegoJasmKeypad = function(on) {
                var p = player(); if (p) p.setAttribute('keypad', on ? 'on' : 'off');
              };
              window.meegoJasmPauseToggle = function() {
                var p = player(); if (!p) return;
                try {
                  if (p.player && p.player.state === 'paused') p.play(); else p.pause();
                } catch (e) {}
              };
              setInterval(function() {
                var p = player();
                var playing = !!p;
                if (playing && !wasPlaying) {
                  p.setAttribute('keypad', ${if (mask) "'off'" else "'on'"});
                }
                if (playing !== wasPlaying) {
                  wasPlaying = playing;
                  var t = p ? (p.getAttribute('game-title') || document.title || '') : '';
                  if (window.MeegoJasm) MeegoJasm.gameState(playing, t);
                }
              }, 500);
            })();
            """.trimIndent(), null
        )
    }

    private inner class LocalJasmClient : WebViewClient() {
        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            injectCatalogueBridge()
        }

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
            if (host == LOCAL_HOST || host == "jasm.devfunsho.me" || host.endsWith(".devfunsho.me") ||
                host == "analogbits.github.io") {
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
                    if (catalogue) "$catalogueLabel inaccessible : vérifie la connexion"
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
        const val EXTRA_URL = "catalogue_url"
        const val EXTRA_LABEL = "catalogue_label"
        private const val LOCAL_HOST = "meego.jasm.local"
        private const val CATALOGUE_URL = "https://jasm.devfunsho.me/"
        private const val REQ_FILE_CHOOSER = 0x92
    }
}
