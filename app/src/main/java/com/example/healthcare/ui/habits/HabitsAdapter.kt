package com.example.healthcare.ui.habits

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.healthcare.R
import com.example.healthcare.data.model.Habit
import com.google.android.material.button.MaterialButton
import android.content.res.ColorStateList

class HabitsAdapter(
    private val onHabitChecked: (Habit, Boolean) -> Unit,
    private val onEdit: (Habit) -> Unit = {}, // no-op; edit removed from row UI
    private val onDelete: (Habit) -> Unit = {},
    private val showActions: Boolean = true, // pills + delete on Habits screen
    private val backgroundColorRes: Int? = null
) : ListAdapter<Habit, HabitsAdapter.HabitViewHolder>(HabitDiffCallback()) {

    private var habits: List<Habit> = emptyList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HabitViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_habit, parent, false)
        return HabitViewHolder(view, onHabitChecked, onEdit, onDelete, showActions, backgroundColorRes)
    }

    override fun onBindViewHolder(holder: HabitViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    fun updateHabits(newHabits: List<Habit>) {
        habits = newHabits
        submitList(habits)
    }

    inner class HabitViewHolder(
        itemView: View,
        private val onHabitChecked: (Habit, Boolean) -> Unit,
        private val onEdit: (Habit) -> Unit,
        private val onDelete: (Habit) -> Unit,
        private val showActions: Boolean,
        private val backgroundColorRes: Int?
    ) : RecyclerView.ViewHolder(itemView) {
        
        private val titleText: TextView = itemView.findViewById(R.id.habitTitle)
        private val descriptionText: TextView = itemView.findViewById(R.id.habitDescription)
        private val btnPending: MaterialButton? = itemView.findViewById(R.id.btnPendingPill)
        private val btnComplete: MaterialButton? = itemView.findViewById(R.id.btnCompletePill)
        private val btnEdit: ImageButton? = itemView.findViewById(R.id.btnEdit)
        private val btnDelete: ImageButton? = itemView.findViewById(R.id.btnDelete)
        private val actionsBar: LinearLayout? = itemView.findViewById(R.id.habitActions)
        private val card: CardView? = itemView as? CardView
        
        fun bind(habit: Habit) {
            titleText.text = habit.title
            
            if (!habit.description.isNullOrEmpty()) {
                descriptionText.text = habit.description
                descriptionText.visibility = View.VISIBLE
            } else {
                descriptionText.visibility = View.GONE
            }

            // Update card background if requested
            backgroundColorRes?.let { colorRes ->
                val color = ContextCompat.getColor(itemView.context, colorRes)
                card?.setCardBackgroundColor(color)
            }

            // Style pills: active = blush pink bg; inactive = white bg.
            fun stylePills(isCompleted: Boolean) {
                val ctx = itemView.context
                val blush = ContextCompat.getColor(ctx, R.color.brand_green)
                val white = ContextCompat.getColor(ctx, android.R.color.white)

                btnPending?.backgroundTintList = ColorStateList.valueOf(if (isCompleted) white else blush)
                btnComplete?.backgroundTintList = ColorStateList.valueOf(if (isCompleted) blush else white)
                // Text colors are set in XML: Pending red, Complete green
            }

            stylePills(habit.isCompleted)

            btnPending?.setOnClickListener { onHabitChecked(habit, false) }
            btnComplete?.setOnClickListener { onHabitChecked(habit, true) }

            // Actions visibility (edit/delete)
            val actionsVisibility = if (showActions) View.VISIBLE else View.GONE
            actionsBar?.visibility = actionsVisibility
            btnEdit?.visibility = actionsVisibility
            btnDelete?.visibility = actionsVisibility

            btnEdit?.setOnClickListener { onEdit(habit) }
            btnDelete?.setOnClickListener { onDelete(habit) }
        }
    }
}

class HabitDiffCallback : DiffUtil.ItemCallback<Habit>() {
    override fun areItemsTheSame(oldItem: Habit, newItem: Habit): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Habit, newItem: Habit): Boolean {
        return oldItem == newItem
    }
}

