package com.example.healthcare.ui.mood

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.healthcare.R
import com.example.healthcare.data.model.Mood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MoodEntryAdapter(
    private val onDelete: (Mood) -> Unit
) : RecyclerView.Adapter<MoodEntryAdapter.VH>() {

    private val items = mutableListOf<Mood>()
    private val dateTimeFmt = SimpleDateFormat("yyyy-MM-dd 'at' hh:mm a", Locale.getDefault())

    fun submitList(list: List<Mood>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_mood_entry, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val emoji: TextView = itemView.findViewById(R.id.moodEmoji)
        private val moodLabel: TextView? = itemView.findViewById(R.id.moodLabelChip)
        private val dateText: TextView? = itemView.findViewById(R.id.moodDate)
        private val note: TextView = itemView.findViewById(R.id.moodNote)
        private val btnDelete: android.widget.ImageButton? = itemView.findViewById(R.id.btnDelete)
        fun bind(m: Mood) {
            dateText?.text = dateTimeFmt.format(Date(m.timestamp))
            emoji.text = emojiFor(m.mood)
            moodLabel?.text = displayLabelFor(m.mood)
            note.text = m.note.ifBlank { "" }
            btnDelete?.setOnClickListener { onDelete(m) }
        }
    }
}

private fun emojiFor(mood: String): String {
    val up = mood.uppercase(Locale.getDefault())
    if (up.startsWith("OTHER:")) {
        // extract the part after OTHER:
        val idx = mood.indexOf(":")
        if (idx >= 0 && idx + 1 < mood.length) {
            return mood.substring(idx + 1)
        }
    }
    return when (up) {
        "HAPPY" -> "😊"
        "NEUTRAL" -> "😐"
        "SAD" -> "😞"
        "ANGRY" -> "😠"
        "TIRED" -> "😴"
        "ANXIOUS" -> "😰"
        "CALM" -> "😊"
        "LOVED" -> "🥰"
        "THOUGHTFUL" -> "🤔"
        "EXCITED" -> "🤩"
        "CONFIDENT" -> "😎"
        else -> "🙂"
    }
}

private fun displayLabelFor(mood: String): String {
    val up = mood.uppercase(Locale.getDefault())
    return when {
        up.startsWith("OTHER:") -> "Other"
        else -> mood.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }
}

