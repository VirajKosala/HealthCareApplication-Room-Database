package com.example.healthcare.ui.mood

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.TextView
import com.example.healthcare.R
import com.example.healthcare.data.model.Mood
import com.example.healthcare.ui.base.BaseFragment
import com.example.healthcare.ui.widgets.MoodPieChartView
import com.google.android.material.button.MaterialButton
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@AndroidEntryPoint
class MoodChartsFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_mood_charts
    override val titleRes: Int = R.string.title_mood

    private enum class Mode { WEEKLY, MONTHLY }
    private var mode: Mode = Mode.WEEKLY

    private val prefsName = "ayubo_prefs"
    private val keyMoodHistory = "mood_entries_json"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val title = view.findViewById<TextView>(R.id.moodChartTitle)
        val toggle = view.findViewById<MaterialButton>(R.id.btnToggleMoodChart)
        val chart = view.findViewById<MoodPieChartView>(R.id.moodChartView)
        val back = view.findViewById<MaterialButton>(R.id.btnBackMoodCharts)
        val backTop = view.findViewById<MaterialButton>(R.id.btnBackTop)

        // Initial render
        refreshChart(title, toggle, chart)

        toggle.setOnClickListener {
            mode = if (mode == Mode.WEEKLY) Mode.MONTHLY else Mode.WEEKLY
            refreshChart(title, toggle, chart)
        }

        back.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        backTop.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
    }

    private fun refreshChart(title: TextView, toggle: MaterialButton, chart: MoodPieChartView) {
        val data = when (mode) {
            Mode.WEEKLY -> buildWeeklyDistribution()
            Mode.MONTHLY -> buildMonthlyDistribution()
        }
        chart.setData(data)
        when (mode) {
            Mode.WEEKLY -> { title.text = "Weekly Mood Analysis"; toggle.text = "Monthly" }
            Mode.MONTHLY -> { title.text = "Monthly Mood Analysis"; toggle.text = "Weekly" }
        }
    }

    private fun buildWeeklyDistribution(): Map<String, Float> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val all = loadMoods(prefs)
        // End at end of today
        val endCal = Calendar.getInstance()
        endOfDay(endCal)
        val endMillis = endCal.timeInMillis
        // Start at Monday 00:00 of the current week
        val startCal = endCal.clone() as Calendar
        startOfWeekMonday(startCal)
        val startMillis = startCal.timeInMillis
        val slice = all.filter { it.timestamp in startMillis..endMillis }
        return aggregate(slice)
    }

    private fun buildMonthlyDistribution(): Map<String, Float> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val all = loadMoods(prefs)
        val endCal = Calendar.getInstance()
        endOfDay(endCal)
        // End at end of today
        val endMillis = endCal.timeInMillis
        // Start at first day of this month 00:00
        val startCal = endCal.clone() as Calendar
        startCal.set(Calendar.DAY_OF_MONTH, 1)
        startCal.set(Calendar.HOUR_OF_DAY, 0)
        startCal.set(Calendar.MINUTE, 0)
        startCal.set(Calendar.SECOND, 0)
        startCal.set(Calendar.MILLISECOND, 0)
        val startMillis = startCal.timeInMillis
        val slice = all.filter { it.timestamp in startMillis..endMillis }
        return aggregate(slice)
    }

    private fun endOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
    }

    private fun startOfWeekMonday(cal: Calendar) {
        cal.firstDayOfWeek = Calendar.MONDAY
        // Move to the Monday of the current week
        val currentDOW = cal.get(Calendar.DAY_OF_WEEK)
        var delta = currentDOW - Calendar.MONDAY
        if (delta < 0) delta += 7
        cal.add(Calendar.DAY_OF_YEAR, -delta)
        // Set to 00:00:00.000
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }

    private fun aggregate(list: List<Mood>): Map<String, Float> {
        val base = mutableMapOf(
            "HAPPY" to 0f,
            "NEUTRAL" to 0f,
            "SAD" to 0f,
            "ANGRY" to 0f,
            "TIRED" to 0f
        )
        val other = mutableMapOf<String, Float>()
        list.forEach { m ->
            val up = m.mood.uppercase(Locale.getDefault())
            if (base.containsKey(up)) {
                base[up] = base.getValue(up) + 1f
            } else if (up.startsWith("OTHER:")) {
                val idx = m.mood.indexOf(":")
                if (idx >= 0 && idx + 1 < m.mood.length) {
                    val emoji = m.mood.substring(idx + 1)
                    other[emoji] = (other[emoji] ?: 0f) + 1f
                }
            }
        }
        return base + other
    }

    private fun loadMoods(prefs: android.content.SharedPreferences): List<Mood> {
        val json = prefs.getString(keyMoodHistory, null) ?: return emptyList()
        val type = object : TypeToken<List<Mood>>() {}.type
        return try { Gson().fromJson<List<Mood>>(json, type) ?: emptyList() } catch (_: Exception) { emptyList() }
    }
}
