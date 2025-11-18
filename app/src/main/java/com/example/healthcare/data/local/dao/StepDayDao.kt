package com.example.healthcare.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.healthcare.data.local.entity.StepDayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StepDayDao {
    @Query("SELECT * FROM step_days ORDER BY dayKey DESC")
    fun getAll(): Flow<List<StepDayEntity>>

    @Query("SELECT * FROM step_days WHERE dayKey = :dayKey LIMIT 1")
    suspend fun getByDay(dayKey: String): StepDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StepDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<StepDayEntity>)
}
