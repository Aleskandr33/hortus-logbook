package com.hortusapp.hortuslogbook

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull

@Dao
interface GardenPlanDao {
    @Query("SELECT * FROM garden_plans ORDER BY is_default DESC, name ASC")
    fun getAllGardenPlans(): Flow<List<GardenPlan>>

    @Query("SELECT * FROM garden_plans WHERE id = :id")
    fun getGardenPlanById(id: Int): Flow<GardenPlan?>

    @Query("SELECT * FROM garden_plans WHERE is_default = 1 LIMIT 1")
    fun getDefaultGardenPlan(): Flow<GardenPlan?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGardenPlan(gardenPlan: GardenPlan): Long

    @Update
    suspend fun updateGardenPlan(gardenPlan: GardenPlan)

    @Delete
    suspend fun deleteGardenPlan(gardenPlan: GardenPlan)

    @Query("UPDATE garden_plans SET is_default = 0")
    suspend fun clearDefaultPlan()

    @Transaction
    suspend fun setDefaultPlan(planId: Int) {
        clearDefaultPlan()

        val plan = getGardenPlanById(planId).firstOrNull() ?: return
        updateGardenPlan(plan.copy(isDefault = true))
    }
}