package org.einklauncher.home

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.provider.Settings
import androidx.core.graphics.ColorUtils

/** Unified typographic scale used across all screens, adapters, and overlays. */
object TypeScale {
    const val HERO = 26f
    const val PAGE_TITLE = 21f
    const val SECTION = 11.5f
    const val TITLE = 15.5f
    const val BODY = 13.5f
    const val META = 12f
    const val CONTROL = 13f
    const val GLYPH = 17f
    const val MENU_ITEM = 17f
    const val MENU_ITEM_COMPACT = 15f
    const val MENU_BUTTON = 15f
}

data class Palette(
    val bg: Int,
    val surface: Int,
    val border: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val accent: Int,
    val accentText: Int,
    val secondAccent: Int,
    val scrim: Int,
    val strokeWidthPx: Int,
    val isDark: Boolean,
    val isEInkMax: Boolean,
    val einkMode: Int,
    val themePreset: Int,
    val flatUi: Boolean,
    val fontScale: Float,
    val letterSpacingExtra: Float,
    val typeface: Typeface,
    val typefaceBold: Typeface
)

object EInkController {
    const val ADB_GRANT_CMD =
        "adb shell pm grant org.einklauncher.home android.permission.WRITE_SECURE_SETTINGS"

    fun hasSystemSecureWrite(ctx: Context): Boolean {
        return ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") ==
            PackageManager.PERMISSION_GRANTED
    }

