package com.example.healthcare

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import com.example.healthcare.data.local.PrefsToRoomMigrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@HiltAndroidApp
class HealthCareAppApplication : Application() {
    @Inject lateinit var prefsToRoomMigrator: PrefsToRoomMigrator

    override fun onCreate() {
        super.onCreate()
        // Run one-time migration in background
        CoroutineScope(Dispatchers.Default).launch {
            runCatching { prefsToRoomMigrator.runIfNeeded() }
        }
    }
}

