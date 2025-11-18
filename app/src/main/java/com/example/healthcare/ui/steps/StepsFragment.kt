package com.example.healthcare.ui.steps

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.healthcare.R
import com.example.healthcare.ui.base.BaseFragment
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import androidx.navigation.fragment.findNavController
import com.google.android.material.textfield.TextInputLayout
import androidx.core.widget.doOnTextChanged
import android.text.InputFilter
import android.text.Spanned
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import android.view.animation.AccelerateDecelerateInterpolator

class StepsFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_waterlevel
    override val titleRes: Int = R.string.title_water

    // Store pending reminder request while asking for notification permission (Android 13+)
    private var pendingFirstTriggerAt: Long? = null
    private var pendingIntervalMinutes: Long? = null
    private var pendingNotificationType: String? = null

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val first = pendingFirstTriggerAt
            val interval = pendingIntervalMinutes
            val type = pendingNotificationType
            if (first != null && interval != null && type != null) {
                scheduleHydrationReminders(first, interval, type)
                sendSetupConfirmation(first)
                // Refresh UI (button text/state) after scheduling
                view?.let { restoreReminderUI(it) }
            }
        }
        // Clear pending regardless
        pendingFirstTriggerAt = null
        pendingIntervalMinutes = null
        pendingNotificationType = null
    }

    private enum class WaterChartMode { WEEKLY, MONTHLY }
    private var waterChartMode: WaterChartMode = WaterChartMode.WEEKLY

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        // Load and render water level first
        loadAndRenderWater(view)
        
        setupWaterUI(view)
        setupWaterGoalUI(view)
        setupCustomAddUI(view)
        setupAdjustPanel(view)
        setupReminderUI(view)
        restoreReminderUI(view)
        // Bell icon -> open notifications
        view.findViewById<android.widget.ImageButton>(R.id.waterNotifButton)?.setOnClickListener {
            val prefs = requireContext().getSharedPreferences("ayubo_prefs", android.content.Context.MODE_PRIVATE)
            prefs.edit().putInt("notif_count", 0).apply()
            findNavController().navigate(R.id.navigation_notifications)
        }

        // Chart toggle
        view.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnToggleWaterChart)?.setOnClickListener {
            waterChartMode = if (waterChartMode == WaterChartMode.WEEKLY) WaterChartMode.MONTHLY else WaterChartMode.WEEKLY
            refreshWaterChart(view)
        }

        // Initial chart render (if present)
        refreshWaterChart(view)
        
        // Set up Remove Water button
        view.findViewById<MaterialButton>(R.id.btnRemoveWater)?.setOnClickListener {
            val currentMl = loadTotalMl()
            if (currentMl > 0) {
                val newMl = (currentMl - 250).coerceAtLeast(0) // Remove 250ml (half cup) or set to 0 if less than 250
                saveTotalMl(newMl)
                renderWater(view)
                
                // Show toast feedback
                Toast.makeText(context, "Removed 250ml", Toast.LENGTH_SHORT).show()
                
                // Update history
                updateTodayHistory(newMl / cupMl)
                refreshWaterChart(view)
            } else {
                Toast.makeText(context, "Water level is already at 0ml", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateTodayHistory(cups: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
        val todayKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault()).format(java.util.Date())
        val type = object : TypeToken<MutableMap<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val map: MutableMap<String, Int> = if (json.isNullOrEmpty()) mutableMapOf() else try {
            Gson().fromJson<MutableMap<String, Int>>(json, type) ?: mutableMapOf()
        } catch (_: Exception) { mutableMapOf() }
        if (map[todayKey] != cups) {
            map[todayKey] = cups
            prefs.edit().putString(keyWaterHistory, Gson().toJson(map)).apply()
        }
    }

    private fun getGoalMl(): Int {
        val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
        return prefs.getInt(keyWaterDailyGoalMl, 4000).coerceIn(1000, 6000)
    }

    private fun setGoalMl(value: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
        prefs.edit().putInt(keyWaterDailyGoalMl, value.coerceIn(1000, 6000)).apply()
    }

    private fun setupWaterGoalUI(root: View) {
        val inputLayout: TextInputLayout? = root.findViewById(R.id.waterLevelGoalInputLayout)
        val input: TextInputEditText? = root.findViewById(R.id.waterLevelGoalInput)
        val saveBtn: MaterialButton? = root.findViewById(R.id.waterLevelGoalSaveButton)
        val goalLabel: TextView? = root.findViewById(R.id.dailyGoalMl)
        // Re-render will rebuild the two rows

        val current = getGoalMl()
        input?.setText(current.toString())
        goalLabel?.text = "${current}ML"

        // Filters: numeric only, max 4 digits (since 6000 max), 1000..6000 allowed
        val rangeFilter = object : InputFilter {
            override fun filter(
                source: CharSequence?, start: Int, end: Int,
                dest: Spanned?, dstart: Int, dend: Int
            ): CharSequence? {
                val newText = StringBuilder(dest ?: "").apply {
                    replace(dstart, dend, source?.subSequence(start, end)?.toString() ?: "")
                }.toString()
                if (newText.isEmpty()) return null
                if (newText.length > 4) return ""
                if (newText.length < 4) return null
                val v = newText.toIntOrNull() ?: return ""
                if (v > 6000) return ""
                return null
            }
        }
        input?.filters = arrayOf(InputFilter.LengthFilter(4), rangeFilter)

        input?.doOnTextChanged { text, _, _, _ ->
            val str = text?.toString()?.trim().orEmpty()
            if (str.isEmpty()) { inputLayout?.error = null; return@doOnTextChanged }
            val v = str.toIntOrNull()
            inputLayout?.error = when {
                v == null -> "Numbers only"
                v < 1000 -> "Enter at least 1,000ml"
                v > 6000 -> "Enter at most 6,000ml"
                else -> null
            }
        }

        saveBtn?.setOnClickListener {
            val v = input?.text?.toString()?.trim()?.toIntOrNull()
            if (v == null || v < 1000 || v > 6000) {
                inputLayout?.error = when {
                    v == null -> "Numbers only"
                    v < 1000 -> "Enter at least 1,000ml"
                    else -> "Enter at most 6,000ml"
                }
                return@setOnClickListener
            }
            setGoalMl(v)
            goalLabel?.text = "${v}ML"
            inputLayout?.error = null
            // Re-render with new goal
            renderWater(root)
        }
    }

    // --- Water UI ---
    private val prefsName = "ayubo_prefs"
    private val keyWaterCups = "water_cups" // legacy cups
    private val keyWaterMl = "water_ml"     // new: total ml for today
    private val keyWaterHistory = "water_history_json"
    private val cupMl = 500
    private val keyWaterDailyGoalMl = "water_daily_goal_ml"
    private val maxTotalMlPerDay = 10_000

    private var gaugeView: com.example.healthcare.ui.widgets.WaterGaugeView? = null
    private var waveDriftAnimator: android.animation.ObjectAnimator? = null
    private var amountAnimator: android.animation.ValueAnimator? = null
    private var lastAmountMl: Int = 0
    

    private fun setupWaterUI(root: View) {
        val addFab: FloatingActionButton = root.findViewById(R.id.addCupFab)
        val removeFab: FloatingActionButton = root.findViewById(R.id.removeCupFab)
        gaugeView = root.findViewById(R.id.waterGauge)
        // Start a slow, subtle horizontal drift animation for the wave (infinite) – applied to the gauge for gentle parallax
        gaugeView?.post {
            if (waveDriftAnimator == null && gaugeView != null) {
                val drift = android.animation.ObjectAnimator.ofFloat(gaugeView, "translationX", -6f, 6f)
                drift.duration = 16000L
                drift.repeatCount = android.animation.ValueAnimator.INFINITE
                drift.repeatMode = android.animation.ValueAnimator.REVERSE
                drift.interpolator = android.view.animation.LinearInterpolator()
                drift.start()
                waveDriftAnimator = drift
            }
        }

        addFab.setOnClickListener {
            val proposed = loadTotalMl() + cupMl
            val total = proposed.coerceAtMost(maxTotalMlPerDay)
            if (proposed > maxTotalMlPerDay) {
                Toast.makeText(requireContext(), "You cannot add more than 10,000ml per day", Toast.LENGTH_SHORT).show()
            }
            saveTotalMl(total)
            renderWater(root)
            refreshWaterChart(root)
        }

        removeFab.setOnClickListener {
            val total = (loadTotalMl() - cupMl).coerceAtLeast(0)
            saveTotalMl(total)
            renderWater(root)
            refreshWaterChart(root)
        }

        // Initial render
        renderWater(root)
    }

    private fun setupCustomAddUI(root: View) {
        val inputLayout: TextInputLayout? = root.findViewById(R.id.customAddMlInputLayout)
        val input: TextInputEditText? = root.findViewById(R.id.customAddMlInput)
        val addBtn: MaterialButton? = root.findViewById(R.id.addCustomMlButton)
        val removeBtn: MaterialButton? = root.findViewById(R.id.removeCustomMlButton)

        // Prefill with 250 as a sensible default
        input?.setText("250")

        // Allow numeric, up to 4 digits, enforce range 50..1000, use exact amount (no rounding)
        val filter = object : InputFilter {
            override fun filter(
                source: CharSequence?, start: Int, end: Int,
                dest: Spanned?, dstart: Int, dend: Int
            ): CharSequence? {
                val newText = StringBuilder(dest ?: "").apply {
                    replace(dstart, dend, source?.subSequence(start, end)?.toString() ?: "")
                }.toString()
                if (newText.isEmpty()) return null
                if (newText.length > 4) return ""
                val v = newText.toIntOrNull() ?: return ""
                if (v < 0 || v > 1000) return ""
                return null
            }
        }
        input?.filters = arrayOf(InputFilter.LengthFilter(4), filter)

        input?.doOnTextChanged { text, _, _, _ ->
            val v = text?.toString()?.trim()?.toIntOrNull()
            inputLayout?.error = when {
                v == null -> null // allow empty while typing
                v < 50 -> "Min 50ml"
                v > 1000 -> "Max 1000ml"
                else -> null
            }
        }

        fun exactAmount(x: Int): Int = x

        addBtn?.setOnClickListener {
            val entered = input?.text?.toString()?.trim()?.toIntOrNull()
            if (entered == null) {
                inputLayout?.error = "Enter amount"
                return@setOnClickListener
            }
            val toAdd = exactAmount(entered)
            if (toAdd < 50 || toAdd > 1000) {
                inputLayout?.error = "Enter 50-1000ml"
                return@setOnClickListener
            }
            val proposed = loadTotalMl() + toAdd
            val total = proposed.coerceAtMost(maxTotalMlPerDay)
            if (proposed > maxTotalMlPerDay) {
                Toast.makeText(requireContext(), "You cannot add more than 10,000ml per day", Toast.LENGTH_SHORT).show()
            }
            saveTotalMl(total)
            inputLayout?.error = null
            renderWater(root)
            refreshWaterChart(root)
        }

        removeBtn?.setOnClickListener {
            val entered = input?.text?.toString()?.trim()?.toIntOrNull()
            if (entered == null) {
                inputLayout?.error = "Enter amount"
                return@setOnClickListener
            }
            val toRemove = exactAmount(entered)
            if (toRemove < 50 || toRemove > 1000) {
                inputLayout?.error = "Enter 50-1000ml"
                return@setOnClickListener
            }
            val total = (loadTotalMl() - toRemove).coerceAtLeast(0)
            saveTotalMl(total)
            inputLayout?.error = null
            renderWater(root)
            refreshWaterChart(root)
        }
    }

    // --- New Adjust Water Level panel wiring ---
    private var adjustAmountMl: Int = 300
    private fun setupAdjustPanel(root: View) {
        val minus: com.google.android.material.button.MaterialButton? = root.findViewById(R.id.btnAdjustMinus)
        val plus: com.google.android.material.button.MaterialButton? = root.findViewById(R.id.btnAdjustPlus)
        val preset100: com.google.android.material.button.MaterialButton? = root.findViewById(R.id.btnPreset100)
        val preset250: com.google.android.material.button.MaterialButton? = root.findViewById(R.id.btnPreset250)
        val preset500: com.google.android.material.button.MaterialButton? = root.findViewById(R.id.btnPreset500)
        val save: com.google.android.material.button.MaterialButton? = root.findViewById(R.id.btnSaveToToday)
        val amountText: android.widget.TextView? = root.findViewById(R.id.adjustAmountText)
        val todayText: android.widget.TextView? = root.findViewById(R.id.todayTotalText)

        fun refreshAmountLabel() {
            amountText?.text = "${adjustAmountMl} ml"
        }
        fun refreshTodayLabel() {
            val today = loadTotalMl().coerceAtLeast(0)
            todayText?.text = "Today: ${today} ml"
        }

        // Initialize labels
        refreshAmountLabel()
        refreshTodayLabel()

        minus?.setOnClickListener {
            adjustAmountMl = (adjustAmountMl - 50).coerceAtLeast(50)
            refreshAmountLabel()
        }
        plus?.setOnClickListener {
            adjustAmountMl = (adjustAmountMl + 50).coerceAtMost(1000)
            refreshAmountLabel()
        }
        preset100?.setOnClickListener { adjustAmountMl = 100; refreshAmountLabel() }
        preset250?.setOnClickListener { adjustAmountMl = 250; refreshAmountLabel() }
        preset500?.setOnClickListener { adjustAmountMl = 500; refreshAmountLabel() }

        save?.setOnClickListener {
            val proposed = loadTotalMl() + adjustAmountMl
            val total = proposed.coerceAtMost(maxTotalMlPerDay)
            if (proposed > maxTotalMlPerDay) {
                android.widget.Toast.makeText(requireContext(), "You cannot add more than 10,000ml per day", android.widget.Toast.LENGTH_SHORT).show()
            }
            saveTotalMl(total)
            // Update water UI and labels
            renderWater(root)
            refreshWaterChart(root)
            refreshTodayLabel()
        }
    }

    // ----------------------
    // Weekly/Monthly water chart (moved from Home)
    // ----------------------
    private fun refreshWaterChart(root: View) {
        val title = root.findViewById<TextView?>(R.id.waterChartTitle)
        val toggle = root.findViewById<com.google.android.material.button.MaterialButton?>(R.id.btnToggleWaterChart)
        val chart = root.findViewById<com.example.healthcare.ui.widgets.WeeklyWaterChartView?>(R.id.weeklyWaterChart)
        if (chart == null || title == null || toggle == null) return

        when (waterChartMode) {
            WaterChartMode.WEEKLY -> {
                val (days, valuesMl) = buildWeekSeriesSundayToSaturdayMl()
                title.text = "Weekly Water Intake"
                toggle.text = "Monthly"
                val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
                val goalMl = prefs.getInt(keyWaterDailyGoalMl, 4000)
                if (goalMl >= 10_000) {
                    chart.setYAxisMl(10_000, 1_000)
                } else {
                    chart.setYAxisMl(null, null)
                }
                val dynamicMaxCups = (goalMl / cupMl).coerceAtLeast(1)
                chart.setDataMl(days, valuesMl, dynamicMaxCups)
            }
            WaterChartMode.MONTHLY -> {
                val (labels, vals) = buildCalendarYearSeries()
                title.text = "Monthly Water Intake"
                toggle.text = "Weekly"
                chart.setYAxisMl(150000, 15000)
                val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
                val goalMl = prefs.getInt(keyWaterDailyGoalMl, 4000)
                val dynamicMaxCups = (goalMl / cupMl).coerceAtLeast(1)
                chart.setData(labels, vals, dynamicMaxCups)
            }
        }
    }

    // Weekly series in milliliters for precise rendering (supports arbitrary ml totals)
    private fun buildWeekSeriesSundayToSaturdayMl(): Pair<List<String>, List<Int>> {
        val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
        val type = object : com.google.gson.reflect.TypeToken<Map<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val storedCups: Map<String, Int> = if (json.isNullOrEmpty()) {
            emptyMap()
        } else {
            try { com.google.gson.Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap() } catch (_: Exception) { emptyMap() }
        }

        val cal = java.util.Calendar.getInstance()
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }

        val sdfKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
        val sdfDay = java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault())
        val labels = mutableListOf<String>()
        val valuesMl = mutableListOf<Int>()
        val todayKeyNow = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault()).format(java.util.Date())
        val prefsRoot = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)

        for (i in 0 until 7) {
            val date = cal.time
            val key = sdfKey.format(date)
            labels.add(sdfDay.format(date))
            var ml = (storedCups[key] ?: 0) * cupMl
            if (key == todayKeyNow) {
                val storedDayMl = prefsRoot.getString("water_ml_day", null)
                if (storedDayMl == todayKeyNow) ml = prefsRoot.getInt(keyWaterMl, 0).coerceAtLeast(0)
            }
            valuesMl.add(ml)
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return labels to valuesMl
    }

    private fun buildCalendarYearSeries(): Pair<List<String>, List<Int>> {
        val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
        val type = object : com.google.gson.reflect.TypeToken<Map<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val stored: Map<String, Int> = if (json.isNullOrEmpty()) emptyMap() else try {
            com.google.gson.Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap()
        } catch (_: Exception) { emptyMap() }

        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.MONTH, java.util.Calendar.JANUARY)
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        val targetYear = cal.get(java.util.Calendar.YEAR)

        val sdfKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
        val sdfMonthLabel = java.text.SimpleDateFormat("MMM", java.util.Locale.getDefault())

        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()

        for (m in 0 until 12) {
            val monthStart = cal.clone() as java.util.Calendar
            val monthLabel = sdfMonthLabel.format(monthStart.time)
            var totalCups = 0
            while ((cal.get(java.util.Calendar.MONTH) == monthStart.get(java.util.Calendar.MONTH)) &&
                (cal.get(java.util.Calendar.YEAR) == targetYear)) {
                val key = sdfKey.format(cal.time)
                val cups = stored[key] ?: 0
                totalCups += cups
                cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            labels.add(monthLabel)
            values.add(totalCups)
        }
        return labels to values
    }

    private fun renderWater(root: View) {
        val goal = getGoalMl()
        val totalMl = loadTotalMl().coerceAtLeast(0)
        val cups = totalMl / cupMl
        val goalCups = (goal / cupMl).coerceAtLeast(1)
        val maxCupsNow = maxOf(goalCups, (totalMl + cupMl - 1) / cupMl)
        val amount = totalMl
        val percent = (amount.toFloat() / goal.toFloat() * 100).toInt().coerceIn(0, 100)

        val waterAmountText: TextView = root.findViewById(R.id.waterAmountText)
        val waterPercentText: TextView = root.findViewById(R.id.waterPercentText)
        val cupsSummary: TextView = root.findViewById(R.id.cupsSummary)
        val dailyGoalMl: TextView = root.findViewById(R.id.dailyGoalMl)

        // Smoothly animate the numeric display to the new amount
        if (amount != lastAmountMl) {
            amountAnimator?.cancel()
            amountAnimator = ValueAnimator.ofInt(lastAmountMl, amount).apply {
                duration = 600L
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { anim ->
                    val valNow = anim.animatedValue as Int
                    waterAmountText.text = "${valNow}ML"
                }
                start()
            }
            lastAmountMl = amount
        } else {
            waterAmountText.text = "${amount}ML"
        }
        waterPercentText.text = "$percent%"
        val shownCups = cups.coerceAtMost(goalCups)
        cupsSummary.text = "$shownCups/$goalCups"
        dailyGoalMl.text = "${goal}ML"

        // Update custom gauge with animation
        gaugeView?.setPercentAnimated(percent)

        // Build cups rows (two lines to better fit many cups)
        val rowTop: LinearLayout? = root.findViewById(R.id.cupsRowTop)
        val rowBottom: LinearLayout? = root.findViewById(R.id.cupsRowBottom)
        rowTop?.removeAllViews()
        rowBottom?.removeAllViews()
        val size = (root.resources.displayMetrics.density * 28).toInt()
        val margin = (root.resources.displayMetrics.density * 4).toInt()
        val topCount = (maxCupsNow + 1) / 2
        for (i in 0 until maxCupsNow) {
            val iv = ImageView(root.context)
            iv.setImageResource(R.drawable.ic_water_drop)
            val params = LinearLayout.LayoutParams(size, size)
            params.setMargins(margin, margin, margin, margin)
            iv.layoutParams = params
            if (i < cups) {
                iv.imageTintList = android.content.res.ColorStateList.valueOf(
                    root.resources.getColor(R.color.water_blue, root.context.theme)
                )
                iv.alpha = 1f
            } else {
                iv.imageTintList = android.content.res.ColorStateList.valueOf(
                    root.resources.getColor(R.color.water_blue, root.context.theme)
                )
                iv.alpha = 0.25f
            }
            if (i < topCount) rowTop?.addView(iv) else rowBottom?.addView(iv)
        }
    }

    

    private fun loadAndRenderWater(view: View) {
        val ml = loadTotalMl()
        // Make sure the gauge view is updated with the current value
        val waterGauge = view.findViewById<com.example.healthcare.ui.widgets.WaterGaugeView>(R.id.waterGauge)
        val progress = (ml.toFloat() / maxTotalMlPerDay * 100).coerceIn(0f, 100f)
        waterGauge?.setPercentAnimated(progress.toInt())
        
        // Update the today's intake label
        val todayMl = ml
        val goalMl = getGoalMl()
        val percentage = if (goalMl > 0) (todayMl * 100 / goalMl).coerceAtMost(100) else 0
        // Find the correct TextView for the water intake label
        view.findViewById<TextView>(R.id.waterIntakeText)?.text = 
            "${todayMl}ml / ${goalMl}ml ($percentage%)"
            
        refreshWaterChart(view)
    }

    private fun loadTotalMl(): Int {
        val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val storedDay = prefs.getString("water_ml_day", null)
        
        // If it's a new day, reset the counter
        if (storedDay != todayKey) {
            prefs.edit()
                .putInt(keyWaterMl, 0)
                .putString("water_ml_day", todayKey)
                .apply()
            return 0
        }
        
        // Return saved value or 0 if not found
        return prefs.getInt(keyWaterMl, 0)
    }

    private fun saveTotalMl(ml: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val newMl = ml.coerceIn(0, maxTotalMlPerDay)
        
        prefs.edit()
            .putInt(keyWaterMl, newMl)
            .putString("water_ml_day", todayKey)
            .apply()
            
        // Update the UI immediately
        view?.let { rootView ->
            // Update water gauge
            val waterGauge = rootView.findViewById<com.example.healthcare.ui.widgets.WaterGaugeView>(R.id.waterGauge)
            val progress = (newMl.toFloat() / maxTotalMlPerDay * 100).coerceIn(0f, 100f)
            waterGauge?.setPercentAnimated(progress.toInt())
            
            // Update today's intake label
            val goalMl = getGoalMl()
            val percentage = if (goalMl > 0) (newMl * 100 / goalMl).coerceAtMost(100) else 0
            rootView.findViewById<TextView>(R.id.waterIntakeText)?.text = 
                "${newMl}ml / ${goalMl}ml ($percentage%)"
                
            refreshWaterChart(rootView)
        }
    }

    // --- Hydration Reminder UI ---
    private fun setupReminderUI(root: View) {
        // Grab views (they exist in fragment_waterlevel.xml)
        val intervalInput: MaterialAutoCompleteTextView? = root.findViewById(R.id.reminderIntervalInput)
        val notificationTypeInput: MaterialAutoCompleteTextView? = root.findViewById(R.id.notificationTypeInput)
        val startTimeInput: TextInputEditText? = root.findViewById(R.id.startTimeInput)
        val startButton: MaterialButton? = root.findViewById(R.id.startRemindersButton)
        val statusText: TextView? = root.findViewById(R.id.reminderStatusText)
        val daysGroup: ChipGroup? = root.findViewById(R.id.activeDaysGroup)

        // Populate dropdowns
        intervalInput?.let { ac ->
            val items = resources.getStringArray(R.array.reminder_intervals).toList()
            val adapter = ArrayAdapter(requireContext(), R.layout.item_dropdown_text, items)
            adapter.setDropDownViewResource(R.layout.item_dropdown_text)
            ac.setAdapter(adapter)
            if (ac.text.isNullOrBlank()) ac.setText(items.getOrNull(1) ?: "", false)
            ac.setOnClickListener { ac.showDropDown() }
            ac.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) ac.showDropDown() }
        }

        notificationTypeInput?.let { ac ->
            val items = resources.getStringArray(R.array.notification_types).toList()
            val adapter = ArrayAdapter(requireContext(), R.layout.item_dropdown_text, items)
            adapter.setDropDownViewResource(R.layout.item_dropdown_text)
            ac.setAdapter(adapter)
            if (ac.text.isNullOrBlank()) ac.setText(items.getOrNull(2) ?: "", false)
            ac.setOnClickListener { ac.showDropDown() }
            ac.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) ac.showDropDown() }
        }

        // Active days: save selection on change
        daysGroup?.let { group ->
            for (i in 0 until group.childCount) {
                val chip = group.getChildAt(i) as? Chip ?: continue
                chip.setOnCheckedChangeListener { _, _ ->
                    saveActiveDays(group)
                }
            }
        }

        // Time picker for start time
        startTimeInput?.setOnClickListener {
            val now = Calendar.getInstance()
            val hour = now.get(Calendar.HOUR_OF_DAY)
            val minute = now.get(Calendar.MINUTE)
            TimePickerDialog(requireContext(), { _, h, m ->
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, m)
                }
                val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
                startTimeInput.setText(fmt.format(Date(cal.timeInMillis)))
            }, hour, minute, false).show()
        }

        // Single toggle button: Start -> schedules; Stop -> cancels
        startButton?.setOnClickListener {
            val prefs = requireContext().getSharedPreferences("ayubo_prefs", android.content.Context.MODE_PRIVATE)
            val isActiveNow = prefs.getBoolean("reminder_active", false)
            if (isActiveNow) {
                // Currently active -> stop
                cancelHydrationReminders()
                statusText?.text = "Reminders are inactive."
                updateStartButtonStyle(startButton, isActive = false)
                return@setOnClickListener
            }
            val intervalLabel = intervalInput?.text?.toString()?.trim().orEmpty()
            val intervalMinutes = parseIntervalMinutes(intervalLabel)
            val startText = startTimeInput?.text?.toString()?.trim().orEmpty()
            val firstTriggerAt = computeFirstTrigger(startText)

            val notifType = notificationTypeInput?.text?.toString().orEmpty()
            // Persist chosen active days alongside scheduling
            daysGroup?.let { saveActiveDays(it) }

            // Android 13+ requires runtime permission to post notifications
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasPermission = ContextCompat.checkSelfPermission(
                    requireContext(), Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPermission) {
                    // Save pending args and request permission
                    pendingFirstTriggerAt = firstTriggerAt
                    pendingIntervalMinutes = intervalMinutes
                    pendingNotificationType = notifType
                    requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    scheduleHydrationReminders(firstTriggerAt, intervalMinutes, notifType)
                    sendSetupConfirmation(firstTriggerAt)
                }
            } else {
                scheduleHydrationReminders(firstTriggerAt, intervalMinutes, notifType)
                sendSetupConfirmation(firstTriggerAt)
            }

            val nextAt = computeNextOccurrence(startText, intervalMinutes)
            val nextFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
            statusText?.text = "Reminders are active. Next at: ${nextFmt.format(Date(nextAt))}"
            updateStartButtonStyle(startButton, isActive = true)
        }
    }

    // --- Scheduling helpers ---
    private fun parseIntervalMinutes(label: String): Long {
        // Supported formats: 15m, 30m, 1h, 2h, 3h, 4h, 5h, 10h
        return when {
            label.endsWith("m", true) -> label.dropLast(1).toLongOrNull()?.coerceAtLeast(1) ?: 60L
            label.endsWith("h", true) -> (label.dropLast(1).toLongOrNull()?.coerceAtLeast(1) ?: 1L) * 60L
            else -> 60L
        }
    }

    private fun computeFirstTrigger(timeLabel: String): Long {
        return try {
            val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
            val parsed = fmt.parse(timeLabel)
            val now = Calendar.getInstance()
            val cal = Calendar.getInstance().apply {
                if (parsed != null) {
                    time = parsed
                    set(Calendar.YEAR, now.get(Calendar.YEAR))
                    set(Calendar.MONTH, now.get(Calendar.MONTH))
                    set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
                }
            }
            cal.timeInMillis
        } catch (e: Exception) {
            System.currentTimeMillis() + 5 * 60 * 1000 // fallback 5 minutes later
        }
    }

    private fun scheduleHydrationReminders(firstTriggerAt: Long, intervalMinutes: Long, notificationType: String) {
        val ctx = requireContext().applicationContext
        val am = ctx.getSystemService(android.content.Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, HydrationReminderReceiver::class.java).apply {
            putExtra("notification_type", notificationType)
        }
        val pi = PendingIntent.getBroadcast(
            ctx,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val intervalMs = intervalMinutes * 60_000L
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, firstTriggerAt, intervalMs, pi)

        // Persist state so UI stays active on next visit
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("reminder_active", true)
            .putString("reminder_interval_label", resources.getStringArray(R.array.reminder_intervals).find { it == intervalMinutesLabel(intervalMinutes) } ?: intervalMinutesLabel(intervalMinutes))
            .putString("reminder_start_time", SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(firstTriggerAt)))
            .putString("reminder_type", notificationType)
            .apply()
    }

    private fun sendSetupConfirmation(nextAtMillis: Long) {
        val ctx = requireContext().applicationContext
        val confirmation = Intent(ctx, HydrationReminderReceiver::class.java).apply {
            action = HydrationReminderReceiver.ACTION_SETUP
            putExtra("next_at", nextAtMillis)
        }
        ctx.sendBroadcast(confirmation)
    }

    private fun restoreReminderUI(root: View) {
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", android.content.Context.MODE_PRIVATE)
        val isActive = prefs.getBoolean("reminder_active", false)
        val label = prefs.getString("reminder_interval_label", null)
        val start = prefs.getString("reminder_start_time", null)
        val type = prefs.getString("reminder_type", null)

        val intervalInput: MaterialAutoCompleteTextView? = root.findViewById(R.id.reminderIntervalInput)
        val startTimeInput: TextInputEditText? = root.findViewById(R.id.startTimeInput)
        val notificationTypeInput: MaterialAutoCompleteTextView? = root.findViewById(R.id.notificationTypeInput)
        val statusText: TextView? = root.findViewById(R.id.reminderStatusText)
        val startButton: MaterialButton? = root.findViewById(R.id.startRemindersButton)
        val daysGroup: ChipGroup? = root.findViewById(R.id.activeDaysGroup)

        label?.let { intervalInput?.setText(it, false) }
        start?.let { startTimeInput?.setText(it) }
        type?.let { notificationTypeInput?.setText(it, false) }

        // Restore active days selection
        val savedDays = prefs.getStringSet("reminder_days_set", emptySet()) ?: emptySet()
        daysGroup?.let { group ->
            for (i in 0 until group.childCount) {
                val chip = group.getChildAt(i) as? Chip ?: continue
                chip.isChecked = savedDays.contains(chip.text.toString())
            }
        }

        if (isActive && !start.isNullOrBlank()) {
            val minutes = parseIntervalMinutes(label ?: "")
            val nextAt = computeNextOccurrence(start, minutes)
            val nextFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
            statusText?.text = "Reminders are active. Next at: ${nextFmt.format(Date(nextAt))}"
            startButton?.let { updateStartButtonStyle(it, isActive = true) }
        } else {
            statusText?.text = "Reminders are inactive."
            startButton?.let { updateStartButtonStyle(it, isActive = false) }
        }
    }

    private fun intervalMinutesLabel(minutes: Long): String = when (minutes) {
        15L -> "15m"
        30L -> "30m"
        60L -> "1h"
        120L -> "2h"
        180L -> "3h"
        240L -> "4h"
        300L -> "5h"
        600L -> "10h"
        else -> "${minutes}m"
    }

    // Compute next occurrence time based on a start time label (e.g., "11:30 AM")
    // and an interval in minutes. We keep adding the interval until the time
    // is in the future relative to now.
    private fun computeNextOccurrence(startTimeLabel: String, intervalMinutes: Long): Long {
        return try {
            val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
            val parsed = fmt.parse(startTimeLabel) ?: return System.currentTimeMillis()
            val now = Calendar.getInstance()
            val cal = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.YEAR, now.get(Calendar.YEAR))
                set(Calendar.MONTH, now.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val intervalMs = (intervalMinutes.coerceAtLeast(1)) * 60_000L
            while (cal.timeInMillis <= now.timeInMillis) {
                cal.timeInMillis += intervalMs
            }
            cal.timeInMillis
        } catch (_: Exception) {
            System.currentTimeMillis() + (intervalMinutes.coerceAtLeast(1)) * 60_000L
        }
    }

    private fun cancelHydrationReminders() {
        val ctx = requireContext().applicationContext
        val am = ctx.getSystemService(android.content.Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, HydrationReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)

        val prefs = requireContext().getSharedPreferences("ayubo_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("reminder_active", false)
            .remove("reminder_start_time")
            .apply()
    }

    private fun updateStartButtonStyle(button: MaterialButton, isActive: Boolean) {
        if (isActive) {
            button.text = "Stop Reminders"
            button.backgroundTintList = android.content.res.ColorStateList.valueOf(
                requireContext().getColor(R.color.reminder_stop_bg)
            )
        } else {
            button.text = "Start Reminders"
            button.backgroundTintList = android.content.res.ColorStateList.valueOf(
                requireContext().getColor(R.color.brand_green)
            )
        }
    }

    private fun saveActiveDays(group: ChipGroup) {
        val selected = mutableSetOf<String>()
        for (i in 0 until group.childCount) {
            val chip = group.getChildAt(i) as? Chip ?: continue
            if (chip.isChecked) selected += chip.text.toString()
        }
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putStringSet("reminder_days_set", selected).apply()
    }
}

