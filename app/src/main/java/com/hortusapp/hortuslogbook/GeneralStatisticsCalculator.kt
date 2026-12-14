package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.ActivityType
import kotlinx.coroutines.flow.first
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Calculateur pour les statistiques générales du jardin
 */
object GeneralStatisticsCalculator {

    suspend fun calculateGeneralStatistics(
        context: Context,
        database: GardenDatabase,
        selectedYear: Int? = null,
        aggregationMode: AggregationMode = AggregationMode.SUM
    ): GeneralStatistics {
        
        // Récupérer toutes les données de base
        val allSeeds = database.seedDao().getAllSeeds().first()
        val allPerennials = database.perennialDao().getAllPerennials().first()
        val allActivities = database.gardenActivityDao().getAllActivities().first()
        val allPlots = database.gardenPlotDao().getAllPlots().first()
        val allPlacements = database.plantPlacementDao().getAllPlacements().first()
        val allSeedAssociations = database.activityPlantAssociationDao().getAllActivitySeedAssociations().first()
        val allPerennialAssociations = database.activityPlantAssociationDao().getAllActivityPerennialAssociations().first()
        val allNotes = database.noteDao().getAllNotes().first()
        
        // Créer le contexte de données filtrées
        val dataContext = createFilteredDataContext(
            selectedYear = selectedYear,
            allSeeds = allSeeds,
            allPerennials = allPerennials,
            allActivities = allActivities,
            allPlots = allPlots,
            allPlacements = allPlacements,
            allSeedAssociations = allSeedAssociations,
            allPerennialAssociations = allPerennialAssociations,
            allNotes = allNotes
        )
        
        // Calculer chaque section avec le contexte filtré
        val gardenOverviewRaw = calculateGardenOverview(dataContext)
        val rankings = calculateRankings(dataContext)
        val trends = calculateTrends(dataContext)
        val associations = calculateAssociations(dataContext)

        // Mode Moyenne : diviser les métriques cumulatives par le nombre d'années actives
        val gardenOverview = if (aggregationMode == AggregationMode.AVERAGE && selectedYear == null) {
            val activeYearCount = allActivities
                .map { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
                .distinct()
                .size
            if (activeYearCount > 1) applyAveraging(gardenOverviewRaw, activeYearCount, trends)
            else gardenOverviewRaw.copy(activeYearCount = activeYearCount)
        } else {
            gardenOverviewRaw
        }

        val recommendations = calculateRecommendations(context, dataContext, trends, rankings, gardenOverview)
        
        return GeneralStatistics(
            gardenOverview = gardenOverview,
            rankings = rankings,
            trends = trends,
            associations = associations,
            recommendations = recommendations
        )
    }
    
    /**
     * Crée un contexte de données filtrées de manière cohérente
     */
    private fun createFilteredDataContext(
        selectedYear: Int?,
        allSeeds: List<Seed>,
        allPerennials: List<Perennial>,
        allActivities: List<GardenActivity>,
        allPlots: List<GardenPlot>,
        allPlacements: List<PlantPlacement>,
        allSeedAssociations: List<ActivitySeedAssociation>,
        allPerennialAssociations: List<ActivityPerennialAssociation>,
        allNotes: List<Note>
    ): FilteredDataContext {
        
        // Filtrer les activités par année si spécifiée
        val filteredActivities = if (selectedYear != null) {
            allActivities.filter { activity ->
                Calendar.getInstance().apply { timeInMillis = activity.date }.get(Calendar.YEAR) == selectedYear
            }
        } else {
            allActivities
        }
        
        // Filtrer les notes par année si spécifiée
        val notes = if (selectedYear != null) {
            allNotes.filter { note ->
                Calendar.getInstance().apply { timeInMillis = note.date }.get(Calendar.YEAR) == selectedYear
            }
        } else {
            allNotes
        }
        
        // Filtrer les placements avec logique correcte pour vivaces
        val placements = if (selectedYear != null) {
            allPlacements.filter { placement ->
                when {
                    // Pour les graines (annuelles) : seulement l'année de plantation
                    placement.seedId != null -> {
                        placement.plantingDate?.let { plantingDate ->
                            Calendar.getInstance().apply { timeInMillis = plantingDate }.get(Calendar.YEAR) == selectedYear
                        } ?: true
                    }
                    // Pour les vivaces : vérifier via les activités de plantation associées
                    placement.perennialId != null -> {
                        val perennialId = placement.perennialId
                        val plantingActivities = allPerennialAssociations
                            .filter { it.perennialId == perennialId }
                            .mapNotNull { association ->
                                allActivities.find { it.id == association.activityId && it.typeKey == ActivityType.PLANTING.storageKey }
                            }
                        
                        if (plantingActivities.isNotEmpty()) {
                            // Utiliser la première date de plantation trouvée via les activités
                            val earliestPlantingYear = plantingActivities
                                .minByOrNull { it.date }
                                ?.let { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
                            earliestPlantingYear != null && earliestPlantingYear <= selectedYear
                        } else {
                            // Fallback vers placement.plantingDate si pas d'activité trouvée
                            placement.plantingDate?.let { plantingDate ->
                                Calendar.getInstance().apply { timeInMillis = plantingDate }.get(Calendar.YEAR) <= selectedYear
                            } ?: true
                        }
                    }
                    // Autres placements : inclure
                    else -> true
                }
            }
        } else {
            allPlacements
        }
        
        // Filtrer les associations basées sur les activités filtrées
        val activityIds = filteredActivities.map { it.id }.toSet()
        val seedAssociations = allSeedAssociations.filter { it.activityId in activityIds }
        val perennialAssociations = allPerennialAssociations.filter { it.activityId in activityIds }
        
        // Identifier les graines et vivaces qui ont des données cette année
        val activeSeedIds = seedAssociations.map { it.seedId }.toSet()
        val activePerennialIds = perennialAssociations.map { it.perennialId }.toSet()
        
        // Si pas d'année spécifiée, toutes les graines/vivaces sont actives
        val activeSeeds = if (selectedYear == null) {
            allSeeds
        } else {
            allSeeds.filter { it.id in activeSeedIds }
        }
        
        // Pour les vivaces : utiliser les dates des activités de plantation via ActivityPlantAssociation
        val activePerennials = if (selectedYear == null) {
            allPerennials
        } else {
            // Trouver les vivaces plantées avant ou pendant l'année sélectionnée via les activités
            val perennialsPlantedByYear = mutableMapOf<Int, Int>()
            
            // Parcourir toutes les associations d'activités de vivaces pour trouver les dates de plantation
            allPerennialAssociations.forEach { association ->
                val activity = allActivities.find { it.id == association.activityId }
                if (activity != null && activity.typeKey == ActivityType.PLANTING.storageKey) {
                    val perennialId = association.perennialId
                    val plantingYear = Calendar.getInstance().apply { timeInMillis = activity.date }.get(Calendar.YEAR)
                    val currentEarliestYear = perennialsPlantedByYear[perennialId]
                    if (currentEarliestYear == null || plantingYear < currentEarliestYear) {
                        perennialsPlantedByYear[perennialId] = plantingYear
                    }
                }
            }
            
            // Inclure les vivaces plantées <= année sélectionnée
            val perennialsActive = perennialsPlantedByYear.filter { (_, plantingYear) -> 
                plantingYear <= selectedYear 
            }.keys
            
            // Fallback : vivaces qui ont des placements mais pas d'activité de plantation associée
            val perennialsWithoutPlantingActivity = allPlacements
                .filter { it.perennialId != null }
                .mapNotNull { it.perennialId }
                .toSet()
                .filter { it !in perennialsPlantedByYear.keys }
            
            val allRelevantPerennialIds = perennialsActive + perennialsWithoutPlantingActivity
            
            allPerennials.filter { it.id in allRelevantPerennialIds }
        }
        
        // Filtrer les parcelles qui ont eu une activité de plantation ou de semis dans l'année sélectionnée
        val activePlots = if (selectedYear != null) {
            val cultivationTypeKeys = setOf(
                ActivityType.PLANTING.storageKey,
                ActivityType.SOWING.storageKey
            )
            val cultivationActivities = filteredActivities.filter { it.typeKey in cultivationTypeKeys }
            val plotsWithCultivationActivity = cultivationActivities
                .mapNotNull { it.gardenPlotId?.toInt() }
                .toSet()
            allPlots.filter { it.id in plotsWithCultivationActivity }
        } else {
            allPlots
        }

        return FilteredDataContext(
            seeds = activeSeeds,
            perennials = activePerennials,
            activities = filteredActivities,
            plots = activePlots,
            placements = placements,
            seedAssociations = seedAssociations,
            perennialAssociations = perennialAssociations,
            notes = notes,
            selectedYear = selectedYear,
            allActivities = allActivities,
            allSeedAssociations = allSeedAssociations,
            allPerennialAssociations = allPerennialAssociations,
            allSeeds = allSeeds,
            allPerennials = allPerennials
        )
    }

    private fun calculateGardenOverview(dataContext: FilteredDataContext): GardenOverviewStats {
        val seeds = dataContext.seeds
        val perennials = dataContext.perennials
        val activities = dataContext.activities
        val plots = dataContext.plots
        val placements = dataContext.placements
        val seedAssociations = dataContext.seedAssociations
        val perennialAssociations = dataContext.perennialAssociations
        
        // Calcul optimisé des surfaces - éviter le double comptage
        
        // 1. Surface totale des parcelles (basée sur la taille des parcelles, pas des placements)
        val totalPlotArea = plots.sumOf { (it.widthCm * it.heightCm) / 10000.0 }.toFloat()
        
        // Surface réellement cultivée dans les parcelles (parcelles ayant eu des plantations ou des semis)
        val cultivationTypeKeys = setOf(
            ActivityType.PLANTING.storageKey,
            ActivityType.SOWING.storageKey
        )
        val cultivatedPlotArea = plots.sumOf { plot ->
            val hasCultivationActivity = activities.any { activity ->
                activity.typeKey in cultivationTypeKeys &&
                activity.gardenPlotId?.toInt() == plot.id
            }
            if (hasCultivationActivity) {
                (plot.widthCm * plot.heightCm) / 10000.0
            } else {
                0.0
            }
        }.toFloat()
        
        // 2. Surface des vivaces (placement directs de vivaces, hors parcelles ou dans parcelles)
        val perennialsArea = placements
            .filter { it.perennialId != null }
            .sumOf { (it.widthCm * it.heightCm) / 10000.0 }.toFloat()
        
        // 3. Surface totale cultivée (surface réellement plantée dans les parcelles + vivaces)
        val totalCultivatedArea = cultivatedPlotArea + perennialsArea
        
        // Nombre total de plantes (déjà filtrées dans le contexte)
        val totalPlants = seeds.size + perennials.size
        
        // Biodiversité (espèces uniques)
        // Si année sélectionnée : espèces cultivées cette année-là
        // Si toutes années : max atteint sur une année (meilleure biodiversité d'une seule saison)
        val biodiversityCount = if (dataContext.selectedYear != null) {
            val uniqueSpecies = mutableSetOf<String>()
            seeds.forEach { uniqueSpecies.add(it.name) }
            perennials.forEach { uniqueSpecies.add(it.name) }
            uniqueSpecies.size
        } else {
            // Calculer la biodiversité maximale atteinte sur une seule année
            val speciesByYear = dataContext.allActivities
                .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
                .mapValues { (_, yearActs) ->
                    val yearIds = yearActs.map { it.id }.toSet()
                    val seedIds = dataContext.allSeedAssociations.filter { it.activityId in yearIds }.map { it.seedId }.toSet()
                    val perennialIds = dataContext.allPerennialAssociations.filter { it.activityId in yearIds }.map { it.perennialId }.toSet()
                    val uniqueSpecies = mutableSetOf<String>()
                    dataContext.allSeeds.filter { it.id in seedIds }.forEach { uniqueSpecies.add(it.name) }
                    dataContext.allPerennials.filter { it.id in perennialIds }.forEach { uniqueSpecies.add(it.name) }
                    uniqueSpecies.size
                }
            speciesByYear.values.maxOrNull() ?: 0
        }
        
        // Production annuelle (déjà filtrée par année)
        val harvestActivities = activities.filter { activity ->
            activity.typeKey == ActivityType.HARVEST.storageKey
        }
        val annualProduction = harvestActivities.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat()
        
        // Production séparée par type de plante
        val (annualProductionSeeds, annualProductionPerennials) = calculateSeparateProduction(
            harvestActivities, seedAssociations, perennialAssociations
        )
        
        // Rendement par m² (basé sur la surface réellement cultivée)
        val yieldPerSquareMeter = if (totalCultivatedArea > 0) annualProduction / totalCultivatedArea else 0f
        
        // Rendements séparés par type
        val yieldPerM2Seeds = if (cultivatedPlotArea > 0) annualProductionSeeds / cultivatedPlotArea else 0f
        val yieldPerM2Perennials = if (perennialsArea > 0) annualProductionPerennials / perennialsArea else 0f
        
        // Mois de pic de production
        // Si année sélectionnée : somme simple par mois
        // Si toutes années : moyenne par mois sur les années avec données (évite qu'une grosse année domine)
        val peakProductionMonth = if (dataContext.selectedYear != null) {
            harvestActivities
                .filter { it.quantity != null }
                .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.MONTH) + 1 }
                .mapValues { (_, harvests) -> harvests.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat() }
                .maxByOrNull { it.value }?.key
        } else {
            // Production par (année, mois), puis moyenne par mois
            val productionByYearMonth = harvestActivities
                .filter { it.quantity != null }
                .groupBy {
                    val cal = Calendar.getInstance().apply { timeInMillis = it.date }
                    cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
                }
                .mapValues { (_, harvests) -> harvests.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat() }

            val monthlyAverages = (1..12).associateWith { month ->
                val monthValues = productionByYearMonth.filterKeys { it.second == month }.values
                if (monthValues.isNotEmpty()) monthValues.average().toFloat() else 0f
            }
            monthlyAverages.filterValues { it > 0f }.maxByOrNull { it.value }?.key
        }
        
        // Distribution par catégorie (graines) et par type (vivaces)
        val categoryDistribution = mutableMapOf<String, Int>()
        
        // Ajouter les graines par leur catégorie définie
        seeds.groupBy { it.categoryKey }.forEach { (categoryKey, seedList) ->
            categoryDistribution[categoryKey] = (categoryDistribution[categoryKey] ?: 0) + seedList.size
        }
        
        // Ajouter les vivaces par leur type défini (pas de conversion en catégorie)
        perennials.groupBy { it.typeKey }.forEach { (typeKey, perennialList) ->
            categoryDistribution[typeKey] = (categoryDistribution[typeKey] ?: 0) + perennialList.size
        }
        
        // Distribution par type
        val plantTypeDistribution = perennials.groupBy { it.typeKey }.mapValues { it.value.size }
        
        // Nouvelles distributions séparées pour annuelles et vivaces
        val annualPlantsDistribution = seeds.groupBy { it.categoryKey }.mapValues { it.value.size }
        val perennialPlantsDistribution = perennials.groupBy { it.typeKey }.mapValues { it.value.size }
        
        // Nouvelles statistiques
        val totalActivities = activities.size
        val totalNotes = dataContext.notes.size
        
        // Nombre d'activités semis/plantation de l'année sélectionnée (ou de l'année en cours)
        val plantedThisYear = if (dataContext.selectedYear != null) {
            activities.count { it.typeKey in cultivationTypeKeys }
        } else {
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            dataContext.allActivities.count { activity ->
                activity.typeKey in cultivationTypeKeys &&
                Calendar.getInstance().apply { timeInMillis = activity.date }.get(Calendar.YEAR) == currentYear
            }
        }
        
        // Moyenne d'activités par plante
        val averageActivitiesPerPlant = if (totalPlants > 0) {
            totalActivities.toFloat() / totalPlants
        } else 0f
        
        // Calcul des pourcentages de récolte par catégorie
        val harvestCategoryDistribution = calculateHarvestCategoryDistribution(harvestActivities)

        // Calcul des statistiques d'achats
        val purchaseActivities = activities.filter { it.typeKey == ActivityType.PURCHASE.storageKey }
        val (totalPurchaseCost, purchaseCategoryBreakdown) = calculatePurchaseStats(purchaseActivities)
        val purchaseCount = purchaseActivities.size

        // Calcul de la valeur produite (récoltes × prix au kg des plantes)
        val producedValue = calculateProducedValue(
            harvestActivities, seedAssociations, perennialAssociations,
            seeds, perennials
        )

        // Économies = valeur produite - dépenses totales
        val estimatedSavings = if (producedValue != null || totalPurchaseCost != null) {
            (producedValue ?: 0f) - (totalPurchaseCost ?: 0f)
        } else null

        // Dépenses par année — toujours calculées sur TOUTES les années (pour graphique et badges N vs N-1)
        val yearlyPurchaseCost = calculateYearlyPurchaseCost(dataContext.allActivities)

        // Valeur produite par année — toutes années (pour graphique et badges N vs N-1)
        val allHarvestActivities = dataContext.allActivities.filter { it.typeKey == ActivityType.HARVEST.storageKey }
        val yearlyProducedValue = calculateYearlyProducedValue(
            allHarvestActivities, dataContext.allSeedAssociations, dataContext.allPerennialAssociations,
            dataContext.allSeeds, dataContext.allPerennials
        )

        // Économies par année — uniquement si les deux valeurs sont disponibles pour une année
        val yearlySavings = yearlyProducedValue.keys.intersect(yearlyPurchaseCost.keys)
            .associateWith { year ->
                (yearlyProducedValue[year] ?: 0f) - (yearlyPurchaseCost[year] ?: 0f)
            }

        // Classement des plantes par valeur produite (top 10)
        val producedValueByPlant = calculateProducedValueByPlant(
            harvestActivities, seedAssociations, perennialAssociations, seeds, perennials
        )

        // Répartition de la valeur produite par catégorie de plante
        val producedValueByCategory = calculateProducedValueByCategory(
            harvestActivities, seedAssociations, perennialAssociations, seeds, perennials
        )

        return GardenOverviewStats(
            totalCultivatedArea = totalCultivatedArea,
            plotsArea = cultivatedPlotArea, // Surface réellement cultivée dans les parcelles
            perennialsArea = perennialsArea,
            totalPlants = totalPlants,
            biodiversityCount = biodiversityCount,
            annualProduction = annualProduction,
            yieldPerSquareMeter = yieldPerSquareMeter,
            peakProductionMonth = peakProductionMonth,
            categoryDistribution = categoryDistribution,
            plantTypeDistribution = plantTypeDistribution,
            annualPlantsDistribution = annualPlantsDistribution,
            perennialPlantsDistribution = perennialPlantsDistribution,
            totalActivities = totalActivities,
            totalNotes = totalNotes,
            plantedThisYear = plantedThisYear,
            averageActivitiesPerPlant = averageActivitiesPerPlant,
            annualProductionSeeds = annualProductionSeeds,
            annualProductionPerennials = annualProductionPerennials,
            yieldPerM2Seeds = yieldPerM2Seeds,
            yieldPerM2Perennials = yieldPerM2Perennials,
            harvestCategoryDistribution = harvestCategoryDistribution,
            totalPurchaseCost = totalPurchaseCost,
            purchaseCategoryBreakdown = purchaseCategoryBreakdown,
            producedValue = producedValue,
            estimatedSavings = estimatedSavings,
            yearlyPurchaseCost = yearlyPurchaseCost,
            purchaseCount = purchaseCount,
            producedValueByPlant = producedValueByPlant,
            producedValueByCategory = producedValueByCategory,
            yearlyProducedValue = yearlyProducedValue,
            yearlySavings = yearlySavings
        )
    }

