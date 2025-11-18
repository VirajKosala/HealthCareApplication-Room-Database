package com.example.healthcare.data.repository

import com.example.healthcare.data.local.dao.HabitDao
import com.example.healthcare.data.local.dao.MoodDao
import com.example.healthcare.data.local.dao.StepDayDao
import com.example.healthcare.data.local.dao.WaterDayDao
import com.example.healthcare.data.local.dao.SettingsDao
import com.example.healthcare.data.local.dao.NotificationsDao
import com.example.healthcare.data.local.entity.HabitEntity
import com.example.healthcare.data.local.entity.MoodEntity
import com.example.healthcare.data.local.entity.StepDayEntity
import com.example.healthcare.data.local.entity.WaterDayEntity
import com.example.healthcare.data.local.entity.AppSettingEntity
import com.example.healthcare.data.local.entity.NotificationEntity
import com.example.healthcare.data.model.Habit
import com.example.healthcare.data.model.Mood
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.*

class HealthRepository(
    private val habitDao: HabitDao,
    private val moodDao: MoodDao,
    private val waterDayDao: WaterDayDao,
    private val stepDayDao: StepDayDao,
    private val settingsDao: SettingsDao,
    private val notificationsDao: NotificationsDao
) {
    // Habits
    fun observeHabits(): Flow<List<Habit>> = habitDao.getAll().map { it.map { e -> e.toModel() } }

    suspend fun upsertHabit(h: Habit) {
        habitDao.upsert(h.toEntity())
    }

    suspend fun upsertHabits(list: List<Habit>) {
        habitDao.upsertAll(list.map { it.toEntity() })
    }

    suspend fun deleteHabitById(id: String) {
        habitDao.deleteById(id)
    }

    // Moods
    fun observeMoods(): Flow<List<Mood>> = moodDao.getAll().map { it.map { e -> e.toModel() } }

    suspend fun saveMood(mood: Mood) {
        moodDao.upsert(mood.toEntity())
    }

    suspend fun deleteMoodById(id: String) {
        moodDao.deleteById(id)
    }

    // Water (per day)
    suspend fun upsertWaterForDay(dayKey: String, totalMl: Int, goalMl: Int?) {
        waterDayDao.upsert(WaterDayEntity(dayKey, totalMl, goalMl))
    }
    suspend fun getWaterForDay(dayKey: String): Int? = waterDayDao.getByDay(dayKey)?.totalMl

    // Steps (per day)
    suspend fun upsertStepsForDay(dayKey: String, steps: Int) {
        stepDayDao.upsert(StepDayEntity(dayKey, steps))
    }
    suspend fun getStepsForDay(dayKey: String): Int? = stepDayDao.getByDay(dayKey)?.steps

    // Settings (key/value)
    suspend fun setSetting(key: String, value: String) {
        settingsDao.upsert(AppSettingEntity(key, value))
    }
    suspend fun getSetting(key: String): String? = settingsDao.getValue(key)
    fun observeSetting(key: String) = settingsDao.observeValue(key)

    // Notifications
    fun observeNotifications(): Flow<List<NotificationEntity>> = notificationsDao.observeAll()

    suspend fun addNotification(
        id: String,
        title: String,
        message: String,
        meta: String,
        isRead: Boolean = false,
        timestamp: Long = System.currentTimeMillis()
    ) {
        notificationsDao.upsert(
            NotificationEntity(
                id = id,
                title = title,
                message = message,
                meta = meta,
                isRead = isRead,
                timestamp = timestamp
            )
        )
    }

    suspend fun markNotificationRead(id: String) = notificationsDao.markRead(id)
    suspend fun markAllNotificationsRead() = notificationsDao.markAllRead()
    suspend fun deleteNotification(id: String) = notificationsDao.deleteById(id)
    suspend fun unreadNotificationsCount(): Int = notificationsDao.unreadCount()

    private fun HabitEntity.toModel(): Habit = Habit(
        id = id,
        title = title,
        description = description,
        targetCount = targetCount,
        currentCount = currentCount,
        isCompleted = isCompleted,
        date = date,
        repeatDays = repeatDays,
        reminderTimeMillis = reminderTimeMillis
    )

    private fun Habit.toEntity(): HabitEntity = HabitEntity(
        id = id,
        title = title,
        description = description,
        targetCount = targetCount,
        currentCount = currentCount,
        isCompleted = isCompleted,
        date = date,
        repeatDays = repeatDays,
        reminderTimeMillis = reminderTimeMillis
    )

    private fun MoodEntity.toModel(): Mood = Mood(
        id = id,
        mood = mood,
        note = note,
        timestamp = timestamp
    )

    private fun Mood.toEntity(): MoodEntity = MoodEntity(
        id = id,
        mood = mood,
        note = note,
        timestamp = timestamp
    )

    companion object {
        fun dayKey(date: Date = Date()): String = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(date)
    }
}
