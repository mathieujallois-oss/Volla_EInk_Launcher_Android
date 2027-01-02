package com.amiigo.harmattan

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.Html
import android.text.Layout
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.net.URLDecoder
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Lecteur EPUB de Meego Update, repris exactement de BookOS :
 * vrai plein écran, en-tête et progression, dock du bas
 * SOMM / Aa / LIRE / vitesse / PAGES-SCROLL / FERMER, zones
 * tactiles gauche et bas-droite, appui long paragraphe
 * précédent/suivant, menu Aa complet, pagination réelle
 * mesurée par StaticLayout, lecture à voix haute par
 * paragraphe surligné et enchaînement automatique.
 *
 * Thème de lecture au choix : blanc papier ou noir OLED.
 * Voix de lecture : français de France (fr-FR) uniquement,
 * jamais une voix fr-CA à l'accent canadien.
 */
class EpubReaderActivity : Activity() {

    private data class Chapter(val title: String, val paragraphs: List<String>)

    /** Un morceau de paragraphe sur une page : un long paragraphe
     *  est coupé entre pages, ligne par ligne, au lieu de déborder. */
    private data class PagePart(val para: Int, val start: Int, val end: Int)

    private val prefs get() = getSharedPreferences("epub_reader", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())

    private var chapters: List<Chapter> = emptyList()
    private var bookKey = "book"
    private var bookTitle = "Livre"
    private var chapter = 0
    private var paragraph = 0
    private var page = 0
    // Ancre de la page affichée : paragraphe et caractère de son
    // premier morceau. Sans elle, une page qui commence au milieu
    // d'un long paragraphe retomberait sur la première page de
    // ce paragraphe à chaque rendu.
    private var pageAnchorPara = 0
    private var pageAnchorChar = 0
    private var pagesRead = 0
    private var controlsVisible = true
    private var lastMeasuredH = 0

    private lateinit var rootView: LinearLayout
    private lateinit var head: TextView
    private lateinit var progress: ProgressBar
    private lateinit var scroll: ScrollView
    private lateinit var bodyText: TextView
    private lateinit var controls: LinearLayout

    private var epubTts: TextToSpeech? = null
    private var epubTtsReady = false
    private var epubTtsPlaying = false
    private var ttsFallbackTried = false

    // ----- Menu Aa, comme BookOS -----
    private val epubFontLabels = listOf(
        "Livre (Serif — recommandé)", "Moderne (Sans-serif)",
        "Épuré (Fin)", "Machine à écrire (Monospace)",
        "Police du lanceur")
    private val epubThemeLabels = listOf(
        "Blanc (papier)", "Noir OLED (Noir pur)")
    private val epubSizeOptions = listOf(14, 16, 18, 20, 22, 24, 26)
    private val epubLineLabels = listOf(
        "Serré (1.15x)", "Compact (1.28x)", "Livre (1.42x)",
        "Aéré (1.58x)", "Large (1.75x)")
    private val epubLineMults = listOf(1.15f, 1.28f, 1.42f, 1.58f, 1.75f)
    private val epubParaLabels = listOf(
        "Alinéa classique", "Paragraphes espacés", "Alinéa + espacés")
    private val epubMarginLabels = listOf(
        "Ultra-fines (4dp)", "Fines (10dp)", "Livre (16dp)",
        "Confort (24dp)")
    private val epubMarginDps = listOf(4, 10, 16, 24)
    private val ttsSpeeds = listOf(0.85f, 1.0f, 1.15f, 1.30f, 1.50f)

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    private fun prefInt(key: String, def: Int): Int =
        runCatching { prefs.getInt(key, def) }.getOrDefault(def)

    private fun prefBool(key: String, def: Boolean): Boolean =
        runCatching { prefs.getBoolean(key, def) }.getOrDefault(def)

    private fun prefStr(key: String, def: String): String =
        runCatching { prefs.getString(key, def) ?: def }.getOrDefault(def)

    private fun readerTheme(): Int =
        prefInt("epub_reader_theme", 0).coerceIn(0, 1)

    private val night: Boolean get() = readerTheme() == 1
    private val bg: Int get() = if (night) Color.BLACK else Color.WHITE
    private val fg: Int get() =
        if (night) Color.WHITE else Color.parseColor("#111111")
    private val soft: Int get() =
        if (night) Color.parseColor("#AAAAAA")
        else Color.parseColor("#555555")

