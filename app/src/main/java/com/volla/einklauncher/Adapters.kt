package com.volla.einklauncher

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.GradientDrawable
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

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.actionRowRoot)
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
            cornerRadius = 16f
            setColor(palette.surface)
            setStroke(palette.strokeWidthPx, palette.border)
        }
        holder.glyph.text = item.glyph
        holder.glyph.setTextColor(palette.accent)
        holder.title.text = item.title
        holder.title.setTextColor(palette.textPrimary)
        holder.sub.text = item.subtitle
        holder.sub.setTextColor(palette.textMuted)
        holder.itemView.setOnClickListener { item.onExecute() }
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<SpringboardAction>, newPalette: Palette) {
        items = newItems
        palette = newPalette
        notifyDataSetChanged()
    }
}

class AppListAdapter(
    private var items: List<AppItem>,
    private var pinnedKeys: Set<String>,
    private var palette: Palette,
    private val onClick: (AppItem) -> Unit,
    private val onLongClick: (AppItem) -> Unit
) : RecyclerView.Adapter<AppListAdapter.VH>() {

    private val grayscaleFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.appRowRoot)
        val icon: ImageView = v.findViewById(R.id.ivAppIcon)
        val name: TextView = v.findViewById(R.id.tvAppName)
        val tag: TextView = v.findViewById(R.id.tvAppTag)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app_row, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val app = items[position]
        holder.root.background = GradientDrawable().apply {
            cornerRadius = 12f
            setColor(palette.surface)
            setStroke(palette.strokeWidthPx, palette.border)
        }
        holder.icon.setImageDrawable(app.icon)
        holder.icon.colorFilter = if (palette.isEInkMax) grayscaleFilter else null
        holder.name.text = app.label
        holder.name.setTextColor(palette.textPrimary)

        val isPinned = pinnedKeys.contains(app.uniqueKey())
        val tagText = when {
            app.isWorkProfile && isPinned -> "PRO • ●"
            app.isWorkProfile -> "PRO"
            isPinned -> "●"
            else -> ""
        }
        if (tagText.isNotEmpty()) {
            holder.tag.visibility = View.VISIBLE
            holder.tag.text = tagText
            holder.tag.setTextColor(palette.accent)
        } else {
            holder.tag.visibility = View.GONE
        }

        holder.itemView.setOnClickListener { onClick(app) }
        holder.itemView.setOnLongClickListener {
            onLongClick(app)
            true
        }
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<AppItem>, newPinned: Set<String>, newPalette: Palette) {
        items = newItems
        pinnedKeys = newPinned
        palette = newPalette
        notifyDataSetChanged()
    }
}

data class CollectionRowModel(
    val title: String,
    val subtitle: String,
    val onRowClick: (() -> Unit)? = null,
    val action1Label: String? = null,
    val onAction1: (() -> Unit)? = null,
    val action2Label: String? = null,
    val onAction2: (() -> Unit)? = null
)

class CollectionAdapter(
    private var items: List<CollectionRowModel>,
    private var palette: Palette
) : RecyclerView.Adapter<CollectionAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.collRowRoot)
        val title: TextView = v.findViewById(R.id.tvCollTitle)
        val sub: TextView = v.findViewById(R.id.tvCollSub)
        val act1: TextView = v.findViewById(R.id.btnCollAction1)
        val act2: TextView = v.findViewById(R.id.btnCollAction2)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_collection_row, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        holder.root.background = GradientDrawable().apply {
            cornerRadius = 14f
            setColor(palette.surface)
            setStroke(palette.strokeWidthPx, palette.border)
        }
        holder.title.text = m.title
        holder.title.setTextColor(palette.textPrimary)
        holder.sub.text = m.subtitle
        holder.sub.setTextColor(palette.textMuted)

        if (m.onRowClick != null) {
            holder.itemView.setOnClickListener { m.onRowClick.invoke() }
        } else {
            holder.itemView.setOnClickListener(null)
        }

        bindActionBtn(holder.act1, m.action1Label, m.onAction1)
        bindActionBtn(holder.act2, m.action2Label, m.onAction2)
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

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<CollectionRowModel>, newPalette: Palette) {
        items = newItems
        palette = newPalette
        notifyDataSetChanged()
    }
}
