package org.einklauncher.home.ime

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import org.einklauncher.home.EInkController
import org.einklauncher.home.Palette
import org.einklauncher.home.PrefsManager

/**
 * Integrated launcher keyboard (IME) that automatically adapts its colors, borders,
 * E-Ink high-contrast mode, and typography to the active launcher theme.
 */
class EInkKeyboardService : InputMethodService() {

    private var shifted = false
    private var symbolsMode = false
    private var rootContainer: LinearLayout? = null

    private val rowNum = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")

    private val azertyRows = listOf(
        listOf("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("q", "s", "d", "f", "g", "h", "j", "k", "l", "m"),
        listOf("SHIFT", "w", "x", "c", "v", "b", "n", "'", "DEL")
    )

    private val qwertyRows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("SHIFT", "z", "x", "c", "v", "b", "n", "m", "DEL")
    )

    private val symbolRows = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "€", "_", "&", "-", "+", "(", ")", "/"),
        listOf("SHIFT", "*", "\"", "'", ":", ";", "!", "?", "DEL")
    )

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        rootContainer = root
        rebuildKeyboard()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        rebuildKeyboard()
    }

    private fun rebuildKeyboard() {
        val root = rootContainer ?: return
        val palette: Palette = EInkController.buildPalette(this)
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()

        val keyH = when (PrefsManager.getImeHeight(this)) {
            0 -> px(38)
            2 -> px(52)
            else -> px(45)
        }
        val showNumRow = PrefsManager.isImeNumRow(this)
        val isQwerty = PrefsManager.getImeLayout(this) == 1

        root.removeAllViews()
        root.setBackgroundColor(palette.bg)
        root.setPadding(px(4), px(6), px(4), px(8))

        val rowsToDraw = mutableListOf<List<String>>()
        if (showNumRow && !symbolsMode) {
            rowsToDraw.add(rowNum)
        }
        rowsToDraw.addAll(
            when {
                symbolsMode -> symbolRows
                isQwerty -> qwertyRows
                else -> azertyRows
            }
        )

        for (keys in rowsToDraw) {
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = px(4) }
            }
            for (k in keys) {
                val weight = if (k == "SHIFT" || k == "DEL") 1.45f else 1f
                val label = when (k) {
                    "SHIFT" -> if (shifted) "⬆" else "⇧"
                    "DEL" -> "⌫"
                    else -> if (shifted && !symbolsMode) k.uppercase() else k
                }
                val isSpecial = k == "SHIFT" || k == "DEL"
                rowView.addView(
                    makeKeyButton(label, palette, keyH, isSpecial, k == "SHIFT" && shifted) {
                        handleKey(k)
                    },
                    LinearLayout.LayoutParams(0, keyH, weight).apply {
                        marginStart = px(2)
                        marginEnd = px(2)
                    }
                )
            }
            root.addView(rowView)
        }

        // Bottom control row
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        bottomRow.addView(
            makeKeyButton(if (symbolsMode) "ABC" else "?123", palette, keyH, true, symbolsMode) {
                symbolsMode = !symbolsMode
                vibrateKey()
                rebuildKeyboard()
            },
            LinearLayout.LayoutParams(0, keyH, 1.5f).apply { marginStart = px(2); marginEnd = px(2) }
        )
        bottomRow.addView(
            makeKeyButton(",", palette, keyH, false, false) { commitChar(",") },
            LinearLayout.LayoutParams(0, keyH, 0.9f).apply { marginStart = px(2); marginEnd = px(2) }
        )
        bottomRow.addView(
            makeKeyButton(if (isQwerty) "Space" else "Espace", palette, keyH, false, false) { commitChar(" ") },
            LinearLayout.LayoutParams(0, keyH, 4.2f).apply { marginStart = px(2); marginEnd = px(2) }
        )
        bottomRow.addView(
            makeKeyButton(".", palette, keyH, false, false) { commitChar(".") },
            LinearLayout.LayoutParams(0, keyH, 0.9f).apply { marginStart = px(2); marginEnd = px(2) }
        )
        bottomRow.addView(
            makeKeyButton("↵", palette, keyH, true, true) {
                vibrateKey()
                val ic = currentInputConnection ?: return@makeKeyButton
                val sent = ic.performEditorAction(currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_DONE)
                if (!sent) {
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                }
            },
            LinearLayout.LayoutParams(0, keyH, 1.6f).apply { marginStart = px(2); marginEnd = px(2) }
        )
        root.addView(bottomRow)
    }

    private fun makeKeyButton(
        label: String,
        palette: Palette,
        heightPx: Int,
        isSpecial: Boolean,
        isAccent: Boolean,
        onTap: () -> Unit
    ): TextView {
        val d = resources.displayMetrics.density
        val fill = when {
            isAccent -> palette.accent
            isSpecial -> palette.bg
            else -> palette.surface
        }
        val textCol = if (isAccent) palette.accentText else palette.textPrimary
        val strokeCol = if (palette.isEInkMax || isSpecial) palette.border else (palette.border and 0x00FFFFFF) or 0x66000000
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            typeface = if (isSpecial) palette.typefaceBold else palette.typeface
            setTextColor(textCol)
            textSize = (if (label.length > 2) 13f else 17f) * palette.fontScale.coerceAtMost(1.15f)
            background = GradientDrawable().apply {
                cornerRadius = 7 * d
                setColor(fill)
                setStroke(palette.strokeWidthPx.coerceAtLeast(1), strokeCol)
            }
            setOnClickListener { onTap() }
        }
    }

    private fun handleKey(code: String) {
        when (code) {
            "SHIFT" -> {
                shifted = !shifted
                vibrateKey()
                rebuildKeyboard()
            }
            "DEL" -> {
                vibrateKey()
                currentInputConnection?.deleteSurroundingText(1, 0)
            }
            else -> {
                val out = if (shifted && !symbolsMode) code.uppercase() else code
                commitChar(out)
                if (shifted) {
                    shifted = false
                    rebuildKeyboard()
                }
            }
        }
    }

    private fun commitChar(ch: String) {
        vibrateKey()
        currentInputConnection?.commitText(ch, 1)
    }

    private fun vibrateKey() {
        if (!PrefsManager.isImeVibrate(this)) return
        try {
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(10L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(10L)
            }
        } catch (_: Exception) {}
    }
}
