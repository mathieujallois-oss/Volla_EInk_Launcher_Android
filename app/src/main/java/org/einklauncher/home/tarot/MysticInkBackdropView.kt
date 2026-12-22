package org.einklauncher.home.tarot

import org.einklauncher.home.R

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class MysticInkBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val spiralPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x12ECE6D8
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
    }

    private val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x0AECE6D8
        style = Paint.Style.STROKE
        strokeWidth = 1.0f
    }

    private val spiralPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val step = 18f
        var d = 0f
        while (d < w * 0.45f) {
            canvas.drawLine(0f, d, d, 0f, hatchPaint)
            canvas.drawLine(w - d, h, w, h - d, hatchPaint)
            d += step
        }

        val cx = w * 0.5f
        val cy = h * 0.52f
        val maxR = min(w, h) * 0.46f
        spiralPath.reset()
        val turns = 5.5f
        val totalSteps = 220
        for (i in 0..totalSteps) {
            val t = i.toFloat() / totalSteps
            val angle = t * turns * Math.PI * 2.0
            val r = t * maxR
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) spiralPath.moveTo(x, y) else spiralPath.lineTo(x, y)
        }
        canvas.drawPath(spiralPath, spiralPaint)
    }
}