    private fun calculateRankings(dataContext: FilteredDataContext): GardenRankings {
        val seeds = dataContext.seeds
        val perennials = dataContext.perennials
        val activities = dataContext.activities
        val seedAssociations = dataContext.seedAssociations
        val perennialAssociations = dataContext.perennialAssociations
        val placements = dataContext.placements
        val plots = dataContext.plots
        
        // Helper pour obtenir les activités d'une plante
        fun getActivitiesForSeed(seedId: Int): List<GardenActivity> {
            val activityIds = seedAssociations.filter { it.seedId == seedId }.map { it.activityId }
            return activities.filter { it.id in activityIds }
        }
        
        fun getActivitiesForPerennial(perennialId: Int): List<GardenActivity> {
            val activityIds = perennialAssociations.filter { it.perennialId == perennialId }.map { it.activityId }
            return activities.filter { it.id in activityIds }
        }
        
        // Top plantes productives
        val plantProductivity = mutableListOf<PlantProductivityRanking>()
        
        seeds.forEach { seed ->
            val harvestActivities = getActivitiesForSeed(seed.id)
                .filter { it.typeKey == ActivityType.HARVEST.storageKey }
            val totalProduction = harvestActivities.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat()
            if (totalProduction > 0) {
                plantProductivity.add(
                    PlantProductivityRanking(
                        plantName = seed.name,
                        plantVariety = seed.variety,
                        totalProduction = totalProduction,
                        isPerennial = false
                    )
                )
            }
        }
        
        perennials.forEach { perennial ->
            val harvestActivities = getActivitiesForPerennial(perennial.id)
                .filter { it.typeKey == ActivityType.HARVEST.storageKey }
            val totalProduction = harvestActivities.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat()
            if (totalProduction > 0) {
                plantProductivity.add(
                    PlantProductivityRanking(
                        plantName = perennial.name,
                        plantVariety = perennial.variety,
                        totalProduction = totalProduction,
                        isPerennial = true
                    )
                )
            }
        }
        
        val topProductivePlants = plantProductivity
            .sortedByDescending { it.totalProduction }
            .take(10)
        
        // Meilleur rendement par plant (plus équitable pour les annuelles)
        val yieldRankings = mutableListOf<PlantYieldRanking>()
        
        // Analyser toutes les graines (annuelles)
        seeds.forEach { seed ->
            val plantingActivities = getActivitiesForSeed(seed.id)
                .filter { it.typeKey == ActivityType.PLANTING.storageKey }
            val harvestActivities = getActivitiesForSeed(seed.id)
                .filter { it.typeKey == ActivityType.HARVEST.storageKey }
            
            val totalPlantsCount = plantingActivities.sumOf { it.plantsCount ?: 0 }
            val totalProduction = harvestActivities.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat()
            
            if (totalPlantsCount > 0 && totalProduction > 0.0f) {
                val yieldPerPlant = totalProduction / totalPlantsCount.toFloat()
                yieldRankings.add(
                    PlantYieldRanking(
                        plantName = seed.name,
                        plantVariety = seed.variety,
                        yieldPerPlant = yieldPerPlant,
                        plantCount = totalPlantsCount.toFloat(),
                        isPerennial = false
                    )
                )
            }
        }
        
        // Analyser toutes les vivaces
        perennials.forEach { perennial ->
            val plantingActivities = getActivitiesForPerennial(perennial.id)
                .filter { it.typeKey == ActivityType.PLANTING.storageKey }
            val harvestActivities = getActivitiesForPerennial(perennial.id)
                .filter { it.typeKey == ActivityType.HARVEST.storageKey }
            
            val totalPlantsCount = plantingActivities.sumOf { it.plantsCount ?: 0 }
            val totalProduction = harvestActivities.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat()
            
            // Si pas d'activité de plantation avec plantsCount, utiliser le nombre de placements comme approximation
            val effectivePlantsCount = if (totalPlantsCount > 0) {
                totalPlantsCount
            } else {
                val placementsCount = placements.count { it.perennialId == perennial.id }
                if (placementsCount > 0) placementsCount else 1 // Au minimum 1 plant
            }
            
            if (totalProduction > 0.0f) {
                val yieldPerPlant = totalProduction / effectivePlantsCount.toFloat()
                yieldRankings.add(
                    PlantYieldRanking(
                        plantName = perennial.name,
                        plantVariety = perennial.variety,
                        yieldPerPlant = yieldPerPlant,
                        plantCount = effectivePlantsCount.toFloat(),
                        isPerennial = true
                    )
                )
            }
        }
        
        val bestYieldPerArea = yieldRankings
            .sortedByDescending { it.yieldPerPlant }
            .take(10)
        
        // Plantes les plus fréquemment cultivées (basé sur le nombre d'activités semis + plantation)
        val cultivationTypeKeysRanking = setOf(
            ActivityType.PLANTING.storageKey,
            ActivityType.SOWING.storageKey
        )
        val cultivationFrequency = mutableListOf<PlantFrequencyRanking>()

        seeds.forEach { seed ->
            val cultivationActivities = getActivitiesForSeed(seed.id)
                .filter { it.typeKey in cultivationTypeKeysRanking }
            val cultivationCount = cultivationActivities.size
            val totalQuantity = cultivationActivities.sumOf { it.plantsCount ?: 0 }

            if (cultivationCount > 0) {
                cultivationFrequency.add(
                    PlantFrequencyRanking(
                        plantName = seed.name,
                        plantVariety = seed.variety,
                        cultivationCount = cultivationCount,
                        totalQuantity = totalQuantity,
                        isPerennial = false
                    )
                )
            }
        }

        // Ajouter les vivaces aussi
        perennials.forEach { perennial ->
            val cultivationActivities = getActivitiesForPerennial(perennial.id)
                .filter { it.typeKey in cultivationTypeKeysRanking }
            val cultivationCount = cultivationActivities.size
            val totalQuantity = cultivationActivities.sumOf { it.plantsCount ?: 0 }

            if (cultivationCount > 0) {
                cultivationFrequency.add(
                    PlantFrequencyRanking(
                        plantName = perennial.name,
                        plantVariety = perennial.variety,
                        cultivationCount = cultivationCount,
                        totalQuantity = totalQuantity,
                        isPerennial = true
                    )
                )
            }
        }

        val mostCultivatedPlants = cultivationFrequency
            .sortedByDescending { it.cultivationCount }
            .take(10)
        
        return GardenRankings(
            topProductivePlants = topProductivePlants,
            bestYieldPerArea = bestYieldPerArea,
            mostCultivatedPlants = mostCultivatedPlants
        )
    }


