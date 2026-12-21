package com.volla.einklauncher

import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class EpubParagraphAdapter(
    private var palette: Palette,
    private val onTapParagraph: (Int) -> Unit
) : RecyclerView.Adapter<EpubParagraphAdapter.VH>() {

    private var paragraphs: List<String> = emptyList()
    private var activeIndex: Int = -1

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tv: TextView = v.findViewById(R.id.tvParagraph)
    }

    fun update(newParagraphs: List<String>, newActiveIndex: Int, newPalette: Palette) {
        paragraphs = newParagraphs
        activeIndex = newActiveIndex
        palette = newPalette
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = paragraphs.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_epub_paragraph, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val tv = holder.tv
        val isActive = position == activeIndex
        tv.text = paragraphs[position]
        tv.typeface = if (isActive) palette.typefaceBold else palette.typeface
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * palette.fontScale)
        tv.letterSpacing = palette.letterSpacingExtra
        if (isActive) {
            tv.setTextColor(palette.accentText)
            tv.background = GradientDrawable().apply {
                cornerRadius = 8f * tv.resources.displayMetrics.density
                setColor(palette.accent)
            }
        } else {
            tv.setTextColor(palette.textPrimary)
            tv.background = null
        }
        tv.setOnClickListener { onTapParagraph(position) }
    }
}
