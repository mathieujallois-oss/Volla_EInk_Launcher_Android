package com.amiigo.harmattan

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Rect
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View

/**
 * The transparency wave behind the dock: as [progress] goes 0 → 1, everything
 * behind the dock (wallpaper, panels, gradient, status bar) is erased from
 * the BOTTOM of the screen towards the TOP — a soft front of pure OLED black
 * rises with the dock, never in from the sides. Dismissing the dock runs the
 * wave back down, so the home reappears from the top and the bottom (where
 * the dock is leaving) comes back last. The root behind is pure OLED black,
 * so the erased area is seamless with it.
 */
@SuppressLint("ViewConstructor")
class DockBackdropView(ctx: Context) : View(ctx) {
    /** 0 = home fully visible, 1 = erased up to the top, only the dock lit. */
    var progress = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    private val paint = Paint()

    init {
        visibility = INVISIBLE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        if (progress <= 0f || height == 0) return
        // Soft front, about a quarter of the screen tall, travelling from
        // just below the bottom edge (progress 0) to just above the top
        // edge (progress 1): below the front, pure black; above it, the
        // home still shows through untouched.
        val band = height * 0.26f
        val front = height + band - progress * (height + 2f * band)
        paint.shader = LinearGradient(
            0f, front - band, 0f, front + band,
            Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }
}

/**
 * The MeeGo dock: a bottom menu of chosen apps, brought up by swiping down and
 * back (aller-retour) on home, and sent back down the same way, by swiping it
 * down, tapping outside it, or Back. Its apps are chosen in
 * Settings → Applications → Dock (automatic Phone/Messages/Web/Mail/Camera
 * until then).
 */
@SuppressLint("ViewConstructor")
class DockView(ctx: Context) : View(ctx) {
    var onOpen: ((AppEntry, View, Rect) -> Unit)? = null
    /** Home fades everything else to pure OLED black while the dock is up. */
    var onShownChanged: ((Boolean) -> Unit)? = null
    var bottomInset = 0
        set(v) { field = v; requestLayout() }

    var shown = false
        private set
    private var apps: List<AppEntry> = emptyList()
    private var pressed = -1
    private var downY = 0f
    private var downIndex = -1

    private val iconPaint = Apps.iconPaint()
    private val labelPaint = TextPaint(N9.textPaint(N9.regular, N9.FONT_XSMALL, Color.WHITE))
    private val emptyPaint = TextPaint(N9.textPaint(N9.light, N9.FONT_SMALL, 0xFFC8C8C8.toInt()))
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pressedPaint = Paint().apply { color = 0x1AFFFFFF }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val countPaint = N9.textPaint(N9.bold, 16f, Color.WHITE)
    private val iconRect = RectF()

    init {
        visibility = INVISIBLE
        alpha = 0f
        contentDescription = "Dock"
        Apps.addListener { if (shown) refresh() }
        EventStore.addBadgeListener { if (shown) invalidate() }
    }

    /** Re-read the dock apps (chosen in Settings, or the automatic ones). */
    fun refresh() {
        apps = Apps.dockApps()
        pressed = -1
        invalidate()
    }

    fun show(on: Boolean) {
        if (on == shown) {
            // Already hidden: still tell home, so a black wave frozen
            // mid-dismissal is cleared instead of filtering the panels.
            if (!on) onShownChanged?.invoke(false)
            return
        }
        shown = on
        onShownChanged?.invoke(on)
        if (on) refresh()
        animate().cancel()
        val slide = N9.px(118f) + bottomInset
        if (on) { visibility = VISIBLE; if (alpha == 0f) translationY = slide }
        animate().alpha(if (on) 1f else 0f).translationY(if (on) 0f else slide)
            .setDuration(if (on) 380 else 300)
            .setInterpolator(if (on) Ease.overshotBezier else Ease.outExpo)
            .withEndAction { if (!shown) visibility = INVISIBLE }
            .start()
    }

    fun toggle() = show(!shown)

    override fun onMeasure(w: Int, h: Int) =
        setMeasuredDimension(MeasureSpec.getSize(w), N9.ipx(118) + bottomInset)

