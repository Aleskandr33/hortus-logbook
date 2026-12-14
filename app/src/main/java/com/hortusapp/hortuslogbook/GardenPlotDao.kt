package com.hortusapp.hortuslogbook

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GardenPlotDao {
    @Query("SELECT * FROM garden_plots ORDER BY garden_plan_id, name")
    fun getAllPlots(): Flow<List<GardenPlot>>

    @Query("SELECT * FROM garden_plots WHERE garden_plan_id = :gardenPlanId")
    fun getPlotsForPlan(gardenPlanId: Int): Flow<List<GardenPlot>>

    @Query("SELECT * FROM garden_plots WHERE id = :id")
    fun getPlotById(id: Int): Flow<GardenPlot?>
    
    @Query("SELECT * FROM garden_plots WHERE id = :id")
    suspend fun getPlotByIdDirect(id: Int): GardenPlot?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlot(plot: GardenPlot): Long

    @Update
    suspend fun updatePlot(plot: GardenPlot)

    @Delete
    suspend fun deletePlot(plot: GardenPlot)
}