    private fun calculateTrends(dataContext: FilteredDataContext): GardenTrends {
        val activities = dataContext.activities
        
        // Si une année spécifique est sélectionnée, les tendances sont limitées à cette année
        if (dataContext.selectedYear != null) {
            // Pour une année spécifique, montrer les tendances mensuelles
            val monthlyActivity = activities
                .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.MONTH) + 1 }
                .mapValues { (_, monthActivities) -> monthActivities.size }

            val seasonalDistribution = calculateSeasonalDistribution(activities)

            // yearlyProduction et diversityEvolution calculés depuis TOUTES les activités
            // pour permettre la comparaison N vs N-1
            val allHarvestActs = dataContext.allActivities.filter { it.typeKey == ActivityType.HARVEST.storageKey }
            val yearlyProduction = allHarvestActs
                .filter { it.quantity != null }
                .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
                .mapValues { (_, harvests) -> harvests.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat() }

            val diversityEvolution = dataContext.allActivities
                .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
                .mapValues { (_, yearActs) ->
                    val yearIds = yearActs.map { it.id }.toSet()
                    val seedIds = dataContext.allSeedAssociations.filter { it.activityId in yearIds }.map { it.seedId }.toSet()
                    val perennialIds = dataContext.allPerennialAssociations.filter { it.activityId in yearIds }.map { it.perennialId }.toSet()
                    val uniqueSpecies = mutableSetOf<String>()
                    dataContext.allSeeds.filter { it.id in seedIds }.forEach { uniqueSpecies.add(it.name) }
                    dataContext.allPerennials.filter { it.id in perennialIds }.forEach { uniqueSpecies.add(it.name) }
                    uniqueSpecies.size
                }

