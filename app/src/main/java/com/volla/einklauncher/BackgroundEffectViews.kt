package com.volla.einklauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class MatrixRainView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val chars = "01アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲン"
    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A8FFB8")
        typeface = Typeface.MONOSPACE
        textSize = 28f
    }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00FF41")
        typeface = Typeface.MONOSPACE
        textSize = 28f
    }

    private var colCount = 0
    private var drops = IntArray(0)
    private var speeds = IntArray(0)
    private var colWidth = 34f
    private var running = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!running || visibility != VISIBLE) return
            invalidate()
            postDelayed(this, 85L)
        }
    }

    fun setActive(active: Boolean) {
        running = active
        removeCallbacks(tickRunnable)
        if (active && visibility == VISIBLE) {
            post(tickRunnable)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val density = resources.displayMetrics.density
        colWidth = 18f * density
        headPaint.textSize = 14f * density
        trailPaint.textSize = 14f * density
        colCount = (w / colWidth).toInt().coerceAtLeast(8)
        val maxRow = (h / colWidth).toInt().coerceAtLeast(10)
        drops = IntArray(colCount) { Random.nextInt(0, maxRow) }
        speeds = IntArray(colCount) { Random.nextInt(1, 3) }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        if (colCount <= 0) return
        val maxRow = (height / colWidth).toInt().coerceAtLeast(10)

        for (i in 0 until colCount) {
            val x = i * colWidth
            val headRow = drops[i]
            val trailLen = 8
            for (t in 0 until trailLen) {
                val r = headRow - t
                if (r < 0 || r > maxRow) continue
                val ch = chars[(i * 13 + r * 7) % chars.length].toString()
                val y = r * colWidth
                if (t == 0) {
                    headPaint.alpha = 90
                    canvas.drawText(ch, x, y, headPaint)
                } else {
                    trailPaint.alpha = ((trailLen - t) * 10).coerceIn(10, 75)
                    canvas.drawText(ch, x, y, trailPaint)
                }
            }
            if (running) {
                drops[i] += speeds[i]
                if (drops[i] - trailLen > maxRow && Random.nextFloat() > 0.72f) {
                    drops[i] = Random.nextInt(-6, 0)
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
        removeCallbacks(tickRunnable)
    }
}

class CyberpunkBgView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val bgPaint = Paint()
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3300F0FF")
        strokeWidth = 2f
    }
    private val magentaLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#44FF007F")
        strokeWidth = 3f
    }
    private val scanlinePaint = Paint().apply {
        color = Color.parseColor("#16000000")
        strokeWidth = 2f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        bgPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(
                Color.parseColor("#080412"),
                Color.parseColor("#130726"),
                Color.parseColor("#210935"),
                Color.parseColor("#090614")
            ),
            floatArrayOf(0f, 0.55f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)
        val horizonY = h * 0.70f
        canvas.drawLine(0f, horizonY, w, horizonY, magentaLinePaint)

        for (i in 1..8) {
            val t = (i / 8f) * (i / 8f)
            val y = horizonY + t * (h - horizonY)
            canvas.drawLine(0f, y, w, y, gridPaint)
        }

        val centerX = w / 2f
        for (i in -6..6) {
            val topX = centerX + i * (w * 0.06f)
            val botX = centerX + i * (w * 0.24f)
            canvas.drawLine(topX, horizonY, botX, h, gridPaint)
        }

        var sy = 0f
        while (sy < h) {
            canvas.drawLine(0f, sy, w, sy, scanlinePaint)
            sy += 8f
        }
    }
}

