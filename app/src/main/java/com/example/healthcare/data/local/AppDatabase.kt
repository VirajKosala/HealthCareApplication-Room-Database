package com.example.healthcare.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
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

@Database(
    entities = [
        HabitEntity::class,
        MoodEntity::class,
        WaterDayEntity::class,
        StepDayEntity::class,
        AppSettingEntity::class,
        NotificationEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun moodDao(): MoodDao
    abstract fun waterDayDao(): WaterDayDao
    abstract fun stepDayDao(): StepDayDao
    abstract fun settingsDao(): SettingsDao
    abstract fun notificationsDao(): NotificationsDao
}
