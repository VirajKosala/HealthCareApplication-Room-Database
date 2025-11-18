package com.example.healthcare.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

// Stores one row per day for water intake in milliliters
@Entity(tableName = "water_days")
data class WaterDayEntity(
    @PrimaryKey val dayKey: String, // yyyyMMdd
    val totalMl: Int,               // total ml for that day
    val goalMl: Int? = null         // optional daily goal ml used that day
)
