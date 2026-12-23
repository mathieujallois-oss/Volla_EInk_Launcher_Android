package org.einklauncher.home

import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class CollectionAdapter(
    private var palette: Palette,
    private val onHeaderClick: (String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        const val TYPE_HEADER = 0
        const val TYPE_ITEM = 1
    }

    private var rows: List<CollectionListRow> = emptyList()

    class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        val letter: TextView = v.findViewById(R.id.tvWpLetter)
        val line: View = v.findViewById(R.id.wpHeaderLine)
    }

    class ItemVH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.collRowRoot)
        val title: TextView = v.findViewById(R.id.tvCollTitle)
        val sub: TextView = v.findViewById(R.id.tvCollSub)
        val act1: TextView = v.findViewById(R.id.btnCollAction1)
        val act2: TextView = v.findViewById(R.id.btnCollAction2)
    }

    fun update(newRows: List<CollectionListRow>, newPalette: Palette) {
        rows = newRows
        palette = newPalette
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return when (rows[position]) {
            is CollectionListRow.LetterHeader -> TYPE_HEADER
            is CollectionListRow.Item -> TYPE_ITEM
        }
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderVH(inf.inflate(R.layout.item_wp_letter_header, parent, false))
        } else {
            ItemVH(inf.inflate(R.layout.item_collection_row, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is CollectionListRow.LetterHeader -> {
                val h = holder as HeaderVH
                h.letter.text = row.letter
                h.letter.typeface = palette.typefaceBold
                h.letter.setTextColor(palette.accentText)
                h.letter.background = GradientDrawable().apply {
                    cornerRadius = 8f * h.itemView.resources.displayMetrics.density
                    setColor(palette.accent)
                }
                h.line.setBackgroundColor(palette.border)
                h.itemView.setOnClickListener { onHeaderClick(row.letter) }
            }
            is CollectionListRow.Item -> {
                val h = holder as ItemVH
                val d = h.itemView.resources.displayMetrics.density
                h.root.background = GradientDrawable().apply {
                    cornerRadius = 10f * d
                    setColor(palette.surface)
                    if (!palette.flatUi && palette.strokeWidthPx > 0) {
                        setStroke(palette.strokeWidthPx, palette.border)
                    }
                }
                h.title.text = row.title
                h.title.typeface = palette.typefaceBold
                h.title.setTextColor(palette.textPrimary)
                h.title.letterSpacing = palette.letterSpacingExtra
                h.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.TITLE * palette.fontScale)

                if (!row.subtitle.isNullOrBlank()) {
                    h.sub.visibility = View.VISIBLE
                    h.sub.text = row.subtitle
                    h.sub.typeface = palette.typeface
                    h.sub.setTextColor(palette.textSecondary)
                    h.sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.META * palette.fontScale)
                } else {
                    h.sub.visibility = View.GONE
                }

                bindActionBtn(h.act1, row.action1Label, row.onAction1, true)
                bindActionBtn(h.act2, row.action2Label, row.onAction2, false)

                h.root.setOnClickListener { row.onRowClick?.invoke() }
            }
        }
    }

    private fun bindActionBtn(tv: TextView, label: String?, action: (() -> Unit)?, primary: Boolean) {
        if (label.isNullOrBlank() || action == null) {
            tv.visibility = View.GONE
            return
        }
        val d = tv.resources.displayMetrics.density
        tv.visibility = View.VISIBLE
        tv.text = label
        tv.typeface = palette.typefaceBold
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, TypeScale.CONTROL * palette.fontScale)
        tv.setTextColor(if (primary) palette.accentText else palette.textPrimary)
        tv.background = GradientDrawable().apply {
            cornerRadius = 8f * d
            setColor(if (primary) palette.accent else palette.bg)
            if (!primary && !palette.flatUi) setStroke(palette.strokeWidthPx.coerceAtLeast(1), palette.border)
        }
        tv.setOnClickListener { action.invoke() }
    }
}
