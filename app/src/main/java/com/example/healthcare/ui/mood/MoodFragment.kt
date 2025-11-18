package com.example.healthcare.ui.mood

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.CalendarView
import android.widget.TextView
import android.widget.Button
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthcare.R
import com.example.healthcare.data.model.Mood
import com.example.healthcare.ui.base.BaseFragment
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MoodFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_mood
    override val titleRes: Int = R.string.title_mood

    private val prefsName = "ayubo_prefs"
    private val keyMoodHistory = "mood_entries_json"

    private var adapterRecent: MoodEntryAdapter? = null
    private var adapterCalendar: MoodEntryAdapter? = null
    private var selectedMood: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Header actions and containers
        val emptyState: View? = view.findViewById(R.id.emptyStateCard)
        val logInputs: View? = view.findViewById(R.id.logInputsContainer)
        val btnLogMoodHeader: com.google.android.material.button.MaterialButton? = view.findViewById(R.id.btnLogMood)
        val ctaLogFirstMood: com.google.android.material.button.MaterialButton? = view.findViewById(R.id.ctaLogFirstMood)
        val toggleGroup: com.google.android.material.button.MaterialButtonToggleGroup? = view.findViewById(R.id.moodViewToggle)
        val btnListView: com.google.android.material.button.MaterialButton? = view.findViewById(R.id.btnListView)
        val btnCalendarView: com.google.android.material.button.MaterialButton? = view.findViewById(R.id.btnCalendarView)

        // Mood selection buttons
        val btnHappy: MaterialButton = view.findViewById(R.id.btnHappy) ?: return
        val btnNeutral: MaterialButton = view.findViewById(R.id.btnNeutral) ?: return
        val btnSad: MaterialButton = view.findViewById(R.id.btnSad) ?: return
        val btnAngry: MaterialButton = view.findViewById(R.id.btnAngry) ?: return
        val btnTired: MaterialButton = view.findViewById(R.id.btnTired) ?: return
        val btnOther: MaterialButton = view.findViewById(R.id.btnOther) ?: return
        
        // Note input & buttons
        val noteInput = view.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.moodNoteEdit) ?: return
        val saveBtn = view.findViewById<com.google.android.material.button.MaterialButton>(R.id.saveMoodButton) ?: return
        val openCalendarBtn = view.findViewById<com.google.android.material.button.MaterialButton>(R.id.openCalendarButton) ?: return
        val openChartsBtn = view.findViewById<com.google.android.material.button.MaterialButton>(R.id.openMoodChartsButton) ?: return

        // Set up mood selection
        val moodButtons = listOf(btnHappy, btnNeutral, btnSad, btnAngry, btnTired, btnOther)
        
        // Set click listeners for mood buttons
        btnHappy.setOnClickListener { selectMood("Happy", moodButtons, it as MaterialButton) }
        btnNeutral.setOnClickListener { selectMood("Neutral", moodButtons, it as MaterialButton) }
        btnSad.setOnClickListener { selectMood("Sad", moodButtons, it as MaterialButton) }
        btnAngry.setOnClickListener { selectMood("Angry", moodButtons, it as MaterialButton) }
        btnTired.setOnClickListener { selectMood("Tired", moodButtons, it as MaterialButton) }
        btnOther.setOnClickListener {
            // Open a very lightweight emoji picker using a simple dialog list
            showEmojiPicker { emoji ->
                // Update selected mood with the chosen emoji encoded
                selectedMood = "OTHER:$emoji"
                // Also update button label to reflect recent pick
                btnOther.text = "$emoji OTHER"
                // Style selection
                selectMood("Other", moodButtons, btnOther)
            }
        }

        // Recent list
        view.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.moodsRecycler)?.let { rv ->
            adapterRecent = MoodEntryAdapter { entry ->
                confirmDelete(entry)
            }
            rv.layoutManager = LinearLayoutManager(requireContext())
            rv.adapter = adapterRecent
        }

        // Calendar overlay
        val calendarPanel: View? = view.findViewById(R.id.calendarPanel)
        val closeCalendarBtn: com.google.android.material.button.MaterialButton? = view.findViewById(R.id.closeCalendarButton)
        val calendarView: CalendarView? = view.findViewById(R.id.moodCalendar)
        val calendarRecycler: androidx.recyclerview.widget.RecyclerView? = view.findViewById(R.id.calendarEntriesRecycler)
        calendarRecycler?.let { rv ->
            adapterCalendar = MoodEntryAdapter { entry ->
                confirmDelete(entry)
            }
            rv.layoutManager = LinearLayoutManager(requireContext())
            rv.adapter = adapterCalendar
        }

        // Initial recent list load
        refreshRecent()
        // Empty state visibility based on recent list
        val prefsInit = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val hasItems = loadMoods(prefsInit).isNotEmpty()
        emptyState?.visibility = if (hasItems) View.GONE else View.VISIBLE

        // Save handler
        saveBtn.setOnClickListener {
            val mood = selectedMood ?: return@setOnClickListener
            val note = noteInput.text?.toString()?.trim().orEmpty()
            saveMood(mood, note)
            noteInput.text?.clear()
            // Reset selection after save
            selectMood("", moodButtons, null)
            refreshRecent()
            // After saving, hide empty state if it was visible
            val hasAny = loadMoods(requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)).isNotEmpty()
            emptyState?.visibility = if (hasAny) View.GONE else View.VISIBLE
        }

        // Open and close calendar
        openCalendarBtn.setOnClickListener {
            calendarPanel?.visibility = View.VISIBLE
            // Default to today selection if available
            val dateMillis = calendarView?.date ?: System.currentTimeMillis()
            filterCalendarByDate(Date(dateMillis))
        }
        closeCalendarBtn?.setOnClickListener { calendarPanel?.visibility = View.GONE }

        openChartsBtn.setOnClickListener {
            findNavController().navigate(R.id.navigation_mood_charts)
        }

        // Header CTAs open dialog
        val openDialog: (View) -> Unit = { showLogMoodDialog() }
        btnLogMoodHeader?.setOnClickListener(openDialog)
        ctaLogFirstMood?.setOnClickListener(openDialog)

        // Segmented control default selection: List View
        btnListView?.let { toggleGroup?.check(it.id) }
        toggleGroup?.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            when (checkedId) {
                btnListView?.id -> {
                    // show list + empty state card logic already handled
                }
                btnCalendarView?.id -> {
                    // open calendar overlay
                    openCalendarBtn.performClick()
                }
            }
        }

        // Filter by day clicks
        calendarView?.setOnDateChangeListener { _, year, month, dayOfMonth ->
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.YEAR, year)
                set(java.util.Calendar.MONTH, month)
                set(java.util.Calendar.DAY_OF_MONTH, dayOfMonth)
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            filterCalendarByDate(Date(cal.timeInMillis))
        }

        // Default selection
        selectMood("Happy", moodButtons, btnHappy)
    }

    private fun selectMood(mood: String, buttons: List<MaterialButton>, selectedButton: MaterialButton?) {
        // Reset all buttons
        buttons.forEach { button ->
            button.backgroundTintList = ContextCompat.getColorStateList(requireContext(), android.R.color.transparent)
            button.strokeWidth = 0
        }
        
        // Set the selected button style
        selectedButton?.let { button ->
            button.backgroundTintList = ContextCompat.getColorStateList(requireContext(), R.color.brand_green_light)
            button.strokeColor = ContextCompat.getColorStateList(requireContext(), R.color.brand_green)
            button.strokeWidth = 2
        }
        
        // If user previously picked a custom emoji ("OTHER:<emoji>") and taps Other again, keep that
        selectedMood = if (mood.equals("Other", ignoreCase = true) && (selectedMood?.startsWith("OTHER:") == true)) {
            selectedMood
        } else if (mood.isNotEmpty()) {
            mood
        } else null
    }

    private fun showEmojiPicker(onPick: (String) -> Unit) {
        // Limited set requested: Sleeping, Injured, Yawning, Laughing, Crying, Cool, Celebrating, Loving
        val emojis = arrayOf(
            "😴", // Sleeping
            "🤕", // Injured
            "🥱", // Yawning
            "😄", // Laughing
            "😢", // Crying
            "😎", // Cool
            "🥳", // Celebrating
            "😍"  // Loving
        )
        val names = arrayOf(
            "Sleeping",
            "Injured",
            "Yawning",
            "Laughing",
            "Crying",
            "Cool",
            "Celebrating",
            "Loving"
        )
        val items: Array<CharSequence> = Array(emojis.size) { i -> "${emojis[i]}  ${names.getOrNull(i) ?: ""}" }
        // Build a simple selectable list dialog
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Pick an emoji")
            .setItems(items) { dlg, which ->
                val picked = emojis.getOrNull(which) ?: "🙂"
                onPick(picked)
                dlg.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLogMoodDialog() {
        val ctx = requireContext()
        val dialogView = layoutInflater.inflate(R.layout.dialog_log_mood_basic, null)

        val rbMap: List<Pair<Int, String>> = listOf(
            R.id.rbHappy to "Happy",
            R.id.rbSad to "Sad",
            R.id.rbAngry to "Angry",
            R.id.rbAnxious to "Anxious",
            R.id.rbCalm to "Calm",
            R.id.rbLoved to "Loved",
            R.id.rbTired to "Tired",
            R.id.rbThoughtful to "Thoughtful",
            R.id.rbExcited to "Excited",
            R.id.rbConfident to "Confident"
        )
        val radios: List<android.widget.RadioButton> = rbMap.mapNotNull { (id, _) ->
            dialogView.findViewById<android.widget.RadioButton>(id)
        }
        // enforce single selection manually since we're in a GridLayout
        radios.forEach { rb ->
            rb.setOnClickListener {
                radios.forEach { other -> if (other != rb) other.isChecked = false }
            }
        }

        val noteField = dialogView.findViewById<android.widget.EditText>(R.id.dlgNoteBasic)

        val dlg = MaterialAlertDialogBuilder(ctx)
            .setTitle("How are you feeling?")
            .setView(dialogView)
            .setPositiveButton("Save Mood", null)
            .setNegativeButton("Cancel", null)
            .create()

        dlg.setOnShowListener {
            val saveBtn = dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            saveBtn.setOnClickListener {
                val selected: Pair<Int, String>? = rbMap.firstOrNull { (id, _) ->
                    dialogView.findViewById<android.widget.RadioButton>(id)?.isChecked == true
                }
                val mood = selected?.second
                if (mood.isNullOrEmpty()) {
                    return@setOnClickListener
                }
                val note = noteField?.text?.toString()?.trim().orEmpty()
                saveMood(mood, note)
                refreshRecent()
                dlg.dismiss()
            }
        }

        dlg.show()
    }

    private fun saveMood(mood: String, note: String) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val list = loadMoodsMutable(prefs)
        val entry = Mood(
            id = System.currentTimeMillis().toString(),
            mood = mood,
            note = note,
            timestamp = System.currentTimeMillis()
        )
        list.add(entry)
        // keep most recent first by storing reversed
        val json = Gson().toJson(list.sortedByDescending { it.timestamp })
        prefs.edit().putString(keyMoodHistory, json).apply()
    }

    private fun deleteMood(entry: Mood) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val list = loadMoodsMutable(prefs)
        val newList = list.filterNot { it.id == entry.id }
        val json = Gson().toJson(newList.sortedByDescending { it.timestamp })
        prefs.edit().putString(keyMoodHistory, json).apply()
        // refresh both lists
        refreshRecent()
        // if calendar panel visible, keep its current date filter
        view?.findViewById<CalendarView>(R.id.moodCalendar)?.date?.let { millis ->
            filterCalendarByDate(Date(millis))
        }
    }

    private fun confirmDelete(entry: Mood) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete entry?")
            .setMessage("Are you sure you want to delete this mood entry?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ -> deleteMood(entry) }
            .show()
    }

    private fun refreshRecent() {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val list = loadMoods(prefs).sortedByDescending { it.timestamp }
        adapterRecent?.submitList(list)
    }

    private fun filterCalendarByDate(date: Date) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val all = loadMoods(prefs)
        val sdfDay = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val key = sdfDay.format(date)
        val filtered = all.filter { sdfDay.format(Date(it.timestamp)) == key }
            .sortedByDescending { it.timestamp }
        adapterCalendar?.submitList(filtered)
        // Update title with human date (optional)
        view?.findViewById<TextView>(R.id.calendarEntriesTitle)?.text = "Entries"
    }

    private fun loadMoods(prefs: android.content.SharedPreferences): List<Mood> {
        val json = prefs.getString(keyMoodHistory, null) ?: return emptyList()
        val type = object : TypeToken<List<Mood>>() {}.type
        return try { Gson().fromJson<List<Mood>>(json, type) ?: emptyList() } catch (_: Exception) { emptyList() }
    }

    private fun loadMoodsMutable(prefs: android.content.SharedPreferences): MutableList<Mood> {
        val json = prefs.getString(keyMoodHistory, null)
        val type = object : TypeToken<MutableList<Mood>>() {}.type
        return if (json.isNullOrEmpty()) mutableListOf() else try {
            Gson().fromJson<MutableList<Mood>>(json, type) ?: mutableListOf()
        } catch (_: Exception) { mutableListOf() }
    }
}

