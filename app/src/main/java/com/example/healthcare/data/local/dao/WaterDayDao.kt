package com.example.healthcare.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.healthcare.data.local.entity.WaterDayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WaterDayDao {
    @Query("SELECT * FROM water_days ORDER BY dayKey DESC")
    fun getAll(): Flow<List<WaterDayEntity>>

    @Query("SELECT * FROM water_days WHERE dayKey = :dayKey LIMIT 1")
    suspend fun getByDay(dayKey: String): WaterDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WaterDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<WaterDayEntity>)
}
