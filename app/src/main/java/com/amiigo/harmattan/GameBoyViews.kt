package com.amiigo.harmattan

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

data class GbRomMeta(
    val id: String,
    val title: String,
    val fileName: String,
    val isCgb: Boolean
)

class GameBoyScreenView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val bitmap: Bitmap = Bitmap.createBitmap(
        GameBoyCore.SCREEN_W,
        GameBoyCore.SCREEN_H,
        Bitmap.Config.ARGB_8888
    )
    private val pixelPaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
        isDither = false
    }
    private val srcRect = Rect(0, 0, GameBoyCore.SCREEN_W, GameBoyCore.SCREEN_H)
    private val dstRect = RectF()
    private val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#111316") }

    @Synchronized
    fun postFrame(pixels: IntArray) {
        if (pixels.size >= GameBoyCore.SCREEN_W * GameBoyCore.SCREEN_H) {
            bitmap.setPixels(pixels, 0, GameBoyCore.SCREEN_W, 0, 0, GameBoyCore.SCREEN_W, GameBoyCore.SCREEN_H)
            postInvalidate()
        }
    }

    @Synchronized
    fun snapshot(): Bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)

    @Synchronized
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawColor(Color.TRANSPARENT)
        // Marge pour le cadre : l'image ne touche jamais les
        // bords de la vue, le bezel dessiné autour reste
        // entièrement visible au lieu d'être rogné.
        val availW = (w - 16f).coerceAtLeast(1f)
        val availH = (h - 16f).coerceAtLeast(1f)
        val aspect = GameBoyCore.SCREEN_W.toFloat() / GameBoyCore.SCREEN_H.toFloat()
        var drawW = availW
        var drawH = drawW / aspect
        if (drawH > availH) {
            drawH = availH
            drawW = drawH * aspect
        }
        val left = (w - drawW) / 2f
        val top = (h - drawH) / 2f
        dstRect.set(left, top, left + drawW, top + drawH)

        bezelPaint.color = Color.parseColor("#121418")
        canvas.drawRoundRect(left - 6f, top - 6f, dstRect.right + 6f, dstRect.bottom + 6f, 12f, 12f, bezelPaint)
        canvas.drawBitmap(bitmap, srcRect, dstRect, pixelPaint)
    }
}

class GameBoyDpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onDirectionChanged: ((up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit)? = null

    private var up = false
    private var down = false
    private var left = false
    private var right = false

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f }
    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private var colorBody = Color.parseColor("#2A2E36")
    private var colorStroke = Color.parseColor("#555D6A")
    private var colorActive = Color.parseColor("#D93829")

    fun applyStyle(body: Int, stroke: Int, active: Int) {
        colorBody = body
        colorStroke = stroke
        colorActive = active
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val size = min(w, h) * 0.92f
        val cx = w / 2f
        val cy = h / 2f
        val armW = size * 0.34f
        val half = size / 2f
        val r = armW * 0.18f

        bodyPaint.color = colorBody
        strokePaint.color = colorStroke
        activePaint.color = colorActive
        centerPaint.color = colorStroke

        val horiz = RectF(cx - half, cy - armW / 2f, cx + half, cy + armW / 2f)
        val vert = RectF(cx - armW / 2f, cy - half, cx + armW / 2f, cy + half)
        canvas.drawRoundRect(horiz, r, r, bodyPaint)
        canvas.drawRoundRect(vert, r, r, bodyPaint)
        canvas.drawRoundRect(horiz, r, r, strokePaint)
        canvas.drawRoundRect(vert, r, r, strokePaint)

        if (up) canvas.drawRoundRect(cx - armW / 2f + 2f, cy - half + 2f, cx + armW / 2f - 2f, cy - armW / 2f, r, r, activePaint)
        if (down) canvas.drawRoundRect(cx - armW / 2f + 2f, cy + armW / 2f, cx + armW / 2f - 2f, cy + half - 2f, r, r, activePaint)
        if (left) canvas.drawRoundRect(cx - half + 2f, cy - armW / 2f + 2f, cx - armW / 2f, cy + armW / 2f - 2f, r, r, activePaint)
        if (right) canvas.drawRoundRect(cx + armW / 2f, cy - armW / 2f + 2f, cx + half - 2f, cy + armW / 2f - 2f, r, r, activePaint)

        canvas.drawCircle(cx, cy, armW * 0.24f, centerPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val cx = width / 2f
                val cy = height / 2f
                val dead = min(width, height) * 0.13f
                val dx = event.x - cx
                val dy = event.y - cy
                val nUp = dy < -dead
                val nDown = dy > dead
                val nLeft = dx < -dead
                val nRight = dx > dead
                updateDir(nUp, nDown, nLeft, nRight)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                updateDir(false, false, false, false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateDir(nUp: Boolean, nDown: Boolean, nLeft: Boolean, nRight: Boolean) {
        if (nUp != up || nDown != down || nLeft != left || nRight != right) {
            up = nUp; down = nDown; left = nLeft; right = nRight
            invalidate()
            onDirectionChanged?.invoke(up, down, left, right)
        }
    }
}
