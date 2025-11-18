package com.example.healthcare.data.model

data class WaterIntake(
    val id: String,
    val amount: Int, // in ml
    val timestamp: Long = System.currentTimeMillis()
)

