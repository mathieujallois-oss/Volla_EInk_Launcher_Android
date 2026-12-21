package com.volla.einklauncher

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class SpringboardAdapter(
    private var palette: Palette
) : RecyclerView.Adapter<SpringboardAdapter.VH>() {

    private var items: List<SpringboardAction> = emptyList()
    private var showIcons: Boolean = true
    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.actionRowRoot)
        val icon: ImageView = v.findViewById(R.id.ivActionIcon)
        val glyph: TextView = v.findViewById(R.id.tvActionGlyph)
        val title: TextView = v.findViewById(R.id.tvActionTitle)
        val sub: TextView = v.findViewById(R.id.tvActionSub)
        val arrow: TextView = v.findViewById(R.id.tvActionArrow)
    }

    fun update(newItems: List<SpringboardAction>, newPalette: Palette, newShowIcons: Boolean) {
        items = newItems
        palette = newPalette
        showIcons = newShowIcons
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_springboard_action, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val d = holder.itemView.resources.displayMetrics.density

        if (palette.flatUi) {
            holder.root.background = null
        } else {
            holder.root.background = GradientDrawable().apply {
                cornerRadius = 10f * d
                setColor(palette.surface)
                if (palette.strokeWidthPx > 0) setStroke(palette.strokeWidthPx, palette.border)
            }
        }

        if (item.icon != null && showIcons) {
            holder.icon.visibility = View.VISIBLE
            holder.glyph.visibility = View.GONE
            holder.icon.setImageDrawable(item.icon)
            holder.icon.colorFilter = if (palette.isEInkMax) grayscaleFilter else null
        } else if (!item.glyph.isNullOrBlank()) {
            holder.icon.visibility = View.GONE
            holder.glyph.visibility = View.VISIBLE
            holder.glyph.text = item.glyph
            holder.glyph.typeface = palette.typefaceBold
            holder.glyph.setTextColor(palette.accent)
        } else {
            holder.icon.visibility = View.GONE
            holder.glyph.visibility = View.GONE
        }

        holder.title.text = item.title
        holder.title.typeface = palette.typefaceBold
        holder.title.setTextColor(palette.textPrimary)
        holder.title.letterSpacing = palette.letterSpacingExtra
        holder.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * palette.fontScale)

        if (!item.subtitle.isNullOrBlank()) {
            holder.sub.visibility = View.VISIBLE
            holder.sub.text = item.subtitle
            holder.sub.typeface = palette.typeface
            holder.sub.setTextColor(palette.textSecondary)
            holder.sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * palette.fontScale)
        } else {
            holder.sub.visibility = View.GONE
        }

        holder.arrow.setTextColor(palette.textMuted)
        holder.root.setOnClickListener { item.onExecute() }
    }
}