    /** Reprend les anciens réglages du lecteur v1.0.5 sans les perdre. */
    private fun migrateOldReaderPrefs() {
        if (prefBool("bookos_reader_v106", false)) return
        val editor = prefs.edit()
        val oldSize = runCatching { prefs.getFloat("font_sp", 19f) }
            .getOrDefault(19f)
        val size = epubSizeOptions.minByOrNull { abs(it - oldSize) } ?: 18
        editor.putInt("epub_reader_size", size)
        editor.putInt("epub_size", size)
        val oldLine = runCatching { prefs.getFloat("line_spacing", 1.42f) }
            .getOrDefault(1.42f)
        editor.putInt("epub_reader_line",
            epubLineMults.indices.minByOrNull {
                abs(epubLineMults[it] - oldLine)
            } ?: 2)
        val oldMargin = prefInt("margin_dp", 16)
        editor.putInt("epub_reader_margin",
            epubMarginDps.indices.minByOrNull {
                abs(epubMarginDps[it] - oldMargin)
            } ?: 2)
        // Ancien thème : 0 Papier, 1 Sépia, 2 Nuit OLED.
        // Nouveau choix demandé : blanc ou noir OLED seulement.
        editor.putInt("epub_reader_theme",
            if (prefInt("theme", 0) == 2) 1 else 0)
        // Ancienne police : 0 Serif, 1 Sans, 2 Mono.
        editor.putInt("epub_reader_font",
            when (prefInt("font", 0)) {
                1 -> 1
                2 -> 3
                else -> 0
            })
        editor.putBoolean("epub_reader_justify",
            prefBool("justify", true))
        // L'ancienne voix mémorisée n'est gardée que si c'est
        // explicitement une voix fr-FR ; une voix fr-CA est oubliée.
        val oldVoice = prefStr("tts_voice", "")
        if (oldVoice.lowercase(Locale.ROOT).contains("fr-fr") ||
            oldVoice.lowercase(Locale.ROOT).contains("fr_fr")) {
            editor.putString("tts_voice_fr", oldVoice)
        }
        editor.remove("tts_voice")
        editor.putBoolean("bookos_reader_v106", true)
        editor.apply()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        N9.init(this)
        TodayExtras.init(this)
        migrateOldReaderPrefs()
        volumeControlStream = AudioManager.STREAM_MUSIC
        bookTitle = TodayExtras.epubTitle ?: "Livre"
        val uri = TodayExtras.epubUri?.let { Uri.parse(it) }
        bookKey = "book_" + (TodayExtras.epubUri?.hashCode() ?: 0)
        chapter = prefInt(bookKey + "_ch", 0).coerceAtLeast(0)
        paragraph = prefInt(bookKey + "_para", 0).coerceAtLeast(0)
        pageAnchorPara = prefInt(bookKey + "_anchor_para", paragraph)
            .coerceAtLeast(0)
        pageAnchorChar = prefInt(bookKey + "_anchor_char", 0)
            .coerceAtLeast(0)
        buildUi()
        applyReaderFullscreen()
        if (uri == null) {
            head.text = bookTitle
            bodyText.text = "Aucun livre choisi.\n\nChoisis ton livre EPUB " +
                "dans les options du feed (appui long sur Today → Feed)."
            updateDock()
            return
        }
        head.text = bookTitle
        bodyText.text = "Ouverture du livre…"
        updateDock()
        Thread {
            val parsed = runCatching { parseEpub(uri) }.getOrNull()
            runOnUiThread {
                if (parsed.isNullOrEmpty()) {
                    bodyText.text = "Ce livre n'a pas pu être lu ici.\n\n" +
                        "Vérifie que le fichier EPUB est toujours " +
                        "accessible, puis choisis-le à nouveau dans " +
                        "les options du feed."
                    updateDock()
                } else {
                    chapters = parsed
                    chapter = chapter.coerceIn(0, chapters.size - 1)
                    paragraph = paragraph.coerceIn(
                        0, paragraphsOf(chapter).size - 1)
                    pageAnchorPara = pageAnchorPara.coerceIn(
                        0, paragraphsOf(chapter).size - 1)
                    page = 0
                    renderReader()
                    if (!prefBool("epub_reader_hint_bookos", false)) {
                        prefs.edit()
                            .putBoolean("epub_reader_hint_bookos", true)
                            .apply()
                        toast("Plein écran · ▶ LIRE : lecture à haute " +
                            "voix · gauche : précédente · bas à " +
                            "droite : suivante")
                    }
                }
            }
        }.start()
    }

