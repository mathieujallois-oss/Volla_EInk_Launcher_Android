package org.einklauncher.home

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable

/** Titre de page dessiné dans la bande du haut, à gauche de la caméra frontale. */
class CameraBand(
    title: String,
    color: Int,
    private val height: Int,
    private val room: Float,
    density: Float,
    typeface: Typeface? = null,
    fontScale: Float = 1f
) : Drawable() {
    private val label = title
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        if (typeface != null) {
            this.typeface = typeface
        } else {
            isFakeBoldText = true
        }
        textSize = TypeScale.PAGE_TITLE * fontScale.coerceIn(0.8f, 1.35f) * density
        // le titre rétrécit plutôt que de passer sous la caméra
        val width = measureText(label)
        if (room > 0f && width > room) textSize *= room / width
    }
    private val left = 12f * density

    override fun draw(canvas: Canvas) {
        canvas.drawText(label, left, height / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
