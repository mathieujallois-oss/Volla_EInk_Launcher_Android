package com.volla.einklauncher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class AppGridPagerAdapter(
    private var palette: Palette,
    private val onClick: (AppItem) -> Unit,
    private val onLongClick: (AppItem) -> Unit
) : RecyclerView.Adapter<AppGridPagerAdapter.PageVH>() {

    private var pages: List<List<AppItem>> = emptyList()
    private var columns: Int = 4
    private var showIcons: Boolean = true
    private var pinnedRedKeys: Set<String> = emptySet()
    private var pinnedSecondKeys: Set<String> = emptySet()

    class PageVH(v: View) : RecyclerView.ViewHolder(v) {
        val rv: RecyclerView = v.findViewById(R.id.rvPageApps)
    }

    fun update(
        apps: List<AppItem>,
        cols: Int,
        rows: Int,
        newPalette: Palette,
        newPinnedRed: Set<String>,
        newPinnedSecond: Set<String>,
        newShowIcons: Boolean
    ) {
        columns = cols.coerceIn(3, 5)
        val perPage = (columns * rows.coerceIn(4, 6)).coerceAtLeast(12)
        pages = if (apps.isEmpty()) listOf(emptyList()) else apps.chunked(perPage)
        palette = newPalette
        pinnedRedKeys = newPinnedRed
        pinnedSecondKeys = newPinnedSecond
        showIcons = newShowIcons
        notifyDataSetChanged()
    }

    fun pageCount(): Int = pages.size

    override fun getItemCount(): Int = pages.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageVH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app_page, parent, false)
        return PageVH(v)
    }

    override fun onBindViewHolder(holder: PageVH, position: Int) {
        holder.rv.layoutManager = GridLayoutManager(holder.itemView.context, columns)
        val pageAdapter = AppListAdapter(
            palette = palette,
            onClick = onClick,
            onLongClick = onLongClick,
            onHeaderClick = {}
        )
        val pageRows = pages[position].map { AppListRow.AppEntry(it) }
        pageAdapter.update(
            newRows = pageRows,
            newPalette = palette,
            newPinnedRed = pinnedRedKeys,
            newPinnedSecond = pinnedSecondKeys,
            newShowIcons = showIcons,
            newGridMode = true
        )
        holder.rv.adapter = pageAdapter
    }
}
