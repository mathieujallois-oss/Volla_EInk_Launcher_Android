package org.einklauncher.home

import android.app.Dialog
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Rangement des applications par usage (pro et perso réunis). */
object SmartCategories {
    val ORDER = listOf("💬 Communication", "🎵 Médias", "📷 Photos", "💼 Travail",
        "🛒 Achats et argent", "🧭 Sorties et trajets", "🎮 Jeux", "🔧 Outils", "📦 Autres")
    private val KEYWORDS = listOf(
        0 to "whatsapp|telegram|signal|messag|messenger|instagram|facebook|linkedin|reddit|snap|tiktok|discord|threads|mail|outlook|gm$|dialer|contacts|teams|slack",
        1 to "music|spotify|deezer|youtube|netflix|video|podcast|antennapod|radio|player|prime|twitch",
        2 to "camera|photo|gallery|galerie",
        4 to "amazon|aliexpress|leboncoin|vinted|shop|bank|banque|paypal|wallet|lydia|sumeria|pay",
        5 to "maps|waze|sncf|uber|transport|train|booking|airbnb|weather|meteo|arval|drive\\.belt",
        3 to "office|docs|sheets|drive|notes|calendar|agenda|zoom|authenticator|work|annuaire",
        7 to "settings|calculator|clock|file|explorer|termux|browser|chrome|firefox|vpn|keyboard|fdroid|tool")

    fun of(ctx: Context, app: AppItem): String {
        PrefsManager.getAppCategoryOverride(ctx, app.uniqueKey())?.let { override ->
            if (override in ORDER) return override
        }
        val pkg = app.packageName.lowercase()
        val declared = try {
            ctx.packageManager.getApplicationInfo(app.packageName, 0).category
        } catch (_: Exception) { ApplicationInfo.CATEGORY_UNDEFINED }
        if (declared == ApplicationInfo.CATEGORY_GAME) return ORDER[6]
        KEYWORDS.firstOrNull { Regex(it.second).containsMatchIn(pkg) }?.let { return ORDER[it.first] }
        return when (declared) {
            ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> ORDER[1]
            ApplicationInfo.CATEGORY_IMAGE -> ORDER[2]
            ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_NEWS -> ORDER[0]
            ApplicationInfo.CATEGORY_MAPS -> ORDER[5]
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> ORDER[3]
            else -> ORDER[8]
        }
    }

    fun rows(ctx: Context, apps: List<AppItem>): List<AppListRow> {
        val groups = apps.groupBy { of(ctx, it) }
        val rows = mutableListOf<AppListRow>()
        for (name in ORDER) {
            val list = groups[name] ?: continue
            rows.add(AppListRow.LetterHeader(name))
            list.forEach { rows.add(AppListRow.AppEntry(it)) }
        }
        return rows
    }
}

/** Vue « applications récentes » ouverte par un glissement depuis le bas : cartes ou bulles. */
object Overview {
    private var shown: Dialog? = null

    fun show(ctx: Context, apps: List<AppItem>, palette: Palette, open: (AppItem) -> Unit) {
        if (shown?.isShowing == true) return
        val prefs = ctx.getSharedPreferences("overview", Context.MODE_PRIVATE)
        val bubbles = prefs.getBoolean("bubbles", false)
        val d = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val dialog = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bg)
            setPadding(px(12), px(36), px(12), px(12))
        }
        val body = FrameLayout(ctx)
        root.addView(body, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val choose: (AppItem) -> Unit = { dialog.dismiss(); open(it) }

        if (apps.isEmpty()) {
            body.addView(TextView(ctx).apply {
                text = "Aucune application récente"
                setTextColor(palette.textPrimary)
                gravity = Gravity.CENTER
                typeface = palette.typeface
                letterSpacing = palette.letterSpacingExtra
                textSize = TypeScale.BODY * palette.fontScale
            })
        } else if (bubbles) {
            val view = BubblesView(ctx, null)
            body.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT))
            view.render(apps, palette, PrefsManager.isShowAppIcons(ctx), PrefsManager.getBubbleColorMode(ctx),
                PrefsManager.getBubbleCustomColor(ctx), choose, {})
            val sensors = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    view.setTiltOffset((-e.values[0] / 5f).coerceIn(-1f, 1f), (e.values[1] / 5f).coerceIn(-1f, 1f))
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
            }
            dialog.setOnDismissListener { sensors.unregisterListener(listener) }
        } else {
            val grid = GridLayout(ctx).apply { columnCount = 2 }
            val cardWidth = (ctx.resources.displayMetrics.widthPixels - px(48)) / 2
            for (app in apps) {
                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        setColor(palette.surface)
                        cornerRadius = 18 * d
                        setStroke(px(1), (palette.accent and 0x00FFFFFF) or 0x66000000)
                    }
                    setOnClickListener { choose(app) }
                }
                card.addView(ImageView(ctx).apply {
                    if (palette.isEInkMax) colorFilter = android.graphics.ColorMatrixColorFilter(
                        android.graphics.ColorMatrix().apply { setSaturation(0f) })
                    setImageDrawable(app.icon?.constantState?.newDrawable()?.mutate() ?: app.icon)
                }, LinearLayout.LayoutParams(px(64), px(64)))
                card.addView(TextView(ctx).apply {
                    text = app.label
                    maxLines = 1
                    gravity = Gravity.CENTER
                    textSize = TypeScale.TITLE * palette.fontScale
                    typeface = palette.typeface
                    letterSpacing = palette.letterSpacingExtra
                    setTextColor(palette.textPrimary)
                    setPadding(px(6), px(10), px(6), 0)
                })
                grid.addView(card, GridLayout.LayoutParams().apply {
                    this.width = cardWidth
                    height = px(190)
                    setMargins(px(6), px(6), px(6), px(6))
                })
            }
            body.addView(ScrollView(ctx).apply { addView(grid) })
        }

        val bar = LinearLayout(ctx).apply { gravity = Gravity.CENTER }
        fun chip(label: String, action: () -> Unit) = bar.addView(TextView(ctx).apply {
            text = label
            textSize = TypeScale.MENU_BUTTON * palette.fontScale
            typeface = palette.typefaceBold
            letterSpacing = palette.letterSpacingExtra
            setTextColor(palette.textPrimary)
            setPadding(px(18), px(12), px(18), px(12))
            background = GradientDrawable().apply { setColor(palette.surface); cornerRadius = 16 * d }
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { setMargins(px(6), px(8), px(6), 0) })
        chip(if (bubbles) "▦ Cartes" else "◉ Bulles") {
            prefs.edit().putBoolean("bubbles", !bubbles).apply()
            dialog.dismiss()
            shown = null
            show(ctx, apps, palette, open)
        }
        chip("✕ Fermer") { dialog.dismiss() }
        root.addView(bar)
        dialog.setContentView(root)
        shown = dialog
        dialog.show()
    }
}