object StackBlurHelper {
    fun fastBlur(src: Bitmap, radius: Int): Bitmap {
        if (radius <= 0) return src
        val scale = if (radius >= 20) 4 else 2
        val smallW = (src.width / scale).coerceAtLeast(16)
        val smallH = (src.height / scale).coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(src, smallW, smallH, true)
        val r = (radius / scale).coerceIn(1, 25)

        val w = small.width
        val h = small.height
        val pix = IntArray(w * h)
        small.getPixels(pix, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = r + r + 1
        val rArr = IntArray(wh)
        val gArr = IntArray(wh)
        val bArr = IntArray(wh)
        var rsum: Int
        var gsum: Int
        var bsum: Int
        var x: Int
        var y: Int
        var i: Int
        var p: Int
        var yp: Int
        var yi = 0
        var yw = 0
        val vmin = IntArray(max(w, h))
        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (idx in 0 until 256 * divsum) {
            dv[idx] = idx / divsum
        }

        val stack = Array(div) { IntArray(3) }
        var stackpointer: Int
        var stackstart: Int
        var sir: IntArray
        var rbs: Int
        val r1 = r + 1
        var routsum: Int
        var goutsum: Int
        var boutsum: Int
        var rinsum: Int
        var ginsum: Int
        var binsum: Int

        y = 0
        while (y < h) {
            rinsum = 0; ginsum = 0; binsum = 0
            routsum = 0; goutsum = 0; boutsum = 0
            rsum = 0; gsum = 0; bsum = 0
            i = -r
            while (i <= r) {
                p = pix[yi + min(wm, max(i, 0))]
                sir = stack[i + r]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rbs = r1 - abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                } else {
                    routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                }
                i++
            }
            stackpointer = r
            x = 0
            while (x < w) {
                rArr[yi] = dv[rsum]
                gArr[yi] = dv[gsum]
                bArr[yi] = dv[bsum]
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum
                stackstart = stackpointer - r + div
                sir = stack[stackstart % div]
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2]
                if (y == 0) vmin[x] = min(x + r + 1, wm)
                p = pix[yw + vmin[x]]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                rsum += rinsum; gsum += ginsum; bsum += binsum
                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer % div]
                routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                rinsum -= sir[0]; ginsum -= sir[1]; binsum -= sir[2]
                yi++
                x++
            }
            yw += w
            y++
        }

        x = 0
        while (x < w) {
            rinsum = 0; ginsum = 0; binsum = 0
            routsum = 0; goutsum = 0; boutsum = 0
            rsum = 0; gsum = 0; bsum = 0
            yp = -r * w
            i = -r
            while (i <= r) {
                yi = max(0, yp) + x
                sir = stack[i + r]
                sir[0] = rArr[yi]; sir[1] = gArr[yi]; sir[2] = bArr[yi]
                rbs = r1 - abs(i)
                rsum += rArr[yi] * rbs
                gsum += gArr[yi] * rbs
                bsum += bArr[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                } else {
                    routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                }
                if (i < hm) yp += w
                i++
            }
            yi = x
            stackpointer = r
            y = 0
            while (y < h) {
                pix[yi] = (0xff shl 24) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum
                stackstart = stackpointer - r + div
                sir = stack[stackstart % div]
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2]
                if (x == 0) vmin[y] = min(y + r1, hm) * w
                p = x + vmin[y]
                sir[0] = rArr[p]; sir[1] = gArr[p]; sir[2] = bArr[p]
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                rsum += rinsum; gsum += ginsum; bsum += binsum
                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer]
                routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                rinsum -= sir[0]; ginsum -= sir[1]; binsum -= sir[2]
                yi += w
                y++
            }
            x++
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pix, 0, w, 0, 0, w, h)
        if (small != src) small.recycle()
        return out
    }
}


