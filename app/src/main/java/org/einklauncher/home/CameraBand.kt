package org.einklauncher.home

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Heure à gauche de la caméra frontale, date juste en dessous, sur toutes les pages. */
class CameraBand(color: Int, private val band: Int, private val height: Int, private val d: Float,
                 bold: Typeface, private val scale: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        typeface = bold
    }

    override fun draw(canvas: Canvas) {
        val now = Date()
        paint.textSize = 28f * d * scale.coerceIn(0.9f, 1.1f)
        canvas.drawText(SimpleDateFormat("HH:mm", Locale.FRANCE).format(now), 14f * d,
            band / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
        paint.textSize = 15f * d * scale.coerceIn(0.9f, 1.1f)
        val date = SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(now)
            .replaceFirstChar { it.uppercase(Locale.FRANCE) }
        canvas.drawText(date, 14f * d, height - 9f * d, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
