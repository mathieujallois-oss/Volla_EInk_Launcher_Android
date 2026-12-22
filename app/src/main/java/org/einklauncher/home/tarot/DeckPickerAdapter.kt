package org.einklauncher.home.tarot

import org.einklauncher.home.R

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

class DeckPickerAdapter(
    private var cards: List<TarotCard>,
    private val pickedIds: Set<Int>,
    private val onPick: (TarotCard) -> Unit
) : RecyclerView.Adapter<DeckPickerAdapter.VH>() {

    class VH(val cardView: ItoTarotCardView) : RecyclerView.ViewHolder(cardView)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val density = parent.context.resources.displayMetrics.density
        val v = ItoTarotCardView(parent.context).apply {
            layoutParams = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (108 * density).toInt()
            ).apply {
                val m = (4 * density).toInt()
                setMargins(m, m, m, m)
            }
            faceUp = false
            compactMode = true
        }
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val c = cards[position]
        val isPicked = pickedIds.contains(c.id)
        holder.cardView.card = c
        holder.cardView.faceUp = false
        holder.cardView.alpha = if (isPicked) 0.18f else 1f
        holder.cardView.isEnabled = !isPicked
        holder.cardView.setOnClickListener {
            if (!isPicked) onPick(c)
        }
    }

    override fun getItemCount(): Int = cards.size

    fun update(newCards: List<TarotCard>) {
        cards = newCards
        notifyDataSetChanged()
    }
}
