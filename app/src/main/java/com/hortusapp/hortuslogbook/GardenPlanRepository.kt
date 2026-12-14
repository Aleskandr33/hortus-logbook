package com.hortusapp.hortuslogbook

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull

class GardenPlanRepository(
    private val gardenPlanDao: GardenPlanDao,
    private val gardenPlotDao: GardenPlotDao,
    val plantPlacementDao: PlantPlacementDao // Rendu public pour le débogage
) {
    // Méthodes pour GardenPlan
    fun getAllGardenPlans(): Flow<List<GardenPlan>> = gardenPlanDao.getAllGardenPlans()

    fun getGardenPlanById(id: Int): Flow<GardenPlan?> = gardenPlanDao.getGardenPlanById(id)

    fun getDefaultGardenPlan(): Flow<GardenPlan?> = gardenPlanDao.getDefaultGardenPlan()

    suspend fun insertGardenPlan(gardenPlan: GardenPlan): Long = gardenPlanDao.insertGardenPlan(gardenPlan)

    suspend fun updateGardenPlan(gardenPlan: GardenPlan) = gardenPlanDao.updateGardenPlan(gardenPlan)

    suspend fun deleteGardenPlan(gardenPlan: GardenPlan) = gardenPlanDao.deleteGardenPlan(gardenPlan)

    suspend fun setDefaultPlan(planId: Int) = gardenPlanDao.setDefaultPlan(planId)

    // Méthodes pour GardenPlot
    fun getPlotsForPlan(gardenPlanId: Int): Flow<List<GardenPlot>> = gardenPlotDao.getPlotsForPlan(gardenPlanId)

    fun getPlotById(id: Int): Flow<GardenPlot?> = gardenPlotDao.getPlotById(id)
    
    // Méthode pour récupérer une parcelle avec un ID Long (pour les gardenPlotId des activités)
    suspend fun getPlotById(id: Long): GardenPlot? {
        return getPlotById(id.toInt()).firstOrNull()
    }

    suspend fun insertPlot(plot: GardenPlot): Long = gardenPlotDao.insertPlot(plot)

    suspend fun updatePlot(plot: GardenPlot) = gardenPlotDao.updatePlot(plot)

    suspend fun deletePlot(plot: GardenPlot) = gardenPlotDao.deletePlot(plot)

    // Méthodes pour PlantPlacement
    private fun getPlacementsForPlot(plotId: Int): Flow<List<PlantPlacement>> =
        plantPlacementDao.getPlacementsForPlot(plotId)

    fun getPlacementById(id: Int): Flow<PlantPlacement?> = plantPlacementDao.getPlacementById(id)

    // Ces fonctions pourront être utiles pour de futures fonctionnalités comme:
    // - Trouver tous les emplacements d'une plante spécifique
    // - Afficher les placements liés à une activité (plantation, récolte, etc.)

    /* Fonctions temporairement non utilisées mais gardées pour les futures fonctionnalités
    fun getPlacementsForSeed(seedId: Int): Flow<List<PlantPlacement>> =
        plantPlacementDao.getPlacementsForSeed(seedId)

    fun getPlacementsForPerennial(perennialId: Int): Flow<List<PlantPlacement>> =
        plantPlacementDao.getPlacementsForPerennial(perennialId)

    fun getPlacementsForActivity(activityId: Long): Flow<List<PlantPlacement>> =
        plantPlacementDao.getPlacementsForActivity(activityId)
    */

    fun getAllPlacementsForPlan(planId: Int): Flow<Map<Int, List<PlantPlacement>>> {
        return plantPlacementDao.getAllPlacementsForPlan(planId)
            .combine(getPlotsForPlan(planId)) { placements, plots ->
                // Regroupe les placements par l'ID de parcelle
                val result = placements.groupBy { it.gardenPlotId }
                
                // S'assurer que chaque parcelle existe dans le résultat, même si elle n'a pas de placements
                val finalResult = result.toMutableMap()
                for (plot in plots) {
                    if (!finalResult.containsKey(plot.id)) {
                        finalResult[plot.id] = emptyList()
                    }
                }
                
                // Traitement des vivaces et chemins non associés
                val perennials = placements.filter { it.perennialId != null }
                val paths = placements.filter { it.shapeType == "PATH" }
                
                // 1. Traitement des vivaces
                if (perennials.isNotEmpty()) {
                    val perennialsInResult = finalResult.values.flatten().count { it.perennialId != null }
                    
                    if (perennialsInResult < perennials.size) {
                        // Essayer de déterminer si une parcelle spéciale pour vivaces existe
                        val vivacePlot = plots.firstOrNull { it.name == "Parcelle Vivaces" }
                        
                        if (vivacePlot != null) {
                            // Utiliser cette parcelle pour regrouper toutes les vivaces
                            val existingList = finalResult[vivacePlot.id] ?: emptyList()
                            val missingPerennials = perennials.filter { p -> existingList.none { it.id == p.id } }
                            
                            if (missingPerennials.isNotEmpty()) {
                                finalResult[vivacePlot.id] = existingList + missingPerennials
                            }
                        } else if (plots.isNotEmpty()) {
                            // Utiliser la première parcelle disponible comme solution de secours
                            val firstPlotId = plots.first().id
                            val existingList = finalResult[firstPlotId] ?: emptyList()
                            val missingPerennials = perennials.filter { p -> existingList.none { it.id == p.id } }
                            
                            if (missingPerennials.isNotEmpty()) {
                                finalResult[firstPlotId] = existingList + missingPerennials
                            }
                        }
                    }
                }
                
                // 2. Traitement des chemins
                if (paths.isNotEmpty()) {
                    val pathsInResult = finalResult.values.flatten().count { it.shapeType == "PATH" }
                    
                    if (pathsInResult < paths.size && plots.isNotEmpty()) {
                        val firstPlotId = plots.first().id
                        val existingList = finalResult[firstPlotId] ?: emptyList()
                        val missingPaths = paths.filter { p -> existingList.none { it.id == p.id } }
                        
                        if (missingPaths.isNotEmpty()) {
                            finalResult[firstPlotId] = existingList + missingPaths
                        }
                    }
                }
                
                finalResult
            }
    }
    
    fun getPerennialPlacementsCount(): Flow<Int> = plantPlacementDao.countPerennialPlacements()

    suspend fun insertPlacement(placement: PlantPlacement): Long {
        return plantPlacementDao.insertPlacement(placement)
    }

    suspend fun updatePlacement(placement: PlantPlacement) = plantPlacementDao.updatePlacement(placement)

    suspend fun deletePlacement(placement: PlantPlacement) = plantPlacementDao.deletePlacement(placement)

    suspend fun markPlacementCompleted(id: Int) = plantPlacementDao.markPlacementCompleted(id)

    // Méthodes utilitaires
    suspend fun ensureDefaultPlanExists(): GardenPlan {
        val defaultPlan = getDefaultGardenPlan().firstOrNull()

        if (defaultPlan != null) {
            return defaultPlan
        }

        // Aucun plan par défaut, en créer un nouveau
        val newPlanId = insertGardenPlan(
            GardenPlan(
                name = "Mon Jardin", // TODO: Utiliser une resource string quand le contexte sera disponible
                widthCm = 500,
                heightCm = 500,
                gridSizeCm = 20,
                isDefault = true
            )
        ).toInt()

        return getGardenPlanById(newPlanId).firstOrNull()
            ?: throw IllegalStateException("Impossible de créer le plan par défaut")
    }

    suspend fun duplicatePlan(planId: Int, newName: String): Int {
        val plan = getGardenPlanById(planId).firstOrNull()
            ?: throw IllegalArgumentException("Plan non trouvé")

        // Créer un nouveau plan avec un nom différent
        val newPlanId = insertGardenPlan(
            plan.copy(
                id = 0,
                name = newName,
                isDefault = false,
                createdDate = System.currentTimeMillis(),
                lastModifiedDate = System.currentTimeMillis()
            )
        ).toInt()

        // Copier toutes les parcelles
        val plots = getPlotsForPlan(planId).firstOrNull() ?: emptyList()
        val plotIdMap = mutableMapOf<Int, Int>() // Associe les anciens IDs aux nouveaux

        plots.forEach { plot ->
            val newPlotId = insertPlot(
                plot.copy(
                    id = 0,
                    gardenPlanId = newPlanId
                )
            ).toInt()

            plotIdMap[plot.id] = newPlotId
        }

        // Copier tous les placements de plantes pour chaque parcelle
        plotIdMap.forEach { (oldPlotId, newPlotId) ->
            val placements = getPlacementsForPlot(oldPlotId).firstOrNull() ?: emptyList()

            placements.forEach { placement ->
                insertPlacement(
                    placement.copy(
                        id = 0,
                        gardenPlotId = newPlotId
                    )
                )
            }
        }

        return newPlanId
    }
}