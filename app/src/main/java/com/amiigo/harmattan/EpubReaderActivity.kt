package com.amiigo.harmattan

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.Html
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.URLDecoder
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Lecteur EPUB intégré, plein écran, mise en page de liseuse : page papier,
 * marges réglables, boutons en bas, voix Google, boutons de volume pour
 * tourner les pages (et régler le son pendant la lecture à voix haute).
 */
class EpubReaderActivity : Activity() {

    private data class Chapter(val title: String, val paragraphs: List<String>)
    private data class Block(val chapter: Int, val paragraph: Int, val text: String)
    private data class Page(val blocks: List<Block>) {
        val chapter: Int get() = blocks.firstOrNull()?.chapter ?: 0
    }

    private val prefs get() = getSharedPreferences("epub_reader", Context.MODE_PRIVATE)
    private var chapters: List<Chapter> = emptyList()
    private var pages: List<Page> = emptyList()
    private var pageIndex = 0
    private var bookKey = "book"
    private var bookTitle = "Livre"

    private lateinit var root: LinearLayout
    private lateinit var topBar: TextView
    private lateinit var pageView: TextView
    private lateinit var progressBar: TextView
    private lateinit var playButton: Button

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsTriedGoogle = false
    private var speaking = false
    private var speakBlock = 0 // index du bloc lu dans la page courante
    private var frenchVoices: List<Voice> = emptyList()

    // Réglages de lecture (menu Aa), mémorisés.
    private var fontSp: Float
        get() = prefs.getFloat("font_sp", 19f)
        set(v) { prefs.edit().putFloat("font_sp", v).apply() }
    private var lineSpacing: Float
        get() = prefs.getFloat("line_spacing", 1.35f)
        set(v) { prefs.edit().putFloat("line_spacing", v).apply() }
    private var marginDp: Int
        get() = prefs.getInt("margin_dp", 22)
        set(v) { prefs.edit().putInt("margin_dp", v).apply() }
    private var themeIdx: Int // 0 Papier, 1 Sépia, 2 Nuit OLED
        get() = prefs.getInt("theme", 0)
        set(v) { prefs.edit().putInt("theme", v).apply() }
    private var fontIdx: Int // 0 Serif, 1 Sans, 2 Mono
        get() = prefs.getInt("font", 0)
        set(v) { prefs.edit().putInt("font", v).apply() }
    private var justify: Boolean
        get() = prefs.getBoolean("justify", true)
        set(v) { prefs.edit().putBoolean("justify", v).apply() }
    private var ttsRate: Float
        get() = prefs.getFloat("tts_rate", 1.0f)
        set(v) { prefs.edit().putFloat("tts_rate", v).apply() }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity

