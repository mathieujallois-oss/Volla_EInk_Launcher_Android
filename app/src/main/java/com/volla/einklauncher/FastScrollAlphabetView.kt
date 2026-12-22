package com.volla.einklauncher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class FastScrollAlphabetView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val letters = listOf("#") + ('A'..'Z').map { it.toString() }
    private var activeIndex = -1
    private var availableLetters: Set<String> = emptySet()

    var onLetterSelected: ((String) -> Unit)? = null
    var onScrubStateChanged: ((Boolean, String?) -> Unit)? = null

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    private var colorActive = 0xFFD62828.toInt()
    private var colorNormal = 0xFF888888.toInt()
    private var colorDim = 0x44888888

    fun applyStyle(palette: Palette, available: Set<String>) {
        availableLetters = available
        colorActive = palette.accent
        colorNormal = palette.textSecondary
        colorDim = (palette.textMuted and 0x00FFFFFF) or 0x45000000
        textPaint.typeface = palette.typefaceBold
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val padV = h * 0.02f
        val usableH = (h - padV * 2f).coerceAtLeast(1f)
        val step = usableH / letters.size
        textPaint.textSize = (step * 0.68f).coerceIn(18f, 32f)
        val fm = textPaint.fontMetrics
        val textOffset = -(fm.ascent + fm.descent) / 2f

        for (i in letters.indices) {
            val l = letters[i]
            val cy = padV + step * (i + 0.5f)
            textPaint.color = when {
                i == activeIndex -> colorActive
                availableLetters.isEmpty() || availableLetters.contains(l) -> colorNormal
                else -> colorDim
            }
            canvas.drawText(l, w / 2f, cy + textOffset, textPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val h = height.toFloat().coerceAtLeast(1f)
        val padV = h * 0.02f
        val usableH = (h - padV * 2f).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val relY = ((event.y - padV) / usableH).coerceIn(0f, 0.999f)
                val idx = (relY * letters.size).toInt().coerceIn(0, letters.lastIndex)
                if (idx != activeIndex) {
                    activeIndex = idx
                    val letter = letters[idx]
                    invalidate()
                    onScrubStateChanged?.invoke(true, letter)
                    onLetterSelected?.invoke(letter)
                } else if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    onScrubStateChanged?.invoke(true, letters[idx])
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeIndex = -1
                invalidate()
                onScrubStateChanged?.invoke(false, null)
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
