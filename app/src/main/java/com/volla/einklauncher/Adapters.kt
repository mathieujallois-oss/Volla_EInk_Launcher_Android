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
    private var items: List<SpringboardAction>,
    private var palette: Palette
) : RecyclerView.Adapter<SpringboardAdapter.VH>() {

    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.actionRowRoot)
        val icon: ImageView = v.findViewById(R.id.ivActionIcon)
        val glyph: TextView = v.findViewById(R.id.tvActionGlyph)
        val title: TextView = v.findViewById(R.id.tvActionTitle)
        val sub: TextView = v.findViewById(R.id.tvActionSub)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_springboard_action, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.root.background = GradientDrawable().apply {
            cornerRadius = 14f
            setColor(palette.surface)
            setStroke(palette.strokeWidthPx, palette.border)
        }
        if (item.icon != null) {
            holder.icon.visibility = View.VISIBLE
            holder.glyph.visibility = View.GONE
            holder.icon.setImageDrawable(item.icon)
            holder.icon.colorFilter = if (palette.isEInkMax) grayscaleFilter else null
        } else {
            holder.icon.visibility = View.GONE
            holder.glyph.visibility = View.VISIBLE
            holder.glyph.text = item.glyph
            holder.glyph.setTextColor(palette.accent)
        }
        holder.title.text = item.title
        holder.title.setTextColor(palette.textPrimary)
        holder.title.typeface = palette.typefaceBold
        holder.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f * palette.fontScale)

        holder.sub.text = item.subtitle
        holder.sub.setTextColor(palette.textMuted)
        holder.sub.typeface = palette.typeface
        holder.sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f * palette.fontScale)

        holder.itemView.setOnClickListener { item.onExecute() }
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<SpringboardAction>, newPalette: Palette) {
        items = newItems
        palette = newPalette
        notifyDataSetChanged()
    }
}

sealed class AppListRow {
    data class LetterHeader(val letter: String) : AppListRow()
    data class AppEntry(val app: AppItem) : AppListRow()
}

class AppListAdapter(
    private var rows: List<AppListRow>,
    private var pinnedKeys: Set<String>,
    private var palette: Palette,
    private val onHeaderClick: (String) -> Unit,
    private val onClick: (AppItem) -> Unit,
    private val onLongClick: (AppItem) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_APP = 1
    }

    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        val letter: TextView = v.findViewById(R.id.tvWpLetter)
        val line: View = v.findViewById(R.id.wpHeaderLine)
    }

    class AppVH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.appRowRoot)
        val icon: ImageView = v.findViewById(R.id.ivAppIcon)
        val name: TextView = v.findViewById(R.id.tvAppName)
        val tag: TextView = v.findViewById(R.id.tvAppTag)
    }

    override fun getItemViewType(position: Int): Int =
        if (rows[position] is AppListRow.LetterHeader) TYPE_HEADER else TYPE_APP

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderVH(inf.inflate(R.layout.item_wp_letter_header, parent, false))
        } else {
            AppVH(inf.inflate(R.layout.item_app_row, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is AppListRow.LetterHeader -> {
                val h = holder as HeaderVH
                h.letter.text = row.letter
                h.letter.typeface = palette.typefaceBold
                h.letter.setTextColor(palette.accentText)
                h.letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * palette.fontScale)
                h.letter.background = GradientDrawable().apply {
                    cornerRadius = 6f
                    setColor(palette.accent)
                }
                h.line.setBackgroundColor(palette.border)
                h.itemView.setOnClickListener { onHeaderClick(row.letter) }
            }
            is AppListRow.AppEntry -> {
                val h = holder as AppVH
                val app = row.app
                h.root.background = GradientDrawable().apply {
                    cornerRadius = 12f
                    setColor(palette.surface)
                    setStroke(palette.strokeWidthPx, palette.border)
                }
                h.icon.setImageDrawable(app.icon)
                h.icon.colorFilter = if (palette.isEInkMax) grayscaleFilter else null
                h.name.text = app.label
                h.name.setTextColor(palette.textPrimary)
                h.name.typeface = palette.typeface
                h.name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * palette.fontScale)

                val isPinned = pinnedKeys.contains(app.uniqueKey())
                val tagText = when {
                    app.isWorkProfile && isPinned -> "PRO • ●"
                    app.isWorkProfile -> "PRO"
                    isPinned -> "●"
                    else -> ""
                }
                if (tagText.isNotEmpty()) {
                    h.tag.visibility = View.VISIBLE
                    h.tag.text = tagText
                    h.tag.setTextColor(palette.accent)
                    h.tag.typeface = palette.typefaceBold
                } else {
                    h.tag.visibility = View.GONE
                }
                h.itemView.setOnClickListener { onClick(app) }
                h.itemView.setOnLongClickListener {
                    onLongClick(app)
                    true
                }
            }
        }
    }

    override fun getItemCount(): Int = rows.size

    fun update(newRows: List<AppListRow>, newPinned: Set<String>, newPalette: Palette) {
        rows = newRows
        pinnedKeys = newPinned
        palette = newPalette
        notifyDataSetChanged()
    }
}

