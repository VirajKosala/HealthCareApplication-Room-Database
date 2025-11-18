package com.example.healthcare.ui.steps

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.TextView
import com.example.healthcare.R
import com.example.healthcare.ui.base.BaseFragment
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import androidx.navigation.fragment.findNavController

class StepsChartFragment : BaseFragment() {
    override val layoutRes = R.layout.fragment_steps_chart
    override val titleRes = R.string.title_steps

    // No toggle mode anymore; both charts are shown

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<View>(R.id.btnBack)?.setOnClickListener {
            findNavController().navigateUp()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshCharts()
    }

    private fun refreshCharts() {
        val titleWeekly = view?.findViewById<TextView>(R.id.stepsChartTitle) ?: return
        val chartWeekly = view?.findViewById<com.example.healthcare.ui.widgets.StepsLineChartView>(R.id.stepsLineChart) ?: return
        val titleMonthly = view?.findViewById<TextView>(R.id.stepsChartTitleMonthly) ?: return
        val chartMonthly = view?.findViewById<com.example.healthcare.ui.widgets.StepsLineChartView>(R.id.stepsLineChartMonthly) ?: return

        // Weekly (fixed Y axis: 3K, 6K, 9K, ... up to 30K)
        val (wLabels, wData, _, _) = buildWeeklyStepsSeries()
        // Override with random-looking dummy data: shuffle + noise (today = 0)
        val rnd = kotlin.random.Random(System.currentTimeMillis())
        val baseSeq = mutableListOf(3000, 6000, 9000, 12000, 15000, 18000, 21000)
        baseSeq.shuffle(rnd)
        // Determine today's index in labels (Sunday..Saturday) based on current locale calendar
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.SUNDAY
        val todayIdx = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> 0
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            else -> 6 // Saturday
        }
        val weeklyData = baseSeq.mapIndexed { idx, v ->
            if (idx == todayIdx) 0 else (v + rnd.nextInt(-1500, 1501)).coerceIn(1000, 29000)
        }
        titleWeekly.text = "Steps Analysis (Weekly)"
        chartWeekly.setYAxis(30_000, 3_000, 3_000)
        chartWeekly.setData(wLabels, weeklyData)

        // Monthly (fixed ticks: 50K, 100K, ..., up to 1,000K)
        val (mLabels, mData, _, _) = buildMonthlyStepsSeries()
        titleMonthly.text = "Steps Analysis (Monthly)"
        val ticks = mutableListOf<Int>()
        var v = 50_000
        while (v <= 1_000_000) { ticks.add(v); v += 50_000 }
        chartMonthly.setYAxisTicks(ticks)
        chartMonthly.setData(mLabels, mData)
    }

    private fun buildWeeklyStepsSeries(): Quadruple<List<String>, List<Int>, Int, Int> {
        val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.SUNDAY
        while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        val sdfKeyRepo = SimpleDateFormat("yyyy_M_d", Locale.getDefault())
        val sdfDay = SimpleDateFormat("EEE", Locale.getDefault())
        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()
        var maxVal = 0
        for (i in 0 until 7) {
            val date = cal.time
            labels.add(sdfDay.format(date))
            val key = "steps_" + sdfKeyRepo.format(date)
            val v = prefs.getInt(key, 0)
            values.add(v)
            if (v > maxVal) maxVal = v
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        val yMax = ((maxVal + 999) / 1000) * 1000 + 1000
        val yStep = maxOf(1000, yMax / 5)
        return Quadruple(labels, values, yMax, yStep)
    }

    private fun buildMonthlyStepsSeries(): Quadruple<List<String>, List<Int>, Int, Int> {
        val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val cal = Calendar.getInstance()
        cal.set(Calendar.MONTH, Calendar.JANUARY)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val targetYear = cal.get(Calendar.YEAR)
        val sdfKeyRepo = SimpleDateFormat("yyyy_M_d", Locale.getDefault())
        val sdfMonth = SimpleDateFormat("MMM", Locale.getDefault())
        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()
        var maxVal = 0
        for (m in 0 until 12) {
            val monthStart = cal.clone() as Calendar
            val monthLabel = sdfMonth.format(monthStart.time)
            var monthTotal = 0
            while (cal.get(Calendar.MONTH) == monthStart.get(Calendar.MONTH) && cal.get(Calendar.YEAR) == targetYear) {
                val key = "steps_" + sdfKeyRepo.format(cal.time)
                monthTotal += prefs.getInt(key, 0)
                cal.add(Calendar.DAY_OF_MONTH, 1)
            }
            labels.add(monthLabel)
            values.add(monthTotal)
            if (monthTotal > maxVal) maxVal = monthTotal
        }
        val yMax = ((maxVal + 9999) / 10000) * 10000 + 10000
        val yStep = maxOf(2000, yMax / 5)
        return Quadruple(labels, values, yMax, yStep)
    }
}

// Simple data holder since Kotlin Triple is only 3 values
private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
