package org.einklauncher.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class AppGridPagerAdapter(
    private var palette: Palette,
    private val onClick: (AppItem) -> Unit,
    private val onLongClick: (AppItem) -> Unit,
    private val onDropOn: (AppItem, AppItem) -> Unit = { _, _ -> },
    private val onScroll: ((Int, Boolean) -> Unit)? = null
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
        columns = cols.coerceIn(3, 6)
        val perPage = (columns * rows.coerceIn(4, 8)).coerceAtLeast(12)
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
        holder.rv.layoutManager = object : GridLayoutManager(holder.itemView.context, columns) {
            override fun canScrollVertically(): Boolean = false
        }
        holder.rv.isNestedScrollingEnabled = false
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
        if (holder.rv.tag != "chrome-scroll") {
            holder.rv.tag = "chrome-scroll"
            holder.rv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    onScroll?.invoke(dy, !rv.canScrollVertically(-1))
                }
            })
        }
        // Façon iOS : glisser une icône sur une autre crée un dossier.
        val pageApps = pages[position]
        var dragFrom = -1
        var dragTo = -1
        val helper = androidx.recyclerview.widget.ItemTouchHelper(
            object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
                androidx.recyclerview.widget.ItemTouchHelper.UP or
                    androidx.recyclerview.widget.ItemTouchHelper.DOWN or
                    androidx.recyclerview.widget.ItemTouchHelper.LEFT or
                    androidx.recyclerview.widget.ItemTouchHelper.RIGHT, 0
            ) {
                override fun onMove(
                    rv: RecyclerView,
                    vh: RecyclerView.ViewHolder,
                    target: RecyclerView.ViewHolder
                ): Boolean {
                    if (dragFrom < 0) dragFrom = vh.bindingAdapterPosition
                    dragTo = target.bindingAdapterPosition
                    pageAdapter.notifyItemMoved(vh.bindingAdapterPosition, target.bindingAdapterPosition)
                    return true
                }
                override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {}
                override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                    super.clearView(rv, vh)
                    if (dragFrom in pageApps.indices && dragTo in pageApps.indices && dragFrom != dragTo) {
                        onDropOn(pageApps[dragFrom], pageApps[dragTo])
                    }
                    dragFrom = -1; dragTo = -1
                }
            })
        helper.attachToRecyclerView(holder.rv)
    }
}
