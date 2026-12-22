package org.einklauncher.home.tarot

import org.einklauncher.home.R
import org.einklauncher.home.EInkController
import org.einklauncher.home.Palette

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var navTirages: TextView
    private lateinit var navGrimoire: TextView
    private lateinit var navJournal: TextView

    private lateinit var screenHome: View
    private lateinit var screenPicker: View
    private lateinit var screenReading: View
    private lateinit var screenGrimoire: View
    private lateinit var screenJournal: View

    private lateinit var etQuestion: EditText
    private lateinit var btnToggleDeckMode: TextView
    private lateinit var btnToggleReversed: TextView
    private lateinit var llSpreads: LinearLayout

    private lateinit var tvPickerTitle: TextView
    private lateinit var tvPickerPrompt: TextView
    private lateinit var rvDeckPicker: RecyclerView

    private lateinit var tvReadingTitle: TextView
    private lateinit var tvReadingQuestion: TextView
    private lateinit var spreadBoardContainer: FrameLayout

    private lateinit var llGrimoireFilters: LinearLayout
    private lateinit var rvGrimoire: RecyclerView
    private lateinit var grimoireAdapter: GrimoireAdapter

    private lateinit var tvJournalEmpty: TextView
    private lateinit var rvJournal: RecyclerView
    private lateinit var journalAdapter: JournalAdapter

    private lateinit var overlayCardDetail: View
    private lateinit var tvDetailPosition: TextView
    private lateinit var detailCardView: TarotCardView
    private lateinit var tvDetailTitle: TextView
    private lateinit var tvDetailOrientation: TextView
    private lateinit var tvDetailKeywords: TextView
    private lateinit var tvDetailBody: TextView

    private lateinit var overlaySynthesis: View
    private lateinit var tvSynthesisContent: TextView

    private var useFullDeck = false
    private var allowReversed = true
    private var currentSpread: TarotSpread = TarotDeck.SPREADS[2]
    private var currentQuestion: String = ""
    private var shuffledDeck: List<TarotCard> = emptyList()
    private val pickedCardIds = linkedSetOf<Int>()
    private val drawnCards = mutableListOf<DrawnCard>()
    private var activeGrimoireFilter: ArcanaSuit? = ArcanaSuit.MAJOR
    private var savedReadings = mutableListOf<SavedReading>()
    private var readingAlreadySaved = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()
        setContentView(R.layout.tarot_main)

        useFullDeck = JournalStorage.isFullDeck(this)
        allowReversed = JournalStorage.allowReversed(this)
        savedReadings = JournalStorage.loadReadings(this)

        bindViews()
        setupNav()
        setupHome()
        setupPicker()
        setupReading()
        setupGrimoire()
        setupJournal()
        setupOverlays()

        setupBackHandler()
        applyLauncherTheme()
        showMainSection("HOME")
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveFullscreen()
        applyLauncherTheme()
    }

    private fun applyLauncherTheme() {
        val p: Palette = EInkController.buildPalette(this)
        val d = resources.displayMetrics.density
        findViewById<View?>(android.R.id.content)?.setBackgroundColor(p.bg)
        window?.decorView?.setBackgroundColor(p.bg)
        val navViews = listOf(navTirages, navGrimoire, navJournal)
        navViews.forEachIndexed { idx, tv ->
            val selected = idx == 0
            tv.typeface = p.typefaceBold
            tv.setTextColor(if (selected) p.accentText else p.textPrimary)
            tv.background = GradientDrawable().apply {
                cornerRadius = 14f * d
                setColor(if (selected) p.accent else p.surface)
                if (!selected) setStroke(p.strokeWidthPx.coerceAtLeast(1), p.border)
            }
        }
        etQuestion.setTextColor(p.textPrimary)
        etQuestion.setHintTextColor(p.textMuted)
        btnToggleDeckMode.setTextColor(p.textPrimary)
        btnToggleReversed.setTextColor(p.textPrimary)
        tvPickerTitle.setTextColor(p.textPrimary)
        tvPickerPrompt.setTextColor(p.textSecondary)
        tvReadingTitle.setTextColor(p.textPrimary)
        tvReadingQuestion.setTextColor(p.textSecondary)
        tvJournalEmpty.setTextColor(p.textSecondary)
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    overlayCardDetail.visibility == View.VISIBLE -> overlayCardDetail.visibility = View.GONE
                    overlaySynthesis.visibility == View.VISIBLE -> overlaySynthesis.visibility = View.GONE
                    screenReading.visibility == View.VISIBLE || screenPicker.visibility == View.VISIBLE ||
                        screenGrimoire.visibility == View.VISIBLE || screenJournal.visibility == View.VISIBLE -> showMainSection("HOME")
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveFullscreen()
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun bindViews() {
        navTirages = findViewById(R.id.navTirages)
        navGrimoire = findViewById(R.id.navGrimoire)
        navJournal = findViewById(R.id.navJournal)

        screenHome = findViewById(R.id.screenHome)
        screenPicker = findViewById(R.id.screenPicker)
        screenReading = findViewById(R.id.screenReading)
        screenGrimoire = findViewById(R.id.screenGrimoire)
        screenJournal = findViewById(R.id.screenJournal)

        etQuestion = findViewById(R.id.etQuestion)
        btnToggleDeckMode = findViewById(R.id.btnToggleDeckMode)
        btnToggleReversed = findViewById(R.id.btnToggleReversed)
        llSpreads = findViewById(R.id.llSpreads)

        tvPickerTitle = findViewById(R.id.tvPickerTitle)
        tvPickerPrompt = findViewById(R.id.tvPickerPrompt)
        rvDeckPicker = findViewById(R.id.rvDeckPicker)

        tvReadingTitle = findViewById(R.id.tvReadingTitle)
        tvReadingQuestion = findViewById(R.id.tvReadingQuestion)
        spreadBoardContainer = findViewById(R.id.spreadBoardContainer)

        llGrimoireFilters = findViewById(R.id.llGrimoireFilters)
        rvGrimoire = findViewById(R.id.rvGrimoire)

        tvJournalEmpty = findViewById(R.id.tvJournalEmpty)
        rvJournal = findViewById(R.id.rvJournal)

        overlayCardDetail = findViewById(R.id.overlayCardDetail)
        tvDetailPosition = findViewById(R.id.tvDetailPosition)
        detailCardView = findViewById(R.id.detailCardView)
        tvDetailTitle = findViewById(R.id.tvDetailTitle)
        tvDetailOrientation = findViewById(R.id.tvDetailOrientation)
        tvDetailKeywords = findViewById(R.id.tvDetailKeywords)
        tvDetailBody = findViewById(R.id.tvDetailBody)

        overlaySynthesis = findViewById(R.id.overlaySynthesis)
        tvSynthesisContent = findViewById(R.id.tvSynthesisContent)
    }

    private fun setupNav() {
        findViewById<View>(R.id.tvBrandTitle).setOnClickListener { showMainSection("HOME") }
        navTirages.setOnClickListener { showMainSection("HOME") }
        navGrimoire.setOnClickListener {
            renderGrimoire()
            showMainSection("GRIMOIRE")
        }
        navJournal.setOnClickListener {
            renderJournal()
            showMainSection("JOURNAL")
        }
    }

    private fun showMainSection(section: String) {
        screenHome.visibility = if (section == "HOME") View.VISIBLE else View.GONE
        screenPicker.visibility = if (section == "PICKER") View.VISIBLE else View.GONE
        screenReading.visibility = if (section == "READING") View.VISIBLE else View.GONE
        screenGrimoire.visibility = if (section == "GRIMOIRE") View.VISIBLE else View.GONE
        screenJournal.visibility = if (section == "JOURNAL") View.VISIBLE else View.GONE

        val activeColor = 0xFFECE6D8.toInt()
        val mutedColor = 0xFF736E65.toInt()
        navTirages.setTextColor(if (section in listOf("HOME", "PICKER", "READING")) activeColor else mutedColor)
        navGrimoire.setTextColor(if (section == "GRIMOIRE") activeColor else mutedColor)
        navJournal.setTextColor(if (section == "JOURNAL") activeColor else mutedColor)
    }

    private fun setupHome() {
        updateOptionButtons()

        btnToggleDeckMode.setOnClickListener {
            vibrateSoft()
            useFullDeck = !useFullDeck
            JournalStorage.setFullDeck(this, useFullDeck)
            updateOptionButtons()
        }

        btnToggleReversed.setOnClickListener {
            vibrateSoft()
            allowReversed = !allowReversed
            JournalStorage.setAllowReversed(this, allowReversed)
            updateOptionButtons()
        }

        llSpreads.removeAllViews()
        val inflater = LayoutInflater.from(this)
        for (spread in TarotDeck.SPREADS) {
            val row = inflater.inflate(R.layout.item_spread_option, llSpreads, false)
            row.findViewById<TextView>(R.id.tvSpreadName).text = spread.name
            row.findViewById<TextView>(R.id.tvSpreadDesc).text = spread.subtitle
            val count = spread.positions.size
            row.findViewById<TextView>(R.id.tvSpreadCount).text =
                if (count == 1) "1 LAME" else "$count LAMES"
            row.setOnClickListener {
                vibrateSoft()
                startSpreadPicker(spread)
            }
            llSpreads.addView(row)
        }
    }

    private fun updateOptionButtons() {
        btnToggleDeckMode.text = if (useFullDeck) "Jeu complet (78 lames)" else "22 Arcanes Majeurs"
        btnToggleReversed.text = if (allowReversed) "Lames inversées : Oui" else "Lames inversées : Non"
    }

    private fun setupPicker() {
        rvDeckPicker.layoutManager = GridLayoutManager(this, 4)

        findViewById<View>(R.id.btnBackFromPicker).setOnClickListener {
            showMainSection("HOME")
        }

        findViewById<View>(R.id.btnShuffleDeck).setOnClickListener {
            vibrateSoft()
            val pool = if (useFullDeck) TarotDeck.FULL_DECK else TarotDeck.MAJOR_ARCANA
            shuffledDeck = pool.shuffled()
            pickedCardIds.clear()
            drawnCards.clear()
            refreshPickerUi()
            Toast.makeText(this, "Lames mélangées", Toast.LENGTH_SHORT).show()
        }

        findViewById<View>(R.id.btnAutoDraw).setOnClickListener {
            vibrateSoft()
            val needed = currentSpread.positions.size
            val remaining = shuffledDeck.filterNot { pickedCardIds.contains(it.id) }.shuffled()
            for (c in remaining) {
                if (drawnCards.size >= needed) break
                pickedCardIds.add(c.id)
                val rev = allowReversed && Random.nextInt(100) < 28
                drawnCards.add(DrawnCard(c, rev, revealed = false))
            }
            openReadingBoard()
        }
    }

    private fun startSpreadPicker(spread: TarotSpread) {
        currentSpread = spread
        currentQuestion = etQuestion.text.toString().trim()
        val pool = if (useFullDeck) TarotDeck.FULL_DECK else TarotDeck.MAJOR_ARCANA
        shuffledDeck = pool.shuffled()
        pickedCardIds.clear()
        drawnCards.clear()
        readingAlreadySaved = false
        tvPickerTitle.text = spread.name
        refreshPickerUi()
        showMainSection("PICKER")
    }

    private fun refreshPickerUi() {
        val needed = currentSpread.positions.size
        val nextIdx = drawnCards.size
        if (nextIdx < needed) {
            val pos = currentSpread.positions[nextIdx]
            tvPickerPrompt.text = "Choisissez la lame ${nextIdx + 1} / $needed — ${pos.title}"
        }
        rvDeckPicker.adapter = DeckPickerAdapter(shuffledDeck, pickedCardIds) { card ->
            vibrateSoft()
            pickedCardIds.add(card.id)
            val rev = allowReversed && Random.nextInt(100) < 28
            drawnCards.add(DrawnCard(card, rev, revealed = false))
            if (drawnCards.size >= needed) {
                openReadingBoard()
            } else {
                refreshPickerUi()
            }
        }
    }

    private fun setupReading() {
        findViewById<View>(R.id.btnBackFromReading).setOnClickListener {
            showMainSection("HOME")
        }

        findViewById<View>(R.id.btnRevealAll).setOnClickListener {
            vibrateSoft()
            for (d in drawnCards) d.revealed = true
            renderSpreadBoard()
        }

        findViewById<View>(R.id.btnSaveReading).setOnClickListener {
            saveCurrentReading()
        }

        findViewById<View>(R.id.btnFullSynthesis).setOnClickListener {
            vibrateSoft()
            for (d in drawnCards) d.revealed = true
            renderSpreadBoard()
            tvSynthesisContent.text = buildFullReadingText()
            overlaySynthesis.visibility = View.VISIBLE
        }
    }

    private fun openReadingBoard() {
        tvReadingTitle.text = currentSpread.name
        tvReadingQuestion.text = if (currentQuestion.isBlank()) {
            "Tirage en silence"
        } else {
            "« $currentQuestion »"
        }
        renderSpreadBoard()
        showMainSection("READING")
    }

    private fun renderSpreadBoard() {
        spreadBoardContainer.removeAllViews()
        when (currentSpread.layoutType) {
            SpreadLayoutType.SINGLE -> buildSingleBoard()
            SpreadLayoutType.LINE_THREE -> buildRowBoard(listOf(0, 1, 2), 104, 174)
            SpreadLayoutType.MARSEILLE_CROSS -> buildCrossBoard()
            SpreadLayoutType.TWO_PATHS -> buildTwoPathsBoard()
            SpreadLayoutType.RELATIONAL -> buildRelationalBoard()
            SpreadLayoutType.HORSESHOE_SEVEN -> buildHorseshoeBoard()
            SpreadLayoutType.YEAR_TWELVE -> buildGridBoard(3, 96, 152)
        }
    }

    private fun buildSingleBoard() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        box.addView(createBoardSlot(0, 185, 305))
        spreadBoardContainer.addView(box)
    }

    private fun buildRowBoard(indices: List<Int>, cardWdp: Int, cardHdp: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        for (idx in indices) {
            row.addView(createBoardSlot(idx, cardWdp, cardHdp))
        }
        spreadBoardContainer.addView(row)
    }

    private fun buildCrossBoard() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val topRow = makeCenteredRow()
        topRow.addView(createBoardSlot(2, 92, 146))
        col.addView(topRow)

        val midRow = makeCenteredRow()
        midRow.addView(createBoardSlot(0, 92, 146))
        midRow.addView(createBoardSlot(4, 92, 146))
        midRow.addView(createBoardSlot(1, 92, 146))
        col.addView(midRow)

        val botRow = makeCenteredRow()
        botRow.addView(createBoardSlot(3, 92, 146))
        col.addView(botRow)

        spreadBoardContainer.addView(col)
    }

    private fun buildTwoPathsBoard() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val rTop = makeCenteredRow()
        rTop.addView(createBoardSlot(3, 98, 154))
        rTop.addView(makeSpacer(26))
        rTop.addView(createBoardSlot(4, 98, 154))
        col.addView(rTop)

        val rMid = makeCenteredRow()
        rMid.addView(createBoardSlot(1, 98, 154))
        rMid.addView(makeSpacer(16))
        rMid.addView(createBoardSlot(2, 98, 154))
        col.addView(rMid)

        val rBot = makeCenteredRow()
        rBot.addView(createBoardSlot(0, 98, 154))
        col.addView(rBot)

        spreadBoardContainer.addView(col)
    }

    private fun buildRelationalBoard() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val topRow = makeCenteredRow()
        topRow.addView(createBoardSlot(4, 92, 146))
        col.addView(topRow)

        val midRow = makeCenteredRow()
        midRow.addView(createBoardSlot(0, 92, 146))
        midRow.addView(createBoardSlot(2, 92, 146))
        midRow.addView(createBoardSlot(1, 92, 146))
        col.addView(midRow)

        val botRow = makeCenteredRow()
        botRow.addView(createBoardSlot(3, 92, 146))
        col.addView(botRow)

        spreadBoardContainer.addView(col)
    }

    private fun buildHorseshoeBoard() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val r1 = makeCenteredRow()
        r1.addView(createBoardSlot(2, 86, 134))
        r1.addView(createBoardSlot(3, 86, 134))
        r1.addView(createBoardSlot(4, 86, 134))
        col.addView(r1)

        val r2 = makeCenteredRow()
        r2.addView(createBoardSlot(1, 86, 134))
        r2.addView(makeSpacer(46))
        r2.addView(createBoardSlot(5, 86, 134))
        col.addView(r2)

        val r3 = makeCenteredRow()
        r3.addView(createBoardSlot(0, 86, 134))
        r3.addView(makeSpacer(74))
        r3.addView(createBoardSlot(6, 86, 134))
        col.addView(r3)

        spreadBoardContainer.addView(col)
    }

    private fun buildGridBoard(columns: Int, cardWdp: Int, cardHdp: Int) {
        val grid = GridLayout(this).apply {
            columnCount = columns
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL
            )
        }
        for (idx in drawnCards.indices) {
            grid.addView(createBoardSlot(idx, cardWdp, cardHdp))
        }
        spreadBoardContainer.addView(grid)
    }

    private fun makeCenteredRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    private fun makeSpacer(widthDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(4))
    }

    private fun createBoardSlot(index: Int, widthDp: Int, heightDp: Int): View {
        val drawn = drawnCards[index]
        val pos = currentSpread.positions[index]

        val slot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(6))
        }

        val cardView = TarotCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(heightDp))
            card = drawn.card
            faceUp = drawn.revealed
            reversed = drawn.reversed
            compactMode = widthDp < 120
            cameraDistance = 8000f * resources.displayMetrics.density
        }

        val label = TextView(this).apply {
            text = pos.title
            setTextColor(0xFFA8A095.toInt())
            textSize = 10f
            typeface = Typeface.SERIF
            gravity = Gravity.CENTER
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(dp(widthDp + 6), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(3)
            }
        }

        cardView.setOnClickListener {
            vibrateSoft()
            if (!drawn.revealed) {
                drawn.revealed = true
                cardView.animate()
                    .rotationY(90f)
                    .setDuration(150)
                    .withEndAction {
                        cardView.faceUp = true
                        cardView.rotationY = -90f
                        cardView.animate()
                            .rotationY(0f)
                            .setDuration(170)
                            .start()
                    }
                    .start()
            } else {
                openCardDetail(drawn.card, drawn.reversed, "${pos.title} — ${pos.prompt}")
            }
        }

        slot.addView(cardView)
        slot.addView(label)
        return slot
    }

    private fun setupGrimoire() {
        rvGrimoire.layoutManager = GridLayoutManager(this, 3)
        grimoireAdapter = GrimoireAdapter(emptyList()) { card ->
            openCardDetail(card, reversed = false, positionHeader = card.suit.labelFr.uppercase(Locale.FRANCE))
        }
        rvGrimoire.adapter = grimoireAdapter
    }

    private fun renderGrimoire() {
        llGrimoireFilters.removeAllViews()
        val filters: List<Pair<ArcanaSuit?, String>> = listOf(
            ArcanaSuit.MAJOR to "Majeurs (22)",
            ArcanaSuit.BATONS to "Bâtons",
            ArcanaSuit.COUPES to "Coupes",
            ArcanaSuit.EPEES to "Épées",
            ArcanaSuit.DENIERS to "Deniers",
            null to "Tout (78)"
        )
        for ((suit, label) in filters) {
            val selected = suit == activeGrimoireFilter
            val chip = TextView(this).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.SERIF
                setTextColor(if (selected) 0xFF060608.toInt() else 0xFFB8B1A3.toInt())
                setBackgroundResource(if (selected) R.drawable.bg_btn_ivory else R.drawable.bg_minimal_box)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    activeGrimoireFilter = suit
                    renderGrimoire()
                }
            }
            llGrimoireFilters.addView(chip)
        }

        val list = when (activeGrimoireFilter) {
            null -> TarotDeck.FULL_DECK
            ArcanaSuit.MAJOR -> TarotDeck.MAJOR_ARCANA
            else -> TarotDeck.FULL_DECK.filter { it.suit == activeGrimoireFilter }
        }
        grimoireAdapter.update(list)
    }

    private fun setupJournal() {
        rvJournal.layoutManager = LinearLayoutManager(this)
        journalAdapter = JournalAdapter(
            items = emptyList(),
            onOpen = { saved ->
                tvSynthesisContent.text = saved.fullText
                overlaySynthesis.visibility = View.VISIBLE
            },
            onDelete = { saved ->
                savedReadings.removeAll { it.id == saved.id }
                JournalStorage.saveReadings(this, savedReadings)
                renderJournal()
            }
        )
        rvJournal.adapter = journalAdapter
    }

    private fun renderJournal() {
        tvJournalEmpty.visibility = if (savedReadings.isEmpty()) View.VISIBLE else View.GONE
        journalAdapter.update(savedReadings.toList())
    }

    private fun saveCurrentReading() {
        if (readingAlreadySaved) {
            Toast.makeText(this, "Déjà consigné dans le Journal", Toast.LENGTH_SHORT).show()
            return
        }
        for (d in drawnCards) d.revealed = true
        renderSpreadBoard()

        val dateStr = SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.FRANCE).format(Date())
        val summary = drawnCards.mapIndexed { idx, d ->
            val orient = if (d.reversed) " (inv.)" else ""
            "${currentSpread.positions[idx].title} : ${d.card.name}$orient"
        }.joinToString("  •  ")

        val entry = SavedReading(
            id = UUID.randomUUID().toString(),
            dateStr = dateStr,
            spreadName = currentSpread.name,
            question = currentQuestion,
            cardsSummary = summary,
            fullText = buildFullReadingText()
        )
        savedReadings.add(0, entry)
        JournalStorage.saveReadings(this, savedReadings)
        readingAlreadySaved = true
        Toast.makeText(this, "Tirage consigné dans le Journal", Toast.LENGTH_SHORT).show()
    }

    private fun setupOverlays() {
        findViewById<View>(R.id.btnCloseDetail).setOnClickListener {
            overlayCardDetail.visibility = View.GONE
        }
        findViewById<View>(R.id.btnCloseSynthesis).setOnClickListener {
            overlaySynthesis.visibility = View.GONE
        }
    }

    private fun openCardDetail(card: TarotCard, reversed: Boolean, positionHeader: String) {
        tvDetailPosition.text = positionHeader
        detailCardView.card = card
        detailCardView.faceUp = true
        detailCardView.reversed = reversed
        detailCardView.compactMode = false

        tvDetailTitle.text = if (card.roman.isNotEmpty()) "${card.roman} — ${card.name}" else card.name
        tvDetailOrientation.text = if (reversed) "LAME RENVERSÉE" else "LAME À L'ENDROIT"
        tvDetailKeywords.text = if (reversed) card.keywordsReversed else card.keywordsUpright

        val body = buildString {
            append(if (reversed) card.meaningReversed else card.meaningUpright)
            append("\n\n— CŒUR & LIENS\n")
            append(card.loveAdvice)
            append("\n\n— TRAVAIL & MATIÈRE\n")
            append(card.workAdvice)
            append("\n\n— ÉCLAIRAGE INTÉRIEUR\n")
            append(card.spiritualAdvice)
            if (!reversed) {
                append("\n\n— OMBRE (SI RENVERSÉE)\n")
                append(card.meaningReversed)
            }
        }
        tvDetailBody.text = body
        overlayCardDetail.visibility = View.VISIBLE
    }

    private fun buildFullReadingText(): String {
        val sb = StringBuilder()
        sb.append(currentSpread.name.uppercase(Locale.FRANCE)).append("\n")
        if (currentQuestion.isNotBlank()) {
            sb.append("« ").append(currentQuestion).append(" »\n")
        }
        sb.append("\n")

        drawnCards.forEachIndexed { idx, drawn ->
            val pos = currentSpread.positions[idx]
            val c = drawn.card
            val orient = if (drawn.reversed) " [RENVERSÉE]" else ""
            val numPrefix = if (c.roman.isNotEmpty()) "${c.roman} · " else ""
            sb.append("◆ ").append(pos.title.uppercase(Locale.FRANCE)).append(" — ").append(pos.prompt).append("\n")
            sb.append("   ").append(numPrefix).append(c.name).append(orient).append("\n")
            sb.append("   ").append(if (drawn.reversed) c.keywordsReversed else c.keywordsUpright).append("\n")
            sb.append("   ").append(if (drawn.reversed) c.meaningReversed else c.meaningUpright).append("\n\n")
        }

        val synth = TarotDeck.computeTheosophicalSynthesis(drawnCards)
        if (synth != null && drawnCards.size > 1) {
            sb.append("────────────────────────\n")
            sb.append("LAME DE SYNTHÈSE NUMÉROLOGIQUE\n")
            val numPrefix = if (synth.roman.isNotEmpty()) "${synth.roman} · " else ""
            sb.append("$numPrefix${synth.name}\n")
            sb.append(synth.meaningUpright).append("\n")
        }
        return sb.toString()
    }

    @Suppress("DEPRECATION")
    private fun vibrateSoft() {
        try {
            val vib = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
            vib.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
