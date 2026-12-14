package com.hortusapp.hortuslogbook

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlantPlacementDao {
    @Query("SELECT * FROM plant_placements ORDER BY garden_plot_id, name")
    fun getAllPlacements(): Flow<List<PlantPlacement>>

    @Query("SELECT * FROM plant_placements WHERE garden_plot_id = :plotId")
    fun getPlacementsForPlot(plotId: Int): Flow<List<PlantPlacement>>

    @Query("SELECT * FROM plant_placements WHERE id = :id")
    fun getPlacementById(id: Int): Flow<PlantPlacement?>

    @Query("SELECT * FROM plant_placements WHERE seed_id = :seedId")
    fun getPlacementsForSeed(seedId: Int): Flow<List<PlantPlacement>>

    @Query("SELECT * FROM plant_placements WHERE perennial_id = :perennialId")
    fun getPlacementsForPerennial(perennialId: Int): Flow<List<PlantPlacement>>

    @Query("SELECT * FROM plant_placements WHERE activity_id = :activityId")
    fun getPlacementsForActivity(activityId: Long): Flow<List<PlantPlacement>>

    @Query("SELECT p.* FROM plant_placements p LEFT JOIN garden_plots g ON p.garden_plot_id = g.id WHERE g.garden_plan_id = :planId OR p.garden_plot_id = :planId")
    fun getAllPlacementsForPlan(planId: Int): Flow<List<PlantPlacement>>

    @Query("SELECT COUNT(*) FROM plant_placements WHERE perennial_id IS NOT NULL")
    fun countPerennialPlacements(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlacement(placement: PlantPlacement): Long

    @Update
    suspend fun updatePlacement(placement: PlantPlacement)

    @Delete
    suspend fun deletePlacement(placement: PlantPlacement)

    @Query("UPDATE plant_placements SET completed = 1, completed_date = :date WHERE id = :id")
    suspend fun markPlacementCompleted(id: Int, date: Long = System.currentTimeMillis())
    
    // Nouvelles méthodes pour les statistiques spatiales
    @Query("""
        SELECT p.*, plot.width_cm as plot_width, plot.height_cm as plot_height 
        FROM plant_placements p 
        JOIN garden_plots plot ON p.garden_plot_id = plot.id 
        WHERE p.seed_id = :seedId OR p.perennial_id = :perennialId
        ORDER BY p.planting_date DESC
    """)
    suspend fun getPlacementHistoryForPlant(seedId: Int?, perennialId: Int?): List<PlantPlacementWithPlotInfo>
    
    @Query("""
        SELECT p.*, plot.width_cm as plot_width, plot.height_cm as plot_height 
        FROM plant_placements p 
        JOIN garden_plots plot ON p.garden_plot_id = plot.id 
        WHERE p.garden_plot_id = :plotId 
        AND p.planting_date BETWEEN :startDate AND :endDate
        ORDER BY p.planting_date DESC
    """)
    suspend fun getPlacementsInPlotBetweenDates(plotId: Int, startDate: Long, endDate: Long): List<PlantPlacementWithPlotInfo>
    
    @Query("""
        SELECT p.*, plot.width_cm as plot_width, plot.height_cm as plot_height 
        FROM plant_placements p 
        JOIN garden_plots plot ON p.garden_plot_id = plot.id 
        WHERE plot.garden_plan_id = :planId 
        AND p.planting_date BETWEEN :startDate AND :endDate
        ORDER BY p.planting_date DESC
    """)
    suspend fun getPlacementsInPlanBetweenDates(planId: Int, startDate: Long, endDate: Long): List<PlantPlacementWithPlotInfo>
}