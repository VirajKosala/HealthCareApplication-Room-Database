package com.example.healthcare.ui.home

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.View
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.result.contract.ActivityResultContracts
import android.text.InputFilter
import android.text.Spanned
import androidx.core.widget.doOnTextChanged
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.bottomnavigation.BottomNavigationView
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthcare.R
import com.example.healthcare.data.model.Habit
import com.example.healthcare.databinding.FragmentHomeBinding
import com.example.healthcare.ui.base.BaseFragment
import com.example.healthcare.ui.habits.HabitsAdapter
import com.example.healthcare.ui.steps.StepCounterManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.badge.BadgeDrawable
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.AndroidEntryPoint
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import androidx.navigation.fragment.findNavController
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import androidx.lifecycle.lifecycleScope
import com.example.healthcare.data.repository.HealthRepository
import kotlinx.coroutines.launch
 

@AndroidEntryPoint
class HomeFragment : BaseFragment(), SensorEventListener {

    override val layoutRes = R.layout.fragment_home
    override val titleRes = R.string.app_name

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    
    private val viewModel: HomeViewModel by viewModels()
    private lateinit var habitsAdapter: HabitsAdapter
    
    private val defaultStepsGoal = 1000
    private val prefsName = "ayubo_prefs"
    private val keyWaterMl = "water_ml"
    private val keyWaterDailyGoalMl = "water_daily_goal_ml"
    private val cupMl = 500
    private val keyLastMood = "last_mood"
    private val keyLastMoodTime = "last_mood_time"
    
    private val keyHabits = "habits_json"
    private val keyWaterHistory = "water_history_json"
    private val keyStepsGoal = "steps_goal"
    private enum class WaterChartModeHome { WEEKLY, MONTHLY }
    private var waterChartModeHome: WaterChartModeHome = WaterChartModeHome.WEEKLY