class ThemeArtBgView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var themePreset: Int = PrefsManager.THEME_LIGHT
        set(value) {
            field = value
            invalidate()
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = android.graphics.Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        when (themePreset) {
            PrefsManager.THEME_SIMPSONS -> drawSimpsonsBg(canvas, w, h)
            PrefsManager.THEME_OM -> drawOmBg(canvas, w, h)
            PrefsManager.THEME_JUNJI_ITO -> drawJunjiItoBg(canvas, w, h)
            PrefsManager.THEME_HELLO_KITTY -> drawHelloKittyBg(canvas, w, h)
            PrefsManager.THEME_STRAY_KIDS -> drawStrayKidsBg(canvas, w, h)
        }
    }

    private fun drawSimpsonsBg(canvas: Canvas, w: Float, h: Float) {
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                Color.parseColor("#BEE4FF"),
                Color.parseColor("#E3F4FF"),
                Color.parseColor("#FFF8D6")
            ),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null

        fillPaint.color = Color.parseColor("#AAFFFFFF")
        drawCloud(canvas, w * 0.22f, h * 0.19f, w * 0.14f)
        drawCloud(canvas, w * 0.80f, h * 0.30f, w * 0.16f)
        drawCloud(canvas, w * 0.30f, h * 0.62f, w * 0.12f)

        val dcx = w * 0.84f
        val dcy = h * 0.78f
        val dr = w * 0.18f
        strokePaint.color = Color.parseColor("#38F05D9B")
        strokePaint.strokeWidth = dr * 0.44f
        canvas.drawCircle(dcx, dcy, dr * 0.65f, strokePaint)
        fillPaint.color = Color.parseColor("#45FED90F")
        for (i in 0..7) {
            val ang = i * Math.PI / 4.0
            val sx = dcx + (dr * 0.65f * kotlin.math.cos(ang)).toFloat()
            val sy = dcy + (dr * 0.65f * kotlin.math.sin(ang)).toFloat()
            canvas.drawCircle(sx, sy, dr * 0.055f, fillPaint)
        }
    }

    private fun drawCloud(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx, cy, r * 0.55f, fillPaint)
        canvas.drawCircle(cx - r * 0.52f, cy + r * 0.12f, r * 0.42f, fillPaint)
        canvas.drawCircle(cx + r * 0.52f, cy + r * 0.12f, r * 0.44f, fillPaint)
        canvas.drawCircle(cx + r * 0.18f, cy - r * 0.22f, r * 0.38f, fillPaint)
    }

    private fun drawOmBg(canvas: Canvas, w: Float, h: Float) {
        fillPaint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#EEF8FE"),
                Color.parseColor("#DFF3FC")
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null

        fillPaint.color = Color.parseColor("#18009FE3")
        path.reset()
        path.moveTo(0f, h * 0.58f)
        path.lineTo(w, h * 0.36f)
        path.lineTo(w, h * 0.46f)
        path.lineTo(0f, h * 0.68f)
        path.close()
        canvas.drawPath(path, fillPaint)

        fillPaint.color = Color.parseColor("#100A2239")
        path.reset()
        path.moveTo(0f, h * 0.72f)
        path.lineTo(w, h * 0.50f)
        path.lineTo(w, h * 0.54f)
        path.lineTo(0f, h * 0.76f)
        path.close()
        canvas.drawPath(path, fillPaint)

        fillPaint.color = Color.parseColor("#2CD4AF37")
        drawFivePointStar(canvas, w * 0.50f, h * 0.54f, min(w, h) * 0.22f, fillPaint)
        strokePaint.color = Color.parseColor("#24009FE3")
        strokePaint.strokeWidth = 3f
        canvas.drawCircle(w * 0.50f, h * 0.54f, min(w, h) * 0.28f, strokePaint)
    }

    private fun drawFivePointStar(canvas: Canvas, cx: Float, cy: Float, outerR: Float, paint: Paint) {
        val innerR = outerR * 0.40f
        path.reset()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val ang = Math.toRadians((i * 36.0) - 90.0)
            val x = cx + (r * kotlin.math.cos(ang)).toFloat()
            val y = cy + (r * kotlin.math.sin(ang)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawJunjiItoBg(canvas: Canvas, w: Float, h: Float) {
        canvas.drawColor(Color.parseColor("#060608"))

        strokePaint.color = Color.parseColor("#1CECE6D8")
        strokePaint.strokeWidth = 1.4f
        val step = 18f
        var d = 0f
        while (d < w * 0.45f) {
            canvas.drawLine(0f, d, d, 0f, strokePaint)
            canvas.drawLine(w - d, h, w, h - d, strokePaint)
            d += step
        }

        val cx = w * 0.50f
        val cy = h * 0.54f
        val maxR = min(w, h) * 0.46f
        path.reset()
        val turns = 5.5f
        val totalSteps = 220
        for (i in 0..totalSteps) {
            val t = i.toFloat() / totalSteps
            val ang = t * turns * Math.PI * 2.0
            val r = t * maxR
            val x = cx + (r * kotlin.math.cos(ang)).toFloat()
            val y = cy + (r * kotlin.math.sin(ang)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        strokePaint.color = Color.parseColor("#24ECE6D8")
        strokePaint.strokeWidth = 2.0f
        canvas.drawPath(path, strokePaint)

        fillPaint.color = Color.parseColor("#2EB8252E")
        canvas.drawCircle(cx, cy, min(w, h) * 0.032f, fillPaint)
    }

    private fun drawHelloKittyBg(canvas: Canvas, w: Float, h: Float) {
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                Color.parseColor("#FFF7FA"),
                Color.parseColor("#FFEBF2"),
                Color.parseColor("#FFE0EB")
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null

        fillPaint.color = Color.parseColor("#24FF5C93")
        val dotGap = w / 6f
        var row = 0
        var y = dotGap * 0.5f
        while (y < h) {
            val offset = if (row % 2 == 0) 0f else dotGap * 0.5f
            var x = offset
            while (x < w + dotGap) {
                canvas.drawCircle(x, y, 5.5f, fillPaint)
                x += dotGap
            }
            y += dotGap * 0.9f
            row++
        }

        drawKawaiiBow(canvas, w * 0.80f, h * 0.24f, w * 0.11f, -18f)
        drawKawaiiBow(canvas, w * 0.20f, h * 0.74f, w * 0.13f, 14f)
        drawKawaiiBow(canvas, w * 0.76f, h * 0.80f, w * 0.09f, -10f)
    }

    private fun drawKawaiiBow(canvas: Canvas, cx: Float, cy: Float, size: Float, angleDeg: Float) {
        canvas.save()
        canvas.rotate(angleDeg, cx, cy)
        fillPaint.color = Color.parseColor("#2CE61C4D")
        canvas.drawOval(cx - size * 1.15f, cy - size * 0.58f, cx - size * 0.10f, cy + size * 0.58f, fillPaint)
        canvas.drawOval(cx + size * 0.10f, cy - size * 0.58f, cx + size * 1.15f, cy + size * 0.58f, fillPaint)
        fillPaint.color = Color.parseColor("#3CE61C4D")
        canvas.drawCircle(cx, cy, size * 0.34f, fillPaint)
        canvas.restore()
    }

    private fun drawStrayKidsBg(canvas: Canvas, w: Float, h: Float) {
        fillPaint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.parseColor("#08080A"),
                Color.parseColor("#13090C"),
                Color.parseColor("#09090C")
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null

        val cx = w * 0.50f
        val cy = h * 0.58f
        val r = min(w, h) * 0.36f

        strokePaint.color = Color.parseColor("#30E50914")
        strokePaint.strokeWidth = 3.2f
        canvas.drawCircle(cx, cy, r, strokePaint)
        strokePaint.color = Color.parseColor("#24FFFFFF")
        strokePaint.strokeWidth = 1.6f
        canvas.drawCircle(cx, cy, r * 0.84f, strokePaint)

        drawCompassNeedle(canvas, cx, cy, r * 0.96f, r * 0.16f, 0f, Color.parseColor("#34E50914"))
        drawCompassNeedle(canvas, cx, cy, r * 0.96f, r * 0.16f, 90f, Color.parseColor("#34E50914"))
        drawCompassNeedle(canvas, cx, cy, r * 0.62f, r * 0.10f, 45f, Color.parseColor("#26FFFFFF"))
        drawCompassNeedle(canvas, cx, cy, r * 0.62f, r * 0.10f, 135f, Color.parseColor("#26FFFFFF"))

        fillPaint.color = Color.parseColor("#44E50914")
        canvas.drawCircle(cx, cy, r * 0.11f, fillPaint)
    }

    private fun drawCompassNeedle(canvas: Canvas, cx: Float, cy: Float, halfLen: Float, halfW: Float, deg: Float, col: Int) {
        canvas.save()
        canvas.rotate(deg, cx, cy)
        fillPaint.color = col
        path.reset()
        path.moveTo(cx, cy - halfLen)
        path.lineTo(cx + halfW, cy)
        path.lineTo(cx, cy + halfLen)
        path.lineTo(cx - halfW, cy)
        path.close()
        canvas.drawPath(path, fillPaint)
        canvas.restore()
    }
}
