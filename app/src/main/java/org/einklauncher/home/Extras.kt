package org.einklauncher.home

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

object RecentCards {
    fun show(ctx: Context, apps: List<AppItem>, open: (AppItem) -> Unit) {
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val dialog = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val row = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        for (app in apps) {
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(Color.rgb(36, 36, 40))
                    cornerRadius = 18 * d
                }
            }
            card.addView(ImageView(ctx).apply {
                try { setImageDrawable(ctx.packageManager.getApplicationIcon(app.packageName)) } catch (_: Exception) {}
            }, LinearLayout.LayoutParams(px(96), px(96)))
            card.addView(TextView(ctx).apply {
                text = app.label
                setTextColor(Color.WHITE)
                textSize = 18f
                gravity = Gravity.CENTER
                setPadding(px(8), px(16), px(8), 0)
            })
            var startY = 0f
            card.setOnTouchListener { v, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> startY = e.rawY
                    MotionEvent.ACTION_MOVE -> {
                        v.translationY = minOf(0f, e.rawY - startY)
                        if (v.translationY < -px(20)) v.parent.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_UP -> when {
                        v.translationY < -px(120) -> row.removeView(v)
                        v.translationY > -px(10) -> { dialog.dismiss(); open(app) }
                        else -> v.translationY = 0f
                    }
                    MotionEvent.ACTION_CANCEL -> v.translationY = 0f
                }
                true
            }
            row.addView(card, LinearLayout.LayoutParams(px(230), px(400)).apply { setMargins(px(10), 0, px(10), 0) })
        }
        dialog.setContentView(HorizontalScrollView(ctx).apply { isFillViewport = true; addView(row) })
        dialog.show()
    }
}

object RecentStrip {
    fun fill(row: LinearLayout, apps: List<AppItem>, bg: Int, fg: Int, open: (AppItem) -> Unit, close: (AppItem) -> Unit) {
        val ctx = row.context
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        row.removeAllViews()
        for (app in apps) {
            val icon = try { ctx.packageManager.getApplicationIcon(app.packageName) } catch (_: Exception) { null }
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(bg)
                    cornerRadius = 14 * d
                    setStroke(px(1), (fg and 0x00FFFFFF) or 0x33000000)
                }
                setOnClickListener { open(app) }
            }
            val header = LinearLayout(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(8), 0, 0, 0)
            }
            header.addView(ImageView(ctx).apply { setImageDrawable(icon) }, LinearLayout.LayoutParams(px(18), px(18)))
            header.addView(TextView(ctx).apply {
                text = app.label
                setTextColor(fg)
                textSize = 12f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(px(6), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            header.addView(TextView(ctx).apply {
                text = "×"
                setTextColor(fg)
                textSize = 18f
                gravity = Gravity.CENTER
                setOnClickListener { close(app) }
            }, LinearLayout.LayoutParams(px(32), px(32)))
            card.addView(header)
            card.addView(ImageView(ctx).apply { setImageDrawable(icon) },
                LinearLayout.LayoutParams(px(52), px(52)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    setMargins(0, px(6), 0, px(12))
                })
            row.addView(card, LinearLayout.LayoutParams(px(130), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = px(8) })
        }
    }
}

object Slideshow {
    private fun dir(ctx: Context) = File(ctx.filesDir, "slides").apply { mkdirs() }
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("slideshow", Context.MODE_PRIVATE)

    fun clear(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }

    fun import(ctx: Context, uris: List<Uri>): Int {
        clear(ctx)
        var count = 0
        for (uri in uris) try {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, size) }
            var sample = 1
            while (maxOf(size.outWidth, size.outHeight) / sample > 2600) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: continue
            File(dir(ctx), "$count.jpg").outputStream().use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it)
            }
            count++
        } catch (_: Exception) {}
        return count
    }

    fun next(ctx: Context, target: File, force: Boolean): Boolean {
        val files = dir(ctx).listFiles()?.sortedBy { it.name }.orEmpty()
        val now = System.currentTimeMillis()
        if (files.isEmpty() || (!force && now - prefs(ctx).getLong("at", 0) < 600_000)) return false
        val i = (prefs(ctx).getInt("i", -1) + 1) % files.size
        files[i].copyTo(target, overwrite = true)
        prefs(ctx).edit().putInt("i", i).putLong("at", now).apply()
        return true
    }
}
