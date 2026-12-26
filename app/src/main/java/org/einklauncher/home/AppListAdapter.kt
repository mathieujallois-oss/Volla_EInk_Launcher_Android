package org.einklauncher.home

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppListAdapter(
    private var palette: Palette,
    private val onClick: (AppItem) -> Unit,
    private val onLongClick: (AppItem) -> Unit,
    private val onHeaderClick: (String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        const val TYPE_HEADER = 0
        const val TYPE_APP_ROW = 1
        const val TYPE_APP_GRID = 2
    }

    private var rows: List<AppListRow> = emptyList()
    private var pinnedRedKeys: Set<String> = emptySet()
    private var pinnedSecondKeys: Set<String> = emptySet()
    private var showIcons: Boolean = true
    private var gridMode: Boolean = false

    class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        val letter: TextView = v.findViewById(R.id.tvWpLetter)
        val line: View = v.findViewById(R.id.wpHeaderLine)
    }

    class AppRowVH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.appRowRoot)
        val icon: ImageView = v.findViewById(R.id.ivAppIcon)
        val name: TextView = v.findViewById(R.id.tvAppName)
        val tag: TextView = v.findViewById(R.id.tvAppTag)
    }

    class AppGridVH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.appGridRoot)
        val icon: ImageView = v.findViewById(R.id.ivGridIcon)
        val name: TextView = v.findViewById(R.id.tvGridName)
        val badge: TextView = v.findViewById(R.id.tvGridBadge)
    }

    fun update(
        newRows: List<AppListRow>,
        newPalette: Palette,
        newPinnedRed: Set<String>,
        newPinnedSecond: Set<String>,
        newShowIcons: Boolean,
        newGridMode: Boolean
    ) {
        rows = newRows
        palette = newPalette
        pinnedRedKeys = newPinnedRed
        pinnedSecondKeys = newPinnedSecond
        showIcons = newShowIcons
        gridMode = newGridMode
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return when (rows[position]) {
            is AppListRow.LetterHeader -> TYPE_HEADER
            is AppListRow.AppEntry -> if (gridMode) TYPE_APP_GRID else TYPE_APP_ROW
        }
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderVH(inf.inflate(R.layout.item_wp_letter_header, parent, false))
            TYPE_APP_GRID -> AppGridVH(inf.inflate(R.layout.item_app_grid, parent, false))
            else -> AppRowVH(inf.inflate(R.layout.item_app_row, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        // Cellule recyclée : effacer l'effet de défilement de l'ancienne
        // position, sinon échelle/alpha/inclinaison fantômes au scroll.
        holder.itemView.scaleX = 1f
        holder.itemView.scaleY = 1f
        holder.itemView.alpha = 1f
        holder.itemView.rotationX = 0f
        holder.itemView.translationX = 0f
        holder.itemView.translationY = 0f
        when (val row = rows[position]) {
            is AppListRow.LetterHeader -> {
                val h = holder as HeaderVH
                h.letter.text = row.letter
                h.letter.typeface = palette.typefaceBold
                h.letter.setTextColor(palette.accentText)
                h.letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.TITLE * palette.fontScale)
                h.letter.background = GradientDrawable().apply {
                    cornerRadius = 8f * h.itemView.resources.displayMetrics.density
                    setColor(palette.accent)
                }
                h.line.setBackgroundColor(palette.border)
                h.itemView.setOnClickListener { onHeaderClick(row.letter) }
            }
            is AppListRow.AppEntry -> {
                val app = row.app
                val key = app.uniqueKey()
                val isRed = pinnedRedKeys.contains(key)
                val isSecond = pinnedSecondKeys.contains(key)
                val badgeParts = mutableListOf<String>()
                if (isRed) badgeParts.add("●")
                if (isSecond) badgeParts.add("◆")
                val badgeText = badgeParts.joinToString(" ")

                if (holder is AppGridVH) {
                    bindGridHolder(holder, app, badgeText)
                } else if (holder is AppRowVH) {
                    bindRowHolder(holder, app, badgeText)
                }
            }
        }
    }

    private fun bindRowHolder(h: AppRowVH, app: AppItem, badgeText: String) {
        val d = h.itemView.resources.displayMetrics.density
        if (palette.flatUi) {
            // Mode E-Ink : fond opaque couleur du fond, la cellule repeint
            // entièrement sa case pendant le scroll, pas de fantôme.
            h.root.background = if (palette.isEInkMax) ColorDrawable(palette.bg) else null
        } else {
            h.root.background = GradientDrawable().apply {
                cornerRadius = 10f * d
                setColor(palette.surface)
                if (palette.strokeWidthPx > 0) setStroke(palette.strokeWidthPx, palette.border)
            }
        }

        if (showIcons && app.icon != null) {
            h.icon.visibility = View.VISIBLE
            h.icon.setImageDrawable(app.icon)
            // Gris cuit dans le bitmap (IconMasks), aucun filtre de vue.
            h.icon.colorFilter = null
        } else {
            h.icon.visibility = View.GONE
        }

        h.name.text = app.label
        h.name.typeface = if (!showIcons) palette.typefaceBold else palette.typeface
        h.name.setTextColor(palette.textPrimary)
        h.name.letterSpacing = palette.letterSpacingExtra
        val baseSp = if (!showIcons) TypeScale.TITLE + 1.5f else TypeScale.TITLE
        h.name.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * palette.fontScale)

        if (badgeText.isNotEmpty()) {
            h.tag.visibility = View.VISIBLE
            h.tag.text = badgeText
            h.tag.typeface = palette.typefaceBold
            h.tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.META * 0.9f * palette.fontScale)
            h.tag.setTextColor(palette.accent)
        } else {
            h.tag.visibility = View.GONE
        }

        // Pas de bouton ⋮ : l'appui long sur la ligne ouvre le même menu.
        h.root.setOnClickListener { onClick(app) }
        h.root.setOnLongClickListener {
            onLongClick(app)
            true
        }
    }

    private fun bindGridHolder(h: AppGridVH, app: AppItem, badgeText: String) {
        val d = h.itemView.resources.displayMetrics.density
        if (palette.flatUi) {
            h.root.background = if (palette.isEInkMax) ColorDrawable(palette.bg) else null
        } else {
            h.root.background = GradientDrawable().apply {
                cornerRadius = 12f * d
                setColor(palette.surface)
                if (palette.strokeWidthPx > 0) setStroke(palette.strokeWidthPx, palette.border)
            }
        }

        if (showIcons && app.icon != null) {
            h.icon.visibility = View.VISIBLE
            h.icon.setImageDrawable(app.icon)
            // Gris cuit dans le bitmap (IconMasks), aucun filtre de vue.
            h.icon.colorFilter = null
            // Application pro : contour coloré, plus de badge PRO coupé.
            h.icon.background = if (app.isWorkProfile) GradientDrawable().apply {
                cornerRadius = 14f * d
                setStroke((2f * d).toInt(), palette.accent)
            } else null
            h.name.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.META * palette.fontScale)
            h.name.typeface = palette.typeface
        } else {
            h.icon.visibility = View.GONE
            h.name.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.BODY * palette.fontScale)
            h.name.typeface = palette.typefaceBold
        }

        h.name.text = app.label
        h.name.visibility = if (showIcons && PrefsManager.isHideAppNames(h.itemView.context)) android.view.View.GONE else android.view.View.VISIBLE
        h.name.setTextColor(palette.textPrimary)
        h.name.letterSpacing = palette.letterSpacingExtra

        if (badgeText.isNotEmpty()) {
            h.badge.visibility = View.VISIBLE
            h.badge.text = badgeText
            h.badge.typeface = palette.typefaceBold
            h.badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.META * 0.85f * palette.fontScale)
            h.badge.setTextColor(palette.accent)
        } else {
            h.badge.visibility = View.GONE
        }

        h.root.setOnClickListener { onClick(app) }
        h.root.setOnLongClickListener {
            onLongClick(app)
            true
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        holder.itemView.scaleX = 1f
        holder.itemView.scaleY = 1f
        holder.itemView.alpha = 1f
        holder.itemView.rotationX = 0f
        holder.itemView.translationX = 0f
        holder.itemView.translationY = 0f
        super.onViewRecycled(holder)
    }
}
