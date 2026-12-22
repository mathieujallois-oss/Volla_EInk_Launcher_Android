package org.einklauncher.home.tarot

import org.einklauncher.home.R

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class JournalAdapter(
    private var items: List<SavedReading>,
    private val onOpen: (SavedReading) -> Unit,
    private val onDelete: (SavedReading) -> Unit
) : RecyclerView.Adapter<JournalAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tvSpread: TextView = v.findViewById(R.id.tvJournalSpread)
        val tvDate: TextView = v.findViewById(R.id.tvJournalDate)
        val tvQuestion: TextView = v.findViewById(R.id.tvJournalQuestion)
        val tvCards: TextView = v.findViewById(R.id.tvJournalCards)
        val btnDelete: TextView = v.findViewById(R.id.btnDeleteJournal)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_journal_entry, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = items[position]
        holder.tvSpread.text = r.spreadName
        holder.tvDate.text = r.dateStr
        holder.tvQuestion.text = if (r.question.isBlank()) "Tirage silencieux" else "« ${r.question} »"
        holder.tvCards.text = r.cardsSummary
        holder.itemView.setOnClickListener { onOpen(r) }
        holder.btnDelete.setOnClickListener { onDelete(r) }
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<SavedReading>) {
        items = newItems
        notifyDataSetChanged()
    }
}
