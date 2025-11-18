package com.example.healthcare.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.healthcare.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WeekDayAdapter(
    private val days: List<Date>,
    private var selected: Int,
    private val onSelect: (position: Int, date: Date) -> Unit
) : RecyclerView.Adapter<WeekDayAdapter.VH>() {

    private val nameFmt = SimpleDateFormat("EEE", Locale.getDefault())
    private val numFmt = SimpleDateFormat("d", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_week_day, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = days.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val date = days[position]
        holder.bind(nameFmt.format(date), numFmt.format(date), position == selected)
        holder.itemView.setOnClickListener {
            if (selected != position) {
                val old = selected
                selected = position
                notifyItemChanged(old)
                notifyItemChanged(selected)
            }
            onSelect(position, date)
        }
    }

    inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val name: TextView = itemView.findViewById(R.id.dayName)
        private val num: TextView = itemView.findViewById(R.id.dayNumber)
        fun bind(dayName: String, dayNum: String, isSelected: Boolean) {
            name.text = dayName
            num.text = dayNum
            itemView.isSelected = isSelected
        }
    }
}
