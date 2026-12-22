package com.volla.einklauncher

import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView

class SportMatchAdapter(
    private var palette: Palette,
    private val onOpenMatch: (SportMatch) -> Unit
) : RecyclerView.Adapter<SportMatchAdapter.VH>() {

    private var items: List<SportMatch> = emptyList()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.sportRowRoot)
        val league: TextView = v.findViewById(R.id.tvMatchLeague)
        val status: TextView = v.findViewById(R.id.tvMatchStatus)
        val home: TextView = v.findViewById(R.id.tvMatchHome)
        val score: TextView = v.findViewById(R.id.tvMatchScore)
        val away: TextView = v.findViewById(R.id.tvMatchAway)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_sport_match, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        val isLive = m.state == "in"
        val density = holder.itemView.resources.displayMetrics.density

        holder.root.background = GradientDrawable().apply {
            cornerRadius = 12f * density
            setColor(palette.surface)
            if (isLive) {
                setStroke((1.5f * density).toInt().coerceAtLeast(2), palette.accent)
            } else if (!palette.flatUi || palette.isEInkMax) {
                setStroke(palette.strokeWidthPx, palette.border)
            }
        }

        holder.league.text = m.leagueName
        holder.league.typeface = palette.typeface
        holder.league.setTextColor(palette.textMuted)
        holder.league.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * palette.fontScale)

        holder.status.text = m.statusText
        holder.status.typeface = palette.typefaceBold
        holder.status.setTextColor(if (isLive) palette.accent else palette.textSecondary)
        holder.status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * palette.fontScale)

        holder.home.text = m.homeTeam
        holder.home.typeface = palette.typefaceBold
        holder.home.setTextColor(palette.textPrimary)
        holder.home.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * palette.fontScale)

        holder.away.text = m.awayTeam
        holder.away.typeface = palette.typefaceBold
        holder.away.setTextColor(palette.textPrimary)
        holder.away.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * palette.fontScale)

        holder.score.text = if (m.state == "pre") "vs" else "${m.homeScore} - ${m.awayScore}"
        holder.score.typeface = palette.typefaceBold
        holder.score.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f * palette.fontScale)
        holder.score.setTextColor(if (isLive) palette.accentText else palette.textPrimary)
        holder.score.background = GradientDrawable().apply {
            cornerRadius = 8f * density
            setColor(
                if (isLive) palette.accent
                else ColorUtils.setAlphaComponent(palette.border, if (palette.isEInkMax) 35 else 90)
            )
            if (palette.isEInkMax) setStroke(palette.strokeWidthPx, palette.border)
        }

        holder.itemView.setOnClickListener { onOpenMatch(m) }
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<SportMatch>, newPalette: Palette) {
        items = newItems
        palette = newPalette
        notifyDataSetChanged()
    }
}
