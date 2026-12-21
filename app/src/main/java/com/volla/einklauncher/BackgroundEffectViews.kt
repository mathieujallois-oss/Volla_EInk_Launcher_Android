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