    // Step counter manager for automatic tracking
    private var stepCounterManager: StepCounterManager? = null
    private var sensorManager: SensorManager? = null
    private var accelCurrent = 0f
    private var accelLast = 0f
    private var shake = 0f
    private val requestActivityRecPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startStepCounter()
    }

    // Weekly mood chart removed (replaced by Habits Today summary)

    // ----------------------
    // Shake detection for quick mood add
    // ----------------------
    private fun startShakeDetection() {
        val ctx = context ?: return
        sensorManager = ctx.getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val accel = sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) ?: return
        sensorManager?.registerListener(this, accel, android.hardware.SensorManager.SENSOR_DELAY_UI)
        accelCurrent = android.hardware.SensorManager.GRAVITY_EARTH
        accelLast = android.hardware.SensorManager.GRAVITY_EARTH
        shake = 0f
    }

    private fun stopShakeDetection() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: android.hardware.SensorEvent?) {
        if (event?.sensor?.type != android.hardware.Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        accelLast = accelCurrent
        accelCurrent = kotlin.math.sqrt((x * x + y * y + z * z).toDouble()).toFloat()
        val delta = accelCurrent - accelLast
        shake = shake * 0.9f + delta
        if (shake > 12f) {
            onMoodPick("HAPPY")
            shake = 0f
        }
    }

    override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) { }

    // Shake stop is handled in the main onPause() override at the bottom

    private fun setupHomeWeekCalendar() {
        val rv = view?.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.homeCalendarWeek) ?: return
        rv.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)

        // Build current week Sunday..Saturday in Asia/Colombo
        val tz = java.util.TimeZone.getTimeZone("Asia/Colombo")
        val cal = java.util.Calendar.getInstance(tz)
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        val days = (0 until 7).map { i ->
            val c = cal.clone() as java.util.Calendar
            c.add(java.util.Calendar.DAY_OF_YEAR, i)
            c.time
        }

        val header = view?.findViewById<TextView>(R.id.homeCalendarHeader)
        fun updateHeader(date: Date) {
            val fmt = java.text.SimpleDateFormat("EEEE, d MMM yyyy", java.util.Locale.getDefault()).apply { timeZone = tz }
            val todayPrefix = if (isSameDay(date, java.util.Date(), tz)) "Today, " else ""
            header?.text = "$todayPrefix${fmt.format(date)}"
        }

        var selected = days.indexOfFirst { isSameDay(it, java.util.Date(), tz) }.let { if (it >= 0) it else 0 }
        updateHeader(days[selected])

        val adapter = WeekDayAdapter(days, selected) { pos, date ->
            selected = pos
            updateHeader(date)
        }
        rv.adapter = adapter
        rv.post { rv.scrollToPosition(selected) }
    }

    private fun isSameDay(d1: Date, d2: Date, tz: java.util.TimeZone): Boolean {
        val c1 = java.util.Calendar.getInstance(tz).apply { time = d1 }
        val c2 = java.util.Calendar.getInstance(tz).apply { time = d2 }
        return c1.get(java.util.Calendar.YEAR) == c2.get(java.util.Calendar.YEAR) &&
                c1.get(java.util.Calendar.DAY_OF_YEAR) == c2.get(java.util.Calendar.DAY_OF_YEAR)
    }

    // ----------------------
    // Mood pie chart (daily)
    // ----------------------
    private fun refreshMoodPieChartForToday() {
        val view = view ?: return
        val pie = view.findViewById<com.example.healthcare.ui.widgets.MoodPieChartView>(R.id.moodPieChart) ?: return
        val finalMap = computeTodayMoodMap()
        if (finalMap.isEmpty()) {
            pie.setData(mapOf("HAPPY" to 1f, "NEUTRAL" to 0f, "SAD" to 0f, "ANGRY" to 0f, "TIRED" to 0f))
        } else {
            pie.setData(finalMap)
        }
    }

    private fun computeTodayMoodMap(): Map<String, Float> {
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("mood_entries_json", null)
        val type = object : com.google.gson.reflect.TypeToken<List<com.example.healthcare.data.model.Mood>>() {}.type
        val list: List<com.example.healthcare.data.model.Mood> = if (json.isNullOrEmpty()) emptyList() else try {
            com.google.gson.Gson().fromJson<List<com.example.healthcare.data.model.Mood>>(json, type) ?: emptyList()
        } catch (_: Exception) { emptyList() }

        val sdf = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
        val todayKey = sdf.format(java.util.Date())
        val today = list.filter { sdf.format(java.util.Date(it.timestamp)) == todayKey }

        val counts = mutableMapOf(
            "HAPPY" to 0f,
            "NEUTRAL" to 0f,
            "SAD" to 0f,
            "ANGRY" to 0f,
            "TIRED" to 0f
        )
        val otherCounts = mutableMapOf<String, Float>() // key is emoji (e.g., "🙂")
        today.forEach { m ->
            val up = m.mood.uppercase(java.util.Locale.getDefault())
            if (counts.containsKey(up)) {
                counts[up] = counts.getValue(up) + 1f
            } else if (up.startsWith("OTHER:")) {
                val idx = m.mood.indexOf(":")
                if (idx >= 0 && idx + 1 < m.mood.length) {
                    val emoji = m.mood.substring(idx + 1)
                    otherCounts[emoji] = (otherCounts[emoji] ?: 0f) + 1f
                }
            }
        }
        val finalMap = counts + otherCounts
        return finalMap.filterValues { it > 0f }
    }

    // Steps chart moved to its own screen

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHomeBinding.bind(view)
        
        setupViews()
        setupHomeWeekCalendar()
        setupClickListeners()
        setupObservers()
        updateGreeting()
        setupHabitsList()
        refreshTodayHabits()
        refreshWaterFromPrefs()
        refreshWaterChartHome()
        // Update compact date card (Asia/Colombo)
        updateColomboDateCard()
        // Initialize mood of the day card
        updateTodayMoodCard()
        // Update Habits Today summary card
        updateHabitsTodaySummary()
        // Render weekly mood pie (under Habits Today)
        refreshHomeWeeklyMoodPie()
        
        // Init step manager and hide manual toggle button (auto-tracking)
        stepCounterManager = StepCounterManager(requireContext()) { steps ->
            viewModel.onStepsUpdated(steps)
        }
        binding.stepsToggleButton.isVisible = false

        // Prefill target steps input with current goal
        val currentGoal = getStepsGoal()
        binding.stepsGoalInput.setText(currentGoal.toString())
        // Also set current goal label
        binding.stepsGoalText.text = getString(R.string.steps_goal_format, currentGoal)
        // Disallow values outside 1,000..1,000,000 while typing
        val rangeFilter = object : InputFilter {
            override fun filter(
                source: CharSequence?, start: Int, end: Int,
                dest: Spanned?, dstart: Int, dend: Int
            ): CharSequence? {
                val newText = StringBuilder(dest ?: "").apply {
                    replace(dstart, dend, source?.subSequence(start, end)?.toString() ?: "")
                }.toString()
                if (newText.isEmpty()) return null // allow clearing
                // Disallow leading zero as the very first character
                if (newText.length >= 1 && newText[0] == '0') return ""
                // Maximum 7 digits -> up to 1,000,000
                if (newText.length > 7) return ""
                // Allow intermediate typing until 3 digits (so user can reach 1000)
                if (newText.length < 4) return null
                val value = newText.toIntOrNull() ?: return ""
                if (value > 1_000_000) return ""
                return null
            }
        }
        binding.stepsGoalInput.filters = arrayOf(InputFilter.LengthFilter(7), rangeFilter)
        // Live validation error under the field
        binding.stepsGoalInput.doOnTextChanged { text, _, _, _ ->
            val str = text?.toString()?.trim().orEmpty()
            val layout = binding.stepsGoalInputLayout
            if (str.isEmpty()) {
                layout.error = null
                return@doOnTextChanged
            }
            val value = str.toIntOrNull()
            layout.error = when {
                value == null -> "Numbers only"
                value < 1000 -> "Enter at least 1,000"
                value > 1_000_000 -> "Enter at most 1,000,000"
                else -> null
            }
        }

        // Open full Steps chart screen
        binding.btnOpenStepsChart.setOnClickListener {
            findNavController().navigate(R.id.navigation_steps_chart)
        }

        // Home water chart toggle
        view.findViewById<com.google.android.material.button.MaterialButton?>(R.id.btnToggleWaterChartHome)?.setOnClickListener {
            waterChartModeHome = if (waterChartModeHome == WaterChartModeHome.WEEKLY) WaterChartModeHome.MONTHLY else WaterChartModeHome.WEEKLY
            refreshWaterChartHome()
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh in case habits changed on the Habits screen
        refreshTodayHabits()
        // Also refresh water intake from SharedPreferences (synced with Water Level page)
        refreshWaterFromPrefs()
        refreshWaterChartHome()
        // Ensure steps start at 0 on a new day (and small card shows 0 until we store today's steps)
        resetStepsIfNewDay()
        // Update notification bell badge count
        updateBellBadge()
        // Update compact date card when returning to Home
        updateColomboDateCard()
        // Update greeting to reflect any name change from Profile screen
        updateGreeting()
        // Start step counter automatically if permission is granted
        ensureActivityRecognitionPermissionAndStart()
        // Steps chart is now on a dedicated screen
        // Refresh mood pie chart for today
        refreshMoodPieChartForToday()
        // Refresh mood of the day card
        updateTodayMoodCard()
        // Refresh Habits Today summary card
        updateHabitsTodaySummary()
        // Refresh weekly mood pie
        refreshHomeWeeklyMoodPie()
        // Start shake detection
        startShakeDetection()
    }
    
    private fun setupObservers() {
        viewModel.todayHabits.observe(viewLifecycleOwner) { habits ->
            val list = habits ?: emptyList()
            // Keep observer, but our own refresh will supply up-to-date SharedPreferences data
            habitsAdapter.submitList(list)
            binding.emptyState.isVisible = list.isEmpty()
        }

        viewModel.waterIntake.observe(viewLifecycleOwner) { intake ->
            updateWaterIntake(intake ?: 0)
        }

        viewModel.stepsCount.observe(viewLifecycleOwner) { steps ->
            updateSteps(steps ?: 0)
        }

        viewModel.isTrackingSteps.observe(viewLifecycleOwner) { isTracking ->
            updateStepTrackingUI(isTracking == true)
        }

        viewModel.navigateToHabits.observe(viewLifecycleOwner) { shouldNavigate ->
            if (shouldNavigate == true) {
                // Navigate to habits screen
                // TODO: implement navigation when NavController is available
            }
        }

        viewModel.showMoodNoteDialog.observe(viewLifecycleOwner) { show ->
            if (show == true) {
                // Show mood note dialog
                showMoodNoteDialog()
            }
        }
    }

    private fun setupViews() {
        setToolbarTitle("")
        
        // Setup habits RecyclerView
        habitsAdapter = HabitsAdapter(
            onHabitChecked = { habit, isChecked ->
                // Toggle completion and persist, then refresh today's list
                val current = loadAllHabits().toMutableList()
                val idx = current.indexOfFirst { it.id == habit.id }
                if (idx >= 0) {
                    current[idx] = current[idx].copy(isCompleted = isChecked)
                    saveHabits(current)
                    refreshTodayHabits()
                }
            },
            showActions = false,
            backgroundColorRes = R.color.brand_green_light
        )
        
        binding.habitsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = habitsAdapter
        }

        // Hide water add/remove on Home (managed on Water Level page)
        binding.addWaterButton.isVisible = false
        binding.removeWaterButton.isVisible = false
    }

    private fun setupClickListeners() {
        // Water add/remove handled on Water Level page; buttons hidden on Home
        // Navigate to Water Level page when tapping the water card
        binding.waterCard.setOnClickListener {
            activity?.findViewById<BottomNavigationView>(com.example.healthcare.R.id.bottom_navigation)?.selectedItemId = com.example.healthcare.R.id.navigation_steps
        }
        
        binding.stepsToggleButton.setOnClickListener {
            viewModel.onStepsToggle()
        }

        // Open notifications screen from bell and clear badge
        binding.root.findViewById<android.widget.ImageButton>(R.id.notificationButton)?.setOnClickListener {
            val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
            prefs.edit().putInt("notif_count", 0).apply()
            findNavController().navigate(R.id.navigation_notifications)
        }

        // Open Profile screen from top-right profile button
        binding.root.findViewById<android.widget.ImageButton>(R.id.profileButton)?.setOnClickListener {
            findNavController().navigate(R.id.navigation_profile)
        }
        
        binding.viewAllHabits.setOnClickListener {
            // Navigate to Habits tab
            activity?.findViewById<BottomNavigationView>(com.example.healthcare.R.id.bottom_navigation)?.selectedItemId = com.example.healthcare.R.id.navigation_habits
        }
        
        // Mood emoji card removed from Home layout

        // Water chart moved to Water Level screen

        // Save target steps
        binding.stepsGoalSaveButton.setOnClickListener {
            val text = binding.stepsGoalInput.text?.toString()?.trim().orEmpty()
            val value = text.toIntOrNull()
            // If current input is invalid, show error and do not save
            val layout = binding.stepsGoalInputLayout
            if (value == null || value < 1000 || value > 1_000_000) {
                layout.error = when {
                    value == null -> "Numbers only"
                    value < 1000 -> "Enter at least 1,000"
                    else -> "Enter at most 1,000,000"
                }
                return@setOnClickListener
            }
            val newGoal = value
            setStepsGoal(newGoal)
            binding.stepsGoalText.text = getString(R.string.steps_goal_format, newGoal)
            // Recompute progress with current steps
            val steps = viewModel.stepsCount.value ?: 0
            binding.stepsProgressBar.progress = (steps.toFloat() / newGoal * 100).toInt().coerceAtMost(100)
            layout.error = null
        }
    }
    
    private fun updateWaterIntake(cups: Int, maxCups: Int) {
        binding.waterIntakeText.text = getString(R.string.water_intake_count, cups, maxCups)
        // Ensure we don't divide by zero and cap the progress at 100%
        val pct = if (maxCups > 0) {
            (cups.toFloat() / maxCups * 100).toInt().coerceIn(0, 100)
        } else {
            0
        }
        binding.waterProgressBar.max = 100
        binding.waterProgressBar.progress = pct
        binding.waterPercentHomeText?.text = "$pct%"
    }
    // Backward compatibility for any existing observers using only cups
    private fun updateWaterIntake(intake: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val goal = prefs.getInt(keyWaterDailyGoalMl, 4000).coerceIn(1000, 10000)
        val maxCups = (goal / cupMl).coerceAtLeast(1)
        updateWaterIntake(intake.coerceIn(0, maxCups), maxCups)
    }

    private fun refreshWaterFromPrefs() {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val todayKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault()).format(java.util.Date())
        val goal = prefs.getInt(keyWaterDailyGoalMl, 4000).coerceIn(1000, 10000)
        val maxCupsDyn = (goal / cupMl).coerceAtLeast(1)

        // Get current water intake from shared prefs (same source as water level page)
        val storedDay = prefs.getString("water_ml_day", "")
        val totalMl = if (storedDay == todayKey) {
            prefs.getInt("water_ml", 0)
        } else {
            // Reset for new day
            prefs.edit().putString("water_ml_day", todayKey).putInt("water_ml", 0).apply()
            0
        }
        
        val cupsRaw = (totalMl / cupMl).coerceAtLeast(0)
        val cupsDisplay = cupsRaw.coerceIn(0, maxCupsDyn)
        
        // Update water intake display using the proper method that handles progress calculation
        updateWaterIntake(cupsDisplay, maxCupsDyn)
        
        // Update water intake using ViewModel's public methods
        val cups = (totalMl / cupMl).coerceAtLeast(0)
        // Set the water intake through the ViewModel's public methods
        if (cups > (viewModel.waterIntake.value ?: 0)) {
            // Only update if we're increasing the water intake
            repeat(cups - (viewModel.waterIntake.value ?: 0)) {
                viewModel.onAddWater()
            }
        } else if (cups < (viewModel.waterIntake.value ?: 0)) {
            // Only update if we're decreasing the water intake
            repeat((viewModel.waterIntake.value ?: 0) - cups) {
                viewModel.onRemoveWater()
            }
        }
        
        // Store in history for charts
        updateWaterHistory(todayKey, cupsRaw)
        
        // Refresh the water chart
        refreshWaterChartHome()
    }
    
    private fun updateSteps(steps: Int) {
        // Baseline logic: sensor gives cumulative count since boot. We subtract today's baseline so display starts at 0.
        val prefsDay = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val todayKey = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault()).format(java.util.Date())
        var baseline = prefsDay.getInt("steps_baseline_" + todayKey, -1)
        if (baseline < 0) {
            // First reading today: set baseline to current cumulative and show 0
            baseline = steps.coerceAtLeast(0)
            prefsDay.edit().putInt("steps_baseline_" + todayKey, baseline).apply()
        }
        val delta = (steps - baseline).coerceAtLeast(0)
        // Persist today's per-day steps for charts and display
        prefsDay.edit().putInt("steps_" + todayKey, delta).apply()

        val formattedSteps = String.format(Locale.getDefault(), "%,d", delta)
        binding.stepsCountText.text = formattedSteps
        val goal = getStepsGoal()
        binding.stepsGoalText.text = getString(R.string.steps_goal_format, goal)
        binding.stepsProgressBar.progress = (delta.toFloat() / goal * 100).toInt().coerceAtMost(100)
    }
    
    private fun updateStepTrackingUI(isTracking: Boolean) {
        binding.stepsToggleButton.text = getString(if (isTracking) R.string.stop_tracking else R.string.start_tracking)
    }
    
    private fun setupHabitsList() {
        // The list will be refreshed from SharedPreferences filtered for today
    }

    private fun updateBellBadge() {
        // No-op to remove the blue badge on the bell icon
        // If a badge had been attached previously, ensure it is not visible
        val bell = binding.root.findViewById<android.widget.ImageButton>(R.id.notificationButton) ?: return
        try {
            val badge = com.google.android.material.badge.BadgeDrawable.create(requireContext()).apply {
                isVisible = false
                number = 0
            }
            com.google.android.material.badge.BadgeUtils.attachBadgeDrawable(badge, bell)
        } catch (_: Throwable) {
            // Safe fallback: ignore if Badge APIs change
        }
    }
    
    private fun updateGreeting() {
        // Generate greeting based on Asia/Colombo time
        val timeZone = TimeZone.getTimeZone("Asia/Colombo")
        val calendar = Calendar.getInstance(timeZone)
        val hour = calendar.get(Calendar.HOUR_OF_DAY)

        val periodRes = when {
            hour in 5..11 -> R.string.good_morning
            hour in 12..16 -> R.string.good_afternoon
            else -> R.string.good_evening // 17:00â€“23:59 and 00:00â€“04:59
        }

        val period = getString(periodRes)
        binding.greetingSmallText.text = getString(R.string.hello_period, period)
        // Read the saved profile name so Home shows the same name as Profile
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val name = prefs.getString("profile_name", "TestName") ?: "TestName"
        binding.greetingNameText.text = name
    }

    private fun updateColomboDateCard() {
        val root = view ?: return
        val weekdayTv = root.findViewById<TextView?>(R.id.dateWeekday) ?: return
        val dayTv = root.findViewById<TextView?>(R.id.dateDay) ?: return
        val monthYearTv = root.findViewById<TextView?>(R.id.dateMonthYear) ?: return

        val tz = TimeZone.getTimeZone("Asia/Colombo")
        val now = Date()
        val weekday = SimpleDateFormat("EEEE", Locale.getDefault()).apply { timeZone = tz }.format(now)
        val day = SimpleDateFormat("d", Locale.getDefault()).apply { timeZone = tz }.format(now)
        val monthYear = SimpleDateFormat("MMM yyyy", Locale.getDefault()).apply { timeZone = tz }.format(now)

        weekdayTv.text = weekday.uppercase(Locale.getDefault())
        dayTv.text = day
        monthYearTv.text = monthYear.uppercase(Locale.getDefault())
    }

    // Compute and render today's dominant mood with emoji and percentage on the compact card
    private fun updateTodayMoodCard() {
        val root = view ?: return
        val emojiTv = root.findViewById<TextView?>(R.id.moodEmojiText) ?: return
        val nameTv = root.findViewById<TextView?>(R.id.moodNameText) ?: return
        val pctTv = root.findViewById<TextView?>(R.id.moodPercentText) ?: return

        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("mood_entries_json", null)
        val type = object : com.google.gson.reflect.TypeToken<List<com.example.healthcare.data.model.Mood>>() {}.type
        val list: List<com.example.healthcare.data.model.Mood> = if (json.isNullOrEmpty()) emptyList() else try {
            com.google.gson.Gson().fromJson<List<com.example.healthcare.data.model.Mood>>(json, type) ?: emptyList()
        } catch (_: Exception) { emptyList() }

        val sdf = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
        val todayKey = sdf.format(java.util.Date())
        val today = list.filter { sdf.format(java.util.Date(it.timestamp)) == todayKey }

        val todayMap = computeTodayMoodMap()
        if (todayMap.isEmpty()) {
            // Fallback to last picked mood if available, otherwise NEUTRAL
            val last = prefs.getString("last_mood", null)?.uppercase(java.util.Locale.getDefault())
            emojiTv.text = emojiForHome(last ?: "NEUTRAL")
            nameTv.text = (last ?: "NEUTRAL")
            pctTv.text = "0%"
            return
        }
        val total = todayMap.values.sum()
        val (topKey, topVal) = todayMap.maxBy { it.value }
        val core = setOf("HAPPY","NEUTRAL","SAD","ANGRY","TIRED")
        if (core.contains(topKey)) {
            emojiTv.text = emojiForHome(topKey)
            nameTv.text = topKey
        } else {
            // topKey is an emoji string from OTHER
            emojiTv.text = topKey
            nameTv.text = "OTHER"
        }
        val pct = (topVal * 100.0 / total).toInt().coerceIn(0, 100)
        pctTv.text = "$pct%"
    }

    private fun mostFrequentOtherEmoji(today: List<com.example.healthcare.data.model.Mood>): String? {
        if (today.isEmpty()) return null
        val counts = mutableMapOf<String, Int>()
        today.forEach { m ->
            val up = m.mood.uppercase(java.util.Locale.getDefault())
            if (up.startsWith("OTHER:")) {
                val idx = m.mood.indexOf(":")
                if (idx >= 0 && idx + 1 < m.mood.length) {
                    val emoji = m.mood.substring(idx + 1)
                    counts[emoji] = (counts[emoji] ?: 0) + 1
                }
            }
        }
        if (counts.isEmpty()) return null
        return counts.maxBy { it.value }.key
    }

    private fun emojiForHome(mood: String): String = when (mood.uppercase(Locale.getDefault())) {
        "HAPPY" -> "😊"
        "NEUTRAL" -> "😐"
        "SAD" -> "😞"
        "ANGRY" -> "😠"
        "TIRED" -> "😴"
        "OTHER" -> "✨"
        else -> "🙂"
    }
    
    private fun showMoodNoteDialog() {
        // Implement mood note dialog
        // When submitted, call viewModel.onMoodNoteSubmitted(note, mood)
        // When cancelled, call viewModel.onMoodNoteCancelled()
    }

    private fun onMoodPick(mood: String) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(keyLastMood, mood)
            .putLong(keyLastMoodTime, System.currentTimeMillis())
            .apply()
        val (title, body) = suggestionFor(mood)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(body)
            .setPositiveButton(android.R.string.ok, null)
            .show()
        // Update pie immediately based on last mood pick
        refreshMoodPieChartForToday()
        // Also refresh mood card
        updateTodayMoodCard()
    }

    private fun suggestionFor(mood: String): Pair<String, String> = when (mood) {
        "HAPPY" -> "😊 Happy" to "You're feeling great today! Keep the good vibes going — how about a short walk, listening to your favorite song, or a 5-minute meditation to recharge even more?"
        "NEUTRAL" -> "😐 Neutral" to "📝 Feeling in the middle? That's okay. Try jotting down a quick thought in your journal or take a few deep breaths to reset your mind."
        "SAD" -> "😞 Sad" to "💙 It's okay to have tough days. Take a moment for slow breathing, read an uplifting quote, or reach out to someone you trust — you don't have to go through it alone."
        else -> "" to ""
    }

    private fun refreshTodayHabits() {
        viewModel.todayHabits.observe(viewLifecycleOwner) { habits ->
            val todayHabits = habits ?: return@observe
            habitsAdapter.submitList(todayHabits)
            binding.emptyState.isVisible = todayHabits.isEmpty()
            updateHabitsTodaySummary()
        }
    }

    // ----------------------
    // Habits Today summary card (count and progress)
    // ----------------------
    private fun updateHabitsTodaySummary() {
        val root = view ?: return
        val countTv = root.findViewById<android.widget.TextView?>(R.id.habitsTodayCountText) ?: return
        val pctTv = root.findViewById<android.widget.TextView?>(R.id.habitsTodayPercentText) ?: return
        val bar = root.findViewById<android.widget.ProgressBar?>(R.id.habitsTodayProgressBar) ?: return

        viewModel.todayHabits.value?.let { habits ->
            val todayHabits = habits.filter { habit ->
                val calendar = Calendar.getInstance()
                val today = calendar.get(Calendar.DAY_OF_WEEK)
                // Convert Calendar.DAY_OF_WEEK (1=Sunday) to our repeatDays format (0=Sunday)
                val dayOfWeek = (today - 1) % 7
                dayOfWeek in habit.repeatDays
            }
            
            val total = todayHabits.size
            val completed = todayHabits.count { it.isCompleted || (it.targetCount > 0 && it.currentCount >= it.targetCount) }
            val percent = if (total == 0) 0 else ((completed.toFloat() / total) * 100).toInt().coerceIn(0, 100)

            countTv.text = "$completed / $total"
            bar.progress = percent
            pctTv.text = "$percent% complete"
        }
    }

    // Home water chart uses the same data as Water Level screen (SharedPreferences)
    private fun refreshWaterChartHome() {
        val root = view ?: return
        val title = root.findViewById<android.widget.TextView?>(R.id.waterChartTitleHome)
        val toggle = root.findViewById<com.google.android.material.button.MaterialButton?>(R.id.btnToggleWaterChartHome)
        val chart = root.findViewById<com.example.healthcare.ui.widgets.WeeklyWaterChartView?>(R.id.weeklyWaterChartHome)
        if (title == null || toggle == null || chart == null) return

        when (waterChartModeHome) {
            WaterChartModeHome.WEEKLY -> {
                val (days, valuesMl) = buildWeekSeriesSundayToSaturdayMl()
                title.text = "Weekly Water Intake"
                toggle.text = "Monthly"
                // Y-axis auto for up to 10L; use default when goal < 10L
                 chart.setYAxisMl(null, null)
                // dynamic max cups based on daily goal
                val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                val goalMl = prefs.getInt(keyWaterDailyGoalMl, 4000)
                val dynamicMaxCups = (goalMl / cupMl).coerceAtLeast(1)
                chart.setDataMl(days, valuesMl, dynamicMaxCups)
            }
            WaterChartModeHome.MONTHLY -> {
                val (labels, vals) = buildCalendarYearSeries()
                title.text = "Monthly Water Intake"
                toggle.text = "Weekly"
                // Set a larger Y-axis for monthly totals (ml)
                chart.setYAxisMl(150000, 15000)
                val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                val goalMl = prefs.getInt(keyWaterDailyGoalMl, 4000)
                val dynamicMaxCups = (goalMl / cupMl).coerceAtLeast(1)
                chart.setData(labels, vals, dynamicMaxCups)
            }
        }
    }

    private fun updateWaterHistory(dayKey: String, cups: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val type = object : TypeToken<MutableMap<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val map: MutableMap<String, Int> = if (json.isNullOrEmpty()) {
            mutableMapOf()
        } else {
            try {
                Gson().fromJson<MutableMap<String, Int>>(json, type) ?: mutableMapOf()
            } catch (_: Exception) {
                mutableMapOf()
            }
        }
        map[dayKey] = cups
        prefs.edit().putString(keyWaterHistory, Gson().toJson(map)).apply()
    }

    private fun buildWeekSeriesSundayToSaturday(): Pair<List<String>, List<Int>> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val type = object : TypeToken<Map<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val stored: Map<String, Int> = if (json.isNullOrEmpty()) {
            emptyMap()
        } else {
            try {
                Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap()
            } catch (_: Exception) {
                emptyMap()
            }
        }

        val cal = java.util.Calendar.getInstance()
        // Move to Sunday of the current week
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }

        val sdfKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val sdfDay = SimpleDateFormat("EEE", Locale.getDefault())

        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()
        val todayKeyNow = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val prefsRoot = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        // Iterate Sunday -> Saturday
        for (i in 0 until 7) {
            val date = cal.time
            val key = sdfKey.format(date)
            val dayLabel = sdfDay.format(date)
            labels.add(dayLabel)
            val baseVal = stored[key] ?: 0
            // If this is today, override with latest ml-based value to avoid stale/capped history
            val finalVal = if (key == todayKeyNow) {
                val storedDayMl = prefsRoot.getString("water_ml_day", null)
                if (storedDayMl == todayKeyNow) (prefsRoot.getInt("water_ml", 0) / 500).coerceAtLeast(0) else baseVal
            } else baseVal
            values.add(finalVal)
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return labels to values
    }

    // Weekly series in milliliters for precise rendering (supports 250ml, 750ml, etc.)
    private fun buildWeekSeriesSundayToSaturdayMl(): Pair<List<String>, List<Int>> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val type = object : TypeToken<Map<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val storedCups: Map<String, Int> = if (json.isNullOrEmpty()) {
            emptyMap()
        } else {
            try { Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap() } catch (_: Exception) { emptyMap() }
        }

        val cal = java.util.Calendar.getInstance()
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }

        val sdfKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val sdfDay = SimpleDateFormat("EEE", Locale.getDefault())
        val labels = mutableListOf<String>()
        val valuesMl = mutableListOf<Int>()
        val todayKeyNow = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val prefsRoot = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)

        for (i in 0 until 7) {
            val date = cal.time
            val key = sdfKey.format(date)
            labels.add(sdfDay.format(date))
            // Start with history in cups and convert to ml
            var ml = (storedCups[key] ?: 0) * cupMl
            // If today, use exact ml from water_ml (not quantized to cups)
            if (key == todayKeyNow) {
                val storedDayMl = prefsRoot.getString("water_ml_day", null)
                if (storedDayMl == todayKeyNow) ml = prefsRoot.getInt("water_ml", 0).coerceAtLeast(0)
            }
            valuesMl.add(ml)
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return labels to valuesMl
    }

    private fun buildCalendarYearSeries(): Pair<List<String>, List<Int>> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val type = object : TypeToken<Map<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val stored: Map<String, Int> = if (json.isNullOrEmpty()) emptyMap() else try {
            Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap()
        } catch (_: Exception) { emptyMap() }

        // Start at Jan 1st of the current year
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.MONTH, java.util.Calendar.JANUARY)
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        val targetYear = cal.get(java.util.Calendar.YEAR)

        val sdfKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val sdfMonthLabel = SimpleDateFormat("MMM", Locale.getDefault())

        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()

        for (m in 0 until 12) {
            val monthStart = cal.clone() as java.util.Calendar
            val monthLabel = sdfMonthLabel.format(monthStart.time)

            // iterate through days of this month
            var totalCups = 0
            var dayCount = 0
            while ((cal.get(java.util.Calendar.MONTH) == monthStart.get(java.util.Calendar.MONTH)) &&
                (cal.get(java.util.Calendar.YEAR) == targetYear)) {
                val key = sdfKey.format(cal.time)
                val cups = stored[key] ?: 0
                totalCups += cups
                dayCount += 1
                cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            }

            // Use TOTAL cups for the month (not average) to be visible on large monthly scale
            labels.add(monthLabel)
            values.add(totalCups)
        }

        return labels to values
    }

    private fun loadAllHabits(): List<Habit> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val json = prefs.getString(keyHabits, null) ?: return emptyList()
        val type = object : TypeToken<List<Habit>>() {}.type
        return try {
            Gson().fromJson<List<Habit>>(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveHabits(list: List<Habit>) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit().putString(keyHabits, Gson().toJson(list)).apply()
    }

    private fun filterForToday(habits: List<Habit>): List<Habit> {
        val cal = Calendar.getInstance(TimeZone.getDefault())
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun..7=Sat
        val todayIdx = (dayOfWeek - 1) % 7 // 0=Sun..6=Sat
        return habits.filter { h ->
            // If repeatDays empty, consider it valid every day; otherwise must contain today
            h.repeatDays.isEmpty() || h.repeatDays.contains(todayIdx)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun ensureActivityRecognitionPermissionAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                requireContext(),
                android.Manifest.permission.ACTIVITY_RECOGNITION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestActivityRecPermission.launch(android.Manifest.permission.ACTIVITY_RECOGNITION)
                return
            }
        }
        startStepCounter()
    }

    private fun startStepCounter() {
        val mgr = stepCounterManager ?: return
        if (mgr.isAvailable) {
            mgr.start()
        } else {
            // Optionally show a dialog/toast that the device lacks a step counter sensor
        }
    }

    override fun onPause() {
        super.onPause()
        // Stop sensors when leaving screen
        stopShakeDetection()
        stepCounterManager?.stop()
    }

    // --- Steps goal helpers ---
    private fun getStepsGoal(): Int {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        return prefs.getInt(keyStepsGoal, defaultStepsGoal)
    }

    private fun setStepsGoal(goal: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit().putInt(keyStepsGoal, goal).apply()
    }

    // Reset today's steps to 0 at the start of a new day so the small card and charts start fresh
    private fun resetStepsIfNewDay() {
        val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val sdf = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault())
        val todayKey = sdf.format(java.util.Date())
        val lastDay = prefs.getString("steps_last_day", null)
        if (lastDay != todayKey) {
            prefs.edit()
                .putString("steps_last_day", todayKey)
                .putInt("steps_" + todayKey, 0)
                .putInt("steps_baseline_" + todayKey, -1) // unset baseline for today
                .apply()
            // Ensure the small steps card shows 0 immediately
            updateSteps(0)
        } else {
            // Same day: if today's per-day entry is missing, create it with 0 and show 0
            val hasToday = prefs.contains("steps_" + todayKey)
            if (!hasToday) {
                prefs.edit()
                    .putInt("steps_" + todayKey, 0)
                    .putInt("steps_baseline_" + todayKey, -1)
                    .apply()
                updateSteps(0)
            }
        }
    }

    

    private fun buildWeeklyStepsSeries(): Quadruple<List<String>, List<Int>, Int, Int> {
        val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val cal = java.util.Calendar.getInstance()
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        val sdfKeyRepo = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault())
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
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        val yMax = ((maxVal + 999) / 1000) * 1000 + 1000 // round up to next 1000 + headroom
        val yStep = maxOf(1000, yMax / 5)
        return Quadruple(labels, values, yMax, yStep)
    }

    private fun buildMonthlyStepsSeries(): Quadruple<List<String>, List<Int>, Int, Int> {
        val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.MONTH, java.util.Calendar.JANUARY)
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        val targetYear = cal.get(java.util.Calendar.YEAR)
        val sdfKeyRepo = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault())
        val sdfMonth = SimpleDateFormat("MMM", Locale.getDefault())
        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()
        var maxVal = 0
        for (m in 0 until 12) {
            val monthStart = cal.clone() as java.util.Calendar
            labels.add(sdfMonth.format(monthStart.time))
            var monthTotal = 0
            while (cal.get(java.util.Calendar.MONTH) == monthStart.get(java.util.Calendar.MONTH) &&
                cal.get(java.util.Calendar.YEAR) == targetYear) {
                val key = "steps_" + sdfKeyRepo.format(cal.time)
                monthTotal += prefs.getInt(key, 0)
                cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            values.add(monthTotal)
            if (monthTotal > maxVal) maxVal = monthTotal
        }
        val yMax = ((maxVal + 9999) / 10000) * 10000 + 10000 // round to next 10k + headroom
        val yStep = maxOf(2000, yMax / 5)
        return Quadruple(labels, values, yMax, yStep)
    }

    

    private fun buildLast7DayMoodSeries(): Pair<List<String>, List<Float>> {
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("mood_entries_json", null)
        val type = object : com.google.gson.reflect.TypeToken<List<com.example.healthcare.data.model.Mood>>() {}.type
        val all: List<com.example.healthcare.data.model.Mood> = if (json.isNullOrEmpty()) emptyList() else try {
            com.google.gson.Gson().fromJson<List<com.example.healthcare.data.model.Mood>>(json, type) ?: emptyList()
        } catch (_: Exception) { emptyList() }

        val cal = java.util.Calendar.getInstance()
        val days = (6 downTo 0).map { offset ->
            val c = cal.clone() as java.util.Calendar
            c.add(java.util.Calendar.DAY_OF_YEAR, -offset)
            c.time
        }
        val sdfKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
        val sdfLabel = java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault())

        val grouped = all.groupBy { m -> sdfKey.format(java.util.Date(m.timestamp)) }
        val labels = mutableListOf<String>()
        val values = mutableListOf<Float>()
        days.forEach { d ->
            val key = sdfKey.format(d)
            labels.add(sdfLabel.format(d))
            val dayList = grouped[key].orEmpty()
            if (dayList.isEmpty()) {
                values.add(0f)
            } else {
                val score = dayList.map { moodScore(it.mood) }.average().toFloat()
                values.add(score)
            }
        }
        return labels to values
    }

    private fun moodScore(mood: String): Int = when (mood.uppercase(java.util.Locale.getDefault())) {
        "HAPPY" -> 5
        "NEUTRAL" -> 3
        "SAD" -> 1
        "ANGRY" -> 1
        "TIRED" -> 2
        else -> 3
    }

    // ----------------------
    // Weekly Mood Pie (Home under Habits Today)
    // ----------------------
    private fun refreshHomeWeeklyMoodPie() {
        val root = view ?: return
        val chart = root.findViewById<com.github.mikephil.charting.charts.PieChart?>(R.id.homeMoodWeeklyPie) ?: return

        val data = buildWeeklyMoodDistribution()

        val entries = if (data.isEmpty()) {
            mutableListOf(com.github.mikephil.charting.data.PieEntry(1f, "No data"))
        } else {
            data.entries.map { (k, v) -> com.github.mikephil.charting.data.PieEntry(v, k) }.toMutableList()
        }

        val ctx = requireContext()
        val colors = mutableListOf(
            androidx.core.content.ContextCompat.getColor(ctx, R.color.mood_happy),   // HAPPY
            androidx.core.content.ContextCompat.getColor(ctx, R.color.mood_neutral), // NEUTRAL
            androidx.core.content.ContextCompat.getColor(ctx, R.color.mood_sad),     // SAD
            androidx.core.content.ContextCompat.getColor(ctx, R.color.mood_angry),   // ANGRY
            androidx.core.content.ContextCompat.getColor(ctx, R.color.mood_tired)    // TIRED
        )

        val set = com.github.mikephil.charting.data.PieDataSet(entries, "Week").apply {
            sliceSpace = 2f
            valueTextSize = 12f
            valueTextColor = android.graphics.Color.BLACK
            this.colors = colors
        }

        chart.data = com.github.mikephil.charting.data.PieData(set).apply {
            setValueFormatter(com.github.mikephil.charting.formatter.PercentFormatter(chart))
        }
        chart.setUsePercentValues(true)
        chart.description = com.github.mikephil.charting.components.Description().apply { text = "" }
        chart.legend.isEnabled = true
        chart.setDrawEntryLabels(true)
        chart.setEntryLabelColor(android.graphics.Color.BLACK)
        chart.holeRadius = 35f
        chart.transparentCircleRadius = 40f
        chart.invalidate()
    }

    private fun buildWeeklyMoodDistribution(): Map<String, Float> {
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("mood_entries_json", null)
        val type = object : com.google.gson.reflect.TypeToken<List<com.example.healthcare.data.model.Mood>>() {}.type
        val all: List<com.example.healthcare.data.model.Mood> = if (json.isNullOrEmpty()) emptyList() else try {
            com.google.gson.Gson().fromJson<List<com.example.healthcare.data.model.Mood>>(json, type) ?: emptyList()
        } catch (_: Exception) { emptyList() }

        val endCal = java.util.Calendar.getInstance()
        endCal.set(java.util.Calendar.HOUR_OF_DAY, 23)
        endCal.set(java.util.Calendar.MINUTE, 59)
        endCal.set(java.util.Calendar.SECOND, 59)
        endCal.set(java.util.Calendar.MILLISECOND, 999)
        val endMillis = endCal.timeInMillis
        val startCal = endCal.clone() as java.util.Calendar
        startCal.add(java.util.Calendar.DAY_OF_YEAR, -6)
        startCal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        startCal.set(java.util.Calendar.MINUTE, 0)
        startCal.set(java.util.Calendar.SECOND, 0)
        startCal.set(java.util.Calendar.MILLISECOND, 0)
        val startMillis = startCal.timeInMillis

        val slice = all.filter { it.timestamp in startMillis..endMillis }

        val base = mutableMapOf(
            "HAPPY" to 0f,
            "NEUTRAL" to 0f,
            "SAD" to 0f,
            "ANGRY" to 0f,
            "TIRED" to 0f
        )
        val other = mutableMapOf<String, Float>()
        slice.forEach { m ->
            val up = m.mood.uppercase(java.util.Locale.getDefault())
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
        val merged = (base + other).filterValues { it > 0f }
        val total = merged.values.sum()
        if (total <= 0f) return emptyMap()
        return merged.mapValues { it.value / total * 100f }
    }

    // Simple data holder since Kotlin Triple is only 3 values
    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}

