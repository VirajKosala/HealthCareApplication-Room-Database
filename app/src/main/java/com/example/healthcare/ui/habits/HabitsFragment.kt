package com.example.healthcare.ui.habits

import android.app.TimePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthcare.R
import com.example.healthcare.data.model.Habit
import com.example.healthcare.ui.base.BaseFragment
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Calendar
import java.util.UUID
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.example.healthcare.data.repository.HealthRepository
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@AndroidEntryPoint
class HabitsFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_habits
    override val titleRes: Int = R.string.title_habits

    private lateinit var list: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: HabitsAdapter

    @Inject lateinit var healthRepository: HealthRepository
    private var currentHabits: List<Habit> = emptyList()

    // No filter in new UI; we show summary counts and list all habits

    // Permission handling for notifications (Android 13+)
    private var pendingShowHabitNotif: Boolean = false
    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingShowHabitNotif) {
            showHabitReminderNotification(requireContext())
        }
        pendingShowHabitNotif = false
    }

    override fun onResume() {
        super.onResume()
        // Ensure the list and chart reflect the latest real data when returning
        refreshList()
        updateHabitsPieChart()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        list = view.findViewById(R.id.habitsList)
        adapter = HabitsAdapter(
            onHabitChecked = { habit, isChecked ->
                // Toggle completion
                val current = currentHabits.toMutableList()
                val idx = current.indexOfFirst { it.id == habit.id }
                if (idx >= 0) {
                    val updated = current[idx].copy(isCompleted = isChecked)
                    current[idx] = updated
                    viewLifecycleOwner.lifecycleScope.launch {
                        healthRepository.upsertHabits(current)
                    }
                }
            },
            onEdit = { habit -> showEditHabitDialog(habit) },
            onDelete = { habit -> confirmDelete(habit) }
        )
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        // No toggle buttons; summary card only

        // Observe habits from Room and render
        viewLifecycleOwner.lifecycleScope.launch {
            healthRepository.observeHabits().collectLatest { habits ->
                currentHabits = habits
                refreshList()
            }
        }

        view.findViewById<View>(R.id.addHabitButton)?.setOnClickListener {
            showAddHabitDialog()
        }
    }

    private fun refreshList() {
        val all = currentHabits
        val pending = all.count { !it.isCompleted }
        val completed = all.count { it.isCompleted }
        // update summary card texts
        view?.findViewById<TextView>(R.id.tvCompletedCount)?.text = "$completed Completed"
        view?.findViewById<TextView>(R.id.tvPendingCount)?.text = "$pending Pending"

        adapter.updateHabits(all)
        // Also refresh the pie chart
        updateHabitsPieChart()
    }

    // ----------------------
    // Habits completion Pie (today)
    // ----------------------
    private fun updateHabitsPieChart() {
        val root = view ?: return
        val chart = root.findViewById<com.github.mikephil.charting.charts.PieChart?>(R.id.habitsPieChart) ?: return

        val all = currentHabits
        val today = filterForToday(all)
        val total = today.size
        val completed = today.count { it.isCompleted || (it.targetCount > 0 && it.currentCount >= it.targetCount) }
        val pending = (total - completed).coerceAtLeast(0)

        val entries = mutableListOf<com.github.mikephil.charting.data.PieEntry>()
        val ctx = requireContext()
        if (total == 0) {
            // No data today: show a neutral slice without percent labels
            entries.add(com.github.mikephil.charting.data.PieEntry(1f, "No habits"))
            val set = com.github.mikephil.charting.data.PieDataSet(entries, "Today").apply {
                sliceSpace = 2f
                valueTextSize = 12f
                valueTextColor = android.graphics.Color.DKGRAY
                colors = mutableListOf(androidx.core.content.ContextCompat.getColor(ctx, android.R.color.darker_gray))
            }
            chart.data = com.github.mikephil.charting.data.PieData(set).apply { setDrawValues(false) }
            chart.setUsePercentValues(false)
            chart.centerText = "No habits today"
            chart.legend.isEnabled = false
        } else {
            entries.add(com.github.mikephil.charting.data.PieEntry(completed.toFloat(), "Completed"))
            entries.add(com.github.mikephil.charting.data.PieEntry(pending.toFloat(), "Pending"))
            val set = com.github.mikephil.charting.data.PieDataSet(entries, "Today").apply {
                sliceSpace = 2f
                valueTextSize = 12f
                valueTextColor = android.graphics.Color.BLACK
                colors = mutableListOf(
                    androidx.core.content.ContextCompat.getColor(ctx, R.color.colorSuccess),
                    androidx.core.content.ContextCompat.getColor(ctx, R.color.danger_red)
                )
            }
            chart.data = com.github.mikephil.charting.data.PieData(set).apply {
                setValueFormatter(com.github.mikephil.charting.formatter.PercentFormatter(chart))
            }
            chart.setUsePercentValues(true)
            val pctCompleted = if (total == 0) 0 else (completed * 100.0 / total).toInt()
            val pctPending = 100 - pctCompleted
            chart.centerText = "$pctCompleted%\nCompleted\n\n$pctPending%\nPending"
            chart.legend.isEnabled = true
        }

        chart.description = com.github.mikephil.charting.components.Description().apply { text = "" }
        chart.setDrawEntryLabels(true)
        chart.setEntryLabelColor(android.graphics.Color.BLACK)
        chart.holeRadius = 40f
        chart.transparentCircleRadius = 45f
        chart.invalidate()
    }

    private fun filterForToday(habits: List<Habit>): List<Habit> {
        val dayOfWeek = Calendar.getInstance(java.util.TimeZone.getDefault()).get(Calendar.DAY_OF_WEEK)
        val todayIdx = (dayOfWeek - 1) % 7 // 0=Sun..6=Sat
        return habits.filter { h -> h.repeatDays.isEmpty() || h.repeatDays.contains(todayIdx) }
    }

    private fun confirmDelete(habit: Habit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_habit_title)
            .setMessage(R.string.delete_habit_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete_habit_confirm) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    healthRepository.deleteHabitById(habit.id)
                }
            }
            .show()
    }

    private fun showEditHabitDialog(habit: Habit) {
        val ctx = requireContext()
        val green = ContextCompat.getColor(ctx, R.color.brand_green)
        val textColor = ContextCompat.getColor(ctx, android.R.color.black)
        val chipUnchecked = ContextCompat.getColor(ctx, android.R.color.darker_gray)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 16)
        }

        fun addOutlinedField(hint: String, inputType: Int = android.text.InputType.TYPE_CLASS_TEXT): Pair<TextInputLayout, TextInputEditText> {
            val til = TextInputLayout(ctx, null, com.google.android.material.R.attr.textInputStyle).apply {
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
                setBoxCornerRadii(16f, 16f, 16f, 16f)
                setBoxStrokeColor(green)
                hintTextColor = ColorStateList.valueOf(green)
            }
            val et = TextInputEditText(til.context).apply {
                this.hint = hint
                this.inputType = inputType
                setTextColor(textColor)
            }
            til.addView(et)
            container.addView(til)
            return til to et
        }

        val (nameTil, nameEt) = addOutlinedField("Habit name")
        nameEt.setText(habit.title)
        val (_, descEt) = addOutlinedField("Description (optional)")
        descEt.setText(habit.description)

        val alarmLabel = TextView(ctx).apply {
            text = "Alarm time"
            setTextColor(textColor)
            textSize = 14f
        }
        container.addView(alarmLabel)
        val alarmBtn = com.google.android.material.button.MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setTextColor(green)
            strokeColor = ColorStateList.valueOf(green)
            strokeWidth = 2
            cornerRadius = 16
            text = habit.reminderTimeMillis?.let { millis ->
                val minutes = (millis / 60_000L).toInt()
                String.format("%02d:%02d", minutes / 60, minutes % 60)
            } ?: "Set alarm time"
        }
        container.addView(alarmBtn)

        val repeatLabel = TextView(ctx).apply {
            text = "Repeat on"
            setTextColor(textColor)
            textSize = 14f
        }
        container.addView(repeatLabel)

        val days = listOf("S", "M", "T", "W", "T", "F", "S")
        val chipGroup = ChipGroup(ctx).apply { isSingleSelection = false }
        val chipBg = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green, 0xFFEFEFEF.toInt())
        )
        val chipStroke = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green, chipUnchecked)
        )
        val dayChips = days.mapIndexed { idx, d ->
            Chip(ctx).apply {
                text = d
                isCheckable = true
                chipBackgroundColor = chipBg
                chipStrokeWidth = 2f
                chipStrokeColor = chipStroke
                setTextColor(textColor)
                isChecked = habit.repeatDays.contains(idx)
                tag = idx
            }
        }
        dayChips.forEach { chipGroup.addView(it) }
        container.addView(chipGroup)

        // Additional Set Reminder button below Repeat on
        val setReminderBtnEdit = com.google.android.material.button.MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Set Reminder"
            setTextColor(ContextCompat.getColor(ctx, R.color.danger_red))
            strokeColor = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.brand_green))
            strokeWidth = 2
            cornerRadius = 16
            setBackgroundColor(ContextCompat.getColor(ctx, android.R.color.white))
        }
        container.addView(setReminderBtnEdit)

        val cal = Calendar.getInstance()
        var reminderMillis: Long? = habit.reminderTimeMillis
        alarmBtn.setOnClickListener {
            val presetHour: Int
            val presetMinute: Int
            if (reminderMillis != null) {
                val minutes = (reminderMillis!! / 60_000L).toInt()
                presetHour = minutes / 60
                presetMinute = minutes % 60
            } else {
                presetHour = cal.get(Calendar.HOUR_OF_DAY)
                presetMinute = cal.get(Calendar.MINUTE)
            }
            TimePickerDialog(ctx, { _, hourOfDay, minute ->
                reminderMillis = (hourOfDay * 60L + minute) * 60_000L
                alarmBtn.text = String.format("%02d:%02d", hourOfDay, minute)
            }, presetHour, presetMinute, true).show()
        }

        setReminderBtnEdit.setOnClickListener {
            // Android 13+ runtime permission
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val has = androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!has) {
                    pendingShowHabitNotif = true
                    requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    showHabitReminderNotification(ctx)
                }
            } else {
                showHabitReminderNotification(ctx)
            }
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Edit Habit")
            .setView(container)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(green)
            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(green)

            val btn = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            btn.setOnClickListener {
                val name = nameEt.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    nameTil.error = "Name is required"
                    return@setOnClickListener
                } else {
                    nameTil.error = null
                }
                val desc = descEt.text?.toString()?.trim().orEmpty()
                val repeats = dayChips.filter { it.isChecked }.map { it.tag as Int }
                val updated = habit.copy(
                    title = name,
                    description = desc,
                    repeatDays = repeats,
                    reminderTimeMillis = reminderMillis
                )
                val current = currentHabits.toMutableList()
                val idx = current.indexOfFirst { it.id == updated.id }
                if (idx >= 0) {
                    current[idx] = updated
                    viewLifecycleOwner.lifecycleScope.launch {
                        healthRepository.upsertHabits(current)
                    }
                }
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showAddHabitDialog() {
        val ctx = requireContext()
        val green = ContextCompat.getColor(ctx, R.color.brand_green)
        val textColor = ContextCompat.getColor(ctx, android.R.color.black)
        val chipUnchecked = ContextCompat.getColor(ctx, android.R.color.darker_gray)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 16)
        }

        fun addOutlinedField(hint: String, inputType: Int = android.text.InputType.TYPE_CLASS_TEXT): Pair<TextInputLayout, TextInputEditText> {
            val til = TextInputLayout(ctx, null, com.google.android.material.R.attr.textInputStyle).apply {
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
                setBoxCornerRadii(16f, 16f, 16f, 16f)
                setBoxStrokeColor(green)
                hintTextColor = ColorStateList.valueOf(green)
            }
            val et = TextInputEditText(til.context).apply {
                this.hint = hint
                this.inputType = inputType
                setTextColor(textColor)
            }
            til.addView(et)
            container.addView(til)
            return til to et
        }

        val (nameTil, nameEt) = addOutlinedField("Habit name")
        val (_, descEt) = addOutlinedField("Description (optional)")

        // Alarm time picker (replaces numeric target field)
        val alarmLabel = TextView(ctx).apply {
            text = "Alarm time"
            setTextColor(textColor)
            textSize = 14f
        }
        container.addView(alarmLabel)
        val alarmBtn = com.google.android.material.button.MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Set alarm time"
            setTextColor(green)
            strokeColor = ColorStateList.valueOf(green)
            strokeWidth = 2
            cornerRadius = 16
        }
        container.addView(alarmBtn)

        // Repeat on (styled chips)
        val repeatLabel = TextView(ctx).apply {
            text = "Repeat on"
            setTextColor(textColor)
            textSize = 14f
        }
        container.addView(repeatLabel)

        val days = listOf("S", "M", "T", "W", "T", "F", "S")
        val chipGroup = ChipGroup(ctx).apply { isSingleSelection = false }
        val chipBg = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green, 0xFFEFEFEF.toInt())
        )
        val chipStroke = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green, chipUnchecked)
        )
        val dayChips = days.mapIndexed { idx, d ->
            Chip(ctx).apply {
                text = d
                isCheckable = true
                chipBackgroundColor = chipBg
                chipStrokeWidth = 2f
                chipStrokeColor = chipStroke
                setTextColor(textColor)
                tag = idx // 0..6
            }
        }
        dayChips.forEach { chipGroup.addView(it) }
        container.addView(chipGroup)

        // Set Reminder button below Repeat on (Add dialog)
        val setReminderBtn = com.google.android.material.button.MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Set Reminder"
            setTextColor(ContextCompat.getColor(ctx, R.color.danger_red))
            strokeColor = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.brand_green))
            strokeWidth = 2
            cornerRadius = 16
            setBackgroundColor(ContextCompat.getColor(ctx, android.R.color.white))
        }
        container.addView(setReminderBtn)

        val cal = Calendar.getInstance()
        var reminderMillis: Long? = null
        alarmBtn.setOnClickListener {
            TimePickerDialog(ctx, { _, hourOfDay, minute ->
                reminderMillis = (hourOfDay * 60L + minute) * 60_000L
                alarmBtn.text = String.format("%02d:%02d", hourOfDay, minute)
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }

        setReminderBtn.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val has = androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!has) {
                    pendingShowHabitNotif = true
                    requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    showHabitReminderNotification(ctx)
                }
            } else {
                showHabitReminderNotification(ctx)
            }
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Add Habit")
            .setView(container)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            // Tint action buttons to green to match theme
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(green)
            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(green)

            val btn = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            btn.setOnClickListener {
                val name = nameEt.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    nameTil.error = "Name is required"
                    return@setOnClickListener
                } else {
                    nameTil.error = null
                }
                val desc = descEt.text?.toString()?.trim().orEmpty()
                val target = 1 // default when using a specific alarm time
                val repeats = dayChips.filter { it.isChecked }.map { it.tag as Int }
                val newHabit = Habit(
                    id = UUID.randomUUID().toString(),
                    title = name,
                    description = desc,
                    targetCount = target,
                    repeatDays = repeats,
                    reminderTimeMillis = reminderMillis
                )
                val current = currentHabits.toMutableList()
                current.add(0, newHabit)
                viewLifecycleOwner.lifecycleScope.launch {
                    healthRepository.upsertHabits(current)
                }
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showHabitReminderNotification(ctx: Context) {
        val channelId = "habit_reminders"
        ensureHabitChannel(ctx, channelId)

        val builder = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_water_drop)
            .setContentTitle("Habit reminder")
            .setContentText("We'll notify you about your habit.")
            .setAutoCancel(true)
            .setColor(ContextCompat.getColor(ctx, R.color.brand_green))

        with(NotificationManagerCompat.from(ctx)) {
            notify(4001, builder.build())
        }

        android.widget.Toast.makeText(ctx, "Habit reminder notification sent", android.widget.Toast.LENGTH_SHORT).show()

        // Log into Room notifications
        viewLifecycleOwner.lifecycleScope.launch {
            val id = "habit_reminder_" + System.currentTimeMillis()
            val title = "Habit reminder"
            val message = "We'll notify you about your habit."
            val meta = java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault()).format(java.util.Date())
            healthRepository.addNotification(
                id = id,
                title = title,
                message = message,
                meta = meta,
                isRead = false
            )
        }
    }

    private fun ensureHabitChannel(ctx: Context, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Habit Reminders"
            val desc = "Notifications for habit reminders"
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(channelId, name, importance).apply {
                description = desc
            }
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    // Removed SharedPreferences-based load/save; data is observed from Room
}

