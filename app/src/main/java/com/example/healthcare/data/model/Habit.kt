package com.example.healthcare.data.model

data class Habit(
    val id: String,
    val title: String,
    val description: String,
    val targetCount: Int,
    val currentCount: Int = 0,
    val isCompleted: Boolean = false,
    val date: Long = System.currentTimeMillis(),
    // New optional fields for repeat days (0=Sun..6=Sat) and reminder time (millis since midnight or epoch)
    val repeatDays: List<Int> = emptyList(),
    val reminderTimeMillis: Long? = null
)

