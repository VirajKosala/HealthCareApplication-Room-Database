package com.example.healthcare.ui.profile

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.imageview.ShapeableImageView
import android.net.Uri
import android.content.Intent
import android.widget.Button
import android.content.Context
import android.text.InputType
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.example.healthcare.R
import com.example.healthcare.ui.base.BaseFragment
import com.example.healthcare.data.model.Habit
import com.example.healthcare.data.model.Mood

class ProfileFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_profile
    override val titleRes: Int = R.string.title_profile

    // Activity Result launchers for Backup/Restore (API 19+)
    private lateinit var createBackupFile: ActivityResultLauncher<String>
    private lateinit var openRestoreFile: ActivityResultLauncher<Array<String>>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
            createBackupFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                if (uri != null) performBackup(uri)
            }
            openRestoreFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) performRestore(uri)
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        refreshProfileUI()
        refreshSummaryCards()
        view.findViewById<View?>(R.id.btnEditProfile)?.setOnClickListener {
            startActivity(Intent(requireContext(), EditProfileActivity::class.java))
        }
        // Settings: Backup/Restore
        view.findViewById<View?>(R.id.rowBackup)?.setOnClickListener { startBackupFlow() }
        view.findViewById<View?>(R.id.rowRestore)?.setOnClickListener { startRestoreFlow() }
        view.findViewById<View?>(R.id.rowChangePassword)?.setOnClickListener { changePinDialog() }
    }

    override fun onResume() {
        super.onResume()
        refreshProfileUI()
        refreshSummaryCards()
    }

    private fun refreshProfileUI() {
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val name = getStringSafe(prefs, "profile_name") ?: "TestName"
        val age = getIntSafe(prefs, "profile_age") ?: 24
        val email = getStringSafe(prefs, "profile_email") ?: ""
        val height = when {
            prefs.contains("profile_height_m") -> getFloatSafe(prefs, "profile_height_m") ?: 0f
            else -> (getFloatSafe(prefs, "profile_height_cm") ?: 0f) / 100f
        }
        val weight = getFloatSafe(prefs, "profile_weight_kg") ?: 0f
        val avatarUri = getStringSafe(prefs, "profile_avatar_uri")

        view?.findViewById<TextView?>(R.id.profileName)?.text = name
        view?.findViewById<TextView?>(R.id.profileAge)?.text = "$age Age"
        view?.findViewById<TextView?>(R.id.profileEmail)?.apply {
            text = email ?: ""
            visibility = if ((email ?: "").isNotEmpty()) View.VISIBLE else View.GONE
        }
        view?.findViewById<TextView?>(R.id.profileHeight)?.apply {
            val show = height > 0f
            text = if (show) String.format(Locale.getDefault(), "%.2f m", height) else ""
            visibility = if (show) View.VISIBLE else View.GONE
        }
        view?.findViewById<TextView?>(R.id.profileWeight)?.apply {
            val show = weight > 0f
            text = if (show) String.format(Locale.getDefault(), "%.0f kg", weight) else ""
            visibility = if (show) View.VISIBLE else View.GONE
        }
        val avatar = view?.findViewById<ShapeableImageView?>(R.id.profileAvatar)
        if (!avatarUri.isNullOrEmpty()) {
            try { avatar?.setImageURI(Uri.parse(avatarUri)) } catch (_: Throwable) {}
        }
    }

    private fun refreshSummaryCards() {
        val root = view ?: return
        val prefsName = "ayubo_prefs"
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val cupMl = 500
        val keyWaterHistory = "water_history_json"
        val keyHabits = "habits_json"

        // --- Mood: % of HAPPY entries in last 7 days ---
        val moodJson = getStringSafe(prefs, "mood_entries_json")
        val moodType = object : TypeToken<List<Mood>>() {}.type
        val allMoods: List<Mood> = if (moodJson.isNullOrEmpty()) emptyList() else try {
            Gson().fromJson<List<Mood>>(moodJson, moodType) ?: emptyList()
        } catch (_: Exception) { emptyList() }
        val cal = Calendar.getInstance()
        cal.time = Date()
        cal.add(Calendar.DAY_OF_YEAR, -6) // include today + past 6 days
        val start = cal.timeInMillis
        val last7 = allMoods.filter { it.timestamp >= start }
        val happyCount = last7.count { it.mood.equals("HAPPY", ignoreCase = true) }
        val moodPct = if (last7.isNotEmpty()) (happyCount * 100 / last7.size) else null
        root.findViewById<TextView?>(R.id.moodSummaryValue)?.text = moodPct?.let { "$it%" } ?: "—%"

        // Determine most frequent mood in the last 7 days and show emoji
        val topMood = last7
            .groupBy { it.mood.trim().uppercase(Locale.getDefault()) }
            .maxByOrNull { it.value.size }?.key
        val emoji = when (topMood) {
            "HAPPY" -> "😊"
            "NEUTRAL" -> "😐"
            "SAD" -> "😞"
            "ANGRY" -> "😠"
            "TIRED" -> "😴"
            else -> if (last7.isEmpty()) "—" else "🙂"
        }
        root.findViewById<TextView?>(R.id.moodSummaryEmoji)?.text = emoji

        // --- Hydration: avg intake over last 7 days (L) ---
        val type = object : TypeToken<Map<String, Int>>() {}.type
        val json = getStringSafe(prefs, keyWaterHistory)
        val storedCups: Map<String, Int> = if (json.isNullOrEmpty()) emptyMap() else try {
            Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap()
        } catch (_: Exception) { emptyMap() }
        val sdfKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val calIter = Calendar.getInstance()
        var totalMl = 0
        var daysCounted = 0
        val todayKey = sdfKey.format(calIter.time)
        val storedDayMlFlag = getStringSafe(prefs, "water_ml_day")
        val todayMl = if (storedDayMlFlag == todayKey) getIntSafe(prefs, "water_ml")?.coerceAtLeast(0) else null
        repeat(7) {
            val key = sdfKey.format(calIter.time)
            val ml = if (key == todayKey && todayMl != null) todayMl else (storedCups[key] ?: 0) * cupMl
            if (ml > 0) {
                totalMl += ml
                daysCounted += 1
            }
            calIter.add(Calendar.DAY_OF_YEAR, -1)
        }
        val hydrationText = if (daysCounted > 0) {
            val avgMl = totalMl.toDouble() / daysCounted.toDouble()
            val avgL = avgMl / 1000.0
            String.format(Locale.getDefault(), "%.1fL", avgL)
        } else {
            "— L"
        }
        root.findViewById<TextView?>(R.id.hydrationSummaryValue)?.text = hydrationText

        // --- Habits: today's completion % ---
        val habitsJson = getStringSafe(prefs, keyHabits)
        val habitsType = object : TypeToken<List<Habit>>() {}.type
        val allHabits: List<Habit> = if (habitsJson.isNullOrEmpty()) emptyList() else try {
            Gson().fromJson<List<Habit>>(habitsJson, habitsType) ?: emptyList()
        } catch (_: Exception) { emptyList() }
        val todayList = filterForToday(allHabits)
        val completed = todayList.count { it.isCompleted }
        val habitsPct = if (todayList.isNotEmpty()) (completed * 100 / todayList.size) else 0
        root.findViewById<TextView?>(R.id.habitsSummaryValue)?.text = "$habitsPct%"

        // --- Sleep: not tracked -> dash ---
        root.findViewById<TextView?>(R.id.sleepSummaryValue)?.text = "— hr"
    }

    // Safe getters to prevent ClassCastException after restore
    private fun getStringSafe(prefs: android.content.SharedPreferences, key: String): String? {
        return try { prefs.getString(key, null) } catch (_: ClassCastException) {
            // If wrong type stored, remove it to avoid future crashes
            prefs.edit().remove(key).apply(); null
        }
    }

    private fun getIntSafe(prefs: android.content.SharedPreferences, key: String): Int? {
        return try { prefs.getInt(key, 0) } catch (_: ClassCastException) {
            // Try to parse from string if possible
            val str = prefs.all[key]?.toString()
            val parsed = str?.toIntOrNull()
            if (parsed != null) { prefs.edit().putInt(key, parsed).apply(); parsed } else { prefs.edit().remove(key).apply(); null }
        }
    }

    private fun getFloatSafe(prefs: android.content.SharedPreferences, key: String): Float? {
        return try { prefs.getFloat(key, 0f) } catch (_: ClassCastException) {
            val any = prefs.all[key]
            val asFloat = when (any) {
                is Number -> any.toFloat()
                is String -> any.toFloatOrNull()
                else -> null
            }
            if (asFloat != null) { prefs.edit().putFloat(key, asFloat).apply(); asFloat } else { prefs.edit().remove(key).apply(); null }
        }
    }

    private fun filterForToday(habits: List<Habit>): List<Habit> {
        val cal = Calendar.getInstance()
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun..7=Sat
        val todayIdx = (dayOfWeek - 1) % 7 // 0=Sun..6=Sat
        return habits.filter { it.repeatDays.isEmpty() || it.repeatDays.contains(todayIdx) }
    }

    private fun changePinDialog() {
        val input = android.widget.EditText(requireContext()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN (4-6 digits)"
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Change Password (PIN)")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val pin = input.text?.toString()?.trim().orEmpty()
                if (pin.length in 4..6 && pin.all { it.isDigit() }) {
                    requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
                        .edit().putString("profile_pin", pin).apply()
                    Toast.makeText(requireContext(), "PIN saved", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(requireContext(), "Enter 4-6 digits", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // -----------------
    // Backup / Restore
    // -----------------
    private fun startBackupFlow() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.KITKAT) {
            Toast.makeText(requireContext(), "Backup not supported on this Android version", Toast.LENGTH_LONG).show()
            return
        }
        val defaultName = "Medislot_Backup_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date()) + ".json"
        createBackupFile.launch(defaultName)
    }

    private fun startRestoreFlow() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.KITKAT) {
            Toast.makeText(requireContext(), "Restore not supported on this Android version", Toast.LENGTH_LONG).show()
            return
        }
        // Allow selecting JSON or plain text backups
        openRestoreFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
    }

    private fun performBackup(uri: Uri) {
        try {
            val appPrefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
            val stepsPrefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
            val payload = mapOf(
                "ayubo_prefs" to appPrefs.all,
                "HealthAppPrefs" to stepsPrefs.all
            )
            val json = Gson().toJson(payload)
            requireContext().contentResolver.openOutputStream(uri)?.use { os ->
                os.write(json.toByteArray(StandardCharsets.UTF_8))
                os.flush()
            }
            Toast.makeText(requireContext(), "Backup saved", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Backup failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun performRestore(uri: Uri) {
        val resolver = requireContext().contentResolver
        val text = try {
            resolver.openInputStream(uri)?.use { ins ->
                BufferedReader(InputStreamReader(ins, StandardCharsets.UTF_8)).readText()
            } ?: run {
                Toast.makeText(requireContext(), "Unable to read file", Toast.LENGTH_LONG).show()
                return
            }
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Restore failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            return
        }
        val type = object : TypeToken<Map<String, Map<String, Any>>>() {}.type
        val root: Map<String, Map<String, Any>> = try { Gson().fromJson(text, type) } catch (_: Exception) {
            Toast.makeText(requireContext(), "Invalid backup format", Toast.LENGTH_LONG).show(); return
        }

        fun putAll(prefsName: String, data: Map<String, Any>?) {
            if (data == null) return
            val sp = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            // Clear existing to avoid stale/wrong-typed values lingering
            sp.edit().clear().apply()
            val editor = sp.edit()
            data.forEach { (k, v) ->
                when (v) {
                    is Boolean -> editor.putBoolean(k, v)
                    is Int -> editor.putInt(k, v)
                    is Float -> editor.putFloat(k, v)
                    is Long -> editor.putLong(k, v)
                    is String -> editor.putString(k, v)
                    is Double -> {
                        val asLong = v.toLong()
                        if (v % 1.0 != 0.0) editor.putFloat(k, v.toFloat())
                        else if (asLong in Int.MIN_VALUE..Int.MAX_VALUE) editor.putInt(k, asLong.toInt())
                        else editor.putLong(k, asLong)
                    }
                    is List<*> -> {
                        val allStrings = v.all { it is String }
                        if (allStrings) editor.putStringSet(k, v.filterIsInstance<String>().toSet())
                        else editor.putString(k, Gson().toJson(v))
                    }
                    else -> editor.putString(k, Gson().toJson(v))
                }
            }
            editor.apply()
        }

        putAll("ayubo_prefs", root["ayubo_prefs"])
        putAll("HealthAppPrefs", root["HealthAppPrefs"])
        refreshProfileUI()
        refreshSummaryCards()
        Toast.makeText(requireContext(), "Restore complete", Toast.LENGTH_SHORT).show()
    }
}

