package com.example.healthcare.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "step_days")
data class StepDayEntity(
    @PrimaryKey val dayKey: String, // yyyyMMdd
    val steps: Int
)
