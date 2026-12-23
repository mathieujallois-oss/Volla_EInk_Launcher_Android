package org.einklauncher.home.tarot

import org.einklauncher.home.R

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class TarotCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var card: TarotCard? = null
        set(value) {
            field = value
            invalidate()
        }

    var faceUp: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var reversed: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var compactMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECE6D8.toInt()
        style = Paint.Style.FILL
    }

    private val darkBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B0B0E.toInt()
        style = Paint.Style.FILL
    }

    private val inkFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0A0A0D.toInt()
        style = Paint.Style.FILL
    }

    private val inkStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0A0A0D.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1A191E.toInt()
        style = Paint.Style.STROKE
    }

    private val ivoryStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECE6D8.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val ivoryFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECE6D8.toInt()
        style = Paint.Style.FILL
    }

    private val crimsonFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF9E262E.toInt()
        style = Paint.Style.FILL
    }

    private val crimsonStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF9E262E.toInt()
        style = Paint.Style.STROKE
    }

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0A0A0D.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }

    private val romanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0A0A0D.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    }

    private val rect = RectF()
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 4f || h <= 4f) return

        val pad = min(w, h) * 0.025f
        rect.set(pad, pad, w - pad, h - pad)
        val corner = min(w, h) * 0.045f

        if (!faceUp || card == null) {
            drawCardBack(canvas, rect, corner)
            return
        }

        val c = card ?: return
        drawCardFront(canvas, rect, corner, c)
    }

    private fun drawCardBack(canvas: Canvas, r: RectF, corner: Float) {
        val w = r.width()
        val h = r.height()
        canvas.drawRoundRect(r, corner, corner, darkBgPaint)

        ivoryStroke.strokeWidth = (min(w, h) * 0.012f).coerceAtLeast(1.1f)
        canvas.drawRoundRect(r, corner, corner, ivoryStroke)

        val inset = min(w, h) * 0.065f
        val inner = RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset)
        ivoryStroke.strokeWidth = (min(w, h) * 0.008f).coerceAtLeast(0.9f)
        canvas.drawRect(inner, ivoryStroke)

        val hatchIvory = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x45ECE6D8
            style = Paint.Style.STROKE
            strokeWidth = (min(w, h) * 0.006f).coerceAtLeast(0.7f)
        }
        val cs = min(w, h) * 0.16f
        val step = (cs / 5f).coerceAtLeast(3f)
        var d = step
        while (d <= cs) {
            canvas.drawLine(inner.left, inner.top + d, inner.left + d, inner.top, hatchIvory)
            canvas.drawLine(inner.right - d, inner.top, inner.right, inner.top + d, hatchIvory)
            canvas.drawLine(inner.left, inner.bottom - d, inner.left + d, inner.bottom, hatchIvory)
            canvas.drawLine(inner.right - d, inner.bottom, inner.right, inner.bottom - d, hatchIvory)
            d += step
        }

        val cx = r.centerX()
        val cy = r.centerY()
        val maxR = min(inner.width(), inner.height()) * 0.42f
        drawSpiral(canvas, cx, cy, maxR, 4.5f, ivoryStroke)

        val eyeW = maxR * 0.62f
        val eyeH = eyeW * 0.55f
        path.reset()
        path.moveTo(cx - eyeW, cy)
        path.quadTo(cx, cy - eyeH, cx + eyeW, cy)
        path.quadTo(cx, cy + eyeH, cx - eyeW, cy)
        path.close()
        canvas.drawPath(path, ivoryFill)
        canvas.drawCircle(cx, cy, eyeH * 0.42f, inkFill)
        canvas.drawCircle(cx, cy, eyeH * 0.16f, crimsonFill)

        val moonR = min(w, h) * 0.055f
        canvas.drawCircle(cx, inner.top + moonR * 1.9f, moonR, ivoryStroke)
        canvas.drawCircle(cx, inner.bottom - moonR * 1.9f, moonR, ivoryStroke)
    }

    private fun drawCardFront(canvas: Canvas, r: RectF, corner: Float, c: TarotCard) {
        val w = r.width()
        val h = r.height()

        canvas.drawRoundRect(r, corner, corner, paperPaint)
        inkStroke.strokeWidth = (min(w, h) * 0.015f).coerceAtLeast(1.3f)
        canvas.drawRoundRect(r, corner, corner, inkStroke)

        val inset = min(w, h) * 0.055f
        val inner = RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset)
        inkStroke.strokeWidth = (min(w, h) * 0.009f).coerceAtLeast(0.9f)
        canvas.drawRect(inner, inkStroke)

        val topBandH = inner.height() * 0.11f
        val botBandH = inner.height() * 0.13f

        canvas.drawLine(inner.left, inner.top + topBandH, inner.right, inner.top + topBandH, inkStroke)
        canvas.drawLine(inner.left, inner.bottom - botBandH, inner.right, inner.bottom - botBandH, inkStroke)

        romanPaint.textSize = (topBandH * 0.66f).coerceIn(8f, 24f)
        val topLabel = if (c.roman.isNotEmpty()) c.roman else "0"
        canvas.drawText(topLabel, inner.centerX(), inner.top + topBandH * 0.74f, romanPaint)

        val displayTitle = if (compactMode && c.name.length > 14) c.name.take(13) + "…" else c.name
        titlePaint.textSize = (botBandH * 0.44f).coerceIn(7f, 17f)
        canvas.drawText(displayTitle, inner.centerX(), inner.bottom - botBandH * 0.34f, titlePaint)

        if (reversed) {
            val dotR = (min(w, h) * 0.022f).coerceAtLeast(2.5f)
            canvas.drawCircle(inner.right - dotR * 2.2f, inner.top + topBandH * 0.5f, dotR, crimsonFill)
        }

        val artRect = RectF(
            inner.left + 2f,
            inner.top + topBandH + 2f,
            inner.right - 2f,
            inner.bottom - botBandH - 2f
        )

        canvas.save()
        canvas.clipRect(artRect)
        if (reversed) {
            canvas.rotate(180f, artRect.centerX(), artRect.centerY())
        }
        drawMangaBackdropHatching(canvas, artRect, c.id)
        if (c.isMajor) {
            drawMajorArcanaArt(canvas, artRect, c.number)
        } else {
            drawMinorArcanaArt(canvas, artRect, c.suit, c.number)
        }
        canvas.restore()
    }

    private fun drawMangaBackdropHatching(canvas: Canvas, a: RectF, seed: Int) {
        val unit = min(a.width(), a.height())
        hatchPaint.strokeWidth = (unit * 0.0055f).coerceAtLeast(0.6f)
        hatchPaint.color = 0x330A0A0D

        val lines = 22
        val dx = a.width() / lines
        for (i in 0..lines) {
            val x = a.left + i * dx
            val wave = sin((i + seed) * 0.7) * a.height() * 0.06
            val len = a.height() * 0.19f + wave.toFloat()
            canvas.drawLine(x, a.top, x, a.top + len, hatchPaint)
        }

        val cs = unit * 0.28f
        val step = (cs / 6f).coerceAtLeast(3f)
        var d = step
        while (d <= cs) {
            canvas.drawLine(a.left, a.bottom - d, a.left + d, a.bottom, hatchPaint)
            canvas.drawLine(a.right - d, a.bottom, a.right, a.bottom - d, hatchPaint)
            d += step
        }
    }

    private fun drawMajorArcanaArt(canvas: Canvas, a: RectF, num: Int) {
        val cx = a.centerX()
        val cy = a.centerY()
        val u = min(a.width(), a.height())
        inkStroke.strokeWidth = (u * 0.018f).coerceAtLeast(1.3f)
        crimsonStroke.strokeWidth = (u * 0.015f).coerceAtLeast(1.1f)

        when (num) {
            0 -> {
                drawSpiral(canvas, cx + u * 0.18f, cy + u * 0.28f, u * 0.28f, 3.5f, inkStroke)
                path.reset()
                path.moveTo(a.left, cy + u * 0.22f)
                path.lineTo(cx + u * 0.05f, cy + u * 0.20f)
                path.lineTo(cx - u * 0.08f, a.bottom)
                path.lineTo(a.left, a.bottom)
                path.close()
                canvas.drawPath(path, inkFill)
                canvas.drawCircle(cx - u * 0.12f, cy - u * 0.16f, u * 0.075f, inkFill)
                path.reset()
                path.moveTo(cx - u * 0.12f, cy - u * 0.08f)
                path.lineTo(cx - u * 0.26f, cy + u * 0.20f)
                path.lineTo(cx + u * 0.02f, cy + u * 0.20f)
                path.close()
                canvas.drawPath(path, inkFill)
                canvas.drawLine(cx - u * 0.30f, cy - u * 0.28f, cx + u * 0.14f, cy - u * 0.05f, inkStroke)
                drawEerieEye(canvas, cx + u * 0.20f, cy - u * 0.30f, u * 0.15f, true)
            }
            1 -> {
                drawLemniscate(canvas, cx, cy - u * 0.34f, u * 0.26f, u * 0.085f)
                drawItoFace(canvas, cx, cy - u * 0.08f, u * 0.19f, eyesOpen = true)
                canvas.drawLine(a.left + u * 0.1f, cy + u * 0.26f, a.right - u * 0.1f, cy + u * 0.26f, inkStroke)
                canvas.drawLine(cx - u * 0.28f, cy + u * 0.24f, cx - u * 0.22f, cy + u * 0.06f, inkStroke)
                canvas.drawCircle(cx + u * 0.25f, cy + u * 0.16f, u * 0.065f, inkStroke)
                canvas.drawCircle(cx + u * 0.25f, cy + u * 0.16f, u * 0.02f, crimsonFill)
                canvas.drawArc(cx - u * 0.06f, cy + u * 0.10f, cx + u * 0.06f, cy + u * 0.22f, 0f, 180f, false, inkStroke)
                canvas.drawLine(cx, cy + u * 0.22f, cx, cy + u * 0.26f, inkStroke)
            }
            2 -> {
                canvas.drawRect(a.left + u * 0.06f, a.top + u * 0.08f, a.left + u * 0.20f, a.bottom - u * 0.08f, inkFill)
                canvas.drawRect(a.right - u * 0.20f, a.top + u * 0.08f, a.right - u * 0.06f, a.bottom - u * 0.08f, inkStroke)
                path.reset()
                path.moveTo(cx - u * 0.24f, cy + u * 0.26f)
                path.quadTo(cx, cy - u * 0.45f, cx + u * 0.24f, cy + u * 0.26f)
                canvas.drawPath(path, inkStroke)
                drawItoFace(canvas, cx, cy - u * 0.10f, u * 0.16f, eyesOpen = false)
                canvas.drawRect(cx - u * 0.20f, cy + u * 0.14f, cx + u * 0.20f, cy + u * 0.34f, paperPaint)
                canvas.drawRect(cx - u * 0.20f, cy + u * 0.14f, cx + u * 0.20f, cy + u * 0.34f, inkStroke)
                canvas.drawLine(cx, cy + u * 0.14f, cx, cy + u * 0.34f, inkStroke)
                canvas.drawCircle(cx, cy - u * 0.34f, u * 0.045f, crimsonFill)
            }
            3 -> {
                drawStarRays(canvas, cx, cy - u * 0.26f, u * 0.28f, 12, inkStroke)
                drawItoFace(canvas, cx, cy - u * 0.04f, u * 0.20f, eyesOpen = true)
                for (k in -3..3) {
                    val ox = cx + k * u * 0.06f
                    path.reset()
                    path.moveTo(ox, cy + u * 0.15f)
                    path.quadTo(ox + u * 0.08f, cy + u * 0.28f, ox - u * 0.04f, cy + u * 0.42f)
                    canvas.drawPath(path, inkStroke)
                }
                canvas.drawCircle(cx, cy + u * 0.28f, u * 0.07f, crimsonFill)
            }
            4 -> {
                canvas.drawRect(cx - u * 0.32f, cy - u * 0.22f, cx + u * 0.32f, cy + u * 0.38f, inkStroke)
                for (i in 0..7) {
                    val yy = cy - u * 0.18f + i * u * 0.075f
                    canvas.drawLine(cx - u * 0.32f, yy, cx - u * 0.18f, yy, hatchPaint)
                    canvas.drawLine(cx + u * 0.18f, yy, cx + u * 0.32f, yy, hatchPaint)
                }
                path.reset()
                path.moveTo(cx - u * 0.20f, cy - u * 0.18f)
                path.lineTo(cx - u * 0.20f, cy - u * 0.34f)
                path.lineTo(cx - u * 0.08f, cy - u * 0.25f)
                path.lineTo(cx, cy - u * 0.38f)
                path.lineTo(cx + u * 0.08f, cy - u * 0.25f)
                path.lineTo(cx + u * 0.20f, cy - u * 0.34f)
                path.lineTo(cx + u * 0.20f, cy - u * 0.18f)
                path.close()
                canvas.drawPath(path, inkFill)
                drawItoFace(canvas, cx, cy, u * 0.16f, eyesOpen = true)
                canvas.drawLine(cx, cy + u * 0.18f, cx, cy + u * 0.40f, inkStroke)
                canvas.drawLine(cx - u * 0.09f, cy + u * 0.24f, cx + u * 0.09f, cy + u * 0.24f, crimsonStroke)
            }
            5 -> {
                for (tier in 0..2) {
                    val rw = u * (0.24f - tier * 0.055f)
                    val ty = cy - u * (0.14f + tier * 0.10f)
                    canvas.drawArc(cx - rw, ty - u * 0.08f, cx + rw, ty + u * 0.08f, 180f, 180f, true, inkStroke)
                }
                drawEerieEye(canvas, cx, cy + u * 0.02f, u * 0.22f, true)
                canvas.drawLine(cx - u * 0.22f, cy + u * 0.18f, cx + u * 0.22f, cy + u * 0.40f, inkStroke)
                canvas.drawLine(cx + u * 0.22f, cy + u * 0.18f, cx - u * 0.22f, cy + u * 0.40f, inkStroke)
                canvas.drawCircle(cx - u * 0.24f, cy + u * 0.16f, u * 0.05f, inkStroke)
                canvas.drawCircle(cx + u * 0.24f, cy + u * 0.16f, u * 0.05f, inkStroke)
            }
            6 -> {
                drawStarRays(canvas, cx, cy - u * 0.32f, u * 0.18f, 10, inkStroke)
                canvas.drawCircle(cx, cy - u * 0.32f, u * 0.06f, crimsonFill)
                canvas.drawLine(cx, cy - u * 0.24f, cx, cy + u * 0.08f, inkStroke)
                drawItoFace(canvas, cx - u * 0.22f, cy + u * 0.14f, u * 0.14f, eyesOpen = true)
                drawItoFace(canvas, cx + u * 0.22f, cy + u * 0.14f, u * 0.14f, eyesOpen = true)
                path.reset()
                path.moveTo(cx - u * 0.22f, cy + u * 0.30f)
                path.quadTo(cx, cy + u * 0.18f, cx + u * 0.22f, cy + u * 0.30f)
                canvas.drawPath(path, crimsonStroke)
            }
            7 -> {
                canvas.drawRect(cx - u * 0.32f, cy - u * 0.36f, cx + u * 0.32f, cy + u * 0.10f, inkStroke)
                canvas.drawRect(cx - u * 0.32f, cy - u * 0.36f, cx + u * 0.32f, cy - u * 0.22f, inkFill)
                drawItoFace(canvas, cx, cy - u * 0.05f, u * 0.14f, eyesOpen = true)
                canvas.drawCircle(cx - u * 0.28f, cy + u * 0.24f, u * 0.13f, inkStroke)
                canvas.drawCircle(cx + u * 0.28f, cy + u * 0.24f, u * 0.13f, inkStroke)
                drawSpiral(canvas, cx - u * 0.28f, cy + u * 0.24f, u * 0.11f, 2.5f, inkStroke)
                drawSpiral(canvas, cx + u * 0.28f, cy + u * 0.24f, u * 0.11f, 2.5f, crimsonStroke)
            }
            8 -> {
                canvas.drawLine(cx, cy - u * 0.42f, cx, cy + u * 0.42f, inkStroke)
                canvas.drawLine(cx - u * 0.14f, cy + u * 0.24f, cx + u * 0.14f, cy + u * 0.24f, inkStroke)
                drawEerieEye(canvas, cx, cy - u * 0.22f, u * 0.18f, true)
                canvas.drawLine(cx - u * 0.34f, cy - u * 0.02f, cx + u * 0.34f, cy - u * 0.02f, inkStroke)
                canvas.drawLine(cx - u * 0.32f, cy - u * 0.02f, cx - u * 0.40f, cy + u * 0.18f, inkStroke)
                canvas.drawLine(cx - u * 0.32f, cy - u * 0.02f, cx - u * 0.24f, cy + u * 0.18f, inkStroke)
                canvas.drawArc(cx - u * 0.42f, cy + u * 0.12f, cx - u * 0.22f, cy + u * 0.24f, 0f, 180f, true, inkFill)
                canvas.drawLine(cx + u * 0.32f, cy - u * 0.02f, cx + u * 0.24f, cy + u * 0.18f, inkStroke)
                canvas.drawLine(cx + u * 0.32f, cy - u * 0.02f, cx + u * 0.40f, cy + u * 0.18f, inkStroke)
                canvas.drawArc(cx + u * 0.22f, cy + u * 0.12f, cx + u * 0.42f, cy + u * 0.24f, 0f, 180f, true, inkStroke)
            }
            9 -> {
                path.reset()
                path.moveTo(cx - u * 0.34f, a.bottom)
                path.quadTo(cx - u * 0.30f, cy - u * 0.38f, cx - u * 0.04f, cy - u * 0.38f)
                path.quadTo(cx + u * 0.14f, cy - u * 0.30f, cx + u * 0.08f, a.bottom)
                path.close()
                canvas.drawPath(path, inkFill)
                val lx = cx + u * 0.24f
                val ly = cy - u * 0.04f
                drawStarRays(canvas, lx, ly, u * 0.22f, 12, inkStroke)
                canvas.drawRect(lx - u * 0.08f, ly - u * 0.10f, lx + u * 0.08f, ly + u * 0.10f, paperPaint)
                canvas.drawRect(lx - u * 0.08f, ly - u * 0.10f, lx + u * 0.08f, ly + u * 0.10f, inkStroke)
                canvas.drawCircle(lx, ly, u * 0.035f, crimsonFill)
                canvas.drawLine(cx + u * 0.24f, ly + u * 0.10f, cx + u * 0.24f, a.bottom, inkStroke)
            }
            10 -> {
                val rad = u * 0.36f
                canvas.drawCircle(cx, cy, rad, inkStroke)
                canvas.drawCircle(cx, cy, rad * 0.84f, inkStroke)
                drawSpiral(canvas, cx, cy, rad * 0.80f, 5f, inkStroke)
                for (i in 0 until 8) {
                    val ang = i * PI / 4.0
                    canvas.drawLine(
                        cx + (rad * 0.22f * cos(ang)).toFloat(),
                        cy + (rad * 0.22f * sin(ang)).toFloat(),
                        cx + (rad * cos(ang)).toFloat(),
                        cy + (rad * sin(ang)).toFloat(),
                        inkStroke
                    )
                }
                canvas.drawCircle(cx, cy, u * 0.075f, paperPaint)
                canvas.drawCircle(cx, cy, u * 0.075f, inkStroke)
                canvas.drawCircle(cx, cy, u * 0.035f, crimsonFill)
            }
            11 -> {
                drawLemniscate(canvas, cx, cy - u * 0.32f, u * 0.26f, u * 0.08f)
                val br = u * 0.26f
                canvas.drawCircle(cx, cy + u * 0.08f, br, inkStroke)
                path.reset()
                path.moveTo(cx - br * 0.65f, cy + u * 0.04f)
                path.lineTo(cx - br * 0.35f, cy + u * 0.14f)
                path.lineTo(cx, cy + u * 0.04f)
                path.lineTo(cx + br * 0.35f, cy + u * 0.14f)
                path.lineTo(cx + br * 0.65f, cy + u * 0.04f)
                canvas.drawPath(path, inkStroke)
                drawEerieEye(canvas, cx - u * 0.10f, cy - u * 0.04f, u * 0.08f, true)
                drawEerieEye(canvas, cx + u * 0.10f, cy - u * 0.04f, u * 0.08f, true)
                canvas.drawCircle(cx, cy + u * 0.20f, u * 0.045f, crimsonFill)
            }
            12 -> {
                canvas.drawLine(a.left + u * 0.08f, cy - u * 0.36f, a.right - u * 0.08f, cy - u * 0.36f, inkStroke)
                canvas.drawLine(cx, cy - u * 0.36f, cx, cy - u * 0.02f, crimsonStroke)
                path.reset()
                path.moveTo(cx, cy - u * 0.02f)
                path.lineTo(cx - u * 0.18f, cy + u * 0.16f)
                path.lineTo(cx + u * 0.18f, cy + u * 0.16f)
                path.close()
                canvas.drawPath(path, inkFill)
                val hy = cy + u * 0.27f
                drawSpiral(canvas, cx, hy, u * 0.19f, 3.2f, inkStroke)
                canvas.drawCircle(cx, hy, u * 0.08f, paperPaint)
                canvas.drawCircle(cx, hy, u * 0.08f, inkStroke)
            }
            13 -> {
                path.reset()
                path.moveTo(a.left + u * 0.06f, cy - u * 0.36f)
                path.quadTo(cx + u * 0.35f, cy - u * 0.28f, cx + u * 0.28f, cy + u * 0.42f)
                canvas.drawPath(path, inkStroke)
                path.reset()
                path.moveTo(cx + u * 0.12f, cy - u * 0.22f)
                path.quadTo(cx - u * 0.28f, cy - u * 0.38f, a.left + u * 0.06f, cy - u * 0.04f)
                path.quadTo(cx - u * 0.10f, cy - u * 0.20f, cx + u * 0.12f, cy - u * 0.22f)
                path.close()
                canvas.drawPath(path, inkFill)
                val sy = cy + u * 0.08f
                canvas.drawCircle(cx - u * 0.04f, sy, u * 0.18f, paperPaint)
                canvas.drawCircle(cx - u * 0.04f, sy, u * 0.18f, inkStroke)
                canvas.drawCircle(cx - u * 0.10f, sy - u * 0.02f, u * 0.045f, inkFill)
                canvas.drawCircle(cx + u * 0.02f, sy - u * 0.02f, u * 0.045f, inkFill)
                canvas.drawCircle(cx - u * 0.10f, sy - u * 0.02f, u * 0.015f, crimsonFill)
                for (t in -2..1) {
                    val tx = cx - u * 0.04f + t * u * 0.045f
                    canvas.drawLine(tx, sy + u * 0.10f, tx, sy + u * 0.22f, inkStroke)
                }
            }
            14 -> {
                for (side in listOf(-1f, 1f)) {
                    for (k in 0..3) {
                        canvas.drawLine(
                            cx + side * u * 0.06f,
                            cy - u * 0.10f,
                            cx + side * u * (0.38f - k * 0.04f),
                            cy - u * (0.32f - k * 0.09f),
                            inkStroke
                        )
                    }
                }
                canvas.drawCircle(cx - u * 0.24f, cy - u * 0.16f, u * 0.09f, inkStroke)
                canvas.drawCircle(cx + u * 0.24f, cy + u * 0.24f, u * 0.09f, inkStroke)
                path.reset()
                path.moveTo(cx - u * 0.18f, cy - u * 0.10f)
                path.cubicTo(cx + u * 0.24f, cy - u * 0.06f, cx - u * 0.24f, cy + u * 0.16f, cx + u * 0.18f, cy + u * 0.20f)
                canvas.drawPath(path, crimsonStroke)
                path.offset(u * 0.04f, -u * 0.03f)
                canvas.drawPath(path, inkStroke)
            }
            15 -> {
                path.reset()
                path.moveTo(cx - u * 0.12f, cy - u * 0.18f)
                path.quadTo(cx - u * 0.34f, cy - u * 0.34f, cx - u * 0.22f, cy - u * 0.44f)
                path.moveTo(cx + u * 0.12f, cy - u * 0.18f)
                path.quadTo(cx + u * 0.34f, cy - u * 0.34f, cx + u * 0.22f, cy - u * 0.44f)
                canvas.drawPath(path, inkStroke)
                canvas.drawCircle(cx, cy - u * 0.06f, u * 0.20f, inkFill)
                drawEerieEye(canvas, cx - u * 0.08f, cy - u * 0.06f, u * 0.07f, true)
                drawEerieEye(canvas, cx + u * 0.08f, cy - u * 0.06f, u * 0.07f, true)
                drawEerieEye(canvas, cx, cy - u * 0.16f, u * 0.06f, true)
                for (i in 0..4) {
                    canvas.drawCircle(cx - u * 0.22f, cy + u * (0.14f + i * 0.065f), u * 0.032f, inkStroke)
                    canvas.drawCircle(cx + u * 0.22f, cy + u * (0.14f + i * 0.065f), u * 0.032f, inkStroke)
                }
            }
            16 -> {
                val tw = u * 0.22f
                canvas.drawRect(cx - tw, cy - u * 0.18f, cx + tw, a.bottom, inkFill)
                path.reset()
                path.moveTo(cx, cy - u * 0.18f)
                path.lineTo(cx - u * 0.07f, cy)
                path.lineTo(cx + u * 0.06f, cy + u * 0.14f)
                path.lineTo(cx - u * 0.04f, cy + u * 0.32f)
                ivoryStroke.strokeWidth = (u * 0.018f).coerceAtLeast(1.3f)
                canvas.drawPath(path, ivoryStroke)
                path.reset()
                path.moveTo(a.right - u * 0.06f, a.top + u * 0.04f)
                path.lineTo(cx + u * 0.08f, cy - u * 0.24f)
                path.lineTo(cx + u * 0.18f, cy - u * 0.22f)
                path.lineTo(cx, cy - u * 0.10f)
                canvas.drawPath(path, crimsonStroke)
                drawSpiral(canvas, cx - u * 0.24f, cy - u * 0.28f, u * 0.14f, 2.8f, inkStroke)
            }
            17 -> {
                drawStarRays(canvas, cx, cy - u * 0.16f, u * 0.26f, 8, inkStroke)
                canvas.drawCircle(cx, cy - u * 0.16f, u * 0.055f, crimsonFill)
                val pts = listOf(-0.28f to -0.34f, 0.28f to -0.34f, -0.34f to -0.10f, 0.34f to -0.10f, -0.22f to 0.06f, 0.22f to 0.06f)
                for ((px, py) in pts) {
                    drawStarRays(canvas, cx + u * px, cy + u * py, u * 0.065f, 6, inkStroke)
                }
                for (r in 1..4) {
                    canvas.drawArc(
                        cx - u * (0.10f * r), cy + u * (0.20f + 0.02f * r),
                        cx + u * (0.10f * r), cy + u * (0.36f + 0.04f * r),
                        180f, 180f, false, inkStroke
                    )
                }
            }
            18 -> {
                val mcX = cx
                val mcY = cy - u * 0.18f
                val mr = u * 0.24f
                canvas.drawCircle(mcX, mcY, mr, inkStroke)
                canvas.drawCircle(mcX + mr * 0.36f, mcY - mr * 0.12f, mr * 0.78f, paperPaint)
                canvas.drawArc(mcX - mr, mcY - mr, mcX + mr, mcY + mr, 60f, 230f, false, inkStroke)
                drawEerieEye(canvas, mcX - mr * 0.25f, mcY - mr * 0.05f, u * 0.09f, true)
                for (t in 0..2) {
                    val ty = cy + u * (0.04f + t * 0.08f)
                    canvas.drawCircle(mcX - mr * 0.25f, ty, u * 0.018f, crimsonFill)
                }
                canvas.drawRect(a.left + u * 0.08f, cy + u * 0.14f, a.left + u * 0.24f, a.bottom, inkFill)
                canvas.drawRect(a.right - u * 0.24f, cy + u * 0.14f, a.right - u * 0.08f, a.bottom, inkFill)
            }
            19 -> {
                drawStarRays(canvas, cx, cy, u * 0.42f, 16, inkStroke)
                canvas.drawCircle(cx, cy, u * 0.22f, paperPaint)
                canvas.drawCircle(cx, cy, u * 0.22f, inkStroke)
                drawItoFace(canvas, cx, cy, u * 0.18f, eyesOpen = true)
            }
            20 -> {
                path.reset()
                path.moveTo(cx - u * 0.04f, a.top)
                path.lineTo(cx + u * 0.04f, a.top)
                path.lineTo(cx + u * 0.14f, cy - u * 0.12f)
                path.lineTo(cx - u * 0.14f, cy - u * 0.12f)
                path.close()
                canvas.drawPath(path, inkFill)
                for (r in 1..4) {
                    canvas.drawArc(
                        cx - u * (0.09f * r), cy - u * 0.14f,
                        cx + u * (0.09f * r), cy - u * 0.14f + u * (0.12f * r),
                        20f, 140f, false, if (r == 2) crimsonStroke else inkStroke
                    )
                }
                canvas.drawCircle(cx, cy + u * 0.18f, u * 0.065f, inkFill)
                canvas.drawLine(cx, cy + u * 0.24f, cx, cy + u * 0.44f, inkStroke)
                canvas.drawLine(cx - u * 0.18f, cy + u * 0.14f, cx, cy + u * 0.28f, inkStroke)
                canvas.drawLine(cx + u * 0.18f, cy + u * 0.14f, cx, cy + u * 0.28f, inkStroke)
            }
            else -> {
                val rx = u * 0.30f
                val ry = u * 0.40f
                canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, inkStroke)
                canvas.drawOval(cx - rx * 0.86f, cy - ry * 0.86f, cx + rx * 0.86f, cy + ry * 0.86f, inkStroke)
                for (i in 0 until 24) {
                    val ang = i * 2.0 * PI / 24.0
                    canvas.drawLine(
                        cx + (rx * 0.86f * cos(ang)).toFloat(),
                        cy + (ry * 0.86f * sin(ang)).toFloat(),
                        cx + (rx * 1.05f * cos(ang)).toFloat(),
                        cy + (ry * 1.05f * sin(ang)).toFloat(),
                        inkStroke
                    )
                }
                drawSpiral(canvas, cx, cy, u * 0.16f, 3f, crimsonStroke)
                canvas.drawCircle(cx, cy - u * 0.12f, u * 0.06f, inkFill)
                canvas.drawLine(cx, cy - u * 0.06f, cx, cy + u * 0.18f, inkStroke)
                val co = u * 0.36f
                canvas.drawCircle(cx - co, cy - co, u * 0.04f, inkFill)
                canvas.drawCircle(cx + co, cy - co, u * 0.04f, inkFill)
                canvas.drawCircle(cx - co, cy + co, u * 0.04f, inkFill)
                canvas.drawCircle(cx + co, cy + co, u * 0.04f, inkFill)
            }
        }
    }

    private fun drawMinorArcanaArt(canvas: Canvas, a: RectF, suit: ArcanaSuit, rank: Int) {
        val cx = a.centerX()
        val cy = a.centerY()
        val u = min(a.width(), a.height())
        inkStroke.strokeWidth = (u * 0.018f).coerceAtLeast(1.2f)
        crimsonStroke.strokeWidth = (u * 0.015f).coerceAtLeast(1.1f)

        if (rank >= 11) {
            drawSpiral(canvas, cx, cy, u * 0.36f, 3.0f, hatchPaint)
        }

        when (suit) {
            ArcanaSuit.BATONS -> {
                canvas.drawLine(cx - u * 0.24f, cy - u * 0.34f, cx + u * 0.24f, cy + u * 0.34f, inkStroke)
                canvas.drawLine(cx + u * 0.24f, cy - u * 0.34f, cx - u * 0.24f, cy + u * 0.34f, inkStroke)
                canvas.drawLine(cx, cy - u * 0.38f, cx, cy + u * 0.38f, crimsonStroke)
            }
            ArcanaSuit.COUPES -> {
                canvas.drawArc(cx - u * 0.24f, cy - u * 0.28f, cx + u * 0.24f, cy + u * 0.10f, 0f, 180f, true, inkStroke)
                canvas.drawLine(cx, cy + u * 0.10f, cx, cy + u * 0.34f, inkStroke)
                canvas.drawLine(cx - u * 0.16f, cy + u * 0.34f, cx + u * 0.16f, cy + u * 0.34f, inkStroke)
                canvas.drawCircle(cx, cy - u * 0.10f, u * 0.05f, crimsonFill)
            }
            ArcanaSuit.EPEES -> {
                canvas.drawLine(cx, cy - u * 0.40f, cx, cy + u * 0.38f, inkStroke)
                canvas.drawLine(cx - u * 0.20f, cy + u * 0.20f, cx + u * 0.20f, cy + u * 0.20f, inkStroke)
                drawEerieEye(canvas, cx, cy - u * 0.08f, u * 0.16f, true)
            }
            else -> {
                canvas.drawCircle(cx, cy, u * 0.30f, inkStroke)
                canvas.drawCircle(cx, cy, u * 0.24f, inkStroke)
                drawStarRays(canvas, cx, cy, u * 0.22f, 5, crimsonStroke)
            }
        }

        if (rank in 2..10) {
            val pipR = u * 0.024f
            val cols = min(rank, 5)
            val startX = cx - (cols - 1) * pipR * 3f * 0.5f
            for (i in 0 until rank) {
                val col = i % 5
                val row = i / 5
                canvas.drawCircle(startX + col * pipR * 3f, a.bottom - u * 0.12f + row * pipR * 3f, pipR, inkFill)
            }
        }
    }

    private fun drawSpiral(canvas: Canvas, cx: Float, cy: Float, maxR: Float, turns: Float, paint: Paint) {
        path.reset()
        val steps = 110
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val ang = t * turns * 2.0 * PI
            val r = t * maxR
            val x = cx + (r * cos(ang)).toFloat()
            val y = cy + (r * sin(ang)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawLemniscate(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float) {
        path.reset()
        val steps = 80
        for (i in 0..steps) {
            val t = i.toFloat() / steps * 2.0 * PI
            val x = cx + (rx * sin(t)).toFloat()
            val y = cy + (ry * sin(t) * cos(t) * 2.0).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, inkStroke)
    }

    private fun drawStarRays(canvas: Canvas, cx: Float, cy: Float, radius: Float, count: Int, paint: Paint) {
        for (i in 0 until count) {
            val ang = i * 2.0 * PI / count
            val r = if (i % 2 == 0) radius else radius * 0.65f
            canvas.drawLine(cx, cy, cx + (r * cos(ang)).toFloat(), cy + (r * sin(ang)).toFloat(), paint)
        }
    }

    private fun drawEerieEye(canvas: Canvas, cx: Float, cy: Float, halfW: Float, crimsonPupil: Boolean) {
        val halfH = halfW * 0.56f
        path.reset()
        path.moveTo(cx - halfW, cy)
        path.quadTo(cx, cy - halfH, cx + halfW, cy)
        path.quadTo(cx, cy + halfH, cx - halfW, cy)
        path.close()
        canvas.drawPath(path, paperPaint)
        canvas.drawPath(path, inkStroke)
        canvas.drawCircle(cx, cy, halfH * 0.45f, inkFill)
        if (crimsonPupil) {
            canvas.drawCircle(cx, cy, halfH * 0.16f, crimsonFill)
        }
    }

    private fun drawItoFace(canvas: Canvas, cx: Float, cy: Float, rad: Float, eyesOpen: Boolean) {
        path.reset()
        path.moveTo(cx - rad * 0.72f, cy - rad * 0.35f)
        path.quadTo(cx - rad * 0.72f, cy + rad * 0.45f, cx, cy + rad * 0.92f)
        path.quadTo(cx + rad * 0.72f, cy + rad * 0.45f, cx + rad * 0.72f, cy - rad * 0.35f)
        path.quadTo(cx, cy - rad * 1.05f, cx - rad * 0.72f, cy - rad * 0.35f)
        path.close()
        canvas.drawPath(path, paperPaint)
        canvas.drawPath(path, inkStroke)

        val eyeY = cy - rad * 0.06f
        val eyeOff = rad * 0.28f
        if (eyesOpen) {
            drawEerieEye(canvas, cx - eyeOff, eyeY, rad * 0.20f, false)
            drawEerieEye(canvas, cx + eyeOff, eyeY, rad * 0.20f, false)
        } else {
            canvas.drawArc(cx - eyeOff - rad * 0.18f, eyeY - rad * 0.06f, cx - eyeOff + rad * 0.18f, eyeY + rad * 0.10f, 0f, 180f, false, inkStroke)
            canvas.drawArc(cx + eyeOff - rad * 0.18f, eyeY - rad * 0.06f, cx + eyeOff + rad * 0.18f, eyeY + rad * 0.10f, 0f, 180f, false, inkStroke)
        }
        canvas.drawLine(cx - eyeOff - rad * 0.12f, eyeY + rad * 0.16f, cx - eyeOff + rad * 0.12f, eyeY + rad * 0.16f, hatchPaint)
        canvas.drawLine(cx + eyeOff - rad * 0.12f, eyeY + rad * 0.16f, cx + eyeOff + rad * 0.12f, eyeY + rad * 0.16f, hatchPaint)
        canvas.drawLine(cx, eyeY + rad * 0.10f, cx - rad * 0.04f, cy + rad * 0.28f, inkStroke)
        canvas.drawLine(cx - rad * 0.18f, cy + rad * 0.50f, cx + rad * 0.18f, cy + rad * 0.50f, inkStroke)
    }
}
