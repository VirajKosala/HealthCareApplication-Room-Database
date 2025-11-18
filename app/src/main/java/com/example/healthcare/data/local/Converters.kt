package com.example.healthcare.data.local

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromIntList(list: List<Int>?): String? = list?.joinToString(",")

    @TypeConverter
    fun toIntList(data: String?): List<Int> = data?.takeIf { it.isNotBlank() }
        ?.split(",")
        ?.mapNotNull { it.toIntOrNull() }
        ?: emptyList()
}
