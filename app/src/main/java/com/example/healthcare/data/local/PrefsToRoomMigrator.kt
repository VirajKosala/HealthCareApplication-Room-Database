package com.example.healthcare.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.healthcare.data.local.dao.HabitDao
import com.example.healthcare.data.local.dao.MoodDao
import com.example.healthcare.data.local.dao.StepDayDao
import com.example.healthcare.data.local.dao.WaterDayDao
import com.example.healthcare.data.local.entity.HabitEntity
import com.example.healthcare.data.local.entity.MoodEntity
import com.example.healthcare.data.local.entity.StepDayEntity
import com.example.healthcare.data.local.entity.WaterDayEntity
import com.example.healthcare.data.model.Habit
import com.example.healthcare.data.model.Mood
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PrefsToRoomMigrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val habitDao: HabitDao,
    private val moodDao: MoodDao,
    private val waterDayDao: WaterDayDao,
    private val stepDayDao: StepDayDao,
    private val gson: Gson = Gson(),
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    private val appPrefsName = "ayubo_prefs"
    private val stepsPrefsName = "HealthAppPrefs"
    private val cupMl = 500

    suspend fun runIfNeeded() = withContext(io) {
        val appPrefs = context.getSharedPreferences(appPrefsName, Context.MODE_PRIVATE)
        if (appPrefs.getBoolean(KEY_MIGRATED, false)) return@withContext

        migrateHabits(appPrefs)
        migrateMoods(appPrefs)
        migrateWater(appPrefs)
        migrateSteps(context.getSharedPreferences(stepsPrefsName, Context.MODE_PRIVATE))

        appPrefs.edit().putBoolean(KEY_MIGRATED, true).apply()
    }

    private suspend fun migrateHabits(prefs: SharedPreferences) {
        val json = prefs.getString("habits_json", null) ?: return
        val type = object : TypeToken<List<Habit>>() {}.type
        val list: List<Habit> = runCatching { gson.fromJson<List<Habit>>(json, type) }.getOrDefault(emptyList())
        if (list.isEmpty()) return
        val entities = list.map {
            HabitEntity(
                id = it.id,
                title = it.title,
                description = it.description,
                targetCount = it.targetCount,
                currentCount = it.currentCount,
                isCompleted = it.isCompleted,
                date = it.date,
                repeatDays = it.repeatDays,
                reminderTimeMillis = it.reminderTimeMillis
            )
        }
        habitDao.upsertAll(entities)
    }

    private suspend fun migrateMoods(prefs: SharedPreferences) {
        val json = prefs.getString("mood_entries_json", null) ?: return
        val type = object : TypeToken<List<Mood>>() {}.type
        val list: List<Mood> = runCatching { gson.fromJson<List<Mood>>(json, type) }.getOrDefault(emptyList())
        if (list.isEmpty()) return
        val entities = list.map { m ->
            MoodEntity(
                id = m.id,
                mood = m.mood,
                note = m.note,
                timestamp = m.timestamp
            )
        }
        moodDao.upsertAll(entities)
    }

    private suspend fun migrateWater(prefs: SharedPreferences) {
        // history in cups per day
        val typeMap = object : TypeToken<Map<String, Int>>() {}.type
        val historyJson = prefs.getString("water_history_json", null)
        val historyCups: Map<String, Int> = if (historyJson.isNullOrEmpty()) emptyMap() else runCatching {
            gson.fromJson<Map<String, Int>>(historyJson, typeMap)
        }.getOrDefault(emptyMap())

        val todayKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val storedDay = prefs.getString("water_ml_day", null)
        val todayMl: Int? = if (storedDay == todayKey) prefs.getInt("water_ml", 0) else null
        val goalMl: Int? = prefs.getInt("water_daily_goal_ml", 0).takeIf { it > 0 }

        val entities = mutableListOf<WaterDayEntity>()
        historyCups.forEach { (day, cups) ->
            val ml = (cups * cupMl).coerceAtLeast(0)
            entities.add(WaterDayEntity(dayKey = day, totalMl = ml, goalMl = goalMl))
        }
        if (todayMl != null) {
            entities.removeAll { it.dayKey == todayKey }
            entities.add(WaterDayEntity(dayKey = todayKey, totalMl = todayMl.coerceAtLeast(0), goalMl = goalMl))
        }
        if (entities.isNotEmpty()) waterDayDao.upsertAll(entities)
    }

    private suspend fun migrateSteps(prefs: SharedPreferences) {
        val all = prefs.all
        if (all.isEmpty()) return
        val sdf = SimpleDateFormat("yyyy_M_d", Locale.getDefault())
        val dayKeyOutFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val entities = mutableListOf<StepDayEntity>()
        all.forEach { (k, v) ->
            if (k.startsWith("steps_")) {
                val rawKey = k.removePrefix("steps_")
                val date = runCatching { sdf.parse(rawKey) }.getOrNull()
                if (date != null) {
                    val steps = when (v) {
                        is Int -> v
                        is Number -> v.toInt()
                        is String -> v.toIntOrNull() ?: 0
                        else -> 0
                    }.coerceAtLeast(0)
                    val dayKey = dayKeyOutFmt.format(date)
                    entities.add(StepDayEntity(dayKey = dayKey, steps = steps))
                }
            }
        }
        if (entities.isNotEmpty()) stepDayDao.upsertAll(entities)
    }

    companion object {
        private const val KEY_MIGRATED = "prefs_migrated_to_room"
    }
}