    /** Landscape: the apps stay grouped in the middle (portrait-sized cells), bar full width. */
    private fun contentWidth(): Float = minOf(width.toFloat(), N9.px(150f) * maxOf(1, apps.size))
    private fun contentLeft(): Float = (width - contentWidth()) / 2f
    private fun cellWidth(): Float = if (apps.isEmpty()) width.toFloat() else contentWidth() / apps.size

    private fun indexAt(x: Float, y: Float): Int {
        if (apps.isEmpty() || y < 0f || y > height - bottomInset) return -1
        val lx = x - contentLeft()
        if (lx < 0f || lx >= contentWidth()) return -1
        return (lx / cellWidth()).toInt().coerceIn(0, apps.lastIndex)
    }

    override fun onDraw(canvas: Canvas) {
        val barH = (height - bottomInset).toFloat()
        // Pure OLED black, seamless with the black backdrop behind it: no
        // gradient, no hairline, nothing lit but the icons and labels.
        barPaint.shader = null
        barPaint.color = Color.BLACK
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), barPaint)
        if (apps.isEmpty()) {
            val french = java.util.Locale.getDefault().language == "fr"
            val text = if (french) "Aucune application — Réglages → Applications → Dock"
                else "No app — Settings → Applications → Dock"
            val shownText = TextUtils.ellipsize(text, emptyPaint, width - N9.px(24f), TextUtils.TruncateAt.END).toString()
            val fm = emptyPaint.fontMetrics
            canvas.drawText(shownText, (width - emptyPaint.measureText(shownText)) / 2f,
                barH / 2f - (fm.ascent + fm.descent) / 2f, emptyPaint)
            return
        }
        val cell = cellWidth()
        val icon = minOf(N9.px(64f) * Apps.iconScale, cell - N9.px(14f), barH - N9.px(48f))
        val iconTop = N9.px(18f)
        for ((i, e) in apps.withIndex()) {
            val left = contentLeft() + i * cell
            if (i == pressed) canvas.drawRect(left, 0f, left + cell, barH, pressedPaint)
            val cx = left + cell / 2f
            iconRect.set(cx - icon / 2f, iconTop, cx + icon / 2f, iconTop + icon)
            canvas.drawBitmap(e.icon, null, iconRect, iconPaint)
            val label = TextUtils.ellipsize(e.label, labelPaint, cell - N9.px(8f), TextUtils.TruncateAt.END).toString()
            val fm = labelPaint.fontMetrics
            canvas.drawText(label, cx - labelPaint.measureText(label) / 2f,
                iconTop + icon + N9.px(6f) - fm.ascent, labelPaint)
            val mode = Apps.badges
            val n = EventStore.badgeCounts[e.pkg] ?: 0
            if (mode != Apps.BADGES_OFF && n > 0)
                drawAppBadge(canvas, iconRect.right - N9.px(4f), iconRect.top + N9.px(4f), n, mode, 0.8f, 255, dotPaint, countPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!shown) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = e.y
                downIndex = indexAt(e.x, e.y)
                pressed = downIndex
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                // Swiping the dock back down sends it away.
                if (e.y - downY > N9.px(44f)) { pressed = -1; show(false); return true }
                pressed = indexAt(e.x, e.y).takeIf { it == downIndex } ?: -1
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val i = indexAt(e.x, e.y)
                pressed = -1
                invalidate()
                if (i >= 0 && i == downIndex) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    val entry = apps[i]
                    val cell = cellWidth()
                    val icon = minOf(N9.px(64f) * Apps.iconScale, cell - N9.px(14f))
                    val cx = contentLeft() + i * cell + cell / 2f
                    val rect = Rect((cx - icon / 2f).toInt(), N9.ipx(18), (cx + icon / 2f).toInt(), N9.ipx(18) + icon.toInt())
                    show(false)
                    if (Apps.isSearch(entry)) (context as? HomeActivity)?.openSearch()
                    else onOpen?.invoke(entry, this, rect)
                }
            }
            MotionEvent.ACTION_CANCEL -> { pressed = -1; invalidate() }
        }
        return true
    }
}
