package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import kotlinx.coroutines.flow.Flow

class GardenRepository(
    private val gardenActivityDao: GardenActivityDao
) {
    // Méthodes CRUD de base
    fun getAllActivities(): Flow<List<GardenActivity>> =
        gardenActivityDao.getAllActivities()

    fun getPastActivities(cutoffDate: Long): Flow<List<GardenActivity>> =
        gardenActivityDao.getPastActivities(cutoffDate)

    fun getFutureActivities(cutoffDate: Long): Flow<List<GardenActivity>> =
        gardenActivityDao.getFutureActivities(cutoffDate)

    suspend fun insertActivity(activity: GardenActivity): Long =
        gardenActivityDao.insertActivity(activity)

    suspend fun updateActivity(activity: GardenActivity) =
        gardenActivityDao.updateActivity(activity)

    suspend fun deleteActivity(activity: GardenActivity) =
        gardenActivityDao.deleteActivity(activity)
        
    suspend fun getActivityById(activityId: Long): GardenActivity? =
        gardenActivityDao.getActivityById(activityId)
        
    suspend fun markActivityAsCompleted(activityId: Long, completedDate: Long = System.currentTimeMillis()) =
        gardenActivityDao.markActivityAsCompleted(activityId, completedDate)
        
    fun getPlantingActivitiesForPlot(plotId: Long): Flow<List<GardenActivity>> =
        gardenActivityDao.getActivitiesForPlot(
            activityTypes = listOf(ActivityType.PLANTING.storageKey, ActivityType.SOWING.storageKey),
            plotId = plotId
        )
        
    // Solution temporaire pour éviter les erreurs de compilation
    // Retourne simplement une liste vide pour le moment
    fun getActivitiesByTypeInDateRange(
        @Suppress("UNUSED_PARAMETER") activityType: String,
        @Suppress("UNUSED_PARAMETER") startDate: Long,
        @Suppress("UNUSED_PARAMETER") endDate: Long
    ): List<GardenActivity> {
        // TODO: Implémenter cette fonction pour filtrer les activités par type et par plage de dates
        return emptyList()
    }

    // Méthodes liées aux récoltes
    fun getHarvestTotalsByCategory(startDate: Long, endDate: Long): Flow<List<HarvestTotal>> =
        gardenActivityDao.getHarvestTotalsByCategory(
            harvestType = ActivityType.HARVEST.storageKey,
            startDate = startDate,
            endDate = endDate
        )

    fun getHarvestsByNameInCategory(category: HarvestCategory): Flow<List<HarvestSummary>> =
        gardenActivityDao.getHarvestsByNameInCategory(
            harvestType = ActivityType.HARVEST.storageKey,
            categoryKey = category.storageKey
        )

    fun getHarvestsByNameInCategoryAndYear(
        category: HarvestCategory,
        startDate: Long,
        endDate: Long
    ): Flow<List<HarvestSummary>> =
        gardenActivityDao.getHarvestsByNameInCategoryAndYear(
            categoryKey = category.storageKey,
            harvestType = ActivityType.HARVEST.storageKey,
            startDate = startDate,
            endDate = endDate
        )
    
    // Methods needed for rotation advice
    suspend fun getPlotsWithPlantings(sinceDate: Long): List<Long> =
        gardenActivityDao.getPlotsWithPlantings(sinceDate)
        
    suspend fun getPlantingActivitiesForPlot(plotId: Long, sinceDate: Long): List<GardenActivity> =
        gardenActivityDao.getPlantingActivitiesForPlot(plotId, sinceDate)

    // --- Achats (phase 9.5) ---

    fun getPurchaseTotalsByCategory(startDate: Long, endDate: Long): Flow<List<PurchaseCategoryTotal>> =
        gardenActivityDao.getPurchaseTotalsByCategory(startDate, endDate)

    fun getTotalPurchaseCost(startDate: Long, endDate: Long): Flow<Float?> =
        gardenActivityDao.getTotalPurchaseCost(startDate, endDate)
}