    private val bgColor: Int get() = when (themeIdx) {
        1 -> Color.parseColor("#F3E5C8")
        2 -> Color.BLACK
        else -> Color.parseColor("#FAF7EF")
    }
    private val fgColor: Int get() = when (themeIdx) {
        1 -> Color.parseColor("#3B2F1E")
        2 -> Color.parseColor("#E8E8E8")
        else -> Color.parseColor("#1A1A1A")
    }
    private val mutedColor: Int get() = when (themeIdx) {
        2 -> Color.parseColor("#8A8A8A")
        else -> Color.parseColor("#7A7466")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        TodayExtras.init(this)
        bookTitle = TodayExtras.epubTitle ?: "Livre"
        val uri = TodayExtras.epubUri?.let { Uri.parse(it) }
        bookKey = "book_" + (TodayExtras.epubUri?.hashCode() ?: 0)
        buildUi()
        hideSystemBars()
        initTts(google = true)
        if (uri == null) {
            pageView.text = "Aucun livre choisi.\n\nChoisis ton livre EPUB dans les options du feed (appui long sur Today → Feed)."
            return
        }
        pageView.text = "Ouverture du livre…"
        Thread {
            val parsed = runCatching { parseEpub(uri) }.getOrNull()
            runOnUiThread {
                if (parsed.isNullOrEmpty()) {
                    pageView.text = "Ce livre n'a pas pu être lu ici.\n\nVérifie que le fichier EPUB est toujours accessible, puis choisis-le à nouveau dans les options du feed."
                } else {
                    chapters = parsed
                    repaginate(restore = true)
                }
            }
        }.start()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        runCatching {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    override fun onDestroy() {
        saveProgress()
        runCatching { tts?.stop(); tts?.shutdown() }
        super.onDestroy()
    }

    // ---------- interface : page plein écran, boutons en bas ----------

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
        }
        topBar = TextView(this).apply {
            textSize = 13f
            setTextColor(mutedColor)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(4))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        pageView = TextView(this).apply {
            setTextColor(fgColor)
            gravity = Gravity.TOP or Gravity.START
            includeFontPadding = false
            setOnClickListener { /* zones tactiles gérées ci-dessous */ }
            setOnTouchListener { v, e ->
                if (e.actionMasked == android.view.MotionEvent.ACTION_UP && pages.isNotEmpty()) {
                    when {
                        e.x < v.width * 0.28f -> prevPage()
                        e.x > v.width * 0.72f -> nextPage()
                    }
                }
                true
            }
        }
        progressBar = TextView(this).apply {
            textSize = 12f
            setTextColor(mutedColor)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(4), dp(16), dp(2))
        }
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(10))
        }
        fun barButton(label: String, action: () -> Unit): Button = Button(this).apply {
            text = label
            textSize = 17f
            isAllCaps = false
            setTextColor(fgColor)
            setBackgroundColor(Color.TRANSPARENT)
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(4), dp(8), dp(4), dp(8))
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        bottom.addView(barButton("‹") { prevPage() })
        playButton = barButton("▶ Lire") { toggleSpeak() }
        bottom.addView(playButton)
        bottom.addView(barButton("Aa") { showAaMenu() })
        bottom.addView(barButton("☰") { showChapters() })
        bottom.addView(barButton("🔉") { adjustVolume(raise = false) })
        bottom.addView(barButton("🔊") { adjustVolume(raise = true) })
        bottom.addView(barButton("›") { nextPage() })

        root.addView(topBar, LinearLayout.LayoutParams(-1, -2))
        root.addView(pageView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(progressBar, LinearLayout.LayoutParams(-1, -2))
        root.addView(bottom, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        applyTextStyle()
        // Repaginer dès que la taille réelle de la page est connue.
        pageView.post { if (chapters.isNotEmpty() && pages.isEmpty()) repaginate(restore = true) }
    }

    private fun typeface(): Typeface = when (fontIdx) {
        1 -> Typeface.SANS_SERIF
        2 -> Typeface.MONOSPACE
        else -> Typeface.SERIF
    }

    private fun applyTextStyle() {
        root.setBackgroundColor(bgColor)
        topBar.setTextColor(mutedColor)
        progressBar.setTextColor(mutedColor)
        pageView.setTextColor(fgColor)
        pageView.typeface = typeface()
        pageView.textSize = fontSp
        pageView.setLineSpacing(0f, lineSpacing)
        pageView.setPadding(dp(marginDp), dp(8), dp(marginDp), dp(8))
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            pageView.justificationMode = if (justify) {
                android.text.Layout.JUSTIFICATION_MODE_INTER_WORD
            } else {
                android.text.Layout.JUSTIFICATION_MODE_NONE
            }
        }
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            if (child is LinearLayout) {
                for (j in 0 until child.childCount) {
                    (child.getChildAt(j) as? Button)?.setTextColor(fgColor)
                }
            }
        }
    }

    // ---------- pagination mesurée ----------

    private fun textPaint(): TextPaint = TextPaint().apply {
        isAntiAlias = true
        typeface = typeface()
        textSize = sp(fontSp)
        color = fgColor
    }

    private fun layoutHeight(text: String, width: Int): Int {
        if (text.isEmpty()) return 0
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint(), max(1, width))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, lineSpacing)
            .setIncludePad(false)
            .build()
        return layout.height
    }

    /** Découpe un paragraphe long en morceaux lisibles (phrases), sans perdre le fil. */
    private fun splitParagraph(text: String): List<String> {
        if (text.length <= 700) return listOf(text)
        val out = ArrayList<String>()
        var rest = text
        while (rest.length > 700) {
            var cut = rest.lastIndexOf(". ", 700)
            if (cut < 200) cut = rest.lastIndexOf(' ', 700)
            if (cut < 200) cut = 700
            out += rest.substring(0, cut + 1).trim()
            rest = rest.substring(cut + 1).trim()
        }
        if (rest.isNotEmpty()) out += rest
        return out
    }

    private fun repaginate(restore: Boolean) {
        val width = pageView.width - dp(marginDp) * 2
        val height = pageView.height - dp(16)
        if (width <= 0 || height <= 0 || chapters.isEmpty()) {
            pageView.post { repaginate(restore) }
            return
        }
        val anchorChapter: Int
        val anchorParagraph: Int
        if (restore) {
            anchorChapter = prefs.getInt(bookKey + "_ch", 0)
            anchorParagraph = prefs.getInt(bookKey + "_para", 0)
        } else {
            val first = pages.getOrNull(pageIndex)?.blocks?.firstOrNull()
            anchorChapter = first?.chapter ?: 0
            anchorParagraph = first?.paragraph ?: 0
        }
        val built = ArrayList<Page>()
        var current = ArrayList<Block>()
        var currentText = StringBuilder()
        fun flush() {
            if (current.isNotEmpty()) {
                built += Page(current)
                current = ArrayList()
                currentText = StringBuilder()
            }
        }
        chapters.forEachIndexed { ci, chapter ->
            flush() // chaque chapitre commence sur une page neuve, comme une liseuse
            chapter.paragraphs.forEachIndexed { pi, para ->
                for (piece in splitParagraph(para)) {
                    val block = Block(ci, pi, piece)
                    val candidate = if (currentText.isEmpty()) piece else currentText.toString() + "\n\n" + piece
                    if (current.isNotEmpty() && layoutHeight(candidate, width) > height) {
                        flush()
                        current += block
                        currentText = StringBuilder(piece)
                    } else {
                        current += block
                        currentText = StringBuilder(candidate)
                    }
                }
            }
        }
        flush()
        pages = built.ifEmpty { listOf(Page(listOf(Block(0, 0, "Livre vide.")))) }
        pageIndex = pages.indexOfFirst { page ->
            page.blocks.any { it.chapter == anchorChapter && it.paragraph >= anchorParagraph } &&
                page.chapter == anchorChapter
        }.takeIf { it >= 0 } ?: pages.indexOfFirst { it.chapter >= anchorChapter }.coerceAtLeast(0)
        speakBlock = 0
        showPage()
    }

    private fun showPage() {
        val page = pages.getOrNull(pageIndex) ?: return
        applyTextStyle()
        val chapter = chapters.getOrNull(page.chapter)
        topBar.text = bookTitle + (chapter?.let { "  ·  " + it.title } ?: "")
        val full = page.blocks.joinToString("\n\n") { it.text }
        if (speaking && speakBlock in page.blocks.indices) {
            val spannable = SpannableString(full)
            var start = 0
            page.blocks.forEachIndexed { i, block ->
                val end = start + block.text.length
                if (i == speakBlock) {
                    val highlight = if (themeIdx == 2) Color.parseColor("#334155") else Color.parseColor("#FDE68A")
                    spannable.setSpan(BackgroundColorSpan(highlight), start, min(end, full.length), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                start = end + 2
            }
            pageView.text = spannable
        } else {
            pageView.text = full
        }
        val percent = if (pages.size <= 1) 100 else (pageIndex * 100 / (pages.size - 1))
        progressBar.text = "Chapitre ${page.chapter + 1}/${chapters.size}  ·  Page ${pageIndex + 1}/${pages.size}  ·  $percent %"
        playButton.text = if (speaking) "⏸ Pause" else "▶ Lire"
        saveProgress()
    }

    private fun saveProgress() {
        val first = pages.getOrNull(pageIndex)?.blocks?.firstOrNull() ?: return
        prefs.edit()
            .putInt(bookKey + "_ch", first.chapter)
            .putInt(bookKey + "_para", first.paragraph)
            .apply()
    }

    private fun prevPage() {
        if (pageIndex > 0) {
            stopSpeaking()
            pageIndex--
            speakBlock = 0
            showPage()
        }
    }

    private fun nextPage() {
        if (pageIndex < pages.lastIndex) {
            stopSpeaking()
            pageIndex++
            speakBlock = 0
            showPage()
        }
    }

    // ---------- boutons de volume : pages, ou son pendant la voix ----------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (speaking) adjustVolume(raise = true) else prevPage()
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (speaking) adjustVolume(raise = false) else nextPage()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun adjustVolume(raise: Boolean) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
    }

    // ---------- lecture à voix haute, voix Google en priorité ----------

    private fun initTts(google: Boolean) {
        ttsTriedGoogle = google
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                setupVoice()
            } else if (google) {
                // Moteur Google absent : moteur par défaut du téléphone.
                runCatching { tts?.shutdown() }
                initTts(google = false)
            } else {
                ttsReady = false
            }
        }
        tts = if (google) {
            runCatching { TextToSpeech(this, listener, "com.google.android.tts") }
                .getOrElse { TextToSpeech(this, listener) }
        } else {
            TextToSpeech(this, listener)
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                runOnUiThread { advanceSpeech() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                runOnUiThread { advanceSpeech() }
            }
        })
    }

    private fun setupVoice() {
        val engine = tts ?: return
        runCatching {
            frenchVoices = engine.voices.orEmpty()
                .filter { it.locale.language == "fr" }
                .sortedBy { it.name }
            val saved = prefs.getString("tts_voice", null)
            val chosen = frenchVoices.firstOrNull { it.name == saved }
                ?: frenchVoices.firstOrNull { !it.isNetworkConnectionRequired }
                ?: frenchVoices.firstOrNull()
            if (chosen != null) engine.voice = chosen else engine.language = Locale.FRENCH
            engine.setSpeechRate(ttsRate)
        }
    }

    private fun toggleSpeak() {
        if (speaking) {
            stopSpeaking()
            showPage()
            return
        }
        if (pages.isEmpty()) return
        if (!ttsReady) {
            Toast.makeText(this, "La voix démarre, réessaie dans un instant", Toast.LENGTH_SHORT).show()
            if (tts == null) initTts(google = true)
            return
        }
        speaking = true
        speakCurrentBlock()
    }

    private fun stopSpeaking() {
        speaking = false
        runCatching { tts?.stop() }
    }

    private fun speakCurrentBlock() {
        val page = pages.getOrNull(pageIndex) ?: run { speaking = false; return }
        if (speakBlock !in page.blocks.indices) speakBlock = 0
        showPage()
        val text = page.blocks[speakBlock].text
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "epub_" + pageIndex + "_" + speakBlock)
        if (result == TextToSpeech.ERROR) {
            speaking = false
            Toast.makeText(this, "Lecture à voix haute indisponible sur ce téléphone", Toast.LENGTH_LONG).show()
            showPage()
        }
    }

    private fun advanceSpeech() {
        if (!speaking) return
        val page = pages.getOrNull(pageIndex) ?: run { speaking = false; return }
        if (speakBlock < page.blocks.lastIndex) {
            speakBlock++
            speakCurrentBlock()
        } else if (pageIndex < pages.lastIndex) {
            pageIndex++
            speakBlock = 0
            speakCurrentBlock()
        } else {
            speaking = false
            speakBlock = 0
            showPage()
            Toast.makeText(this, "Fin du livre", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- menu Aa : mise en page de liseuse ----------

    private fun choiceDialog(title: String, labels: Array<String>, current: Int, pick: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                pick(which)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showAaMenu() {
        val items = arrayOf(
            "Taille du texte : ${fontSp.toInt()}",
            "Interligne : " + String.format(Locale.FRANCE, "%.2f", lineSpacing),
            "Marges : $marginDp",
            "Thème : " + arrayOf("Papier", "Sépia", "Nuit OLED")[themeIdx],
            "Police : " + arrayOf("Serif", "Sans", "Mono")[fontIdx],
            "Alignement : " + if (justify) "Justifié" else "À gauche",
            "Vitesse de la voix : " + String.format(Locale.FRANCE, "%.2f×", ttsRate),
            "Voix de lecture",
            "Sommaire"
        )
        AlertDialog.Builder(this)
            .setTitle("Aa — Lecture")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        val sizes = (14..28 step 2).toList()
                        choiceDialog("Taille du texte", sizes.map { it.toString() }.toTypedArray(),
                            sizes.indexOfFirst { it >= fontSp.toInt() }.coerceAtLeast(0)) {
                            fontSp = sizes[it].toFloat(); repaginate(restore = false)
                        }
                    }
                    1 -> {
                        val values = listOf(1.15f, 1.25f, 1.35f, 1.5f, 1.65f)
                        choiceDialog("Interligne", values.map { String.format(Locale.FRANCE, "%.2f", it) }.toTypedArray(),
                            values.indexOfFirst { it >= lineSpacing }.coerceAtLeast(0)) {
                            lineSpacing = values[it]; repaginate(restore = false)
                        }
                    }
                    2 -> {
                        val values = listOf(12, 18, 22, 28, 36)
                        choiceDialog("Marges", values.map { it.toString() }.toTypedArray(),
                            values.indexOfFirst { it >= marginDp }.coerceAtLeast(0)) {
                            marginDp = values[it]; repaginate(restore = false)
                        }
                    }
                    3 -> choiceDialog("Thème", arrayOf("Papier", "Sépia", "Nuit OLED"), themeIdx) {
                        themeIdx = it; showPage()
                    }
                    4 -> choiceDialog("Police", arrayOf("Serif", "Sans", "Mono"), fontIdx) {
                        fontIdx = it; repaginate(restore = false)
                    }
                    5 -> choiceDialog("Alignement", arrayOf("Justifié", "À gauche"), if (justify) 0 else 1) {
                        justify = it == 0; showPage()
                    }
                    6 -> {
                        val values = listOf(0.85f, 0.95f, 1.0f, 1.1f, 1.25f, 1.4f)
                        choiceDialog("Vitesse de la voix",
                            values.map { String.format(Locale.FRANCE, "%.2f×", it) }.toTypedArray(),
                            values.indexOfFirst { it >= ttsRate }.coerceAtLeast(0)) {
                            ttsRate = values[it]
                            tts?.setSpeechRate(ttsRate)
                        }
                    }
                    7 -> showVoiceChoice()
                    8 -> showChapters()
                }
            }
            .setNegativeButton("Fermer", null)
            .show()
    }

    private fun showVoiceChoice() {
        if (frenchVoices.isEmpty()) {
            Toast.makeText(this, "Aucune voix française trouvée ; la voix Google par défaut sera utilisée", Toast.LENGTH_LONG).show()
            return
        }
        val labels = frenchVoices.map { voice ->
            voice.name + if (voice.isNetworkConnectionRequired) " (en ligne)" else " (locale)"
        }.toTypedArray()
        val current = frenchVoices.indexOfFirst { it.name == prefs.getString("tts_voice", null) }
        choiceDialog("Voix de lecture", labels, current) { which ->
            val voice = frenchVoices[which]
            prefs.edit().putString("tts_voice", voice.name).apply()
            runCatching { tts?.voice = voice }
            if (speaking) speakCurrentBlock()
        }
    }

    private fun showChapters() {
        if (chapters.isEmpty()) return
        val labels = chapters.mapIndexed { i, ch -> "${i + 1}. ${ch.title}" }.toTypedArray()
        val current = pages.getOrNull(pageIndex)?.chapter ?: 0
        AlertDialog.Builder(this)
            .setTitle("Sommaire")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                dialog.dismiss()
                stopSpeaking()
                val target = pages.indexOfFirst { it.chapter == which }
                if (target >= 0) {
                    pageIndex = target
                    speakBlock = 0
                    showPage()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ---------- lecture du fichier EPUB ----------

    private fun parseEpub(uri: Uri): List<Chapter> {
        val entries = HashMap<String, ByteArray>()
        contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    val lower = name.lowercase()
                    if (!entry.isDirectory && (lower.endsWith(".opf") || lower.endsWith("container.xml") ||
                            lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))
                    ) {
                        val bytes = zip.readBytes()
                        if (bytes.size in 1..8_000_000) entries[name] = bytes
                    }
                    entry = zip.nextEntry
                }
            }
        } ?: return emptyList()
        val container = entries.entries.firstOrNull { it.key.endsWith("container.xml") }
            ?.value?.decodeToString().orEmpty()
        val opfPath = Regex("full-path=\"([^\"]+\\.opf)\"").find(container)?.groupValues?.get(1)
        val opfEntry = entries.entries.firstOrNull { it.key == opfPath }
            ?: entries.entries.firstOrNull { it.key.endsWith(".opf") } ?: return emptyList()
        val opf = opfEntry.value.decodeToString()
        val opfDir = opfEntry.key.substringBeforeLast('/', "")
        fun resolve(href: String): String {
            val clean = URLDecoder.decode(href.substringBefore('#'), "UTF-8")
            val joined = if (opfDir.isEmpty() || clean.startsWith("/")) clean.trimStart('/') else "$opfDir/$clean"
            val parts = ArrayList<String>()
            for (part in joined.split('/')) {
                when (part) {
                    "", "." -> {}
                    ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                    else -> parts += part
                }
            }
            return parts.joinToString("/")
        }
        val manifest = HashMap<String, String>()
        Regex("<item\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(opf).forEach { match ->
            val tag = match.value
            val id = Regex("\\bid=\"([^\"]+)\"").find(tag)?.groupValues?.get(1)
            val href = Regex("\\bhref=\"([^\"]+)\"").find(tag)?.groupValues?.get(1)
            if (id != null && href != null) manifest[id] = resolve(href)
        }
        val spine = Regex("<itemref\\b[^>]*\\bidref=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .findAll(opf).mapNotNull { manifest[it.groupValues[1]] }.toList()
        val ordered = spine.ifEmpty {
            entries.keys.filter {
                val l = it.lowercase()
                l.endsWith(".xhtml") || l.endsWith(".html") || l.endsWith(".htm")
            }.sorted()
        }
        val result = ArrayList<Chapter>()
        for (path in ordered) {
            val bytes = entries[path] ?: entries.entries.firstOrNull {
                it.key.endsWith("/" + path.substringAfterLast('/'))
            }?.value ?: continue
            val html = bytes.decodeToString()
            val paragraphs = htmlToParagraphs(html)
            if (paragraphs.isEmpty()) continue
            val heading = Regex("<h[12]\\b[^>]*>(.*?)</h[12]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.get(1)?.let { stripTags(it) }?.trim()?.ifEmpty { null }
            result += Chapter(heading ?: "Chapitre ${result.size + 1}", paragraphs)
        }
        return result
    }

    private fun stripTags(html: String): String {
        val noTags = html.replace(Regex("<[^>]+>"), " ")
        return Html.fromHtml(noTags, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace(Regex("[ \\t\\u00A0]+"), " ").trim()
    }

    private fun htmlToParagraphs(html: String): List<String> {
        var text = html
            .replace(Regex("(?is)<(script|style|head)\\b.*?</\\1>"), " ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|h[1-6]|blockquote|tr|section|article)>"), "\n\n")
            .replace(Regex("<[^>]+>"), " ")
        text = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString()
        return text.split(Regex("\\n\\s*\\n"))
            .map { it.replace(Regex("[ \\t\\u00A0]+"), " ").replace("\n", " ").trim() }
            .filter { it.length >= 2 }
    }
}
