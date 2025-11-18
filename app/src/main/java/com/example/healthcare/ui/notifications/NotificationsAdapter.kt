package com.example.healthcare.ui.notifications

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.healthcare.R

data class NotificationItem(
    val id: String,            // stable ID for persistence (raw log line)
    val title: String,
    val message: String,
    val meta: String,          // date/time or status
    var isRead: Boolean
)

class NotificationsAdapter(
    private var items: List<NotificationItem>,
    private val onItemClick: (NotificationItem) -> Unit,
    private val onItemDelete: (NotificationItem) -> Unit
) : RecyclerView.Adapter<NotificationsAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.notifyTitle)
        val message: TextView = v.findViewById(R.id.notifyMessage)
        val date: TextView = v.findViewById(R.id.notifyDate)
        val dot: View = v.findViewById(R.id.notifyDot)
        val delete: View? = v.findViewById(R.id.notifyDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_notification, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.title.text = item.title
        holder.message.text = item.message
        holder.date.text = item.meta
        holder.dot.visibility = if (item.isRead) View.INVISIBLE else View.VISIBLE
        // Change background to ash when read
        (holder.itemView as? androidx.cardview.widget.CardView)?.setCardBackgroundColor(
            holder.itemView.context.getColor(if (item.isRead) R.color.ash_light else android.R.color.white)
        )
        holder.itemView.setOnClickListener { onItemClick(item) }
        holder.delete?.setOnClickListener { onItemDelete(item) }
    }

    fun submit(list: List<NotificationItem>) {
        items = list
        notifyDataSetChanged()
    }

    fun updateItemRead(id: String, isRead: Boolean) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx != -1) {
            (items[idx]).isRead = isRead
            notifyItemChanged(idx)
        }
    }
}

