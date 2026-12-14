package com.hortusapp.hortuslogbook

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GardenActivityDao {
    @Query("SELECT * FROM activities ORDER BY date DESC")
    fun getAllActivities(): Flow<List<GardenActivity>>

    @Query("""
        SELECT * FROM activities 
        WHERE date BETWEEN :startDate AND :endDate 
        ORDER BY date DESC
    """)
    fun getActivitiesBetweenDates(startDate: Long, endDate: Long): Flow<List<GardenActivity>>

    @Query("""
        SELECT * FROM activities 
        WHERE type = :activityType
        ORDER BY date DESC
    """)
    fun getActivitiesByType(activityType: String): Flow<List<GardenActivity>>

    @Insert
    suspend fun insertActivity(activity: GardenActivity): Long

    @Insert
    suspend fun insertActivities(activities: List<GardenActivity>)

    @Update
    suspend fun updateActivity(activity: GardenActivity)

    @Delete
    suspend fun deleteActivity(activity: GardenActivity)

    @Query("""
        SELECT * FROM activities 
        WHERE type = :harvestType
        ORDER BY date DESC
    """)
    fun getAllHarvests(harvestType: String = "HARVEST"): Flow<List<GardenActivity>>

    @Query("""
        SELECT category as categoryKey, SUM(quantity) as totalQuantity 
        FROM activities 
        WHERE type = :harvestType 
        AND date BETWEEN :startDate AND :endDate
        AND category IS NOT NULL 
        GROUP BY category
    """)
    fun getHarvestTotalsByCategory(
        harvestType: String,
        startDate: Long,
        endDate: Long
    ): Flow<List<HarvestTotal>>

    @Query("""
        SELECT * FROM activities 
        WHERE type = :harvestType
        AND category = :categoryKey 
        ORDER BY date DESC
    """)
    fun getHarvestsByCategory(
        harvestType: String = "HARVEST",
        categoryKey: String
    ): Flow<List<GardenActivity>>

    @Query("""
        SELECT SUM(quantity)
        FROM activities
        WHERE type = :harvestType
        AND category = :categoryKey
    """)
    fun getTotalQuantityForCategory(
        harvestType: String = "HARVEST",
        categoryKey: String
    ): Flow<Float?>

    @Query("""
        SELECT DISTINCT category 
        FROM activities 
        WHERE type = :harvestType
        AND category IS NOT NULL
    """)
    fun getAllCategories(harvestType: String = "HARVEST"): Flow<List<String>>

    @Query("""
        SELECT
            description as name,
            category as categoryKey,
            GROUP_CONCAT(quantity || ',' || date, '|') as lastHarvests,
            SUM(quantity) as total,
            COUNT(*) as harvestCount
        FROM activities
        WHERE type = :harvestType
        AND category = :categoryKey
        AND date BETWEEN :startDate AND :endDate
        GROUP BY description, category
        ORDER BY description
    """)
    fun getHarvestsByNameInCategoryAndYear(
        categoryKey: String,
        harvestType: String,
        startDate: Long,
        endDate: Long
    ): Flow<List<HarvestSummary>>

    @Query("""
        SELECT
            description as name,
            category as categoryKey,
            GROUP_CONCAT(quantity || ',' || date, '|') as lastHarvests,
            SUM(quantity) as total,
            COUNT(*) as harvestCount
        FROM activities
        WHERE type = :harvestType
        AND category = :categoryKey
        GROUP BY description, category
        ORDER BY description
    """)
    fun getHarvestsByNameInCategory(
        harvestType: String,
        categoryKey: String
    ): Flow<List<HarvestSummary>>

    @Query("""
        SELECT category as categoryKey, COUNT(*) as count 
        FROM activities 
        WHERE type = :harvestType 
        GROUP BY category
    """)
    fun getHarvestCategories(harvestType: String = "HARVEST"): Flow<List<HarvestCategoryCount>>

    @Query("""
        SELECT * FROM activities
        WHERE date <= :cutoffDate
        ORDER BY date DESC
    """)
    fun getPastActivities(cutoffDate: Long): Flow<List<GardenActivity>>

    @Query("""
        SELECT * FROM activities
        WHERE date > :cutoffDate
        ORDER BY date ASC
    """)
    fun getFutureActivities(cutoffDate: Long): Flow<List<GardenActivity>>

    @Query("SELECT * FROM activities WHERE id = :activityId LIMIT 1")
    suspend fun getActivityById(activityId: Long): GardenActivity?

    @Query("SELECT * FROM activities WHERE id IN (:activityIds)")
    fun getActivitiesByIds(activityIds: List<Long>): Flow<List<GardenActivity>>
    
    @Query("""
        SELECT * FROM activities 
        WHERE type = :activityType
        AND date BETWEEN :startDate AND :endDate 
        ORDER BY date DESC
    """)
    suspend fun getActivitiesByTypeInDateRange(
        activityType: String,
        startDate: Long,
        endDate: Long
    ): List<GardenActivity>
    
    @Query("""
        SELECT * FROM activities
        WHERE type IN (:activityTypes)
        AND garden_plot_id = :plotId
        AND is_completed = 0
        ORDER BY date DESC
    """)
    fun getActivitiesForPlot(
        activityTypes: List<String>,
        plotId: Long
    ): Flow<List<GardenActivity>>
    
    @Query("""
        UPDATE activities 
        SET is_completed = 1, completed_date = :completedDate
        WHERE id = :activityId
    """)
    suspend fun markActivityAsCompleted(activityId: Long, completedDate: Long)
    
    @Query("""
        SELECT * FROM activities 
        WHERE type = 'PLANTING' 
        AND garden_plot_id = :plotId
        AND date >= :sinceDate
        ORDER BY date DESC
    """)
    suspend fun getPlantingActivitiesForPlot(plotId: Long, sinceDate: Long): List<GardenActivity>
    
    @Query("""
        SELECT DISTINCT garden_plot_id FROM activities 
        WHERE type = 'PLANTING' 
        AND garden_plot_id IS NOT NULL
        AND date >= :sinceDate
    """)
    suspend fun getPlotsWithPlantings(sinceDate: Long): List<Long>

    // --- Achats (phase 9.5) ---

    @Query("""
        SELECT purchase_category as categoryKey, SUM(cost) as totalCost
        FROM activities
        WHERE type = 'PURCHASE'
        AND cost IS NOT NULL
        AND date BETWEEN :startDate AND :endDate
        GROUP BY purchase_category
    """)
    fun getPurchaseTotalsByCategory(startDate: Long, endDate: Long): Flow<List<PurchaseCategoryTotal>>

    @Query("""
        SELECT SUM(cost) FROM activities
        WHERE type = 'PURCHASE'
        AND cost IS NOT NULL
        AND date BETWEEN :startDate AND :endDate
    """)
    fun getTotalPurchaseCost(startDate: Long, endDate: Long): Flow<Float?>
}