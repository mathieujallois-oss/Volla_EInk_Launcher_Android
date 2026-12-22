package org.einklauncher.home.tarot

import org.einklauncher.home.R

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class GrimoireAdapter(
    private var cards: List<TarotCard>,
    private val onClick: (TarotCard) -> Unit
) : RecyclerView.Adapter<GrimoireAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val preview: ItoTarotCardView = v.findViewById(R.id.cardPreview)
        val label: TextView = v.findViewById(R.id.tvCardLabel)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_grimoire_card, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val c = cards[position]
        holder.preview.card = c
        holder.preview.faceUp = true
        holder.preview.reversed = false
        holder.preview.compactMode = true
        holder.label.text = if (c.roman.isNotEmpty()) "${c.roman} · ${c.name}" else c.name
        holder.itemView.setOnClickListener { onClick(c) }
    }

    override fun getItemCount(): Int = cards.size

    fun update(newCards: List<TarotCard>) {
        cards = newCards
        notifyDataSetChanged()
    }
}
