package org.einklauncher.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Barre de défilement rapide des applications, comme sur Phosh :
 * transparente et sans aucune lettre au repos, les lettres
 * n'apparaissent que lorsque le doigt se pose dessus ; glisser
 * amène la grille à la première application de la lettre, et
 * relâcher fait tout disparaître.
 */
class FastScrollAlphabetView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var letters: List<String> = emptyList()
    private var activeIndex = -1
    private var scrubbing = false

    var onLetterSelected: ((String) -> Unit)? = null
    var onScrubStateChanged: ((Boolean, String?) -> Unit)? = null

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private var colorActive = 0xFFD62828.toInt()
    private var colorNormal = 0xFF888888.toInt()
    private var colorSurface = 0xFF202020.toInt()
    private var colorBorder = 0xFF444444.toInt()

    fun applyStyle(palette: Palette, available: Set<String>) {
        // Seules les lettres réellement présentes dans l'affichage
        // en cours, # d'abord puis A-Z.
        letters = available.sorted()
        if (activeIndex >= letters.size) activeIndex = -1
        colorActive = palette.accent
        colorNormal = palette.textSecondary
        colorSurface = palette.surface
        colorBorder = palette.border
        textPaint.typeface = palette.typefaceBold
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Au repos : rien, la barre est transparente.
        if (!scrubbing || letters.isEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val density = resources.displayMetrics.density
        val radius = 12f * density
        bgPaint.color = (colorSurface and 0x00FFFFFF) or 0xAF000000.toInt()
        canvas.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, bgPaint)
        borderPaint.color = colorBorder
        borderPaint.strokeWidth = density
        val inset = density / 2f
        canvas.drawRoundRect(
            RectF(inset, inset, w - inset, h - inset), radius, radius, borderPaint
        )

        val padV = 8f * density
        val usableH = (h - padV * 2f).coerceAtLeast(1f)
        val step = usableH / letters.size
        for (i in letters.indices) {
            val active = i == activeIndex
            textPaint.textSize = if (active) {
                (step * 0.72f).coerceAtMost(16f * density)
            } else {
                (step * 0.60f).coerceAtMost(13f * density)
            }
            val fm = textPaint.fontMetrics
            val textOffset = -(fm.ascent + fm.descent) / 2f
            val cy = padV + step * (i + 0.5f)
            textPaint.color = if (active) colorActive else colorNormal
            canvas.drawText(letters[i], w / 2f, cy + textOffset, textPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letters.isEmpty()) return false
        val density = resources.displayMetrics.density
        val padV = 8f * density
        val usableH = (height.toFloat() - padV * 2f).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                // Le geste reste à la barre : pas de swipe de page.
                parent?.requestDisallowInterceptTouchEvent(true)
                scrubbing = true
                val relY = ((event.y - padV) / usableH).coerceIn(0f, 0.999f)
                val idx = (relY * letters.size).toInt().coerceIn(0, letters.lastIndex)
                if (idx != activeIndex || event.actionMasked == MotionEvent.ACTION_DOWN) {
                    activeIndex = idx
                    val letter = letters[idx]
                    invalidate()
                    onScrubStateChanged?.invoke(true, letter)
                    onLetterSelected?.invoke(letter)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                scrubbing = false
                activeIndex = -1
                invalidate()
                onScrubStateChanged?.invoke(false, null)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }
}