    fun applySystemMonochrome(ctx: Context, enableMono: Boolean): Boolean {
        if (!hasSystemSecureWrite(ctx)) return false
        return try {
            Settings.Secure.putInt(
                ctx.contentResolver,
                "accessibility_display_daltonizer_enabled",
                if (enableMono) 1 else 0
            )
            if (enableMono) {
                Settings.Secure.putInt(ctx.contentResolver, "accessibility_display_daltonizer", 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resolveTypefaces(fontStyle: Int): Triple<Typeface, Typeface, Float> {
        return when (fontStyle) {
            PrefsManager.FONT_SERIF -> Triple(
                Typeface.SERIF,
                Typeface.create(Typeface.SERIF, Typeface.BOLD),
                0.0f
            )
            PrefsManager.FONT_MONO -> Triple(
                Typeface.MONOSPACE,
                Typeface.create(Typeface.MONOSPACE, Typeface.BOLD),
                0.02f
            )
            PrefsManager.FONT_MATRIX -> Triple(
                Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL),
                Typeface.create(Typeface.MONOSPACE, Typeface.BOLD),
                0.08f
            )
            PrefsManager.FONT_PURE -> Triple(
                // Pure : sans humaniste legere, esprit Nokia Pure.
                Typeface.create("sans-serif-light", Typeface.NORMAL),
                Typeface.create("sans-serif", Typeface.BOLD),
                0.0f
            )
            PrefsManager.FONT_CYBERPUNK -> Triple(
                Typeface.create("sans-serif-condensed", Typeface.NORMAL),
                Typeface.create("sans-serif-condensed", Typeface.BOLD),
                0.10f
            )
            else -> Triple(
                Typeface.create("sans-serif-light", Typeface.NORMAL),
                Typeface.create("sans-serif-medium", Typeface.BOLD),
                0.0f
            )
        }
    }

    fun buildPalette(ctx: Context): Palette {
        val einkMode = PrefsManager.getEInkMode(ctx)
        val themePreset = PrefsManager.getThemePreset(ctx)
        val fontStyle = PrefsManager.getFontStyle(ctx)
        val scale = PrefsManager.getTextScale(ctx)
        val flatUi = PrefsManager.isFlatUi(ctx)
        val (tf, tfBold, letterSp) = resolveTypefaces(fontStyle)
        val dp1 = (ctx.resources.displayMetrics.density).toInt().coerceAtLeast(1)

        if (einkMode == PrefsManager.EINK_WHITE) {
            return Palette(
                bg = Color.WHITE,
                surface = Color.WHITE,
                border = Color.BLACK,
                textPrimary = Color.BLACK,
                textSecondary = Color.parseColor("#222222"),
                textMuted = Color.parseColor("#444444"),
                accent = Color.BLACK,
                accentText = Color.WHITE,
                secondAccent = Color.BLACK,
                scrim = Color.parseColor("#EEFFFFFF"),
                strokeWidthPx = if (flatUi) 0 else dp1 * 2,
                isDark = false,
                isEInkMax = true,
                einkMode = einkMode,
                themePreset = themePreset,
                flatUi = flatUi,
                fontScale = scale,
                letterSpacingExtra = letterSp,
                typeface = tf,
                typefaceBold = tfBold
            )
        }

        if (einkMode == PrefsManager.EINK_BLACK) {
            return Palette(
                bg = Color.BLACK,
                surface = Color.BLACK,
                border = Color.WHITE,
                textPrimary = Color.WHITE,
                textSecondary = Color.parseColor("#DDDDDD"),
                textMuted = Color.parseColor("#AAAAAA"),
                accent = Color.WHITE,
                accentText = Color.BLACK,
                secondAccent = Color.WHITE,
                scrim = Color.parseColor("#EE000000"),
                strokeWidthPx = if (flatUi) 0 else dp1 * 2,
                isDark = true,
                isEInkMax = true,
                einkMode = einkMode,
                themePreset = themePreset,
                flatUi = flatUi,
                fontScale = scale,
                letterSpacingExtra = letterSp,
                typeface = tf,
                typefaceBold = tfBold
            )
        }

        var bg: Int
        var surface: Int
        var border: Int
        var textPrimary: Int
        var textSecondary: Int
        var textMuted: Int
        var accent: Int
        var secondAccent: Int
        var isDark: Boolean

        when (themePreset) {
            PrefsManager.THEME_RETHING -> {
                bg = Color.parseColor("#0B0B0D")
                surface = Color.parseColor("#16161A")
                border = Color.parseColor("#2E2E34")
                textPrimary = Color.parseColor("#F5F5F7")
                textSecondary = Color.parseColor("#A8A8B2")
                textMuted = Color.parseColor("#6E6E78")
                accent = Color.parseColor("#D71921")
                secondAccent = Color.parseColor("#F5F5F7")
                isDark = true
            }
            PrefsManager.THEME_DARK -> {
                bg = Color.parseColor("#0F1115")
                surface = Color.parseColor("#181B22")
                border = Color.parseColor("#2A2F3A")
                textPrimary = Color.parseColor("#F2F4F8")
                textSecondary = Color.parseColor("#B0B7C3")
                textMuted = Color.parseColor("#7A8291")
                accent = Color.parseColor("#E04334")
                secondAccent = Color.parseColor("#4EA1FF")
                isDark = true
            }
            PrefsManager.THEME_MATRIX -> {
                bg = Color.parseColor("#000000")
                surface = Color.parseColor("#061408")
                border = Color.parseColor("#007A20")
                textPrimary = Color.parseColor("#00FF41")
                textSecondary = Color.parseColor("#00C832")
                textMuted = Color.parseColor("#008F23")
                accent = Color.parseColor("#00FF41")
                secondAccent = Color.parseColor("#1877F2")
                isDark = true
            }
            PrefsManager.THEME_CYBERPUNK -> {
                bg = Color.parseColor("#090614")
                surface = Color.parseColor("#150E2A")
                border = Color.parseColor("#00F0FF")
                textPrimary = Color.parseColor("#F5F0FF")
                textSecondary = Color.parseColor("#00F0FF")
                textMuted = Color.parseColor("#C294FF")
                accent = Color.parseColor("#FF007F")
                secondAccent = Color.parseColor("#FCEE0A")
                isDark = true
            }
            PrefsManager.THEME_SIMPSONS -> {
                bg = Color.parseColor("#DCF1FF")
                surface = Color.parseColor("#FFF6BF")
                border = Color.parseColor("#E8B800")
                textPrimary = Color.parseColor("#13233A")
                textSecondary = Color.parseColor("#2B4C7E")
                textMuted = Color.parseColor("#4F6D94")
                accent = Color.parseColor("#E64A8C")
                secondAccent = Color.parseColor("#F2B705")
                isDark = false
            }
            PrefsManager.THEME_OM -> {
                bg = Color.parseColor("#F2FAFF")
                surface = Color.parseColor("#E2F4FD")
                border = Color.parseColor("#009FE3")
                textPrimary = Color.parseColor("#0A2239")
                textSecondary = Color.parseColor("#007BB5")
                textMuted = Color.parseColor("#4A7596")
                accent = Color.parseColor("#009FE3")
                secondAccent = Color.parseColor("#D4AF37")
                isDark = false
            }
            PrefsManager.THEME_JUNJI_ITO -> {
                bg = Color.parseColor("#060608")
                surface = Color.parseColor("#121216")
                border = Color.parseColor("#45424C")
                textPrimary = Color.parseColor("#ECE6D8")
                textSecondary = Color.parseColor("#B5AEA1")
                textMuted = Color.parseColor("#7E786E")
                accent = Color.parseColor("#B8252E")
                secondAccent = Color.parseColor("#ECE6D8")
                isDark = true
            }
            PrefsManager.THEME_HELLO_KITTY -> {
                bg = Color.parseColor("#FFF4F8")
                surface = Color.parseColor("#FFE4EE")
                border = Color.parseColor("#F4A4C0")
                textPrimary = Color.parseColor("#3D1A29")
                textSecondary = Color.parseColor("#A83B66")
                textMuted = Color.parseColor("#B86B89")
                accent = Color.parseColor("#E61C4D")
                secondAccent = Color.parseColor("#F5B700")
                isDark = false
            }
            PrefsManager.THEME_STRAY_KIDS -> {
                bg = Color.parseColor("#09090B")
                surface = Color.parseColor("#15151A")
                border = Color.parseColor("#3B1C20")
                textPrimary = Color.parseColor("#F7F7F7")
                textSecondary = Color.parseColor("#C2C7D0")
                textMuted = Color.parseColor("#8A8F99")
                accent = Color.parseColor("#E50914")
                secondAccent = Color.parseColor("#FFFFFF")
                isDark = true
            }
            PrefsManager.THEME_MEEGO -> {
                // MeeGo Harmattan (Nokia N9) : noir profond, surfaces
                // graphite brillantes, cyan Nokia, touche magenta.
                bg = Color.parseColor("#000000")
                surface = Color.parseColor("#0D0F12")
                border = Color.parseColor("#262B33")
                textPrimary = Color.parseColor("#FFFFFF")
                textSecondary = Color.parseColor("#C7CDD6")
                textMuted = Color.parseColor("#8B94A3")
                accent = Color.parseColor("#00A9E0")
                secondAccent = Color.parseColor("#E4007C")
                isDark = true
            }
            PrefsManager.THEME_SAILFISH -> {
                // Sailfish OS : ambiance bleu-vert profonde, surfaces
                // translucides, accent turquoise, touche orange chaude.
                bg = Color.parseColor("#0A1E26")
                surface = Color.parseColor("#16363F")
                border = Color.parseColor("#2A5563")
                textPrimary = Color.parseColor("#F4FBFC")
                textSecondary = Color.parseColor("#B9D6DC")
                textMuted = Color.parseColor("#7FA3AD")
                accent = Color.parseColor("#00C2A8")
                secondAccent = Color.parseColor("#FF7A45")
                isDark = true
            }
            PrefsManager.THEME_ADAPTIVE -> {
                val adapt = PrefsManager.loadAdaptiveColors(ctx)
                if (adapt != null) {
                    bg = adapt.bg
                    surface = adapt.surface
                    border = adapt.border
                    textPrimary = adapt.textPrimary
                    textSecondary = adapt.textSecondary
                    textMuted = adapt.textMuted
                    accent = adapt.accent
                    secondAccent = adapt.secondAccent
                    isDark = adapt.isDark
                } else {
                    bg = Color.parseColor("#10141C")
                    surface = Color.parseColor("#1A2230")
                    border = Color.parseColor("#32445C")
                    textPrimary = Color.parseColor("#F2F6FC")
                    textSecondary = Color.parseColor("#B8C6DA")
                    textMuted = Color.parseColor("#7D8FA8")
                    accent = Color.parseColor("#5CA8FF")
                    secondAccent = Color.parseColor("#FF8A65")
                    isDark = true
                }
            }
            else -> {
                bg = Color.parseColor("#F7F7F5")
                surface = Color.parseColor("#ECECE8")
                border = Color.parseColor("#D4D4CE")
                textPrimary = Color.parseColor("#141414")
                textSecondary = Color.parseColor("#52524E")
                textMuted = Color.parseColor("#787872")
                accent = Color.parseColor("#D93829")
                secondAccent = Color.parseColor("#1E6CE0")
                isDark = false
            }
        }

        // Fond d'écran personnel actif (image unique ou diaporama) : toutes
        // les couleurs de l'interface suivent l'image, quel que soit le thème
        // choisi. Les couleurs personnalisées explicites ci-dessous restent
        // prioritaires si l'utilisateur en a défini.
        if (PrefsManager.isWallpaperEnabled(ctx)) {
            PrefsManager.loadAdaptiveColors(ctx)?.let { adapt ->
                bg = adapt.bg
                surface = adapt.surface
                border = adapt.border
                textPrimary = adapt.textPrimary
                textSecondary = adapt.textSecondary
                textMuted = adapt.textMuted
                accent = adapt.accent
                secondAccent = adapt.secondAccent
                isDark = adapt.isDark
            }
        }

        val customBg = PrefsManager.getCustomBgColor(ctx)
        if (customBg != 0) {
            bg = customBg
            isDark = ColorUtils.calculateLuminance(bg) < 0.42
            surface = if (isDark) ColorUtils.blendARGB(bg, Color.WHITE, 0.08f)
            else ColorUtils.blendARGB(bg, Color.BLACK, 0.06f)
            border = if (isDark) ColorUtils.blendARGB(bg, Color.WHITE, 0.22f)
            else ColorUtils.blendARGB(bg, Color.BLACK, 0.16f)
            if (PrefsManager.getCustomTextColor(ctx) == 0 && themePreset != PrefsManager.THEME_MATRIX && themePreset != PrefsManager.THEME_CYBERPUNK) {
                textPrimary = if (isDark) Color.parseColor("#F4F6FA") else Color.parseColor("#141414")
                textSecondary = if (isDark) Color.parseColor("#B4BBC8") else Color.parseColor("#52524E")
                textMuted = if (isDark) Color.parseColor("#7E8696") else Color.parseColor("#787872")
            }
        }

        val customText = PrefsManager.getCustomTextColor(ctx)
        if (customText != 0) {
            textPrimary = customText
            textSecondary = ColorUtils.setAlphaComponent(customText, 200)
            textMuted = ColorUtils.setAlphaComponent(customText, 145)
        }

        val customAccent = PrefsManager.getCustomAccentColor(ctx)
        if (customAccent != 0) {
            accent = customAccent
            secondAccent = customAccent
        }

        val accentText = if (ColorUtils.calculateContrast(Color.WHITE, accent) >= ColorUtils.calculateContrast(Color.BLACK, accent)) Color.WHITE else Color.BLACK
        val hasWall = PrefsManager.isWallpaperEnabled(ctx)
        val scrim = if (hasWall) ColorUtils.setAlphaComponent(bg, 204)
            else if (isDark) Color.parseColor("#CC05070B") else Color.parseColor("#CCF2F2EE")
        val hasKpopPhotos = !hasWall && themePreset == PrefsManager.THEME_STRAY_KIDS && PrefsManager.isKpopSlideshowEnabled(ctx)
        val hasArtBg = !hasWall && !hasKpopPhotos && PrefsManager.isThemeAnimEnabled(ctx) && themePreset in listOf(
            PrefsManager.THEME_SIMPSONS, PrefsManager.THEME_OM, PrefsManager.THEME_JUNJI_ITO,
            PrefsManager.THEME_HELLO_KITTY, PrefsManager.THEME_STRAY_KIDS
        )
        val effectiveSurface = when {
            themePreset == PrefsManager.THEME_SAILFISH && !hasWall ->
                ColorUtils.setAlphaComponent(surface, 218)
            hasWall -> ColorUtils.setAlphaComponent(surface, if (flatUi) 145 else 200)
            hasKpopPhotos -> ColorUtils.setAlphaComponent(surface, if (flatUi) 155 else 205)
            hasArtBg -> ColorUtils.setAlphaComponent(surface, if (flatUi) 195 else 225)
            else -> surface
        }

        return Palette(
            bg = bg,
            surface = effectiveSurface,
            border = border,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textMuted = textMuted,
            accent = accent,
            accentText = accentText,
            secondAccent = secondAccent,
            scrim = scrim,
            strokeWidthPx = if (flatUi) 0 else dp1,
            isDark = isDark,
            isEInkMax = false,
            einkMode = einkMode,
            themePreset = themePreset,
            flatUi = flatUi,
            fontScale = scale,
            letterSpacingExtra = letterSp,
            typeface = tf,
            typefaceBold = tfBold
        )
    }
}