            return GardenTrends(
                yearlyProduction = yearlyProduction,
                monthlyActivity = monthlyActivity,
                seasonalDistribution = seasonalDistribution,
                productionGrowthRate = null, // Pas de croissance sur une seule année
                diversityEvolution = diversityEvolution,
                yieldImprovement = null
            )
        } else {
            // Pour toutes les années, calculer les tendances temporelles complètes
            val harvestActivities = activities.filter { it.typeKey == ActivityType.HARVEST.storageKey }
            val yearlyProduction = harvestActivities
                .filter { it.quantity != null }
                .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
                .mapValues { (_, harvests) -> harvests.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat() }
            
            val productionGrowthRate = calculateGrowthRate(yearlyProduction)
            
            val monthlyActivity = activities
                .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.MONTH) + 1 }
                .mapValues { (_, monthActivities) -> monthActivities.size }
            
            val seasonalDistribution = calculateSeasonalDistribution(activities)
            val diversityEvolution = calculateDiversityEvolution(dataContext)
            val yieldImprovement = calculateYieldImprovement(activities)
            
            return GardenTrends(
                yearlyProduction = yearlyProduction,
                monthlyActivity = monthlyActivity,
                seasonalDistribution = seasonalDistribution,
                productionGrowthRate = productionGrowthRate,
                diversityEvolution = diversityEvolution,
                yieldImprovement = yieldImprovement
            )
        }
    }

    private fun calculateAssociations(dataContext: FilteredDataContext): PlantAssociationStats {
        val activities = dataContext.activities
        val seedAssociations = dataContext.seedAssociations
        val perennialAssociations = dataContext.perennialAssociations
        val seeds = dataContext.seeds
        val perennials = dataContext.perennials
        
        // Activités multi-plantes
        val multiPlantActivities = mutableListOf<MultiPlantActivityData>()
        
        // Grouper les associations par activité
        val activitiesWithMultiplePlants = activities.filter { activity ->
            val seedCount = seedAssociations.count { it.activityId == activity.id }
            val perennialCount = perennialAssociations.count { it.activityId == activity.id }
            (seedCount + perennialCount) > 1
        }
        
        // Analyser par type d'activité
        val activitiesByType = activitiesWithMultiplePlants.groupBy { it.typeKey }
        activitiesByType.forEach { (activityType, typeActivities) ->
            val averagePlantsInvolved = typeActivities.map { activity ->
                val seedCount = seedAssociations.count { it.activityId == activity.id }
                val perennialCount = perennialAssociations.count { it.activityId == activity.id }
                seedCount + perennialCount
            }.average().toFloat()
            
            multiPlantActivities.add(
                MultiPlantActivityData(
                    activityType = activityType,
                    averagePlantsInvolved = averagePlantsInvolved,
                    totalActivities = typeActivities.size
                )
            )
        }
        
        // Associations courantes
        val commonAssociations = findCommonAssociations(
            activities, seedAssociations, perennialAssociations, seeds, perennials
        )
        
        // Moyennes
        val totalAssociationsCount = seedAssociations.size + perennialAssociations.size
        val averagePlantsPerActivity = if (activities.isNotEmpty()) {
            totalAssociationsCount.toFloat() / activities.size
        } else 0f
        
        val totalPlants = seeds.size + perennials.size
        val averageActivitiesPerPlant = if (totalPlants > 0) {
            totalAssociationsCount.toFloat() / totalPlants
        } else 0f
        
        return PlantAssociationStats(
            commonAssociations = commonAssociations,
            multiPlantActivities = multiPlantActivities,
            averagePlantsPerActivity = averagePlantsPerActivity,
            averageActivitiesPerPlant = averageActivitiesPerPlant
        )
    }

    /**
     * Applique le mode Moyenne annuelle en divisant les métriques cumulatives par [activeYearCount].
     * Les surfaces, taux et distributions restent inchangés.
     */
    private fun applyAveraging(
        overview: GardenOverviewStats,
        activeYearCount: Int,
        trends: GardenTrends
    ): GardenOverviewStats {
        val n = activeYearCount.toFloat()

        val avgAnnualProduction      = overview.annualProduction / n
        val avgAnnualProductionSeeds = overview.annualProductionSeeds / n
        val avgAnnualProductionPerennials = overview.annualProductionPerennials / n
        val avgTotalPurchaseCost     = overview.totalPurchaseCost?.div(n)
        val avgProducedValue         = overview.producedValue?.div(n)
        val avgEstimatedSavings      = overview.estimatedSavings?.div(n)
        val avgTotalActivities       = (overview.totalActivities.toFloat() / n).roundToInt()

        // Biodiversité : moyenne du nombre d'espèces par an plutôt que total unique
        val avgBiodiversity = if (trends.diversityEvolution.isNotEmpty()) {
            trends.diversityEvolution.values.average().roundToInt()
        } else {
            overview.biodiversityCount
        }

        // Recalculer les rendements depuis les valeurs moyennées
        val avgYieldPerM2 = if (overview.totalCultivatedArea > 0f) avgAnnualProduction / overview.totalCultivatedArea else 0f
        val avgYieldPerM2Seeds = if (overview.plotsArea > 0f) avgAnnualProductionSeeds / overview.plotsArea else 0f
        val avgYieldPerM2Perennials = if (overview.perennialsArea > 0f) avgAnnualProductionPerennials / overview.perennialsArea else 0f

        return overview.copy(
            annualProduction           = avgAnnualProduction,
            annualProductionSeeds      = avgAnnualProductionSeeds,
            annualProductionPerennials = avgAnnualProductionPerennials,
            yieldPerSquareMeter        = avgYieldPerM2,
            yieldPerM2Seeds            = avgYieldPerM2Seeds,
            yieldPerM2Perennials       = avgYieldPerM2Perennials,
            totalPurchaseCost          = avgTotalPurchaseCost,
            producedValue              = avgProducedValue,
            estimatedSavings           = avgEstimatedSavings,
            totalActivities            = avgTotalActivities,
            biodiversityCount          = avgBiodiversity,
            activeYearCount            = activeYearCount
        )
    }

    private fun calculateRecommendations(
        context: Context,
        dataContext: FilteredDataContext,
        trends: GardenTrends,
        rankings: GardenRankings,
        gardenOverview: GardenOverviewStats
    ): GardenRecommendations {
        val seeds = dataContext.seeds
        val perennials = dataContext.perennials
        val activities = dataContext.activities
        val plots = dataContext.plots
        
        // Suggestions de variétés basées sur les performances
        val suggestedVarieties = generateVarietySuggestions(context, rankings, seeds, perennials)
        
        // Optimisation de l'espace
        val spaceOptimization = generateSpaceOptimizationTips(context, plots, rankings)
        
        // Conseils saisonniers
        val seasonalTips = generateSeasonalRecommendations(context, activities, trends)
        
        // Conseils d'association
        val associationTips = generateAssociationRecommendations(context, rankings)
        
        // Suggestions d'amélioration
        val improvementSuggestions = generateImprovementSuggestions(context, trends, rankings, gardenOverview)
        
        return GardenRecommendations(
            suggestedVarieties = suggestedVarieties,
            spaceOptimization = spaceOptimization,
            seasonalTips = seasonalTips,
            associationTips = associationTips,
            improvementSuggestions = improvementSuggestions
        )
    }

    // Fonctions utilitaires
    
    private fun calculateMaintenanceScore(activities: List<GardenActivity>): Int {
        val typeWeights = mapOf(
            ActivityType.WATERING.storageKey to 1,
            ActivityType.PRUNING.storageKey to 2,
            ActivityType.TREATMENT.storageKey to 3,
            ActivityType.AMENDMENT.storageKey to 2,
            ActivityType.REPOTTING.storageKey to 3
        )
        
        val totalScore = activities.sumOf { typeWeights[it.typeKey] ?: 0 }
        return if (activities.isNotEmpty()) {
            (totalScore * 100.0 / activities.size / 3.0).coerceIn(0.0, 100.0).toInt()
        } else 0
    }
    
    private fun calculateGrowthRate(yearlyData: Map<Int, Float>): Float? {
        if (yearlyData.size < 2) return null
        
        val sortedYears = yearlyData.keys.sorted()
        val lastYear = sortedYears.last()
        val previousYear = sortedYears[sortedYears.size - 2]
        
        val lastValue = yearlyData[lastYear] ?: return null
        val previousValue = yearlyData[previousYear] ?: return null
        
        return if (previousValue > 0) {
            ((lastValue - previousValue) / previousValue) * 100f
        } else null
    }
    
    private fun calculateSeasonalDistribution(activities: List<GardenActivity>): Map<String, Float> {
        val seasonalCounts = mutableMapOf(
            "SPRING" to 0,
            "SUMMER" to 0,
            "FALL" to 0,
            "WINTER" to 0
        )
        
        activities.forEach { activity ->
            val month = Calendar.getInstance().apply { timeInMillis = activity.date }.get(Calendar.MONTH) + 1
            val season = when (month) {
                in 3..5 -> "SPRING"
                in 6..8 -> "SUMMER"
                in 9..11 -> "FALL"
                else -> "WINTER"
            }
            seasonalCounts[season] = seasonalCounts[season]!! + 1
        }
        
        val total = activities.size.toFloat()
        return if (total > 0) {
            seasonalCounts.mapValues { (it.value / total) * 100f }
        } else emptyMap()
    }
    
    private fun calculateDiversityEvolution(dataContext: FilteredDataContext): Map<Int, Int> {
        // Calculer l'évolution du nombre d'espèces cultivées par année
        val allActivities = dataContext.activities
        val allSeedAssociations = dataContext.seedAssociations
        val allPerennialAssociations = dataContext.perennialAssociations
        val allSeeds = dataContext.seeds
        val allPerennials = dataContext.perennials
        
        return allActivities
            .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
            .mapValues { (_, yearActivities) ->
                val yearActivityIds = yearActivities.map { it.id }.toSet()
                val yearSeedIds = allSeedAssociations
                    .filter { it.activityId in yearActivityIds }
                    .map { it.seedId }.toSet()
                val yearPerennialIds = allPerennialAssociations
                    .filter { it.activityId in yearActivityIds }
                    .map { it.perennialId }.toSet()
                
                val uniqueSpecies = mutableSetOf<String>()
                allSeeds.filter { it.id in yearSeedIds }.forEach { uniqueSpecies.add(it.name) }
                allPerennials.filter { it.id in yearPerennialIds }.forEach { uniqueSpecies.add(it.name) }
                
                uniqueSpecies.size
            }
    }
    
    private fun calculateYieldImprovement(activities: List<GardenActivity>): Float? {
        // Simplification: amélioration basée sur l'évolution des récoltes
        val harvestActivities = activities.filter { it.typeKey == ActivityType.HARVEST.storageKey }
        val yearlyHarvests = harvestActivities
            .filter { it.quantity != null }
            .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
            .mapValues { (_, harvests) -> harvests.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat() }
        
        return calculateGrowthRate(yearlyHarvests)
    }
    
    private fun findCommonAssociations(
        activities: List<GardenActivity>,
        seedAssociations: List<ActivitySeedAssociation>,
        perennialAssociations: List<ActivityPerennialAssociation>,
        seeds: List<Seed>,
        perennials: List<Perennial>
    ): List<PlantAssociationData> {
        
        val associations = mutableListOf<PlantAssociationData>()
        
        // Grouper les activités qui impliquent plusieurs plantes
        val multiPlantActivities = activities.filter { activity ->
            val seedCount = seedAssociations.count { it.activityId == activity.id }
            val perennialCount = perennialAssociations.count { it.activityId == activity.id }
            (seedCount + perennialCount) > 1
        }
        
        // Analyser les combinaisons de plantes
        val plantCombinations = mutableMapOf<Set<String>, MutableList<GardenActivity>>()
        
        multiPlantActivities.forEach { activity ->
            val plantNames = mutableSetOf<String>()
            
            // Ajouter les semences
            seedAssociations.filter { it.activityId == activity.id }.forEach { association ->
                seeds.find { it.id == association.seedId }?.let { seed ->
                    plantNames.add(seed.name)
                }
            }
            
            // Ajouter les vivaces
            perennialAssociations.filter { it.activityId == activity.id }.forEach { association ->
                perennials.find { it.id == association.perennialId }?.let { perennial ->
                    plantNames.add(perennial.name)
                }
            }
            
            if (plantNames.size > 1) {
                plantCombinations.getOrPut(plantNames) { mutableListOf() }.add(activity)
            }
        }
        
        // Créer les données d'association
        plantCombinations.forEach { (plantNames, activitiesInAssociation) ->
            val harvestActivities = activitiesInAssociation.filter { it.typeKey == ActivityType.HARVEST.storageKey }
            val averageYield = if (harvestActivities.isNotEmpty()) {
                harvestActivities.mapNotNull { it.quantity }.average().toFloat()
            } else 0f
            
            associations.add(
                PlantAssociationData(
                    plantNames = plantNames.toList(),
                    associationFrequency = activitiesInAssociation.size,
                    averageYield = averageYield
                )
            )
        }
        
        return associations.sortedByDescending { it.associationFrequency }.take(10)
    }
    
    private fun generateVarietySuggestions(
        context: Context,
        rankings: GardenRankings,
        seeds: List<Seed>,
        perennials: List<Perennial>
    ): List<VarietySuggestion> {
        val suggestions = mutableListOf<VarietySuggestion>()
        
        // Suggérer des variétés basées sur les meilleures performances
        rankings.topProductivePlants.take(3).forEach { topPlant ->
            suggestions.add(
                VarietySuggestion(
                    plantName = context.getString(R.string.high_yielding_variety_format, topPlant.plantName),
                    reason = context.getString(R.string.based_on_high_productivity),
                    expectedYield = topPlant.totalProduction * 1.1f,
                    difficulty = "MEDIUM"
                )
            )
        }
        
        return suggestions.take(5)
    }
    
    private fun generateSpaceOptimizationTips(
        context: Context,
        plots: List<GardenPlot>,
        rankings: GardenRankings
    ): List<SpaceOptimizationTip> {
        val tips = mutableListOf<SpaceOptimizationTip>()
        
        // Conseils généraux d'optimisation
        tips.add(
            SpaceOptimizationTip(
                plotId = null,
                plotName = null,
                recommendation = context.getString(R.string.consider_vertical_gardening),
                potentialGain = 25f,
                priority = "MEDIUM"
            )
        )
        
        return tips.take(5)
    }
    
    private fun generateSeasonalRecommendations(
        context: Context,
        activities: List<GardenActivity>,
        trends: GardenTrends
    ): List<SeasonalRecommendation> {
        val recommendations = mutableListOf<SeasonalRecommendation>()

        if (trends.monthlyActivity.isEmpty()) return recommendations

        // Remplir tous les mois (1–12), y compris ceux sans activité (valeur 0)
        val allMonths = (1..12).associateWith { month -> trends.monthlyActivity[month] ?: 0 }
        val average = allMonths.values.average().toFloat()
        if (average <= 0f) return recommendations

        val threshold = average * 0.5f

        // Mois "creux" : activité historique inférieure à 50 % de la moyenne mensuelle
        allMonths
            .filter { (_, count) -> count < threshold }
            .map { (month, _) -> month }
            .sorted()
            .take(5)
            .forEach { month ->
                recommendations.add(
                    SeasonalRecommendation(
                        month = month,
                        activityType = ActivityType.PLANTING.storageKey,
                        plantName = null,
                        description = context.getString(R.string.rec_seasonal_creux),
                        priority = "LOW"
                    )
                )
            }

        return recommendations
    }
    
    private fun generateAssociationRecommendations(
        context: Context,
        rankings: GardenRankings
    ): List<AssociationRecommendation> {
        val recommendations = mutableListOf<AssociationRecommendation>()
        
        // Suggestions basées sur les plantes les plus productives
        rankings.topProductivePlants.take(2).forEach { topPlant ->
            recommendations.add(
                AssociationRecommendation(
                    primaryPlant = topPlant.plantName,
                    companionPlants = listOf(context.getString(R.string.complementary_plant)),
                    benefits = listOf(
                        context.getString(R.string.improved_yield),
                        context.getString(R.string.pest_control)
                    ),
                    expectedImprovement = 15f,
                    difficulty = "EASY"
                )
            )
        }
        
        return recommendations.take(5)
    }
    
    private fun generateImprovementSuggestions(
        context: Context,
        trends: GardenTrends,
        rankings: GardenRankings,
        overview: GardenOverviewStats
    ): List<ImprovementSuggestion> {
        val suggestions = mutableListOf<ImprovementSuggestion>()

        // 1. Prix manquants : des récoltes ont eu lieu mais aucun prix de plante n'est défini
        if (overview.producedValue == null && overview.annualProduction > 0f) {
            suggestions.add(
                ImprovementSuggestion(
                    area = "BUDGET",
                    description = context.getString(R.string.rec_missing_prices),
                    expectedImpact = null,
                    effort = "LOW",
                    priority = "LOW"
                )
            )
        }

        // 2. Budget dépassé : les dépenses dépassent la valeur estimée produite
        if (overview.estimatedSavings != null && overview.estimatedSavings < 0f) {
            suggestions.add(
                ImprovementSuggestion(
                    area = "BUDGET",
                    description = context.getString(R.string.rec_budget_exceeded),
                    expectedImpact = null,
                    effort = "MEDIUM",
                    priority = "HIGH"
                )
            )
        }

        // 3. Production en déclin : consécutif (≥ 2 ans) ou simple (1 an)
        val sortedYears = trends.yearlyProduction.keys.sorted()
        val hasConsecutiveDecline = sortedYears.size >= 3 && run {
            val lastProd    = trends.yearlyProduction[sortedYears.last()] ?: 0f
            val prevProd    = trends.yearlyProduction[sortedYears[sortedYears.size - 2]] ?: 0f
            val prevPrevProd = trends.yearlyProduction[sortedYears[sortedYears.size - 3]] ?: 0f
            lastProd < prevProd && prevProd < prevPrevProd
        }
        if (hasConsecutiveDecline) {
            suggestions.add(
                ImprovementSuggestion(
                    area = "PRODUCTIVITY",
                    description = context.getString(R.string.rec_consecutive_decline),
                    expectedImpact = 30f,
                    effort = "HIGH",
                    priority = "HIGH"
                )
            )
        } else if (trends.productionGrowthRate != null && trends.productionGrowthRate < 0) {
            suggestions.add(
                ImprovementSuggestion(
                    area = "PRODUCTIVITY",
                    description = context.getString(R.string.production_declining_suggestion),
                    expectedImpact = 20f,
                    effort = "MEDIUM",
                    priority = "HIGH"
                )
            )
        }

        // 4. Faible biodiversité : moins de 3 espèces cultivées différentes
        if (overview.biodiversityCount in 1..2) {
            suggestions.add(
                ImprovementSuggestion(
                    area = "DIVERSITY",
                    description = context.getString(R.string.rec_low_biodiversity),
                    expectedImpact = 15f,
                    effort = "LOW",
                    priority = "MEDIUM"
                )
            )
        }

        return suggestions.take(5)
    }
    
    /**
     * Calcule la production séparée entre graines (annuelles) et vivaces
     */
    private fun calculateSeparateProduction(
        harvestActivities: List<GardenActivity>,
        seedAssociations: List<ActivitySeedAssociation>,
        perennialAssociations: List<ActivityPerennialAssociation>
    ): Pair<Float, Float> {
        
        var seedProduction = 0f
        var perennialProduction = 0f
        
        harvestActivities.forEach { activity ->
            val quantity = activity.quantity ?: 0f
            
            // Vérifier si cette activité est associée à des graines
            val hasSeeds = seedAssociations.any { it.activityId == activity.id }
            // Vérifier si cette activité est associée à des vivaces  
            val hasPerennials = perennialAssociations.any { it.activityId == activity.id }
            
            when {
                hasSeeds && hasPerennials -> {
                    // Activité mixte : répartir équitablement
                    val seedCount = seedAssociations.count { it.activityId == activity.id }
                    val perennialCount = perennialAssociations.count { it.activityId == activity.id }
                    val totalCount = seedCount + perennialCount
                    
                    if (totalCount > 0) {
                        seedProduction += quantity * (seedCount.toFloat() / totalCount)
                        perennialProduction += quantity * (perennialCount.toFloat() / totalCount)
                    }
                }
                hasSeeds -> {
                    // Seulement des graines
                    seedProduction += quantity
                }
                hasPerennials -> {
                    // Seulement des vivaces
                    perennialProduction += quantity
                }
                // Sinon, activité non associée (ignorée dans le calcul séparé)
            }
        }
        
        return Pair(seedProduction, perennialProduction)
    }
    
    /**
     * Calcule la valeur monétaire totale des récoltes en multipliant quantité × prix au kg de la plante.
     * Retourne null si aucune plante n'a de prix défini.
     * Pour les activités impliquant plusieurs plantes, la quantité est répartie proportionnellement.
     */
    private fun calculateProducedValue(
        harvestActivities: List<GardenActivity>,
        seedAssociations: List<ActivitySeedAssociation>,
        perennialAssociations: List<ActivityPerennialAssociation>,
        seeds: List<Seed>,
        perennials: List<Perennial>
    ): Float? {
        val seedMap = seeds.associateBy { it.id }
        val perennialMap = perennials.associateBy { it.id }

        var totalValue = 0f
        var hasAnyPrice = false

        harvestActivities.forEach { activity ->
            val quantity = activity.quantity ?: return@forEach
            if (quantity <= 0f) return@forEach

            val associatedSeeds = seedAssociations
                .filter { it.activityId == activity.id }
                .mapNotNull { seedMap[it.seedId] }
            val associatedPerennials = perennialAssociations
                .filter { it.activityId == activity.id }
                .mapNotNull { perennialMap[it.perennialId] }

            val totalPlants = associatedSeeds.size + associatedPerennials.size

            if (totalPlants == 0) return@forEach

            // Répartir la quantité équitablement entre toutes les plantes associées
            val quantityPerPlant = quantity / totalPlants

            associatedSeeds.forEach { seed ->
                val price = seed.pricePerKg ?: return@forEach
                if (price > 0f) {
                    totalValue += quantityPerPlant * price
                    hasAnyPrice = true
                }
            }
            associatedPerennials.forEach { perennial ->
                val price = perennial.pricePerKg ?: return@forEach
                if (price > 0f) {
                    totalValue += quantityPerPlant * price
                    hasAnyPrice = true
                }
            }
        }

        return if (hasAnyPrice) totalValue else null
    }

    /**
     * Calcule les dépenses totales par année pour le graphique d'évolution.
     * Retourne Map<année, coût total>.
     */
    private fun calculateYearlyPurchaseCost(activities: List<GardenActivity>): Map<Int, Float> {
        return activities
            .filter { it.typeKey == ActivityType.PURCHASE.storageKey && it.cost != null && it.cost > 0f }
            .groupBy { Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.YEAR) }
            .mapValues { (_, purchaseList) -> purchaseList.sumOf { it.cost!!.toDouble() }.toFloat() }
    }

    /**
     * Calcule la valeur monétaire des récoltes par année (pour le graphique d'économies).
     * Retourne Map<année, valeur totale en devise>.
     */
    private fun calculateYearlyProducedValue(
        harvestActivities: List<GardenActivity>,
        seedAssociations: List<ActivitySeedAssociation>,
        perennialAssociations: List<ActivityPerennialAssociation>,
        seeds: List<Seed>,
        perennials: List<Perennial>
    ): Map<Int, Float> {
        val seedMap = seeds.associateBy { it.id }
        val perennialMap = perennials.associateBy { it.id }
        val yearlyValue = mutableMapOf<Int, Float>()

        harvestActivities.forEach { activity ->
            val quantity = activity.quantity ?: return@forEach
            if (quantity <= 0f) return@forEach

            val year = Calendar.getInstance().apply { timeInMillis = activity.date }.get(Calendar.YEAR)

            val associatedSeeds = seedAssociations
                .filter { it.activityId == activity.id }
                .mapNotNull { seedMap[it.seedId] }
            val associatedPerennials = perennialAssociations
                .filter { it.activityId == activity.id }
                .mapNotNull { perennialMap[it.perennialId] }

            val totalPlants = associatedSeeds.size + associatedPerennials.size
            if (totalPlants == 0) return@forEach

            val quantityPerPlant = quantity / totalPlants

            associatedSeeds.forEach { seed ->
                val price = seed.pricePerKg ?: return@forEach
                if (price > 0f) {
                    yearlyValue[year] = (yearlyValue[year] ?: 0f) + quantityPerPlant * price
                }
            }
            associatedPerennials.forEach { perennial ->
                val price = perennial.pricePerKg ?: return@forEach
                if (price > 0f) {
                    yearlyValue[year] = (yearlyValue[year] ?: 0f) + quantityPerPlant * price
                }
            }
        }

        return yearlyValue
    }

    /**
     * Calcule la valeur produite par plante et retourne un classement trié (top 10).
     * Chaque PlantValueRanking contient le nom, la variété, la valeur monétaire et les kg récoltés.
     */
    private fun calculateProducedValueByPlant(
        harvestActivities: List<GardenActivity>,
        seedAssociations: List<ActivitySeedAssociation>,
        perennialAssociations: List<ActivityPerennialAssociation>,
        seeds: List<Seed>,
        perennials: List<Perennial>
    ): List<PlantValueRanking> {
        val seedMap = seeds.associateBy { it.id }
        val perennialMap = perennials.associateBy { it.id }

        // Accumulateurs : plantKey -> Pair(totalValue, totalKg)
        // plantKey = "seed_<id>" ou "perennial_<id>"
        val valueAccumulator = mutableMapOf<String, Pair<Float, Float>>()

        harvestActivities.forEach { activity ->
            val quantity = activity.quantity ?: return@forEach
            if (quantity <= 0f) return@forEach

            val associatedSeeds = seedAssociations
                .filter { it.activityId == activity.id }
                .mapNotNull { seedMap[it.seedId] }
            val associatedPerennials = perennialAssociations
                .filter { it.activityId == activity.id }
                .mapNotNull { perennialMap[it.perennialId] }

            val totalPlants = associatedSeeds.size + associatedPerennials.size
            if (totalPlants == 0) return@forEach

            val quantityPerPlant = quantity / totalPlants

            associatedSeeds.forEach { seed ->
                val price = seed.pricePerKg ?: return@forEach
                if (price > 0f) {
                    val key = "seed_${seed.id}"
                    val current = valueAccumulator[key] ?: Pair(0f, 0f)
                    valueAccumulator[key] = Pair(
                        current.first + quantityPerPlant * price,
                        current.second + quantityPerPlant
                    )
                }
            }
            associatedPerennials.forEach { perennial ->
                val price = perennial.pricePerKg ?: return@forEach
                if (price > 0f) {
                    val key = "perennial_${perennial.id}"
                    val current = valueAccumulator[key] ?: Pair(0f, 0f)
                    valueAccumulator[key] = Pair(
                        current.first + quantityPerPlant * price,
                        current.second + quantityPerPlant
                    )
                }
            }
        }

        // Construire la liste des rankings
        val rankings = mutableListOf<PlantValueRanking>()
        valueAccumulator.forEach { (key, valuePair) ->
            val (totalValue, totalKg) = valuePair
            if (key.startsWith("seed_")) {
                val seedId = key.removePrefix("seed_").toIntOrNull() ?: return@forEach
                val seed = seedMap[seedId] ?: return@forEach
                rankings.add(
                    PlantValueRanking(
                        plantName = seed.name,
                        plantVariety = seed.variety,
                        producedValue = totalValue,
                        harvestedKg = totalKg,
                        isPerennial = false
                    )
                )
            } else if (key.startsWith("perennial_")) {
                val perennialId = key.removePrefix("perennial_").toIntOrNull() ?: return@forEach
                val perennial = perennialMap[perennialId] ?: return@forEach
                rankings.add(
                    PlantValueRanking(
                        plantName = perennial.name,
                        plantVariety = perennial.variety,
                        producedValue = totalValue,
                        harvestedKg = totalKg,
                        isPerennial = true
                    )
                )
            }
        }

        return rankings.sortedByDescending { it.producedValue }.take(10)
    }

    /**
     * Calcule la répartition de la valeur produite par catégorie de plante.
     * Retourne Map<CategoryKey, valeur totale>.
     */
    private fun calculateProducedValueByCategory(
        harvestActivities: List<GardenActivity>,
        seedAssociations: List<ActivitySeedAssociation>,
        perennialAssociations: List<ActivityPerennialAssociation>,
        seeds: List<Seed>,
        perennials: List<Perennial>
    ): Map<String, Float> {
        val seedMap = seeds.associateBy { it.id }
        val perennialMap = perennials.associateBy { it.id }

        val categoryAccumulator = mutableMapOf<String, Float>()

        harvestActivities.forEach { activity ->
            val quantity = activity.quantity ?: return@forEach
            if (quantity <= 0f) return@forEach

            val associatedSeeds = seedAssociations
                .filter { it.activityId == activity.id }
                .mapNotNull { seedMap[it.seedId] }
            val associatedPerennials = perennialAssociations
                .filter { it.activityId == activity.id }
                .mapNotNull { perennialMap[it.perennialId] }

            val totalPlants = associatedSeeds.size + associatedPerennials.size
            if (totalPlants == 0) return@forEach

            val quantityPerPlant = quantity / totalPlants

            associatedSeeds.forEach { seed ->
                val price = seed.pricePerKg ?: return@forEach
                if (price > 0f) {
                    val categoryKey = seed.categoryKey
                    categoryAccumulator[categoryKey] =
                        (categoryAccumulator[categoryKey] ?: 0f) + quantityPerPlant * price
                }
            }
            associatedPerennials.forEach { perennial ->
                val price = perennial.pricePerKg ?: return@forEach
                if (price > 0f) {
                    val categoryKey = perennial.typeKey
                    categoryAccumulator[categoryKey] =
                        (categoryAccumulator[categoryKey] ?: 0f) + quantityPerPlant * price
                }
            }
        }

        return categoryAccumulator
    }

    /**
     * Calcule le total des achats et la répartition par catégorie
     * Retourne Pair(totalCost, breakdown) où totalCost est null si aucun achat avec coût
     */
    private fun calculatePurchaseStats(purchaseActivities: List<GardenActivity>): Pair<Float?, Map<String, Float>> {
        val activitiesWithCost = purchaseActivities.filter { it.cost != null && it.cost > 0f }

        if (activitiesWithCost.isEmpty()) return Pair(null, emptyMap())

        val totalCost = activitiesWithCost.sumOf { it.cost!!.toDouble() }.toFloat()

        val breakdown = mutableMapOf<String, Float>()
        activitiesWithCost.forEach { activity ->
            val key = activity.purchaseCategoryKey ?: "OTHER"
            breakdown[key] = (breakdown[key] ?: 0f) + activity.cost!!
        }

        return Pair(totalCost, breakdown)
    }

    /**
     * Calcule la distribution des récoltes par catégorie en pourcentages
     */
    private fun calculateHarvestCategoryDistribution(harvestActivities: List<GardenActivity>): Map<String, Float> {
        // Grouper les récoltes par catégorie et sommer les quantités
        val categoryTotals = mutableMapOf<String, Float>()
        
        harvestActivities
            .filter { it.quantity != null && it.categoryKey != null }
            .forEach { activity ->
                val categoryKey = activity.categoryKey!!
                val quantity = activity.quantity ?: 0f
                categoryTotals[categoryKey] = (categoryTotals[categoryKey] ?: 0f) + quantity
            }
        
        // Calculer le total général
        val totalHarvest = categoryTotals.values.sum()
        
        // Convertir en pourcentages
        return if (totalHarvest > 0) {
            categoryTotals.mapValues { (_, quantity) -> (quantity / totalHarvest) * 100f }
        } else {
            emptyMap()
        }
    }
}

/**
 * Contexte de données filtrées pour les calculs de statistiques
 */
data class FilteredDataContext(
    val seeds: List<Seed>,
    val perennials: List<Perennial>,
    val activities: List<GardenActivity>,
    val plots: List<GardenPlot>,
    val placements: List<PlantPlacement>,
    val seedAssociations: List<ActivitySeedAssociation>,
    val perennialAssociations: List<ActivityPerennialAssociation>,
    val notes: List<Note>,
    val selectedYear: Int?,
    // Données non filtrées — nécessaires pour les comparaisons N vs N-1
    val allActivities: List<GardenActivity>,
    val allSeedAssociations: List<ActivitySeedAssociation>,
    val allPerennialAssociations: List<ActivityPerennialAssociation>,
    val allSeeds: List<Seed>,
    val allPerennials: List<Perennial>
)