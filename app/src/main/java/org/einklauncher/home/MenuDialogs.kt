package org.einklauncher.home

import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.AbsListView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Modèle unique de tous les menus déroulants et sous-menus du lanceur,
 * d'après le menu Profil des Réglages rapides : grande fenêtre (96 % de
 * la largeur, hauteur adaptée, tout visible sans défilement interne),
 * titre gras, lignes séparées par des filets, coche ●/○ si choix actif,
 * chevron › aligné à droite, bouton FERMER en accent. Police du thème
 * et tailles de l'échelle TypeScale partout, y compris les vues
 * personnalisées posées dans la fenêtre (saisies, listes, boutons).
 */
object MenuDialogs {

    fun show(ctx: Context, palette: Palette, builder: AlertDialog.Builder): AlertDialog {
        val dialog = builder.create()
        dialog.show()
        dialog.window?.decorView?.setLayerType(View.LAYER_TYPE_NONE, null)
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(palette.bg)
            if (palette.strokeWidthPx > 0) setStroke(palette.strokeWidthPx, palette.border)
        })
        for (which in listOf(
            AlertDialog.BUTTON_POSITIVE,
            AlertDialog.BUTTON_NEGATIVE,
            AlertDialog.BUTTON_NEUTRAL
        )) {
            dialog.getButton(which)?.apply {
                setTextColor(palette.accent)
                typeface = palette.typefaceBold
                letterSpacing = palette.letterSpacingExtra
                isAllCaps = true
                setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    TypeScale.MENU_BUTTON * palette.fontScale
                )
            }
        }
        dialog.findViewById<TextView>(android.R.id.title)?.apply {
            setTextColor(palette.textPrimary)
            typeface = palette.typefaceBold
            letterSpacing = palette.letterSpacingExtra
            setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                TypeScale.PAGE_TITLE * palette.fontScale
            )
        }
        dialog.findViewById<TextView>(android.R.id.message)?.apply {
            setTextColor(palette.textPrimary)
            typeface = palette.typeface
            letterSpacing = palette.letterSpacingExtra
            setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                TypeScale.BODY * palette.fontScale
            )
        }
        // Vues personnalisées (saisie IA, clé API, dock, couleurs…) :
        // même police, tailles ramenées sur l'échelle commune.
        dialog.window?.decorView?.let { normalizeTree(it, palette) }

        val dm = ctx.resources.displayMetrics
        val dialogW = (dm.widthPixels * 0.96f).toInt()
        val maxDialogH = (dm.heightPixels * 0.94f).toInt()
        dialog.window?.let { w ->
            w.setLayout(dialogW, WindowManager.LayoutParams.WRAP_CONTENT)
            w.decorView.post {
                val lv = dialog.listView
                if (lv != null && lv.adapter != null) {
                    val orig = lv.adapter
                    val labels = (0 until orig.count).map { orig.getItem(it)?.toString() ?: "" }
                    val checkedPos = (0 until orig.count).filter { lv.isItemChecked(it) }
                    val choiceMode = lv.choiceMode
                    val itemSp = if (labels.size > 12) {
                        TypeScale.MENU_ITEM_COMPACT
                    } else {
                        TypeScale.MENU_ITEM
                    }
                    lv.adapter = object : ArrayAdapter<String>(
                        ctx, android.R.layout.simple_list_item_1, labels
                    ) {
                        override fun getView(
                            position: Int,
                            convertView: View?,
                            parent: ViewGroup
                        ): View {
                            val row = LinearLayout(ctx).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding(dp(20), dp(8), dp(20), dp(8))
                                minimumHeight = dp(52)
                            }
                            val isChecked = lv.isItemChecked(position)
                            if (choiceMode != AbsListView.CHOICE_MODE_NONE) {
                                row.addView(TextView(ctx).apply {
                                    text = if (isChecked) "●" else "○"
                                    setTextColor(
                                        if (isChecked) palette.accent
                                        else palette.textSecondary
                                    )
                                    typeface = palette.typeface
                                    letterSpacing = palette.letterSpacingExtra
                                    setTextSize(
                                        TypedValue.COMPLEX_UNIT_SP,
                                        TypeScale.MENU_ITEM_COMPACT * palette.fontScale
                                    )
                                    setPadding(0, 0, dp(14), 0)
                                })
                            }
                            row.addView(TextView(ctx).apply {
                                text = labels[position]
                                setTextColor(palette.textPrimary)
                                typeface = if (isChecked) palette.typefaceBold else palette.typeface
                                letterSpacing = palette.letterSpacingExtra
                                setTextSize(
                                    TypedValue.COMPLEX_UNIT_SP,
                                    itemSp * palette.fontScale
                                )
                            }, LinearLayout.LayoutParams(
                                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                            ))
                            row.addView(TextView(ctx).apply {
                                text = "›"
                                setTextColor(palette.textSecondary)
                                typeface = palette.typeface
                                letterSpacing = palette.letterSpacingExtra
                                setTextSize(
                                    TypedValue.COMPLEX_UNIT_SP,
                                    TypeScale.GLYPH * palette.fontScale
                                )
                            })
                            return row
                        }
                    }
                    checkedPos.forEach { lv.setItemChecked(it, true) }
                    lv.divider = ColorDrawable(palette.border)
                    lv.dividerHeight = dp(1)
                    val count = lv.adapter?.count ?: 0
                    val avail = (dm.heightPixels * 0.78f).toInt()
                    val rowH = if (count > 0) {
                        minOf(dp(56), maxOf(dp(36), avail / count))
                    } else {
                        dp(56)
                    }
                    for (i in 0 until lv.childCount) {
                        val child = lv.getChildAt(i)
                        child.minimumHeight = rowH
                        child.setPadding(dp(20), dp(6), dp(20), dp(6))
                    }
                    val lp = lv.layoutParams
                    lp.height = if (count > 0) {
                        minOf(avail, count * rowH + count * dp(1))
                    } else {
                        lp.height
                    }
                    lv.layoutParams = lp
                    lv.isVerticalScrollBarEnabled = false
                }
                w.decorView.post {
                    if (w.decorView.height > maxDialogH) {
                        w.setLayout(dialogW, maxDialogH)
                    }
                }
            }
        }
        return dialog
    }

    /**
     * Police du thème pour tout un arbre de vues, tailles ramenées sur
     * l'échelle TypeScale (le palier le plus proche du rôle actuel).
     * Le gras existant est conservé.
     */
    fun normalizeTree(view: View, palette: Palette) {
        if (view is TextView) {
            val bold = view.typeface?.isBold == true || view is Button
            view.typeface = if (bold) palette.typefaceBold else palette.typeface
            view.letterSpacing = palette.letterSpacingExtra
            val scaledDensity = view.resources.displayMetrics.scaledDensity
            val rawSp = view.textSize / scaledDensity
            val baseSp = if (palette.fontScale > 0f) rawSp / palette.fontScale else rawSp
            val tier = when {
                view is EditText -> TypeScale.BODY + 1f
                baseSp >= 19.5f -> TypeScale.PAGE_TITLE
                baseSp >= 16f -> TypeScale.MENU_ITEM
                baseSp >= 14.5f -> TypeScale.TITLE
                baseSp >= 12.75f -> TypeScale.BODY
                else -> TypeScale.META
            }
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, tier * palette.fontScale)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) normalizeTree(view.getChildAt(i), palette)
        }
    }
}
