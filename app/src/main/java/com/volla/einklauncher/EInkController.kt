package com.volla.einklauncher

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

object EInkController {

    const val ADB_GRANT_CMD =
        "adb shell pm grant com.volla.einklauncher android.permission.WRITE_SECURE_SETTINGS"

    fun hasSystemSecureWrite(context: Context): Boolean {
        return context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * Applies Android's native system-wide hardware monochrome filter when WRITE_SECURE_SETTINGS
     * is granted (via ADB or Shizuku). Returns true if the system-wide display filter was updated.
     */
    fun applySystemMonochrome(context: Context, enable: Boolean): Boolean {
        return try {
            val cr = context.contentResolver
            if (enable) {
                Settings.Secure.putInt(cr, "accessibility_display_daltonizer_enabled", 1)
                Settings.Secure.putInt(cr, "accessibility_display_daltonizer", 0)
            } else {
                Settings.Secure.putInt(cr, "accessibility_display_daltonizer_enabled", 0)
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun buildPalette(context: Context): Palette {
        val density = context.resources.displayMetrics.density
        val eink = PrefsManager.isEInkMax(context)
        val dark = PrefsManager.isDarkTheme(context)
        return when {
            eink -> Palette(
                isEInkMax = true,
                isDark = false,
                bg = 0xFFFFFFFF.toInt(),
                surface = 0xFFFFFFFF.toInt(),
                border = 0xFF000000.toInt(),
                textPrimary = 0xFF000000.toInt(),
                textSecondary = 0xFF1A1A1A.toInt(),
                textMuted = 0xFF3A3A3A.toInt(),
                accent = 0xFF000000.toInt(),
                accentText = 0xFFFFFFFF.toInt(),
                scrim = 0xD9FFFFFF.toInt(),
                strokeWidthPx = (1.6f * density).toInt().coerceAtLeast(2)
            )
            dark -> Palette(
                isEInkMax = false,
                isDark = true,
                bg = 0xFF0C0C0E.toInt(),
                surface = 0xFF17171B.toInt(),
                border = 0xFF2B2B33.toInt(),
                textPrimary = 0xFFF7F6F2.toInt(),
                textSecondary = 0xFFB8B6B0.toInt(),
                textMuted = 0xFF7A7873.toInt(),
                accent = 0xFFD62828.toInt(),
                accentText = 0xFFFFFFFF.toInt(),
                scrim = 0xCC000000.toInt(),
                strokeWidthPx = (1.0f * density).toInt().coerceAtLeast(1)
            )
            else -> Palette(
                isEInkMax = false,
                isDark = false,
                bg = 0xFFF7F6F2.toInt(),
                surface = 0xFFFFFFFF.toInt(),
                border = 0xFFD9D6CE.toInt(),
                textPrimary = 0xFF121214.toInt(),
                textSecondary = 0xFF4F4E4A.toInt(),
                textMuted = 0xFF82807A.toInt(),
                accent = 0xFFD62828.toInt(),
                accentText = 0xFFFFFFFF.toInt(),
                scrim = 0xB3000000.toInt(),
                strokeWidthPx = (1.0f * density).toInt().coerceAtLeast(1)
            )
        }
    }
}
