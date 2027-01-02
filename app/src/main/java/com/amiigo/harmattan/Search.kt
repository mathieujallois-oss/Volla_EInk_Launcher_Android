package com.amiigo.harmattan

import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * The N9's Search (/usr/bin/search), opened by pulling down at the top of a view: a light sheet
 * (COLOR_BACKGROUND #E0E1E2, rounded corners, as its splash screen) with the search field in a
 * header strip (meegotouch-search-input-field-background) and results as a list, each an icon with
 * its name and kind ("Application"). Field: MTextEditStyle, FONT_FAMILY_LIGHT 24px, prompt #A6A8AB.
 *
 * Option "Recherche noire, résultats près du clavier" (Appearance settings, off by default):
 * the sheet turns black (OLED) and the results are anchored just above the keyboard, best
 * match lowest, so the thumb barely leaves the keys. Off: the original light sheet above.
 */
@SuppressLint("ViewConstructor")
class SearchOverlay(private val home: android.app.Activity) : FrameLayout(home) {
    companion object {
        const val HEADER_H = 72f
        const val ROW_H = 88f
        const val ICON = 64f
        const val MAX_RESULTS = 60
        const val REQ_ATTACH = 0xA1
        private const val FG = 0xFF282828.toInt()            // COLOR_FOREGROUND
        private const val FG2 = 0xFF505050.toInt()           // COLOR_SECONDARY_FOREGROUND
        private const val BG = 0xFFE0E1E2.toInt()            // COLOR_BACKGROUND
        private const val DARK_BG = 0xFF000000.toInt()       // black sheet (option)
        private const val DARK_FIELD = 0xFF1C1C1E.toInt()
        private const val DARK_STROKE = 0xFF3A3A3C.toInt()
        private const val DARK_FG2 = 0xFFAAAAAA.toInt()

        /** The black, results-near-the-keyboard search, as chosen in Appearance. */
        fun blackBottom(ctx: Context): Boolean =
            ctx.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean("search_black_bottom", false)

        fun setBlackBottom(ctx: Context, on: Boolean) {
            ctx.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
                .putBoolean("search_black_bottom", on).apply()
        }

        private var aiLogoBmp: Bitmap? = null

        /** Petit logo IA esprit MeeGo : superellipse bleue, étincelles, Mee/Go. */
        fun aiLogoBitmap(): Bitmap {
            aiLogoBmp?.let { return it }
            val size = 192
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            // Fond plein, découpé ensuite au masque exact des icônes MeeGo.
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(0f, 0f, size.toFloat(), size.toFloat(),
                    0xFF2EA3D8.toInt(), 0xFF0B4F8A.toInt(), android.graphics.Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)
            fun spark(cx: Float, cy: Float, r: Float, color: Int) {
                val path = android.graphics.Path()
                val w = r * 0.22f
                path.moveTo(cx, cy - r)
                path.quadTo(cx + w, cy - w, cx + r, cy)
                path.quadTo(cx + w, cy + w, cx, cy + r)
                path.quadTo(cx - w, cy + w, cx - r, cy)
                path.quadTo(cx - w, cy - w, cx, cy - r)
                path.close()
                c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            }
            spark(84f, 80f, 42f, Color.WHITE)
            spark(136f, 52f, 24f, 0xFFBFE6FF.toInt())
            spark(142f, 112f, 18f, 0xFF8FD0F5.toInt())
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textSize = 34f
            }
            text.color = Color.WHITE
            c.drawText("Mee", 68f, 164f, text)
            text.color = 0xFFE6007E.toInt()
            c.drawText("Go", 124f, 164f, text)
            // Silhouette exacte des icônes MeeGo : masque alpha 78/80 des icon-l-*.
            val shaped = runCatching { Apps.n9Shaped(bmp) }.getOrDefault(bmp)
            aiLogoBmp = shaped
            return shaped
        }

    }

    private fun showResults() {
        aiOpen = false
        aiPanel.visibility = GONE
        scroll.visibility = VISIBLE
    }

    private fun aiDark(): Boolean = darkBottom || MeegoTheme.isMatrix(home)

    private val sheet = LinearLayout(home).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(BG); cornerRadius = N9.px(12f) }
        clipToOutline = true
    }
    private val header = FrameLayout(home)
    private val glass = ImageView(home)
    private val field = EditText(home)
    private val list = LinearLayout(home).apply { orientation = LinearLayout.VERTICAL }
    private val scroll = ScrollView(home).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
    private var anim: android.animation.ValueAnimator? = null
    private var darkBottom = false
    private var firstRow: Row? = null
    // IA locale (mécanisme Tessel) : conversation dans la feuille de recherche.
    private val aiPanel = LinearLayout(home).apply { orientation = LinearLayout.VERTICAL; visibility = GONE }
    private val aiList = LinearLayout(home).apply { orientation = LinearLayout.VERTICAL; setPadding(N9.ipx(16), N9.ipx(10), N9.ipx(16), N9.ipx(10)) }
    private val aiScroll = ScrollView(home).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
    private var aiOpen = false
    @Volatile private var aiStop = false
    @Volatile private var aiBusy = false
    private val aiHistory = ArrayList<Array<String>>()
    private var pendingAttachName: String? = null
    private var pendingAttachText: String? = null
    var isOpen = false
        private set
    /** Where the sheet starts (under the status bar), set by home. */
    var top0 = 0
        set(v) { field = v; (sheet.layoutParams as LayoutParams).topMargin = v; updateSheetMargins(); requestLayout() }

    /** Landscape: the sheet is a centred column, not the whole width. */
    private fun updateSheetMargins() {
        if (width <= 0) return
        val side = maxOf(0, (width - N9.ipx(N9.contentWidthN9(760f))) / 2)
        (sheet.layoutParams as LayoutParams).apply { leftMargin = side; rightMargin = side }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateSheetMargins()
    }

    init {
        visibility = GONE
        setBackgroundColor(0xFF000000.toInt())
        isClickable = true
        field.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, N9.px(24f))
            typeface = N9.light
            hint = home.getString(R.string.search)
            highlightColor = MeegoTheme.mix(MeegoTheme.accent(home), Color.WHITE, 0.55f)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(N9.ipx(14), 0, N9.ipx(52), 0)
            gravity = Gravity.CENTER_VERTICAL
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { results() }
            })
            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEARCH) {
                    val q = text.toString().trim()
                    when {
                        aiOpen && q.isNotEmpty() -> { setText(""); askAi(q) }
                        q.startsWith("?") && q.length > 1 -> { setText(""); askAi(q.drop(1).trim()) }
                        else -> firstRow?.performTap()
                    }
                    true
                } else false
            }
        }
        header.addView(field, LayoutParams(-1, N9.ipx(52), Gravity.CENTER_VERTICAL).apply { leftMargin = N9.ipx(12); rightMargin = N9.ipx(12) })
        glass.apply { setImageBitmap(N9.bitmap(home, R.drawable.n9_icon_search)); scaleType = ImageView.ScaleType.FIT_CENTER }
        header.addView(glass, LayoutParams(N9.ipx(32), N9.ipx(32), Gravity.CENTER_VERTICAL or Gravity.END).apply { rightMargin = N9.ipx(24) })
        sheet.addView(header, LinearLayout.LayoutParams(-1, N9.ipx(HEADER_H)))
        scroll.addView(list, LayoutParams(-1, -2))
        sheet.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        aiScroll.addView(aiList, LayoutParams(-1, -2))
        aiPanel.addView(aiScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val aiBar = LinearLayout(home).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(N9.ipx(8), N9.ipx(6), N9.ipx(8), N9.ipx(10))
        }
        fun aiButton(label: String, action: () -> Unit) = TextView(home).apply {
            text = label
            textSize = 14f
            setTextColor(MeegoTheme.DEFAULT_ACCENT)
            setSingleLine(true)
            setPadding(N9.ipx(10), N9.ipx(8), N9.ipx(10), N9.ipx(8))
            setOnClickListener { action() }
        }
        aiBar.addView(aiButton("Nouvelle") {
            aiStop = true
            aiHistory.clear(); saveAiHistory(); aiList.removeAllViews()
        })
        aiBar.addView(aiButton("Modèle") { pickAiModel { } })
        aiBar.addView(aiButton("Fichier") { pickAttach() })
        aiBar.addView(aiButton("Stop") { aiStop = true })
        aiBar.addView(aiButton("Résultats") { showResults() })
        aiPanel.addView(aiBar)
        sheet.addView(aiPanel, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(sheet, LayoutParams(-1, -1))
        // The keyboard (and gesture bar) take the bottom; the list ends above them.
        setOnApplyWindowInsetsListener { _, insets ->
            val bottom = if (Build.VERSION.SDK_INT >= 30)
                maxOf(insets.getInsets(WindowInsets.Type.ime()).bottom, insets.getInsets(WindowInsets.Type.navigationBars()).bottom)
            else @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            (sheet.layoutParams as LayoutParams).bottomMargin = bottom
            sheet.requestLayout()
            insets
        }
    }

    /** Light N9 sheet, or the black sheet with results by the keyboard, per the option. */
    private fun applyStyle() {
        darkBottom = blackBottom(home)
        // Matrix theme: the sheet goes black with green touches whatever
        // the black-search option says; where results anchor stays the
        // option's business (top, or by the keyboard).
        val matrix = MeegoTheme.isMatrix(home)
        val dark = darkBottom || matrix
        sheet.background = GradientDrawable().apply {
            setColor(if (dark) DARK_BG else BG); cornerRadius = N9.px(12f)
        }
        if (dark) {
            header.setBackgroundColor(DARK_BG)
            field.background = GradientDrawable().apply {
                setColor(DARK_FIELD); cornerRadius = N9.px(10f)
                setStroke(N9.ipx(1).coerceAtLeast(1),
                    if (matrix) MeegoTheme.MATRIX_ACCENT2 else DARK_STROKE)
            }
            field.setTextColor(Color.WHITE)
            field.setHintTextColor(if (matrix) MeegoTheme.MATRIX_SECONDARY else DARK_FG2)
            glass.setColorFilter(if (matrix) MeegoTheme.MATRIX_ACCENT else Color.WHITE)
        } else {
            header.background = NineSlice(N9.bitmap(home, R.drawable.n9_search_header), 4, 4, 4, 4)
            field.background = NineSlice(N9.bitmap(home, R.drawable.n9_textedit_selected), 10, 10, 10, 10)
            field.setTextColor(FG)
            field.setHintTextColor(0xFFA6A8AB.toInt())
            glass.clearColorFilter()
        }
        if (Build.VERSION.SDK_INT >= 29) field.textCursorDrawable = GradientDrawable().apply {
            setColor(when {
                MeegoTheme.isMatrix(home) -> MeegoTheme.MATRIX_ACCENT
                darkBottom -> Color.WHITE
                else -> FG
            }); setSize(N9.ipx(2).coerceAtLeast(1), 0)
        }
        // Results hug the keyboard in the black mode; the light sheet keeps them at the top.
        scroll.isFillViewport = darkBottom
        list.gravity = if (darkBottom) Gravity.BOTTOM else Gravity.TOP
    }

    fun open() {
        if (isOpen) return
        isOpen = true
        applyStyle()
        field.setText("")
        showResults()
        results()
        visibility = VISIBLE
        animate(true) {}
        field.requestFocus()
        post { home.getSystemService(InputMethodManager::class.java).showSoftInput(field, 0) }
    }

    /** Accès direct à la conversation IA, sans passer par la recherche. */
    fun openAi() {
        if (!isOpen) open()
        aiOpen = true
        scroll.visibility = GONE
        aiPanel.visibility = VISIBLE
        loadAiHistory()
        if (aiHistory.isEmpty()) aiBubble("Pose-moi une question, ou joins un fichier ZIP, du code ou une capture avec le bouton Fichier.", false)
        field.hint = "Demander à Meego…"
        field.requestFocus()
        post { home.getSystemService(InputMethodManager::class.java).showSoftInput(field, 0) }
    }

    fun close(animated: Boolean = true) {
        if (!isOpen) return
        isOpen = false
        aiStop = true
        MeegoLlm.closed()
        home.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
        field.clearFocus()
        if (!animated) { anim?.cancel(); visibility = GONE; return }
        animate(false) { visibility = GONE }
    }

    /** Comes down from the top and fades in (250ms outexpo); goes back up and out. */
    private fun animate(show: Boolean, end: () -> Unit) {
        anim?.cancel()
        val from = alpha.takeIf { visibility == VISIBLE && it < 1f } ?: if (show) 0f else 1f
        anim = android.animation.ValueAnimator.ofFloat(from, if (show) 1f else 0f).apply {
            duration = if (show) 250 else 200
            interpolator = Ease.outExpo
            addUpdateListener {
                val v = it.animatedValue as Float
                alpha = v
                sheet.translationY = -N9.px(80f) * (1f - v)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { end() }
            })
            start()
        }
    }

    // Historique des recherches, retrouvé sous la case vide.
    private fun searchHistory(): List<String> =
        (home.getSharedPreferences("home", Context.MODE_PRIVATE)
            .getString("search_history", "") ?: "")
            .split("\n").filter { it.isNotBlank() }

    private fun rememberSearch(q: String) {
        val clean = q.trim().removePrefix("?").trim()
        if (clean.length < 2) return
        val next = (listOf(clean) + searchHistory().filter { !it.equals(clean, true) })
            .take(20)
        home.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
            .putString("search_history", next.joinToString("\n")).apply()
    }

    /** Apps whose names match (starting with the query first, then a word in them, then anywhere), and the web. */
    private fun results() {
        list.removeAllViews()
        val q = field.text.toString().trim()
        val apps = Apps.visibleAll().distinctBy { it.key }.filter { !Apps.isSearch(it) }
        val shown = if (q.isEmpty()) apps.sortedBy { it.label.lowercase() } else {
            val lq = q.lowercase()
            apps.mapNotNull { e ->
                val l = e.label.lowercase()
                when {
                    l.startsWith(lq) -> 0 to e
                    l.split(' ', '-', '.').any { it.startsWith(lq) } -> 1 to e
                    l.contains(lq) -> 2 to e
                    else -> null
                }
            }.sortedWith(compareBy({ it.first }, { it.second.label.lowercase() })).map { it.second }
        }
        val rows = ArrayList<Row>()
        for (e in shown.take(MAX_RESULTS)) rows.add(Row(home, e.icon, e.label,
            home.getString(R.string.search_kind_app), darkBottom || MeegoTheme.isMatrix(home)) {
            rememberSearch(q)
            close(false)
            Apps.launch(e, null, null)
        })
        if (q.isNotEmpty()) rows.add(0, Row(home, aiLogo(),
            "Demander à Meego : " + q.removePrefix("?").trim(), "IA locale · hors ligne",
            darkBottom || MeegoTheme.isMatrix(home)) {
            val question = q.removePrefix("?").trim()
            rememberSearch(question)
            field.setText("")
            askAi(question)
        })
        if (q.isNotEmpty()) rows.add(Row(home, N9.bitmap(home, R.drawable.n9_app_browser),
            home.getString(R.string.search_web, q), home.getString(R.string.search_kind_web), darkBottom || MeegoTheme.isMatrix(home)) {
            rememberSearch(q)
            close(false)
            searchWeb(q)
        })
        if (q.isEmpty() && searchHistory().isNotEmpty()) {
            val historyRows = ArrayList<Row>()
            for (h in searchHistory()) historyRows.add(Row(home, aiLogo(), h,
                "Recherche récente", darkBottom || MeegoTheme.isMatrix(home)) {
                field.setText(h)
                field.setSelection(h.length)
            })
            historyRows.add(Row(home, N9.bitmap(home, R.drawable.n9_icon_search),
                "Effacer l'historique", "Recherches récentes",
                darkBottom || MeegoTheme.isMatrix(home)) {
                home.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
                    .remove("search_history").apply()
                results()
            })
            rows.addAll(0, historyRows)
        }
        firstRow = rows.firstOrNull()
        // Black mode: best match lowest, right above the keyboard; scroll up for the rest.
        val display = if (darkBottom) rows.reversed() else rows
        for (r in display) list.addView(r, LinearLayout.LayoutParams(-1, N9.ipx(ROW_H)))
        if (darkBottom) scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } else scroll.scrollTo(0, 0)
    }

    // ---------- IA locale ----------

    private fun aiLogo(): Bitmap = aiLogoBitmap()

    private fun aiBubble(text: String, mine: Boolean): TextView {
        val bubble = TextView(home).apply {
            this.text = text
            textSize = 17f
            setTextIsSelectable(true)
            setPadding(N9.ipx(14), N9.ipx(10), N9.ipx(14), N9.ipx(10))
            if (mine) {
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = N9.px(16f)
                    setColor(MeegoTheme.DEFAULT_ACCENT)
                }
            } else {
                setTextColor(if (aiDark()) Color.WHITE else FG)
            }
        }
        val row = LinearLayout(home).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (mine) Gravity.END else Gravity.START
            setPadding(0, N9.ipx(4), 0, N9.ipx(4))
        }
        if (!mine) {
            row.addView(ImageView(home).apply {
                setImageBitmap(aiLogo())
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, LinearLayout.LayoutParams(N9.ipx(36), N9.ipx(36)).apply {
                rightMargin = N9.ipx(8)
                topMargin = N9.ipx(6)
            })
        }
        row.addView(bubble, LinearLayout.LayoutParams(-2, -2).apply {
            if (mine) leftMargin = N9.ipx(48) else rightMargin = N9.ipx(24)
        })
        aiList.addView(row)
        aiScroll.post { aiScroll.fullScroll(View.FOCUS_DOWN) }
        return bubble
    }

    private fun loadAiHistory() {
        if (aiHistory.isNotEmpty()) return
        val raw = home.getSharedPreferences("home", Context.MODE_PRIVATE).getString("ai_history", "") ?: ""
        for (line in raw.split('\n')) {
            val parts = line.split('\u0001', limit = 2)
            if (parts.size == 2) aiHistory.add(arrayOf(parts[0], parts[1].replace('\u0002', '\n')))
        }
        for (m in aiHistory) aiBubble(m[1], m[0] == "user")
    }

    private fun saveAiHistory() {
        val raw = aiHistory.takeLast(40).joinToString("\n") {
            it[0] + "\u0001" + it[1].replace('\n', '\u0002')
        }
        home.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putString("ai_history", raw).apply()
    }

    private fun pickAiModel(after: () -> Unit) {
        val advised = MeegoLlm.advised(home)
        val names = MeegoLlm.MODELS.indices.map { i ->
            val tags = buildList {
                if (i == advised) add("conseillé pour ce téléphone")
                if (i != advised && MeegoLlm.heavy(home, i)) add("lourd pour ce téléphone")
                if (MeegoLlm.file(home, i).isFile) add("téléchargé")
            }
            MeegoLlm.MODELS[i][0] + " · " + MeegoLlm.size(i) +
                if (tags.isEmpty()) "" else "\n" + tags.joinToString(" · ")
        }.toTypedArray()
        android.app.AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Modèle IA locale")
            .setSingleChoiceItems(names, MeegoLlm.picked(home)) { d, i ->
                MeegoLlm.pick(home, i)
                d.dismiss()
                after()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun offerAiModel(question: String) {
        val i = MeegoLlm.picked(home)
        val card = aiBubble(
            "L'IA répond sur le téléphone, même en mode avion. Il faut d'abord télécharger le modèle " +
                MeegoLlm.MODELS[i][0] + " (" + MeegoLlm.size(i) + ") une fois, depuis Hugging Face. " +
                "Ensuite tes questions ne sortent plus du téléphone.", false)
        val actions = LinearLayout(home).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(N9.ipx(14), 0, N9.ipx(14), N9.ipx(8))
        }
        val go = TextView(home).apply {
            text = "Télécharger · " + MeegoLlm.size(i)
            textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(MeegoTheme.DEFAULT_ACCENT)
            setPadding(0, N9.ipx(8), N9.ipx(20), N9.ipx(8))
        }
        val choose = TextView(home).apply {
            text = "Choisir le modèle"
            textSize = 16f
            setTextColor(MeegoTheme.DEFAULT_ACCENT)
            setPadding(0, N9.ipx(8), 0, N9.ipx(8))
            setOnClickListener { pickAiModel { offerAiModel(question) } }
        }
        go.setOnClickListener {
            if (MeegoLlm.Download.running) { MeegoLlm.Download.cancel(); return@setOnClickListener }
            val err = MeegoLlm.Download.start(home, MeegoLlm.picked(home))
            if (err != null) {
                Toast.makeText(home, err, Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            go.text = "Arrêter le téléchargement"
            MeegoLlm.Download.listen { done, total, error ->
                if (!card.isAttachedToWindow) { MeegoLlm.Download.listen(null); return@listen }
                when {
                    error == null && MeegoLlm.ready(home) -> {
                        MeegoLlm.Download.listen(null)
                        card.text = "Modèle téléchargé. Je réponds…"
                        go.visibility = GONE
                        choose.visibility = GONE
                        runAi(question)
                    }
                    error != null -> {
                        MeegoLlm.Download.listen(null)
                        card.text = error
                        go.text = "Réessayer · " + MeegoLlm.size(MeegoLlm.picked(home))
                    }
                    total > 0 -> card.text = "Téléchargement du modèle… " + (done * 100 / total) + " %"
                }
            }
        }
        actions.addView(go)
        actions.addView(choose)
        aiList.addView(actions)
        aiScroll.post { aiScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun askAi(question: String) {
        if (question.isBlank()) return
        aiOpen = true
        scroll.visibility = GONE
        aiPanel.visibility = VISIBLE
        loadAiHistory()
        aiBubble(question, true)
        val attachName = pendingAttachName
        val attachText = pendingAttachText
        pendingAttachName = null
        pendingAttachText = null
        val full = if (attachText != null)
            question + "\n\n[Pièce jointe : " + attachName + "]\n" + attachText
        else question
        if (!MeegoLlm.ready(home)) { offerAiModel(full); return }
        runAi(full, question)
    }

    private fun pickAttach() {
        if (!MeegoLlm.attachmentsEnabled(home)) {
            Toast.makeText(home, "Pièces jointes coupées dans Réglages → Apparence → IA locale", Toast.LENGTH_LONG).show()
            return
        }
        aiOpen = true
        scroll.visibility = GONE
        aiPanel.visibility = VISIBLE
        loadAiHistory()
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
        @Suppress("DEPRECATION")
        runCatching { home.startActivityForResult(intent, REQ_ATTACH) }
            .onFailure { Toast.makeText(home, "Sélecteur de fichiers indisponible", Toast.LENGTH_LONG).show() }
    }

    fun onAttachResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQ_ATTACH || resultCode != android.app.Activity.RESULT_OK) return
        val uri = data?.data ?: return
        val name = runCatching {
            home.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment ?: "fichier"
        val mime = home.contentResolver.getType(uri) ?: ""
        val wait = aiBubble("Lecture de " + name + "…", false)
        Thread {
            val text = runCatching { readAttach(uri, name, mime) }.getOrElse {
                "Impossible de lire ce fichier : " + (it.message ?: it.javaClass.simpleName)
            }
            wait.post {
                if (text.startsWith("Impossible") || text.isBlank()) {
                    wait.text = if (text.isBlank()) "Rien de lisible dans " + name + "." else text
                } else {
                    pendingAttachName = name
                    pendingAttachText = text
                    wait.text = "📎 " + name + " joint (" + text.length + " caractères lus). Pose ta question dessus."
                }
                aiScroll.fullScroll(View.FOCUS_DOWN)
            }
        }.start()
    }

    /** ZIP/code/texte lus en texte ; capture d'écran lue par OCR hors ligne. */
    private fun readAttach(uri: Uri, name: String, mime: String): String {
        val lower = name.lowercase()
        if (mime.startsWith("image/") || lower.endsWith(".png") || lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") || lower.endsWith(".webp")) {
            if (!MeegoLlm.ocrEnabled(home)) return ""
            val image = com.google.mlkit.vision.common.InputImage.fromFilePath(home, uri)
            val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
                com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
            val task = recognizer.process(image)
            val result = com.google.android.gms.tasks.Tasks.await(task, 60, java.util.concurrent.TimeUnit.SECONDS)
            val ocr = result.text.trim()
            return if (ocr.isEmpty()) ""
                else "[Texte lu dans la capture " + name + " par OCR]\n" + ocr.take(12000)
        }
        val bytes = home.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return ""
        if (lower.endsWith(".zip") || mime == "application/zip" ||
            (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())) {
            return readZipAttach(bytes, name)
        }
        val text = String(bytes, Charsets.UTF_8)
        if (text.count { it == '\u0000' } > 8) return ""
        return "[Fichier " + name + "]\n" + text.take(24000)
    }

    private fun readZipAttach(bytes: ByteArray, name: String): String {
        val textExt = setOf("kt", "java", "py", "js", "ts", "tsx", "jsx", "html", "htm", "css", "json",
            "md", "txt", "xml", "gradle", "kts", "sh", "c", "h", "cpp", "hpp", "rs", "go", "php", "rb",
            "yml", "yaml", "toml", "ini", "properties", "csv", "sql", "swift", "m", "mm")
        val tree = ArrayList<String>()
        val contents = ArrayList<Pair<String, String>>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val path = entry.name
                if (!entry.isDirectory) {
                    tree.add(path)
                    val ext = path.substringAfterLast('.', "").lowercase()
                    val skip = path.contains("/build/") || path.contains("node_modules/") ||
                        path.startsWith(".git/")
                    if (!skip && ext in textExt && entry.size in 1..300_000) {
                        val data = zip.readBytes()
                        val text = String(data, Charsets.UTF_8)
                        if (text.count { it == '\u0000' } <= 8) contents.add(path to text)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (tree.isEmpty()) return ""
        // README et code d'abord, dans le budget de contexte du modèle.
        val ranked = contents.sortedBy { (path, _) ->
            val l = path.lowercase()
            when {
                l.contains("readme") -> 0
                l.endsWith(".kt") || l.endsWith(".java") || l.endsWith(".py") -> 1
                else -> 2
            }
        }
        val out = StringBuilder()
        out.append("[Archive ").append(name).append(" — ").append(tree.size).append(" fichiers]\n")
        out.append(tree.take(120).joinToString("\n"))
        if (tree.size > 120) out.append("\n… et ").append(tree.size - 120).append(" autres")
        var budget = 24000
        for ((path, text) in ranked) {
            if (budget <= 0) break
            val chunk = text.take(minOf(budget, 8000))
            out.append("\n\n--- ").append(path).append(" ---\n").append(chunk)
            if (chunk.length < text.length) out.append("\n[…tronqué]")
            budget -= chunk.length
        }
        return out.toString()
    }

    private fun runAi(question: String, shownQuestion: String = question) {
        if (aiBusy) return
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            home.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            runCatching { home.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 73) }
        }
        aiBusy = true
        aiStop = false
        val answer = aiBubble(if (MeegoLlm.isLoaded()) "réfléchit…" else "chargement de l'IA, quelques secondes…", false)
        val sent = ArrayList(aiHistory.takeLast(12))
        sent.add(arrayOf("user", question))
        Thread {
            val got = StringBuilder()
            val system = "Tu es l'assistant intégré au lanceur Meego Update. Réponds en français, " +
                "clairement et brièvement, sans inventer. Nous sommes le " +
                java.text.SimpleDateFormat("EEEE d MMMM yyyy", java.util.Locale.FRANCE).format(java.util.Date()) + "."
            var code = MeegoLlm.answer(home, MeegoLlm.prompt(MeegoLlm.picked(home), system, sent)) { utf8 ->
                if (aiStop) return@answer false
                got.append(String(utf8, Charsets.UTF_8))
                val shown = got.toString().trim()
                answer.post {
                    answer.text = shown.ifEmpty { "…" }
                    aiScroll.fullScroll(View.FOCUS_DOWN)
                }
                true
            }
            if (code == -2 && sent.size > 2) { // conversation trop longue : on garde la fin
                val short = ArrayList(sent.takeLast(4))
                got.clear()
                code = MeegoLlm.answer(home, MeegoLlm.prompt(MeegoLlm.picked(home), system, short)) { utf8 ->
                    if (aiStop) return@answer false
                    got.append(String(utf8, Charsets.UTF_8))
                    val shown = got.toString().trim()
                    answer.post { answer.text = shown.ifEmpty { "…" } }
                    true
                }
            }
            val text = got.toString().trim()
                .replace("**", "")
                .replace(Regex("(?m)^\\*\\s+"), "• ")
            answer.post {
                aiBusy = false
                when {
                    text.isNotEmpty() -> {
                        answer.text = text
                        aiHistory.add(arrayOf("user", shownQuestion))
                        aiHistory.add(arrayOf("assistant", text))
                        saveAiHistory()
                    }
                    aiStop -> answer.text = "arrêté"
                    code == -1 -> answer.text = "L'IA n'a pas pu démarrer sur ce téléphone." +
                        (MeegoLlm.lastError?.let { "\nDiagnostic : $it" } ?: "")
                    code == -2 -> answer.text = "Conversation trop longue pour ce modèle : commence une nouvelle conversation."
                    else -> answer.text = "Pas de réponse, réessaie."
                }
                aiScroll.fullScroll(View.FOCUS_DOWN)
                if (text.isNotEmpty() && (!isOpen || !aiOpen)) notifyAiDone(text)
            }
        }.start()
    }

    /** Notification quand la réponse est prête et qu'on n'est plus sur la conversation. */
    private fun notifyAiDone(text: String) {
        runCatching {
            val nm = home.getSystemService(android.app.NotificationManager::class.java)
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(android.app.NotificationChannel(
                    "ia", "Réponses de Meego", android.app.NotificationManager.IMPORTANCE_DEFAULT))
            }
            val intent = Intent(home, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pending = android.app.PendingIntent.getActivity(home, 73, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            val builder = if (android.os.Build.VERSION.SDK_INT >= 26)
                android.app.Notification.Builder(home, "ia")
            else @Suppress("DEPRECATION") android.app.Notification.Builder(home)
            nm.notify(7301, builder
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("Meego a répondu")
                .setContentText(text.take(120))
                .setStyle(android.app.Notification.BigTextStyle().bigText(text.take(500)))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build())
        }
    }

    private fun searchWeb(q: String) {
        val ok = runCatching {
            home.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        }.getOrDefault(false)
        if (!ok) runCatching {
            home.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP && isOpen) { close(); return true }
        return super.dispatchKeyEvent(event)
    }

    /** One result: icon, name (FONT_DEFAULT, COLOR_FOREGROUND) and kind (FONT_SMALL, secondary). */
    private class Row(ctx: Context, private val icon: Bitmap, private val title: String, private val kind: String,
                      dark: Boolean, private val onTap: () -> Unit) : View(ctx) {
        private val iconPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val titlePaint = N9.textPaint(N9.regular, 26f, if (dark) Color.WHITE else FG)
        private val kindPaint = N9.textPaint(N9.regular, 20f, if (dark) MeegoTheme.secondary(ctx) else FG2)
        private val pressPaint = Paint().apply { color = if (dark) 0x2FFFFFFF else 0x1F000000 }
        private val dividerPaint = if (dark) Paint().apply { color = 0xFF222222.toInt() } else null
        private var pressed0 = false
            set(v) { field = v; invalidate() }

        fun performTap() = onTap()

        override fun onDraw(c: Canvas) {
            if (pressed0) c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), pressPaint)
            dividerPaint?.let { c.drawRect(N9.px(16f), height - 1f, width - N9.px(16f), height.toFloat(), it) }
            val s = N9.px(ICON)
            val x = N9.px(16f)
            val y = (height - s) / 2f
            c.drawBitmap(icon, null, RectF(x, y, x + s, y + s), iconPaint)
            val tx = x + s + N9.px(16f)
            val avail = width - tx - N9.px(16f)
            val tfm = titlePaint.fontMetrics; val kfm = kindPaint.fontMetrics
            val th = tfm.descent - tfm.ascent; val kh = kfm.descent - kfm.ascent
            val top = (height - th - kh) / 2f
            c.drawText(TextUtils.ellipsize(title, android.text.TextPaint(titlePaint), avail, TextUtils.TruncateAt.END).toString(), tx, top - tfm.ascent, titlePaint)
            c.drawText(kind, tx, top + th - kfm.ascent, kindPaint)
        }

        private var downY = 0f
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downY = e.y; pressed0 = true }
                MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(e.y - downY) > N9.px(20f)) pressed0 = false
                MotionEvent.ACTION_UP -> { if (pressed0) { pressed0 = false; onTap() } }
                MotionEvent.ACTION_CANCEL -> pressed0 = false
            }
            return true
        }
    }
}
