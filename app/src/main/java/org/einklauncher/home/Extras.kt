package org.einklauncher.home

import android.app.Dialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

object RecentCards {
    fun show(ctx: Context, apps: List<AppItem>, open: (AppItem) -> Unit) {
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val palette = EInkController.buildPalette(ctx)
        val dialog = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val row = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        for (app in apps) {
            val shot = ActiveFrameStore.getBitmap(ctx, app.packageName)
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                clipToOutline = true
                background = GradientDrawable().apply {
                    setColor(Color.rgb(26, 26, 30))
                    cornerRadius = 16 * d
                }
            }
            if (shot != null && !shot.isRecycled) {
                card.addView(ImageView(ctx).apply {
                    setImageBitmap(shot)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
                val bar = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundColor(Color.rgb(245, 246, 248))
                    setPadding(px(10), 0, px(10), 0)
                }
                bar.addView(ImageView(ctx).apply {
                    try { setImageDrawable(ctx.packageManager.getApplicationIcon(app.packageName)) } catch (_: Exception) {}
                }, LinearLayout.LayoutParams(px(24), px(24)).apply { marginEnd = px(8) })
                bar.addView(TextView(ctx).apply {
                    text = app.label
                    setTextColor(Color.rgb(20, 22, 26))
                    typeface = palette.typeface
                    letterSpacing = palette.letterSpacingExtra
                    textSize = TypeScale.BODY * palette.fontScale
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                card.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(44)))
            } else {
                card.gravity = Gravity.CENTER
                card.addView(ImageView(ctx).apply {
                    try { setImageDrawable(ctx.packageManager.getApplicationIcon(app.packageName)) } catch (_: Exception) {}
                }, LinearLayout.LayoutParams(px(96), px(96)))
                card.addView(TextView(ctx).apply {
                    text = app.label
                    setTextColor(Color.WHITE)
                    typeface = palette.typefaceBold
                    letterSpacing = palette.letterSpacingExtra
                    textSize = TypeScale.MENU_ITEM * palette.fontScale
                    gravity = Gravity.CENTER
                    setPadding(px(8), px(16), px(8), 0)
                })
            }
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
    val STYLES = listOf("Icônes et texte", "Texte seul", "Icônes seules", "Active Frames (aperçu)")

    fun fill(column: LinearLayout, apps: List<AppItem>, style: Int, bg: Int, fg: Int,
             open: (AppItem) -> Unit, close: (AppItem) -> Unit) {
        val ctx = column.context
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        column.removeAllViews()
        val area = column.parent.parent as View
        if (area.height == 0) {
            area.post { if (area.height > 0) fill(column, apps, style, bg, fg, open, close) }
            return
        }
        val rowHeight = when (style) { 1 -> 46; 2 -> 72; 3 -> 136; else -> 84 }
        val rows = List((area.height / px(rowHeight + 8)).coerceIn(1, 3)) { LinearLayout(ctx) }
        rows.forEach { column.addView(it) }

        fun icon(app: AppItem, size: Int) = ImageView(ctx).apply {
            setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
            contentDescription = app.label
            layoutParams = LinearLayout.LayoutParams(px(size), px(size))
        }
        fun label(app: AppItem, size: Float, color: Int = fg) = TextView(ctx).apply {
            text = app.label
            setTextColor(color)
            textSize = size
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        apps.forEachIndexed { index, app ->
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                clipToOutline = true
                background = GradientDrawable().apply {
                    setColor(bg)
                    cornerRadius = 12 * d
                    setStroke(px(1), (fg and 0x00FFFFFF) or 0x33000000)
                }
                setOnClickListener { open(app) }
                setOnLongClickListener { close(app); true }
            }
            var width = 120
            var height = 84
            when (style) {
                1 -> {
                    height = 46
                    card.setPadding(px(10), 0, px(10), 0)
                    card.addView(label(app, 14f))
                }
                2 -> {
                    width = 72
                    height = 72
                    card.addView(icon(app, 46))
                }
                3 -> {
                    // Active Frame matching Ripe / BB10: screenshot preview on top, crisp title bar on bottom
                    width = 148
                    height = 136
                    card.gravity = Gravity.TOP
                    val shot = ActiveFrameStore.getBitmap(ctx, app.packageName)
                    val previewFrame = FrameLayout(ctx).apply {
                        setBackgroundColor((fg and 0x00FFFFFF) or 0x10000000)
                    }
                    if (shot != null && !shot.isRecycled) {
                        previewFrame.addView(ImageView(ctx).apply {
                            setImageBitmap(shot)
                            scaleType = ImageView.ScaleType.CENTER_CROP
                        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    } else {
                        val live = MediaNotificationListener.latestForPackage(app.packageName)
                        val body = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER
                            setPadding(px(8), px(6), px(8), px(6))
                        }
                        if (live != null) {
                            body.gravity = Gravity.TOP or Gravity.START
                            if (live.title.isNotBlank()) {
                                body.addView(TextView(ctx).apply {
                                    text = live.title
                                    setTextColor(fg)
                                    textSize = 11f
                                    setTypeface(null, android.graphics.Typeface.BOLD)
                                    maxLines = 1
                                    ellipsize = TextUtils.TruncateAt.END
                                })
                            }
                            if (live.text.isNotBlank()) {
                                body.addView(TextView(ctx).apply {
                                    text = live.text
                                    setTextColor((fg and 0x00FFFFFF) or 0xCC000000.toInt())
                                    textSize = 10f
                                    maxLines = 3
                                    ellipsize = TextUtils.TruncateAt.END
                                    setPadding(0, px(2), 0, 0)
                                })
                            }
                        } else {
                            body.addView(icon(app, 42))
                        }
                        previewFrame.addView(body, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    }
                    card.addView(previewFrame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

                    // Bottom bar (icon + name + × close)
                    val footer = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setBackgroundColor(bg)
                        setPadding(px(6), 0, px(2), 0)
                    }
                    footer.addView(icon(app, 18), LinearLayout.LayoutParams(px(18), px(18)).apply { marginEnd = px(5) })
                    footer.addView(label(app, 11.5f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    footer.addView(TextView(ctx).apply {
                        text = "✕"
                        setTextColor(fg)
                        textSize = 13f
                        gravity = Gravity.CENTER
                        setOnClickListener { close(app) }
                    }, LinearLayout.LayoutParams(px(26), px(32)))
                    card.addView(footer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(32)))
                }
                else -> {
                    val header = LinearLayout(ctx).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(px(8), 0, 0, 0)
                    }
                    header.addView(label(app, 12f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    header.addView(TextView(ctx).apply {
                        text = "×"
                        setTextColor(fg)
                        textSize = 17f
                        gravity = Gravity.CENTER
                        setOnClickListener { close(app) }
                    }, LinearLayout.LayoutParams(px(30), px(30)))
                    card.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(30)))
                    card.addView(icon(app, 44))
                    card.setPadding(0, 0, 0, px(6))
                }
            }
            rows[index % rows.size].addView(card, LinearLayout.LayoutParams(px(width), px(height)).apply {
                setMargins(0, 0, px(8), px(8))
            })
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