sealed class CollectionListRow {
    data class LetterHeader(val letter: String) : CollectionListRow()
    data class Item(
        val title: String,
        val subtitle: String,
        val onRowClick: (() -> Unit)? = null,
        val action1Label: String? = null,
        val onAction1: (() -> Unit)? = null,
        val action2Label: String? = null,
        val onAction2: (() -> Unit)? = null
    ) : CollectionListRow()
}

class CollectionAdapter(
    private var rows: List<CollectionListRow>,
    private var palette: Palette,
    private val onHeaderClick: (String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ITEM = 1
    }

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

    override fun getItemViewType(position: Int): Int =
        if (rows[position] is CollectionListRow.LetterHeader) TYPE_HEADER else TYPE_ITEM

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
                h.letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * palette.fontScale)
                h.letter.background = GradientDrawable().apply {
                    cornerRadius = 6f
                    setColor(palette.accent)
                }
                h.line.setBackgroundColor(palette.border)
                h.itemView.setOnClickListener { onHeaderClick(row.letter) }
            }
            is CollectionListRow.Item -> {
                val h = holder as ItemVH
                h.root.background = GradientDrawable().apply {
                    cornerRadius = 14f
                    setColor(palette.surface)
                    setStroke(palette.strokeWidthPx, palette.border)
                }
                h.title.text = row.title
                h.title.setTextColor(palette.textPrimary)
                h.title.typeface = palette.typefaceBold
                h.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f * palette.fontScale)

                h.sub.text = row.subtitle
                h.sub.setTextColor(palette.textMuted)
                h.sub.typeface = palette.typeface
                h.sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * palette.fontScale)

                if (row.onRowClick != null) {
                    h.itemView.setOnClickListener { row.onRowClick.invoke() }
                } else {
                    h.itemView.setOnClickListener(null)
                }
                bindActionBtn(h.act1, row.action1Label, row.onAction1)
                bindActionBtn(h.act2, row.action2Label, row.onAction2)
            }
        }
    }

    private fun bindActionBtn(tv: TextView, label: String?, click: (() -> Unit)?) {
        if (label != null && click != null) {
            tv.visibility = View.VISIBLE
            tv.text = label
            tv.setTextColor(palette.textPrimary)
            tv.background = GradientDrawable().apply {
                cornerRadius = 10f
                setColor(palette.bg)
                setStroke(palette.strokeWidthPx, palette.border)
            }
            tv.setOnClickListener { click() }
        } else {
            tv.visibility = View.GONE
            tv.setOnClickListener(null)
        }
    }

    override fun getItemCount(): Int = rows.size

    fun update(newRows: List<CollectionListRow>, newPalette: Palette) {
        rows = newRows
        palette = newPalette
        notifyDataSetChanged()
    }
}

class EpubParagraphAdapter(
    private var paragraphs: List<String>,
    private var activeIndex: Int,
    private var palette: Palette,
    private val onTapParagraph: (Int) -> Unit
) : RecyclerView.Adapter<EpubParagraphAdapter.VH>() {

    class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_epub_paragraph, parent, false) as TextView
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val isActive = position == activeIndex
        holder.tv.text = paragraphs[position]
        holder.tv.typeface = if (isActive) palette.typefaceBold else palette.typeface
        holder.tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f * palette.fontScale)

        if (isActive) {
            holder.tv.setTextColor(palette.accentText)
            holder.tv.background = GradientDrawable().apply {
                cornerRadius = 10f
                setColor(palette.accent)
            }
        } else {
            holder.tv.setTextColor(palette.textPrimary)
            holder.tv.background = null
        }
        holder.tv.setOnClickListener { onTapParagraph(position) }
    }

    override fun getItemCount(): Int = paragraphs.size

    fun update(newParagraphs: List<String>, newActive: Int, newPalette: Palette) {
        paragraphs = newParagraphs
        activeIndex = newActive
        palette = newPalette
        notifyDataSetChanged()
    }
}