    /** Rotation: re-paginate at the new width, same chapter and paragraph. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        N9.init(this)
        lastMeasuredH = 0
        if (::rootView.isInitialized) {
            rootView.requestApplyInsets()
            rootView.post { if (chapters.isNotEmpty()) renderReader() }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyReaderFullscreen()
    }

    override fun onDestroy() {
        savePos()
        stopEpubTts()
        runCatching { epubTts?.shutdown() }
        epubTts = null
        epubTtsReady = false
        volumeControlStream = AudioManager.USE_DEFAULT_STREAM_TYPE
        super.onDestroy()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    // Vrai plein écran du lecteur, comme BookOS : fenêtre sur
    // tout l'écran, barres système masquées, fond opaque,
    // contenu rentré sous la caméra frontale.
    private fun applyReaderFullscreen() {
        window.setBackgroundDrawable(ColorDrawable(bg))
        window.addFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or
                    WindowInsets.Type.navigationBars())
                it.systemBarsBehavior =
                    WindowInsetsController
                        .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                (View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
    }

    private fun readerText(s: String, size: Float, color: Int,
                           bold: Boolean = false,
                           italic: Boolean = false): TextView =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            typeface = when {
                bold && italic -> Typeface.create(
                    N9.bold, Typeface.BOLD_ITALIC)
                bold -> N9.bold
                italic -> Typeface.create(N9.regular, Typeface.ITALIC)
                else -> N9.regular
            }
            includeFontPadding = true
        }

    private fun buildUi() {
        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            layoutParams = LinearLayout.LayoutParams(-1, -1)
        }
        // En-tête du lecteur déplacé sous la caméra frontale :
        // le fond couvre tout l'écran, seule la marge intérieure
        // grandit jusqu'à la zone sûre annoncée par Android.
        rootView.setOnApplyWindowInsetsListener { v, insets ->
            val cutout = if (Build.VERSION.SDK_INT >= 28) {
                insets.displayCutout
            } else null
            val top = cutout?.safeInsetTop ?: 0
            val left = cutout?.safeInsetLeft ?: 0
            val right = cutout?.safeInsetRight ?: 0
            val bottom = cutout?.safeInsetBottom ?: 0
            // Landscape: a centred reading column (760dp at most), like a
            // real book page, instead of lines across the whole phone.
            val widthDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
            val sideExtra = maxOf(0, ((widthDp - 760f) / 2f).toInt())
            v.setPadding(
                maxOf(0, left) + dp(sideExtra),
                maxOf(dp(12), if (top > 0) top + dp(4) else 0),
                maxOf(0, right) + dp(sideExtra),
                maxOf(0, bottom))
            insets
        }
        rootView.setPadding(0, dp(12), 0, 0)

        head = readerText("", 13f, soft, bold = true).apply {
            setPadding(dp(14), 0, dp(14), dp(4))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        rootView.addView(head)
        progress = ProgressBar(this, null,
            android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            setProgress(0)
        }
        rootView.addView(progress, LinearLayout.LayoutParams(-1, dp(5)))
        bodyText = TextView(this).apply {
            textSize = 19f
            setTextColor(fg)
            typeface = epubTypeface()
            setTextIsSelectable(true)
        }
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            setBackgroundColor(bg)
            addView(bodyText)
        }
        rootView.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(6), dp(6), dp(6), dp(8))
        }
        rootView.addView(controls, LinearLayout.LayoutParams(-1, dp(60)))
        setContentView(rootView)

        var tapDownX = 0f
        var tapDownY = 0f
        var tapDownAt = 0L
        fun pageTap(view: View, event: MotionEvent): Boolean {
            if (chapters.isEmpty()) return false
            val width = scroll.width.takeIf { it > 0 } ?: view.width
            val height = scroll.height.takeIf { it > 0 } ?: view.height
            if (width <= 0 || height <= 0) return false
            val x = event.x
            val y = if (view === bodyText) {
                event.y - scroll.scrollY
            } else event.y
            val pagedTap = prefBool("epub_page_mode", true)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    tapDownX = x
                    tapDownY = y
                    tapDownAt = event.eventTime
                    // Mode Pages : le toucher est consommé dès le
                    // départ, le ScrollView ne peut plus défiler
                    // sous le doigt.
                    return pagedTap
                }
                MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_CANCEL -> return pagedTap
                MotionEvent.ACTION_UP -> {
                    val moved = hypot(x - tapDownX, y - tapDownY)
                    if (moved > dp(28)) return false
                    val longPress = event.eventTime - tapDownAt >= 450
                    if (prefBool("epub_page_mode", true)) {
                        when {
                            x < width * 0.30f -> {
                                if (longPress) paraPrev() else goPrev()
                                return true
                            }
                            x > width * 0.62f &&
                                y > height * 0.62f -> {
                                if (longPress) paraNext() else goNext()
                                return true
                            }
                        }
                    }
                    if (longPress) return false
                    controlsVisible = !controlsVisible
                    renderReader()
                    return true
                }
            }
            return false
        }
        bodyText.setOnTouchListener { view, event -> pageTap(view, event) }
        scroll.setOnTouchListener { view, event -> pageTap(view, event) }

        scroll.addOnLayoutChangeListener {
                _, _, top, _, bottom, _, _, _, _ ->
            val h = bottom - top
            if (h > 0 && h != lastMeasuredH) {
                lastMeasuredH = h
                if (chapters.isNotEmpty()) {
                    scroll.post { renderReader() }
                }
            }
        }
    }

    private fun epubTypeface(): Typeface =
        when (prefInt("epub_reader_font", 0).coerceIn(0, 4)) {
            1 -> Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            2 -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            3 -> Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            4 -> N9.regular
            else -> Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }

    private fun paragraphsOf(ch: Int): List<String> =
        chapters.getOrNull(ch)?.paragraphs
            ?.filter { it.isNotBlank() }
            ?.ifEmpty { listOf("") }
            ?: listOf("")

    private fun applyBodyTypography() {
        bodyText.typeface = epubTypeface()
        bodyText.textSize = prefInt("epub_reader_size",
            prefInt("epub_size", 19)).coerceIn(14, 26).toFloat()
        bodyText.setLineSpacing(0f, epubLineMults[
            prefInt("epub_reader_line", 2).coerceIn(0, 4)])
        val marginDp = epubMarginDps[
            prefInt("epub_reader_margin", 2).coerceIn(0, 3)]
        bodyText.setPadding(dp(marginDp), dp(12), dp(marginDp), dp(14))
        // Même mesure que la pagination (StaticLayout sans pad) :
        // sinon le texte rendu est plus haut que le texte mesuré
        // et la page déborde d'un bout de ligne.
        bodyText.includeFontPadding = false
        bodyText.breakStrategy = Layout.BREAK_STRATEGY_HIGH_QUALITY
        bodyText.hyphenationFrequency =
            if (prefBool("epub_reader_hyphen", true)) {
                Layout.HYPHENATION_FREQUENCY_FULL
            } else Layout.HYPHENATION_FREQUENCY_NONE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            bodyText.justificationMode =
                if (prefBool("epub_reader_justify", true)) {
                    Layout.JUSTIFICATION_MODE_INTER_WORD
                } else Layout.JUSTIFICATION_MODE_NONE
        }
    }

    /** Texte stylé d'une suite de morceaux (une page, ou tout le
     *  chapitre en mode Scroll), alinéas et surlignage compris. */
    private fun styledParts(parts: List<PagePart>, paras: List<String>,
                            paraMode: Int): CharSequence {
        val sb = SpannableStringBuilder()
        parts.forEachIndexed { index, part ->
            if (index > 0) {
                val prev = parts[index - 1]
                sb.append(when {
                    prev.para == part.para -> " "
                    paraMode == 0 -> "\n"
                    else -> "\n\n"
                })
            }
            val raw = paras[part.para]
            var text = raw.substring(
                part.start.coerceIn(0, raw.length),
                part.end.coerceIn(part.start, raw.length))
            if (part.start > 0) text = text.trimStart()
            if (part.end < raw.length) text = text.trimEnd()
            val start = sb.length
            sb.append(text)
            val end = sb.length
            if (paraMode != 1 && part.start == 0 && end > start) {
                sb.setSpan(
                    android.text.style.LeadingMarginSpan.Standard(
                        dp(18), 0),
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (epubTtsPlaying && part.para == paragraph && end > start) {
                sb.setSpan(BackgroundColorSpanCompat(),
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
    }

    // Pagination réelle mesurée par StaticLayout, comme BookOS,
    // mais ligne par ligne : un paragraphe plus haut qu'une page
    // est coupé entre pages au lieu d'être posé entier sur une
    // page qui demande ensuite de scroller. Chaque page finie est
    // remesurée telle qu'elle sera rendue ; si elle dépasse la
    // hauteur visible, sa dernière ligne passe à la page suivante.
    private fun pagesOf(ch: Int): List<List<PagePart>> {
        applyBodyTypography()
        val paras = paragraphsOf(ch)
        val marginDp = epubMarginDps[
            prefInt("epub_reader_margin", 2).coerceIn(0, 3)]
        val lineMult = epubLineMults[
            prefInt("epub_reader_line", 2).coerceIn(0, 4)]
        val paraMode = prefInt("epub_reader_para", 0).coerceIn(0, 2)
        val fullW = if (scroll.width > 0) scroll.width
            else resources.displayMetrics.widthPixels
        val textW = (fullW - dp(marginDp) * 2).coerceAtLeast(dp(120))
        val showChrome = controlsVisible || epubTtsPlaying
        val chromeH = if (showChrome) dp(116) else dp(16)
        // Hauteur réellement visible du texte : celle du
        // ScrollView, moins les marges haut/bas du texte (12+14)
        // et une petite garde. Rien d'autre à retrancher :
        // en-tête, progression et dock sont déjà hors du ScrollView.
        val availH = ((if (scroll.height > 0) scroll.height
            else resources.displayMetrics.heightPixels - chromeH) -
            dp(30)).coerceAtLeast(dp(160))
        val lineH = (bodyText.paint.fontMetricsInt.let {
            it.descent - it.ascent
        } * lineMult)
        // Le séparateur "\n\n" entre paragraphes espacés fait une
        // vraie ligne vide : la compter entière, pas aux deux tiers.
        val paraGapPx = if (paraMode == 0) 0 else
            kotlin.math.ceil(lineH.toDouble()).toInt()

        fun layoutOf(text: CharSequence): StaticLayout =
            StaticLayout.Builder
                .obtain(text, 0, text.length, bodyText.paint, textW)
                .setLineSpacing(0f, lineMult)
                .setIncludePad(false)
                .setBreakStrategy(bodyText.breakStrategy)
                .setHyphenationFrequency(bodyText.hyphenationFrequency)
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setJustificationMode(bodyText.justificationMode)
                    }
                }
                .build()

        val layouts = paras.mapIndexed { i, raw ->
            val spanned: CharSequence = if (paraMode != 1) {
                SpannableString(raw).apply {
                    setSpan(
                        android.text.style.LeadingMarginSpan.Standard(
                            dp(18), 0),
                        0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            } else raw
            layoutOf(spanned)
        }

        val pages = mutableListOf<MutableList<PagePart>>()
        var current = mutableListOf<PagePart>()
        var usedH = 0
        fun closePage() {
            if (current.isNotEmpty()) pages.add(current)
            current = mutableListOf()
            usedH = 0
        }
        paras.forEachIndexed { i, raw ->
            val layout = layouts[i]
            var line = 0
            while (line < layout.lineCount) {
                val gap = if (current.isNotEmpty() && line == 0) {
                    paraGapPx
                } else 0
                // Plus de lignes de ce paragraphe qui tiennent ici.
                var take = 0
                while (line + take < layout.lineCount) {
                    val h = layout.getLineBottom(line + take) -
                        layout.getLineTop(line)
                    if (usedH + gap + h > availH) break
                    take++
                }
                if (take == 0) {
                    if (current.isNotEmpty()) {
                        closePage()
                        continue
                    }
                    // Une seule ligne plus haute que la page
                    // (police énorme, paysage très bas) : la poser
                    // quand même, sinon on boucle sans avancer.
                    take = 1
                }
                val startChar = layout.getLineStart(line)
                val endChar = if (line + take >= layout.lineCount) {
                    raw.length
                } else layout.getLineStart(line + take)
                current.add(PagePart(i, startChar, endChar))
                usedH += gap + (layout.getLineBottom(line + take - 1) -
                    layout.getLineTop(line))
                line += take
                if (line < layout.lineCount) closePage()
            }
        }
        closePage()
        if (pages.isEmpty()) pages.add(mutableListOf(PagePart(0, 0, 0)))

        // Vérification du rendu réel : la découpe ligne par ligne
        // peut refluer d'une ligne quand le morceau est rendu seul
        // (césure, justification). Toute page trop haute cède sa
        // dernière ligne à la suivante, jusqu'à tenir entièrement.
        var pi = 0
        while (pi < pages.size) {
            while (pages[pi].size > 1 ||
                (pages[pi].size == 1 &&
                    pages[pi][0].end - pages[pi][0].start > 1)) {
                val rendered = layoutOf(
                    styledParts(pages[pi], paras, paraMode))
                if (rendered.height <= availH) break
                val last = pages[pi].last()
                val layout = layouts[last.para]
                val lastLine = layout.getLineForOffset(
                    (last.end - 1).coerceAtLeast(last.start))
                val lineStart = layout.getLineStart(lastLine)
                val moved: PagePart
                if (lineStart > last.start) {
                    moved = PagePart(last.para, lineStart, last.end)
                    pages[pi][pages[pi].size - 1] =
                        PagePart(last.para, last.start, lineStart)
                } else if (pages[pi].size > 1) {
                    moved = pages[pi].removeAt(pages[pi].size - 1)
                } else break
                if (pi + 1 >= pages.size) {
                    pages.add(mutableListOf())
                }
                val next = pages[pi + 1]
                if (next.isNotEmpty() && next[0].para == moved.para &&
                    next[0].start == moved.end) {
                    next[0] = PagePart(moved.para, moved.start, next[0].end)
                } else {
                    next.add(0, moved)
                }
            }
            pi++
        }
        return pages
    }

    private fun savePos(pct: Int = -1) {
        if (chapters.isEmpty()) return
        val editor = prefs.edit()
            .putInt(bookKey + "_ch", chapter)
            .putInt(bookKey + "_para", paragraph)
            .putInt(bookKey + "_anchor_para", pageAnchorPara)
            .putInt(bookKey + "_anchor_char", pageAnchorChar)
        if (pct >= 0) editor.putInt(bookKey + "_pct", pct)
        editor.apply()
    }

    private fun goNext() {
        if (chapters.isEmpty()) return
        val paged = prefBool("epub_page_mode", true)
        val pages = pagesOf(chapter)
        when {
            paged && page < pages.size - 1 -> {
                page++
                paragraph = pages[page].first().para
                pageAnchorPara = pages[page].first().para
                pageAnchorChar = pages[page].first().start
                pagesRead++
            }
            chapter < chapters.size - 1 -> {
                chapter++
                paragraph = 0
                page = 0
                pageAnchorPara = 0
                pageAnchorChar = 0
                pagesRead++
            }
            else -> {
                toast("Fin du livre atteinte")
                return
            }
        }
        renderReader()
        if (epubTtsPlaying) speakCurrent()
    }

    private fun goPrev() {
        if (chapters.isEmpty()) return
        val paged = prefBool("epub_page_mode", true)
        when {
            paged && page > 0 -> {
                page--
                val first = pagesOf(chapter)[page].first()
                paragraph = first.para
                pageAnchorPara = first.para
                pageAnchorChar = first.start
            }
            chapter > 0 -> {
                chapter--
                val prevPages = pagesOf(chapter)
                page = prevPages.size - 1
                val first = prevPages[page].first()
                paragraph = first.para
                pageAnchorPara = first.para
                pageAnchorChar = first.start
            }
            else -> {
                toast("Premier chapitre")
                return
            }
        }
        renderReader()
        if (epubTtsPlaying) speakCurrent()
    }

    private fun paraPrev() {
        if (chapters.isEmpty()) return
        if (paragraph > 0) paragraph--
        else if (chapter > 0) {
            chapter--
            paragraph = paragraphsOf(chapter).size - 1
        }
        pageAnchorPara = paragraph
        pageAnchorChar = 0
        renderReader()
        if (epubTtsPlaying) speakCurrent()
    }

    private fun paraNext() {
        if (chapters.isEmpty()) return
        val paras = paragraphsOf(chapter)
        if (paragraph < paras.size - 1) paragraph++
        else if (chapter < chapters.size - 1) {
            chapter++
            paragraph = 0
            page = 0
        }
        pageAnchorPara = paragraph
        pageAnchorChar = 0
        renderReader()
        if (epubTtsPlaying) speakCurrent()
    }

    private fun renderReader() {
        if (chapters.isEmpty()) {
            rootView.setBackgroundColor(bg)
            scroll.setBackgroundColor(bg)
            head.setTextColor(if (night) Color.LTGRAY else soft)
            bodyText.setTextColor(fg)
            applyBodyTypography()
            updateDock()
            applyReaderFullscreen()
            return
        }
        val paras = paragraphsOf(chapter)
        paragraph = paragraph.coerceIn(0, paras.size - 1)
        val paged = prefBool("epub_page_mode", true)
        val pages = pagesOf(chapter)
        if (paged) {
            pageAnchorPara = pageAnchorPara.coerceIn(0, paras.size - 1)
            page = pages.indexOfFirst { parts ->
                parts.first().para == pageAnchorPara &&
                    parts.first().start == pageAnchorChar
            }.takeIf { it >= 0 }
                ?: pages.indexOfFirst { parts ->
                    parts.any { it.para == pageAnchorPara &&
                        pageAnchorChar >= it.start &&
                        pageAnchorChar < it.end }
                }.takeIf { it >= 0 }
                ?: pages.indexOfFirst { parts ->
                    parts.any { it.para > pageAnchorPara }
                }.takeIf { it >= 0 }
                ?: pages.size - 1
            if (pages[page].none { it.para == paragraph }) {
                paragraph = pages[page].first().para
            }
        }
        rootView.setBackgroundColor(bg)
        scroll.setBackgroundColor(bg)
        head.setTextColor(if (night) Color.LTGRAY else soft)
        bodyText.setTextColor(fg)
        applyBodyTypography()
        scroll.isVerticalScrollBarEnabled = !paged
        val paraMode = prefInt("epub_reader_para", 0).coerceIn(0, 2)
        bodyText.text = if (paged) {
            styledParts(pages[page], paras, paraMode)
        } else {
            styledParts(paras.indices.map {
                PagePart(it, 0, paras[it].length)
            }, paras, paraMode)
        }
        bodyText.setTextIsSelectable(!paged)
        val chCount = chapters.size.coerceAtLeast(1)
        val frac = if (paged) {
            (page + 1).toFloat() / pages.size.coerceAtLeast(1)
        } else {
            (paragraph + 1).toFloat() / paras.size.coerceAtLeast(1)
        }
        val pct = (((chapter + frac) / chCount) * 100f).toInt()
            .coerceIn(1, 100)
        head.text = bookTitle + "\n" + chapters[chapter].title +
            " · Ch. " + (chapter + 1) + "/" + chCount +
            (if (paged) {
                " · Page " + (page + 1) + "/" + pages.size
            } else " · Mode Scroll") + " · Aa · " + pct + "%"
        progress.setProgress(pct)
        val showChrome = controlsVisible || epubTtsPlaying
        controls.visibility = if (showChrome) View.VISIBLE else View.GONE
        head.visibility = if (showChrome) View.VISIBLE else View.GONE
        progress.visibility = if (showChrome) View.VISIBLE else View.GONE
        savePos(pct)
        if (!paged && epubTtsPlaying) {
            scroll.post {
                val layout = bodyText.layout ?: return@post
                val upto = paras.take(paragraph).sumOf { it.length + 2 }
                val line = layout.getLineForOffset(
                    upto.coerceAtMost(bodyText.text.length))
                scroll.scrollTo(0,
                    (layout.getLineTop(line) - dp(24)).coerceAtLeast(0))
            }
        } else if (paged) {
            scroll.post { scroll.scrollTo(0, 0) }
        }
        updateDock()
        applyReaderFullscreen()
    }

    // Surlignage du paragraphe lu, comme BookOS.
    private fun BackgroundColorSpanCompat() =
        android.text.style.BackgroundColorSpan(
            Color.argb(90, 128, 128, 128))

    private fun updateDock() {
        controls.removeAllViews()
        fun key(label: String, legend: String,
                active: Boolean = false,
                click: () -> Unit) {
            // Sans encadrement : texte seul, actif souligné,
            // couleurs selon le thème blanc / noir OLED.
            val keyFg = if (night) Color.WHITE else fg
            val legendColor = if (night) Color.LTGRAY else soft
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { click() }
            }
            cell.addView(readerText(legend, 10f, legendColor,
                italic = true, bold = active).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                includeFontPadding = false
                setAutoSizeTextTypeUniformWithConfiguration(
                    7, 10, 1, TypedValue.COMPLEX_UNIT_SP)
            })
            cell.addView(readerText(label, 15f, keyFg, bold = true).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                includeFontPadding = false
                if (active) {
                    paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                }
                setAutoSizeTextTypeUniformWithConfiguration(
                    11, 15, 1, TypedValue.COMPLEX_UNIT_SP)
            })
            controls.addView(cell, LinearLayout.LayoutParams(0, -1, 1f))
        }
        key("SOMM", "chap.") { showChapters() }
        key("Aa", "police") { showReaderTypographyMenu { renderReader() } }
        key(if (epubTtsPlaying) "⏸ PAUSE" else "▶ LIRE", "haute voix",
            active = epubTtsPlaying) {
            if (chapters.isEmpty()) return@key
            if (epubTtsPlaying) {
                stopEpubTts()
                renderReader()
            } else {
                epubTtsPlaying = true
                renderReader()
                speakCurrent()
            }
        }
        key(String.format(Locale.US, "%.2gx",
            prefs.getFloat("tts_rate", 1.0f)), "vitesse") {
            val cur = prefs.getFloat("tts_rate", 1.0f)
            val idx = ttsSpeeds.indexOfFirst { abs(it - cur) < 0.05f }
            val next = ttsSpeeds[(idx + 1) % ttsSpeeds.size]
            prefs.edit().putFloat("tts_rate", next).apply()
            runCatching { epubTts?.setSpeechRate(next) }
            renderReader()
            if (epubTtsPlaying) speakCurrent()
        }
        key(if (prefBool("epub_page_mode", true)) "PAGES" else "SCROLL",
            "mode", active = prefBool("epub_page_mode", true)) {
            val next = !prefBool("epub_page_mode", true)
            prefs.edit().putBoolean("epub_page_mode", next).apply()
            toast(if (next) "Mode Pages" else "Mode Scroll")
            renderReader()
        }
        key(if (night) "BLANC" else "NOIR", "thème", active = night) {
            val next = if (night) 0 else 1
            prefs.edit().putInt("epub_reader_theme", next).apply()
            toast(if (next == 1) "Lecture en noir OLED" else "Lecture en blanc papier")
            renderReader()
        }
        key("FERMER", "epub") { finish() }
    }

    private fun showChapters() {
        if (chapters.isEmpty()) return
        val labels = chapters.mapIndexed { i, ch ->
            (if (i == chapter) "● " else "○ ") +
                (i + 1) + ". " + ch.title
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chapitres")
            .setSingleChoiceItems(labels, chapter) { dialog, which ->
                dialog.dismiss()
                chapter = which
                paragraph = 0
                page = 0
                pageAnchorPara = 0
                pageAnchorChar = 0
                renderReader()
                if (epubTtsPlaying) speakCurrent()
            }
            .setNegativeButton("Fermer", null)
            .show()
        applyReaderFullscreen()
    }

    private fun choiceMenu(title: String, labels: List<String>,
                           current: Int, pick: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(), current) {
                    dialog, which ->
                pick(which)
                dialog.dismiss()
            }
            .setNegativeButton("Fermer", null)
            .show()
        applyReaderFullscreen()
    }

    private fun bigMenu(title: String,
                        items: List<Pair<String, () -> Unit>>) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(items.map { it.first }.toTypedArray()) { _, which ->
                items[which].second()
            }
            .setNegativeButton("Fermer", null)
            .show()
        applyReaderFullscreen()
    }

    private fun showReaderTypographyMenu(after: () -> Unit) {
        val font = prefInt("epub_reader_font", 0).coerceIn(0, 4)
        val size = prefInt("epub_reader_size",
            prefInt("epub_size", 19)).coerceIn(14, 26)
        val line = prefInt("epub_reader_line", 2).coerceIn(0, 4)
        val para = prefInt("epub_reader_para", 0).coerceIn(0, 2)
        val margin = prefInt("epub_reader_margin", 2).coerceIn(0, 3)
        val theme = readerTheme()
        bigMenu("Mise en page EPUB", listOf(
            ("Police de lecture : " + epubFontLabels[font]) to {
                choiceMenu("Police de lecture", epubFontLabels, font) {
                    prefs.edit().putInt("epub_reader_font", it).apply()
                    after()
                }
            },
            ("Taille du texte : $size pt") to {
                choiceMenu("Taille du texte",
                    epubSizeOptions.map { "$it pt" },
                    epubSizeOptions.indexOfFirst {
                        abs(it - size) < 1
                    }.coerceAtLeast(0)) {
                    prefs.edit()
                        .putInt("epub_reader_size", epubSizeOptions[it])
                        .putInt("epub_size", epubSizeOptions[it])
                        .apply()
                    after()
                }
            },
            ("Interligne : " + epubLineLabels[line]) to {
                choiceMenu("Interligne", epubLineLabels, line) {
                    prefs.edit().putInt("epub_reader_line", it).apply()
                    after()
                }
            },
            ("Alignement : " + if (prefBool("epub_reader_justify", true)) {
                "Justifié (Livre)"
            } else "Aligné à gauche") to {
                prefs.edit().putBoolean("epub_reader_justify",
                    !prefBool("epub_reader_justify", true)).apply()
                after()
            },
            ("Césure des mots : " +
                if (prefBool("epub_reader_hyphen", true)) "Activée"
                else "Désactivée") to {
                prefs.edit().putBoolean("epub_reader_hyphen",
                    !prefBool("epub_reader_hyphen", true)).apply()
                after()
            },
            ("Paragraphes : " + epubParaLabels[para]) to {
                choiceMenu("Style de paragraphes", epubParaLabels, para) {
                    prefs.edit().putInt("epub_reader_para", it).apply()
                    after()
                }
            },
            ("Marges latérales : " + epubMarginLabels[margin]) to {
                choiceMenu("Marges latérales", epubMarginLabels, margin) {
                    prefs.edit().putInt("epub_reader_margin", it).apply()
                    after()
                }
            },
            ("Thème de lecture : " + epubThemeLabels[theme]) to {
                choiceMenu("Thème de lecture", epubThemeLabels, theme) {
                    prefs.edit().putInt("epub_reader_theme", it).apply()
                    after()
                }
            },
            ("Mode : " + if (prefBool("epub_page_mode", true)) {
                "Pages"
            } else "Scroll") to {
                prefs.edit().putBoolean("epub_page_mode",
                    !prefBool("epub_page_mode", true)).apply()
                after()
            },
            ("Touches volume : pages, sauf en lecture vocale " +
                "(alors volume du son) : " +
                if (prefBool("epub_volume_turn", true)) "Activées"
                else "Désactivées") to {
                prefs.edit().putBoolean("epub_volume_turn",
                    !prefBool("epub_volume_turn", true)).apply()
                after()
            },
            ("Moteur de lecture vocale : " +
                prefStr("tts_engine", "")
                    .ifBlank { "Google / système" }) to {
                showTtsEnginePicker()
            },
            ("Vitesse de lecture vocale : " + String.format(
                Locale.US, "%.2gx", prefs.getFloat("tts_rate", 1.0f))) to {
                choiceMenu("Vitesse de lecture vocale",
                    ttsSpeeds.map { String.format(Locale.US, "%.2gx", it) },
                    ttsSpeeds.indexOfFirst {
                        abs(it - prefs.getFloat("tts_rate", 1.0f)) < 0.05f
                    }.coerceAtLeast(0)) { i ->
                    prefs.edit().putFloat("tts_rate", ttsSpeeds[i]).apply()
                    runCatching { epubTts?.setSpeechRate(ttsSpeeds[i]) }
                    after()
                }
            },
            "Voix française de France (fr-FR)" to {
                showTtsVoicePicker { after() }
            }
        ))
    }

    // Touches volume : pages hors lecture vocale, son pendant
    // la lecture, comme BookOS (option dans le menu Aa).
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val volumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (!volumeKey || epubTtsPlaying ||
            !prefBool("epub_volume_turn", true) || chapters.isEmpty()) {
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                goNext()
            } else goPrev()
        }
        return true
    }

    // ----- Lecture audio (synthèse vocale fr-FR uniquement) -----

    /** Vrai seulement pour une voix français de France. */
    private fun isFranceVoice(voice: Voice): Boolean {
        val locale = voice.locale ?: return false
        if (!locale.language.equals("fr", ignoreCase = true)) return false
        if (!locale.country.equals("FR", ignoreCase = true)) return false
        val name = voice.name.lowercase(Locale.ROOT)
        if (name.contains("fr-ca") || name.contains("fr_ca") ||
            name.contains("-ca-") || name.contains("_ca_")) return false
        return true
    }

    private fun franceVoices(engine: TextToSpeech): List<Voice> =
        runCatching {
            (engine.voices ?: emptySet())
                .filter { isFranceVoice(it) }
                .sortedBy { it.name }
        }.getOrDefault(emptyList())

    private fun ensureEpubTts(onReady: () -> Unit) {
        if (epubTtsReady && epubTts != null) {
            onReady()
            return
        }
        fun failNoFranceVoice() {
            epubTtsPlaying = false
            epubTtsReady = false
            renderReader()
            Toast.makeText(this,
                "Aucune voix française de France (fr-FR) dans ce " +
                    "moteur vocal : installe-la dans les réglages " +
                    "de synthèse vocale. La voix canadienne ne " +
                    "sera pas utilisée.",
                Toast.LENGTH_LONG).show()
        }
        fun configure() {
            val engine = epubTts ?: return
            val voices = franceVoices(engine)
            if (voices.isEmpty()) {
                // Moteur automatique sans fr-FR : on essaie une
                // fois le moteur par défaut, toujours sans fr-CA.
                if (!ttsFallbackTried &&
                    prefStr("tts_engine", "").isBlank()) {
                    ttsFallbackTried = true
                    runCatching { engine.shutdown() }
                    epubTts = null
                    epubTtsReady = false
                    epubTts = TextToSpeech(this) { fallback ->
                        if (fallback == TextToSpeech.SUCCESS) configure()
                        else failNoFranceVoice()
                    }
                    return
                }
                failNoFranceVoice()
                return
            }
            epubTtsReady = true
            runCatching {
                val lang = engine.setLanguage(Locale.FRANCE)
                if (lang == TextToSpeech.LANG_MISSING_DATA ||
                    lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                    failNoFranceVoice()
                    return
                }
            }
            runCatching {
                engine.setSpeechRate(prefs.getFloat("tts_rate", 1.0f))
            }
            val savedVoice = prefStr("tts_voice_fr", "")
            val chosen = voices.firstOrNull { it.name == savedVoice }
                ?: voices.firstOrNull { !it.isNetworkConnectionRequired }
                ?: voices.first()
            runCatching { engine.voice = chosen }
            // Après le choix explicite, on reverrouille fr-FR.
            runCatching { engine.setLanguage(Locale.FRANCE) }
            runCatching { engine.voice = chosen }
            onReady()
        }
        val enginePkg = prefStr("tts_engine", "")
            .ifBlank { "com.google.android.tts" }
        epubTts = TextToSpeech(this, { status ->
            if (status == TextToSpeech.SUCCESS) configure()
            else {
                ttsFallbackTried = true
                epubTts = TextToSpeech(this) { fallback ->
                    if (fallback == TextToSpeech.SUCCESS) configure()
                    else {
                        epubTtsPlaying = false
                        renderReader()
                        toast("Synthèse vocale indisponible sur cet appareil")
                    }
                }
            }
        }, enginePkg)
    }

    private fun stopEpubTts() {
        epubTtsPlaying = false
        runCatching { epubTts?.stop() }
    }

    private fun showTtsEnginePicker() {
        val probe = TextToSpeech(this) { }
        handler.postDelayed({
            val engines = runCatching { probe.engines ?: emptyList() }
                .getOrDefault(emptyList())
            runCatching { probe.shutdown() }
            val labels = listOf("Automatique (Google si présent)") +
                engines.map { it.label + " (" + it.name + ")" }
            val currentPkg = prefStr("tts_engine", "")
            val current = if (currentPkg.isBlank()) 0
                else engines.indexOfFirst { it.name == currentPkg } + 1
            choiceMenu("Moteur de lecture vocale", labels,
                current.coerceAtLeast(0)) { i ->
                prefs.edit().putString("tts_engine",
                    if (i == 0) "" else engines[i - 1].name).apply()
                stopEpubTts()
                runCatching { epubTts?.shutdown() }
                epubTts = null
                epubTtsReady = false
                ttsFallbackTried = false
                toast("Moteur vocal enregistré")
                renderReader()
            }
        }, 600)
    }

    private fun showTtsVoicePicker(after: () -> Unit) {
        ensureEpubTts {
            val engine = epubTts ?: return@ensureEpubTts
            val voices = franceVoices(engine)
            if (voices.isEmpty()) {
                toast("Aucune voix française de France (fr-FR) détectée")
                return@ensureEpubTts
            }
            val current = voices.indexOfFirst {
                it.name == prefStr("tts_voice_fr", "")
            }
            choiceMenu("Voix française de France (fr-FR)",
                voices.mapIndexed { i, v ->
                    "Voix FR (France) " + (i + 1) + " (" +
                        (if (v.isNetworkConnectionRequired) "En ligne"
                         else "Hors ligne") + ") — " +
                        v.name.takeLast(14)
                }, current) { i ->
                val chosen = voices[i]
                prefs.edit().putString("tts_voice_fr", chosen.name).apply()
                runCatching {
                    engine.setLanguage(Locale.FRANCE)
                    engine.voice = chosen
                }
                after()
                if (epubTtsPlaying) speakCurrent()
            }
        }
    }

    private fun speakCurrent() {
        if (chapters.isEmpty()) return
        ensureEpubTts {
            if (!epubTtsPlaying) return@ensureEpubTts
            val paras = paragraphsOf(chapter)
            paragraph = paragraph.coerceIn(0, paras.size - 1)
            val engine = epubTts ?: return@ensureEpubTts
            // Android refuse les textes trop longs en une seule
            // phrase : on découpe le paragraphe en morceaux
            // enchaînés, on n'avance qu'après le dernier.
            val text = paras[paragraph].replace(Regex("\\s+"), " ").trim()
            val chunks = mutableListOf<String>()
            var rest = text
            while (rest.length > 1100) {
                var cut = rest.lastIndexOf(". ", 1100)
                if (cut < 400) cut = rest.lastIndexOf(" ", 1100)
                if (cut < 400) cut = 1100
                chunks.add(rest.substring(0, cut + 1).trim())
                rest = rest.substring(cut + 1).trim()
            }
            if (rest.isNotBlank()) chunks.add(rest)
            if (chunks.isEmpty()) chunks.add(text)
            val spokenChapter = chapter
            val spokenPara = paragraph
            engine.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        handler.post {
                            if (!epubTtsPlaying) return@post
                            stopEpubTts()
                            renderReader()
                            toast("Lecture à haute voix interrompue")
                        }
                    }
                    override fun onError(id: String?, errorCode: Int) {
                        handler.post {
                            if (!epubTtsPlaying) return@post
                            stopEpubTts()
                            renderReader()
                            toast("Lecture à haute voix interrompue")
                        }
                    }
                    override fun onDone(id: String?) {
                        // Seul le dernier morceau fait avancer.
                        if (id != "p_" + spokenChapter + "_" +
                            spokenPara + "_" + (chunks.size - 1)) return
                        handler.post {
                            if (!epubTtsPlaying) return@post
                            if (chapter != spokenChapter ||
                                paragraph != spokenPara) return@post
                            val current = paragraphsOf(chapter)
                            when {
                                paragraph < current.size - 1 -> {
                                    paragraph++
                                    pageAnchorPara = paragraph
                                    pageAnchorChar = 0
                                    renderReader()
                                    speakCurrent()
                                }
                                chapter < chapters.size - 1 -> {
                                    chapter++
                                    paragraph = 0
                                    page = 0
                                    pageAnchorPara = 0
                                    pageAnchorChar = 0
                                    pagesRead++
                                    renderReader()
                                    speakCurrent()
                                }
                                else -> {
                                    stopEpubTts()
                                    renderReader()
                                    toast("Fin du livre atteinte")
                                }
                            }
                        }
                    }
                })
            renderReader()
            var queued = TextToSpeech.SUCCESS
            chunks.forEachIndexed { i, chunk ->
                val mode = if (i == 0) TextToSpeech.QUEUE_FLUSH
                    else TextToSpeech.QUEUE_ADD
                val r = engine.speak(chunk, mode, null,
                    "p_" + spokenChapter + "_" + spokenPara + "_" + i)
                if (r != TextToSpeech.SUCCESS) queued = r
            }
            if (queued != TextToSpeech.SUCCESS) {
                stopEpubTts()
                renderReader()
                toast("Lecture à haute voix indisponible")
            }
        }
    }

    // ---------- lecture du fichier EPUB ----------

    private fun parseEpub(uri: Uri): List<Chapter> {
        val entries = HashMap<String, ByteArray>()
        contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    val lower = name.lowercase(Locale.ROOT)
                    if (!entry.isDirectory &&
                        (lower.endsWith(".opf") ||
                            lower.endsWith("container.xml") ||
                            lower.endsWith(".xhtml") ||
                            lower.endsWith(".html") ||
                            lower.endsWith(".htm"))) {
                        val bytes = zip.readBytes()
                        if (bytes.size in 1..8_000_000) entries[name] = bytes
                    }
                    entry = zip.nextEntry
                }
            }
        } ?: return emptyList()
        val container = entries.entries
            .firstOrNull { it.key.endsWith("container.xml") }
            ?.value?.decodeToString().orEmpty()
        val opfPath = Regex("full-path=\"([^\"]+\\.opf)\"")
            .find(container)?.groupValues?.get(1)
        val opfEntry = entries.entries.firstOrNull { it.key == opfPath }
            ?: entries.entries.firstOrNull { it.key.endsWith(".opf") }
            ?: return emptyList()
        val opf = opfEntry.value.decodeToString()
        val opfDir = opfEntry.key.substringBeforeLast('/', "")
        fun resolve(href: String): String {
            val clean = URLDecoder.decode(href.substringBefore('#'), "UTF-8")
            val joined = if (opfDir.isEmpty() || clean.startsWith("/")) {
                clean.trimStart('/')
            } else "$opfDir/$clean"
            val parts = ArrayList<String>()
            for (part in joined.split('/')) {
                when (part) {
                    "", "." -> {}
                    ".." -> if (parts.isNotEmpty()) {
                        parts.removeAt(parts.lastIndex)
                    }
                    else -> parts += part
                }
            }
            return parts.joinToString("/")
        }
        val manifest = HashMap<String, String>()
        Regex("<item\\b[^>]*>", RegexOption.IGNORE_CASE)
            .findAll(opf).forEach { match ->
                val tag = match.value
                val id = Regex("\\bid=\"([^\"]+)\"")
                    .find(tag)?.groupValues?.get(1)
                val href = Regex("\\bhref=\"([^\"]+)\"")
                    .find(tag)?.groupValues?.get(1)
                if (id != null && href != null) manifest[id] = resolve(href)
            }
        val spine = Regex("<itemref\\b[^>]*\\bidref=\"([^\"]+)\"",
            RegexOption.IGNORE_CASE)
            .findAll(opf).mapNotNull { manifest[it.groupValues[1]] }
            .toList()
        val ordered = spine.ifEmpty {
            entries.keys.filter {
                val l = it.lowercase(Locale.ROOT)
                l.endsWith(".xhtml") || l.endsWith(".html") ||
                    l.endsWith(".htm")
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
            val heading = Regex(
                "<h[12]\\b[^>]*>(.*?)</h[12]>",
                setOf(RegexOption.IGNORE_CASE,
                    RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.get(1)
                ?.let { stripTags(it) }?.trim()?.ifEmpty { null }
            result += Chapter(
                heading ?: "Chapitre ${result.size + 1}", paragraphs)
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
            .replace(
                Regex("(?i)</(p|div|li|h[1-6]|blockquote|tr|section|article)>"),
                "\n\n")
            .replace(Regex("<[^>]+>"), " ")
        text = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString()
        return text.split(Regex("\\n\\s*\\n"))
            .map {
                it.replace(Regex("[ \\t\\u00A0]+"), " ")
                    .replace("\n", " ").trim()
            }
            .filter { it.length >= 2 }
    }
}
