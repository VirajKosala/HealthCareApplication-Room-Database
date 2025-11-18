package com.example.healthcare.di

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import com.example.healthcare.data.local.AppDatabase
import com.example.healthcare.data.local.dao.HabitDao
import com.example.healthcare.data.local.dao.MoodDao
import com.example.healthcare.data.local.dao.StepDayDao
import com.example.healthcare.data.local.dao.WaterDayDao
import com.example.healthcare.data.local.dao.SettingsDao
import com.example.healthcare.data.local.dao.NotificationsDao
import com.example.healthcare.data.repository.HealthRepository
import com.google.gson.Gson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    
    @Provides
    @Singleton
    fun provideSharedPreferences(@ApplicationContext context: Context): SharedPreferences {
        return context.getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
    }
    
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "healthcare_v4.db"
        )
            .fallbackToDestructiveMigration()
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }
    
    @Provides
    fun provideHabitDao(db: AppDatabase): HabitDao = db.habitDao()

    @Provides
    fun provideMoodDao(db: AppDatabase): MoodDao = db.moodDao()

    @Provides
    fun provideWaterDayDao(db: AppDatabase): WaterDayDao = db.waterDayDao()

    @Provides
    fun provideStepDayDao(db: AppDatabase): StepDayDao = db.stepDayDao()

    @Provides
    fun provideSettingsDao(db: AppDatabase): SettingsDao = db.settingsDao()

    @Provides
    fun provideNotificationsDao(db: AppDatabase): NotificationsDao = db.notificationsDao()

    @Provides
    @Singleton
    fun provideHealthRepository(
        habitDao: HabitDao,
        moodDao: MoodDao,
        waterDayDao: WaterDayDao,
        stepDayDao: StepDayDao,
        settingsDao: SettingsDao,
        notificationsDao: NotificationsDao
    ): HealthRepository {
        return HealthRepository(habitDao, moodDao, waterDayDao, stepDayDao, settingsDao, notificationsDao)
    }

    // Misc dependencies
    @Provides
    @Singleton
    fun provideGson(): Gson = Gson()

    @Provides
    @Singleton
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
