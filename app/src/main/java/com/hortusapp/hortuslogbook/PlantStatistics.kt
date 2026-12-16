package com.hortusapp.hortuslogbook

import android.content.Context
import androidx.room.Ignore
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.PlantType
import com.hortusapp.hortuslogbook.constants.ProductCategory
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Classe qui contient les statistiques calculées pour une plante (annuelle ou vivace)
 */
data class PlantStatistics(
    // Suivi de la germination des semis, par année (la plus récente d'abord)
    val germinationByYear: List<Germination.YearSummary> = emptyList(),

    // Informations de base
    val plantId: Int,
    val plantName: String,
    val plantVariety: String? = null,

    // Compteurs d'activités
    val sowingCount: Int = 0,
    val plantingCount: Int = 0,
    val harvestCount: Int = 0,
    val floweringCount: Int = 0,
    val wateringCount: Int = 0,
    val repottingCount: Int = 0,

    // Total planté
    val totalPlantsPlanted: Int = 0,

    // Quantités récoltées
    val totalHarvestedQuantity: Float = 0f,
    val averageHarvestQuantity: Float = 0f,
    val maxHarvestQuantity: Float = 0f,
    // Rendement par pied
    val yieldPerPlant: Float = 0f,

    // Durées (en jours)
    val daysSowingToHarvest: Int? = null,
    val daysPlantingToHarvest: Int? = null,
    val daysFloweringToHarvest: Int? = null,
    val lastHarvestDate: Long? = null,

    // Dates importantes
    val firstSowingDate: Long? = null,
    val firstPlantingDate: Long? = null,
    val firstHarvestDate: Long? = null,
    val firstFloweringDate: Long? = null,

    // Statistiques de saisonnalité
    val monthlyHarvests: Map<Int, Float> = emptyMap(), // Mois -> Quantité récoltée
    val seasonalPeakMonth: Int? = null,

    // Comparaison annuelle
    val yearlyHarvests: Map<Int, Float> = emptyMap(), // Année -> Quantité récoltée
    val yearlyGrowthRate: Float? = null,

    // Statistiques de floraison
    val yearlyFirstFloweringDates: Map<Int, Long> = emptyMap(), // Année -> Date de première floraison
    val yearlyFloweringComparison: String? = null,             // Tendance de floraison (plus tôt/plus tard)
    val floweringDateDifference: Int? = null,                    // Différence en jours avec l'année précédente

    // Statistiques de prévision
    val estimatedNextSowingDate: Long? = null,
    val estimatedNextHarvestDate: Long? = null,
    val estimatedYield: Float? = null,

    // Niveau d'entretien
    val maintenanceLevel: MaintenanceLevel = MaintenanceLevel.UNKNOWN,
    val maintenanceScore: Int = 0, // Score numérique (0-100)
    val monthlyActivitiesCount: Map<Int, Int> = emptyMap(),

    // Fenêtre de récolte (durée entre première et dernière récolte de la saison)
    val harvestWindowDays: Int? = null,

    // Analyse comparative
    val averageYieldForSpecies: Float? = null,  // Rendement moyen pour cette espèce
    val yieldPercentile: Int? = null,           // Percentile par rapport aux autres plants (0-100)

    // Statistiques de proximité
    val proximityAnalysis: ProximityAnalysis? = null,
    
    // Analyse de densité personnalisée
    val densityAnalysis: DensityAnalysis? = null,

) {
    // Nom complet incluant la variété si disponible
    @get:Ignore
    val fullName: String
        get() = if (plantVariety != null) "$plantName ($plantVariety)" else plantName

    // Formater le nombre de jours en texte lisible
    fun formatDays(context: Context, days: Int?): String {
        if (days == null) return "-"
        return context.getString(R.string.days_format, days)
    }

    // Formater le niveau d'entretien en texte lisible
    fun formatMaintenanceLevel(context: Context): String {
        return context.getString(when (maintenanceLevel) {
            MaintenanceLevel.LOW -> R.string.maintenance_level_low
            MaintenanceLevel.MEDIUM -> R.string.maintenance_level_medium
            MaintenanceLevel.HIGH -> R.string.maintenance_level_high
            else -> R.string.maintenance_level_unknown
        })
    }
    // Formater le rendement par pied
    fun formatYieldPerPlant(context: Context): String {
        return if (yieldPerPlant > 0) {
            context.getString(R.string.yield_per_plant_format, yieldPerPlant)
        } else {
            context.getString(R.string.no_data_available)
        }
    }

    // Formater la fenêtre de récolte en texte lisible
    fun formatHarvestWindow(context: Context): String {
        return if (harvestWindowDays != null) {
            context.getString(R.string.harvest_window_format, harvestWindowDays)
        } else {
            context.getString(R.string.no_data_available)
        }
    }

    // Formater le percentile de rendement
    fun formatYieldPercentile(context: Context): String {
        return if (yieldPercentile != null) {
            context.getString(R.string.yield_percentile_format, yieldPercentile)
        } else {
            context.getString(R.string.no_data_available)
        }
    }

    // Formater l'analyse de proximité
    fun formatProximityAnalysis(context: Context): String {
        return proximityAnalysis?.let { analysis ->
            val favorableText = if (analysis.favorableNeighbors.isNotEmpty()) {
                context.getString(R.string.favorable_neighbors_format, 
                    analysis.favorableNeighbors.joinToString { "${it.neighborName} (+${it.yieldImpactPercent}%)" })
            } else null
            
            val unfavorableText = if (analysis.unfavorableNeighbors.isNotEmpty()) {
                context.getString(R.string.unfavorable_neighbors_format,
                    analysis.unfavorableNeighbors.joinToString { "${it.neighborName} (${it.yieldImpactPercent}%)" })
            } else null
            
            listOfNotNull(favorableText, unfavorableText).joinToString("\n")
        } ?: context.getString(R.string.no_proximity_data)
    }
    
    // Formater l'analyse de densité
    fun formatDensityAnalysis(context: Context): String {
        return densityAnalysis?.let { analysis ->
            val optimalText = context.getString(R.string.optimal_density_format, 
                analysis.optimalDensity, analysis.optimalYieldPerPlant)
            
            val currentText = if (analysis.currentDensity != null && analysis.currentYieldPerPlant != null) {
                context.getString(R.string.current_density_format,
                    analysis.currentDensity, analysis.currentYieldPerPlant)
            } else null
            
            listOfNotNull(optimalText, currentText).joinToString("\n")
        } ?: context.getString(R.string.no_density_data)
    }
}

/**
 * Analyse de proximité - impact des voisins sur les performances
 */
data class ProximityAnalysis(
    val favorableNeighbors: List<NeighborImpact>,
    val unfavorableNeighbors: List<NeighborImpact>,
    val optimalSpacing: Float? = null, // Distance optimale en cm
    val averageYieldWithGoodNeighbors: Float? = null,
    val averageYieldWithBadNeighbors: Float? = null
) {
    data class NeighborImpact(
        val neighborName: String,
        val yieldImpactPercent: Int, // Positif = bénéfique, négatif = défavorable
        val sampleSize: Int, // Nombre d'observations
        val averageDistance: Float? = null // Distance moyenne en cm
    )
}

/**
 * Analyse de densité personnalisée
 */
data class DensityAnalysis(
    val optimalDensity: Float, // Plants par m²
    val optimalYieldPerPlant: Float, // Rendement à densité optimale
    val currentDensity: Float? = null, // Densité actuelle
    val currentYieldPerPlant: Float? = null, // Rendement actuel
    val densityTrials: List<DensityTrial>, // Historique des essais
    val recommendedSpacing: Float? = null // Espacement recommandé en cm
) {
    data class DensityTrial(
        val density: Float, // Plants par m²
        val yieldPerPlant: Float,
        val plotId: Int,
        val year: Int,
        val sampleSize: Int // Nombre de plants observés
    )
}

/**
 * Énumération pour les niveaux d'entretien
 */
enum class MaintenanceLevel {
    UNKNOWN,
    LOW,
    MEDIUM,
    HIGH
}

/**
 * Classe utilitaire pour calculer les statistiques
 */
object PlantStatisticsCalculator {
    suspend fun calculateStatistics(
        context: Context,
        plantId: Int,
        plantName: String,
        plantVariety: String?,
        isPerennial: Boolean,
        plantType: PlantType? = null,
        productCategory: ProductCategory? = null,
        activities: List<GardenActivity>,
        averageYields: Map<String, Float> = emptyMap(),
        database: GardenDatabase? = null
    ): PlantStatistics {
        if (activities.isEmpty()) {
            return PlantStatistics(
                plantId = plantId,
                plantName = plantName,
                plantVariety = plantVariety
            )
        }

        // Comptage des activités par type
        val sowingActivities = activities.filter { it.typeKey == ActivityType.SOWING.storageKey }
        val plantingActivities =
            activities.filter { it.typeKey == ActivityType.PLANTING.storageKey }
        val harvestActivities = activities.filter { it.typeKey == ActivityType.HARVEST.storageKey }
        val floweringActivities =
            activities.filter { it.typeKey == ActivityType.FLOWERING.storageKey }
        val wateringActivities =
            activities.filter { it.typeKey == ActivityType.WATERING.storageKey }
        val repottingActivities =
            activities.filter { it.typeKey == ActivityType.REPOTTING.storageKey }

        // Dates importantes (premières occurrences)
        val firstSowingDate = sowingActivities.minByOrNull { it.date }?.date
        val firstPlantingDate = plantingActivities.minByOrNull { it.date }?.date
        val firstHarvestDate = harvestActivities.minByOrNull { it.date }?.date
        val firstFloweringDate = floweringActivities.minByOrNull { it.date }?.date

        // Utiliser la nouvelle méthode de calcul des temps de croissance
        val (daysSowingToHarvest, daysPlantingToHarvest, daysFloweringToHarvest) =
            calculateImprovedGrowthTimes(
                isPerennial,
                plantType,
                productCategory,
                sowingActivities,
                plantingActivities,
                harvestActivities,
                floweringActivities
            )

        // Total des plantes plantées
        val totalPlantsPlanted = plantingActivities.sumOf { it.plantsCount ?: 0 }

        // Statistiques de récolte
        val totalHarvestedQuantity =
            harvestActivities.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat()
        val averageHarvestQuantity = if (harvestActivities.isNotEmpty()) {
            harvestActivities.mapNotNull { it.quantity }.average().toFloat()
        } else 0f
        val maxHarvestQuantity = harvestActivities.mapNotNull { it.quantity }.maxOrNull() ?: 0f

        // 1. Rendement par pied
        val yieldPerPlant = if (totalPlantsPlanted > 0) {
            totalHarvestedQuantity / totalPlantsPlanted
        } else 0f

        // 2. Saisonnalité (récoltes mensuelles)
        val monthlyHarvests = calculateMonthlyHarvests(harvestActivities)
        val seasonalPeakMonth = monthlyHarvests.entries
            .maxByOrNull { it.value }?.key

        // 3. Comparaison annuelle
        val yearlyHarvests = calculateYearlyHarvests(harvestActivities)
        val yearlyGrowthRate = calculateYearlyGrowthRate(yearlyHarvests)

        // Calcul des dates de floraison par année
        val yearlyFirstFloweringDates = calculateYearlyFirstFloweringDates(floweringActivities)

        // Comparaison de la floraison entre années
        val (floweringComparison, dateDifference) = compareYearlyFlowering(context,yearlyFirstFloweringDates)

        // 5. Prévisions
        val estimatedNextSowingDate = estimateNextSowingDate(sowingActivities)
        val estimatedNextHarvestDate =
            estimateNextHarvestDate(harvestActivities, daysSowingToHarvest)
        val estimatedYield = estimateYield(harvestActivities, totalPlantsPlanted)

        // 4. Niveau d'entretien
        val (maintenanceLevel, maintenanceScore) = calculateMaintenanceLevel(activities)
        val monthlyActivitiesCount = calculateMonthlyActivities(activities)

        // Fenêtre de récolte
        val harvestWindowDays = calculateHarvestWindow(harvestActivities)

        // Analyse comparative
        val averageYieldForSpecies = averageYields[plantName]
        val yieldPercentile = calculateYieldPercentile(yieldPerPlant, plantName, averageYields)

        // Nouvelles analyses spatiales (uniquement si la base de données est disponible)
        val proximityAnalysis = database?.let {
            calculateProximityAnalysis(context, plantId, plantName, isPerennial, activities, it)
        }
        
        val densityAnalysis = database?.let {
            calculateDensityAnalysis(context, plantId, plantName, isPerennial, activities, it)
        }

        return PlantStatistics(
            plantId = plantId,
            plantName = plantName,
            plantVariety = plantVariety,
            sowingCount = sowingActivities.size,
            plantingCount = plantingActivities.size,
            harvestCount = harvestActivities.size,
            floweringCount = floweringActivities.size,
            wateringCount = wateringActivities.size,
            repottingCount = repottingActivities.size,
            totalPlantsPlanted = totalPlantsPlanted,
            totalHarvestedQuantity = totalHarvestedQuantity,
            averageHarvestQuantity = averageHarvestQuantity,
            maxHarvestQuantity = maxHarvestQuantity,
            daysSowingToHarvest = daysSowingToHarvest,
            daysPlantingToHarvest = daysPlantingToHarvest,
            daysFloweringToHarvest = daysFloweringToHarvest,
            lastHarvestDate = harvestActivities.maxByOrNull { it.date }?.date,
            firstSowingDate = firstSowingDate,
            firstPlantingDate = firstPlantingDate,
            firstHarvestDate = firstHarvestDate,
            firstFloweringDate = firstFloweringDate,
            yieldPerPlant = yieldPerPlant,
            monthlyHarvests = monthlyHarvests,
            seasonalPeakMonth = seasonalPeakMonth,
            yearlyHarvests = yearlyHarvests,
            yearlyGrowthRate = yearlyGrowthRate,
            maintenanceLevel = maintenanceLevel,
            maintenanceScore = maintenanceScore,
            monthlyActivitiesCount = monthlyActivitiesCount,
            estimatedNextSowingDate = estimatedNextSowingDate,
            estimatedNextHarvestDate = estimatedNextHarvestDate,
            estimatedYield = estimatedYield,
            harvestWindowDays = harvestWindowDays,
            averageYieldForSpecies = averageYieldForSpecies,
            yieldPercentile = yieldPercentile,
            yearlyFirstFloweringDates = yearlyFirstFloweringDates,
            yearlyFloweringComparison = floweringComparison,
            floweringDateDifference = dateDifference,
            proximityAnalysis = proximityAnalysis,
            densityAnalysis = densityAnalysis
        )
    }

    /**
     * Vérifie si une plante doit être exclue du calcul des temps de croissance standard
     * en fonction de son type (perennial/seed) et de sa catégorie
     */
    private fun shouldExcludeFromGrowthTimeCalculation(
        isPerennial: Boolean,
        plantType: PlantType? = null,
    ): Boolean {
        // Pour les plantes annuelles (Seed), on les inclut toujours dans le calcul standard
        if (!isPerennial) return false

        // Pour les plantes vivaces (Perennial), on vérifie leur type
        return when (plantType) {
            PlantType.TREE,
            PlantType.SHRUB,
            PlantType.BUSH,
            PlantType.CLIMBING -> true

            else -> false
        }
    }

    /**
     * Calcule les temps de croissance en regroupant par saison et en privilégiant les données récentes
     */
    private fun calculateImprovedGrowthTimes(
        isPerennial: Boolean,
        plantType: PlantType? = null,
        productCategory: ProductCategory? = null,
        sowingActivities: List<GardenActivity>,
        plantingActivities: List<GardenActivity>,
        harvestActivities: List<GardenActivity>,
        floweringActivities: List<GardenActivity>
    ): Triple<Int?, Int?, Int?> {
        // Vérifier si on doit exclure cette plante du calcul standard
        if (shouldExcludeFromGrowthTimeCalculation(isPerennial, plantType)) {
            // Pour les arbres et arbustes, on retourne null
            return Triple(null, null, null)
        }

        // Si pas assez de données, retourner nulls
        if (sowingActivities.isEmpty() || harvestActivities.isEmpty()) {
            return Triple(null, null, null)
        }

        // Récupérer l'année actuelle
        val calendar = Calendar.getInstance()
        val currentYear = calendar.get(Calendar.YEAR)
        // Essayer d'abord avec les données de l'année en cours
        val currentYearStats = calculateGrowthTimesByYear(
            isPerennial,
            plantType,
            productCategory,
            currentYear,
            sowingActivities,
            plantingActivities,
            harvestActivities,
            floweringActivities
        )

        // Si nous avons des données valides pour cette année, les utiliser
        if (currentYearStats.first != null) {
            return currentYearStats
        }

        // Sinon, essayer avec l'année précédente
        val lastYearStats = calculateGrowthTimesByYear(
            isPerennial,
            plantType,
            productCategory,
            currentYear - 1,
            sowingActivities,
            plantingActivities,
            harvestActivities,
            floweringActivities
        )

        if (lastYearStats.first != null) {
            return lastYearStats
        }

        // Si toujours pas de données, essayer avec toutes les saisons passées
        return calculateGrowthTimesBySeasons(
            isPerennial,
            plantType,
            productCategory,
            sowingActivities,
            plantingActivities,
            harvestActivities,
            floweringActivities
        )
    }

    /**
     * Calcule les temps de croissance pour une année spécifique
     */
    private fun calculateGrowthTimesByYear(
        isPerennial: Boolean,
        plantType: PlantType? = null,
        productCategory: ProductCategory? = null,
        year: Int,
        sowingActivities: List<GardenActivity>,
        plantingActivities: List<GardenActivity>,
        harvestActivities: List<GardenActivity>,
        floweringActivities: List<GardenActivity>
    ): Triple<Int?, Int?, Int?> {
        // Filtrer les activités pour l'année spécifiée
        val yearSowings = sowingActivities.filter {
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.get(Calendar.YEAR) == year
        }

        val yearPlantings = plantingActivities.filter {
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.get(Calendar.YEAR) == year
        }

        val yearHarvests = harvestActivities.filter {
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.get(Calendar.YEAR) == year
        }

        val yearFlowerings = floweringActivities.filter {
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.get(Calendar.YEAR) == year
        }

        // Regrouper les activités par saison
        val groupedActivities = groupActivitiesBySeasons(
            year,
            yearSowings,
            yearPlantings,
            yearHarvests,
            yearFlowerings
        )

        return calculateAverageGrowthTimes(
            isPerennial,
            plantType,
            productCategory,
            groupedActivities
        )
    }

    /**
     * Regroupe les activités par saisons pour une année donnée
     */
    private fun groupActivitiesBySeasons(
        year: Int,
        sowingActivities: List<GardenActivity>,
        plantingActivities: List<GardenActivity>,
        harvestActivities: List<GardenActivity>,
        floweringActivities: List<GardenActivity>
    ): Map<String, SeasonData> {
        val result = mutableMapOf<String, SeasonData>()

        // Fonction d'aide pour déterminer la saison à partir d'un mois
        fun determineSeason(month: Int): String = when (month) {
            in 3..5 -> "SPRING"
            in 6..8 -> "SUMMER"
            in 9..11 -> "FALL"
            else -> "WINTER"
        }

        // Traiter les semis
        for (sowing in sowingActivities) {
            val calendar = Calendar.getInstance().apply { timeInMillis = sowing.date }
            val month = calendar.get(Calendar.MONTH) + 1
            val season = determineSeason(month)
            val key = "$year-$season"

            val seasonData = result.getOrPut(key) {
                SeasonData(mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf())
            }
            seasonData.sowings.add(sowing)
        }

        // Traiter les plantations
        for (planting in plantingActivities) {
            val calendar = Calendar.getInstance().apply { timeInMillis = planting.date }
            val month = calendar.get(Calendar.MONTH) + 1
            val season = determineSeason(month)
            val key = "$year-$season"

            val seasonData = result.getOrPut(key) {
                SeasonData(mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf())
            }
            seasonData.plantings.add(planting)
        }

        // Traiter les récoltes
        for (harvest in harvestActivities) {
            val calendar = Calendar.getInstance().apply { timeInMillis = harvest.date }
            val month = calendar.get(Calendar.MONTH) + 1
            val season = determineSeason(month)
            val key = "$year-$season"

            val seasonData = result.getOrPut(key) {
                SeasonData(mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf())
            }
            seasonData.harvests.add(harvest)
        }

        // Traiter les floraisons
        for (flowering in floweringActivities) {
            val calendar = Calendar.getInstance().apply { timeInMillis = flowering.date }
            val month = calendar.get(Calendar.MONTH) + 1
            val season = determineSeason(month)
            val key = "$year-$season"

            val seasonData = result.getOrPut(key) {
                SeasonData(mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf())
            }
            seasonData.flowerings.add(flowering)
        }

        return result
    }

    /**
     * Classe de données pour stocker les activités par saison
     */
    private data class SeasonData(
        val sowings: MutableList<GardenActivity>,
        val plantings: MutableList<GardenActivity>,
        val harvests: MutableList<GardenActivity>,
        val flowerings: MutableList<GardenActivity>
    )

    /**
     * Calcule les temps de croissance moyens à partir des données par saison
     */
    private fun calculateAverageGrowthTimes(
        isPerennial: Boolean,
        plantType: PlantType? = null,
        productCategory: ProductCategory? = null,
        groupedActivities: Map<String, SeasonData>
    ): Triple<Int?, Int?, Int?> {
        var validSowingToHarvestPeriods = 0
        var totalDaysSowingToHarvest = 0

        var validPlantingToHarvestPeriods = 0
        var totalDaysPlantingToHarvest = 0

        var validFloweringToHarvestPeriods = 0
        var totalDaysFloweringToHarvest = 0

        // Définir des limites raisonnables pour chaque type de plante
        val maxGrowthDays = getMaxGrowthDays(isPerennial, plantType, productCategory)

        for ((_, seasonData) in groupedActivities) {
            // Calcul pour semis -> récolte
            if (seasonData.sowings.isNotEmpty() && seasonData.harvests.isNotEmpty()) {
                val firstSowing = seasonData.sowings.minByOrNull { it.date }
                val firstHarvest = seasonData.harvests.minByOrNull { it.date }

                if (firstSowing != null && firstHarvest != null && firstSowing.date < firstHarvest.date) {
                    val days =
                        TimeUnit.MILLISECONDS.toDays(firstHarvest.date - firstSowing.date).toInt()

                    // Vérifier que le délai est raisonnable
                    if (days in 1..maxGrowthDays) {
                        totalDaysSowingToHarvest += days
                        validSowingToHarvestPeriods++
                    }
                }
            }

            // Calcul pour plantation -> récolte
            if (seasonData.plantings.isNotEmpty() && seasonData.harvests.isNotEmpty()) {
                val firstPlanting = seasonData.plantings.minByOrNull { it.date }
                val firstHarvest = seasonData.harvests.minByOrNull { it.date }

                if (firstPlanting != null && firstHarvest != null && firstPlanting.date < firstHarvest.date) {
                    val days =
                        TimeUnit.MILLISECONDS.toDays(firstHarvest.date - firstPlanting.date).toInt()

                    if (days in 1..maxGrowthDays) {
                        totalDaysPlantingToHarvest += days
                        validPlantingToHarvestPeriods++
                    }
                }
            }

            // Calcul pour floraison -> récolte
            if (seasonData.flowerings.isNotEmpty() && seasonData.harvests.isNotEmpty()) {
                val firstFlowering = seasonData.flowerings.minByOrNull { it.date }
                val firstHarvest = seasonData.harvests.minByOrNull { it.date }

                if (firstFlowering != null && firstHarvest != null && firstFlowering.date < firstHarvest.date) {
                    val days = TimeUnit.MILLISECONDS.toDays(firstHarvest.date - firstFlowering.date)
                        .toInt()

                    if (days in 1..maxGrowthDays) {
                        totalDaysFloweringToHarvest += days
                        validFloweringToHarvestPeriods++
                    }
                }
            }
        }

        return Triple(
            if (validSowingToHarvestPeriods > 0) totalDaysSowingToHarvest / validSowingToHarvestPeriods else null,
            if (validPlantingToHarvestPeriods > 0) totalDaysPlantingToHarvest / validPlantingToHarvestPeriods else null,
            if (validFloweringToHarvestPeriods > 0) totalDaysFloweringToHarvest / validFloweringToHarvestPeriods else null
        )
    }

    /**
     * Calcule les temps de croissance en regroupant toutes les saisons
     * Méthode de secours si les approches par année ne donnent pas de résultat
     */
    private fun calculateGrowthTimesBySeasons(
        isPerennial: Boolean,
        plantType: PlantType? = null,
        productCategory: ProductCategory? = null,
        sowingActivities: List<GardenActivity>,
        plantingActivities: List<GardenActivity>,
        harvestActivities: List<GardenActivity>,
        floweringActivities: List<GardenActivity>
    ): Triple<Int?, Int?, Int?> {
        // Regrouper les activités par saison, quelle que soit l'année
        val groupedActivities = mutableMapOf<String, SeasonData>()

        // Fonction d'aide pour déterminer la saison à partir d'un mois
        fun determineSeason(month: Int): String = when (month) {
            in 3..5 -> "SPRING"
            in 6..8 -> "SUMMER"
            in 9..11 -> "FALL"
            else -> "WINTER"
        }

        // Traitement des semis
        for (sowing in sowingActivities) {
            val calendar = Calendar.getInstance().apply { timeInMillis = sowing.date }
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH) + 1
            val season = determineSeason(month)
            val key = "$year-$season"

            val seasonData = groupedActivities.getOrPut(key) {
                SeasonData(mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf())
            }
            seasonData.sowings.add(sowing)
        }

        // Traitement similaire pour les autres types d'activités
        for (planting in plantingActivities) {
            val calendar = Calendar.getInstance().apply { timeInMillis = planting.date }
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH) + 1
            val season = determineSeason(month)
            val key = "$year-$season"

            val seasonData = groupedActivities.getOrPut(key) {
                SeasonData(mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf())
            }
            seasonData.plantings.add(planting)
        }

        for (harvest in harvestActivities) {
            val calendar = Calendar.getInstance().apply { timeInMillis = harvest.date }
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH) + 1
            val season = determineSeason(month)
            val key = "$year-$season"

            val seasonData = groupedActivities.getOrPut(key) {
                SeasonData(mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf())
            }
            seasonData.harvests.add(harvest)
        }

        for (flowering in floweringActivities) {
            val calendar = Calendar.getInstance().apply { timeInMillis = flowering.date }
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH) + 1
            val season = determineSeason(month)
            val key = "$year-$season"

            val seasonData = groupedActivities.getOrPut(key) {
                SeasonData(mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf())
            }
            seasonData.flowerings.add(flowering)
        }

        return calculateAverageGrowthTimes(
            isPerennial,
            plantType,
            productCategory,
            groupedActivities
        )
    }

    /**
     * Retourne la durée maximale raisonnable de croissance en fonction du type de plante
     */
    private fun getMaxGrowthDays(
        isPerennial: Boolean,
        plantType: PlantType? = null,
        productCategory: ProductCategory? = null
    ): Int {
        // Pour les plantes annuelles (Seed)
        if (!isPerennial) {
            return when (productCategory) {
                ProductCategory.VEGETABLE -> 120
                ProductCategory.FLOWER -> 150
                ProductCategory.HERB -> 90
                ProductCategory.GREEN_MANURE -> 60
                else -> 180
            }
        }

        // Pour les plantes vivaces (Perennial)
        return when (plantType) {
            PlantType.GROUND_COVER -> 180
            PlantType.MUSHROOM -> 60
            PlantType.TREE,
            PlantType.SHRUB,
            PlantType.BUSH,
            PlantType.CLIMBING -> 730  // ~2 ans
            else -> 240
        }
    }

    /**
     * Calcule les récoltes mensuelles
     */
    private fun calculateMonthlyHarvests(harvestActivities: List<GardenActivity>): Map<Int, Float> {
        if (harvestActivities.isEmpty()) return emptyMap()

        return harvestActivities
            .filter { it.quantity != null }
            .groupBy { activity ->
                val calendar = Calendar.getInstance().apply { timeInMillis = activity.date }
                calendar.get(Calendar.MONTH) + 1 // +1 pour que janvier soit 1 au lieu de 0
            }
            .mapValues { (_, activities) ->
                activities.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat()
            }
    }

    /**
     * Calcule les récoltes annuelles
     */
    private fun calculateYearlyHarvests(harvestActivities: List<GardenActivity>): Map<Int, Float> {
        if (harvestActivities.isEmpty()) return emptyMap()

        return harvestActivities
            .filter { it.quantity != null }
            .groupBy { activity ->
                val calendar = Calendar.getInstance().apply { timeInMillis = activity.date }
                calendar.get(Calendar.YEAR)
            }
            .mapValues { (_, activities) ->
                activities.sumOf { it.quantity?.toDouble() ?: 0.0 }.toFloat()
            }
    }

    /**
     * Calcule les dates de première floraison par année
     */
    private fun calculateYearlyFirstFloweringDates(floweringActivities: List<GardenActivity>): Map<Int, Long> {
        if (floweringActivities.isEmpty()) return emptyMap()

        return floweringActivities.groupBy { activity ->
            val calendar = Calendar.getInstance().apply { timeInMillis = activity.date }
            calendar.get(Calendar.YEAR)
        }.mapValues { (_, activities) ->
            activities.minByOrNull { it.date }?.date ?: 0L
        }
    }

    /**
     * Compare les dates de floraison entre l'année courante et l'année précédente
     * Retourne une paire contenant une description textuelle et la différence en jours
     */
    private fun compareYearlyFlowering(
        context: Context,
        yearlyFirstFloweringDates: Map<Int, Long>
    ): Pair<String?, Int?> {
        if (yearlyFirstFloweringDates.size < 2) return Pair(null, null)

        val sortedYears = yearlyFirstFloweringDates.keys.sorted()
        val currentYear = sortedYears.last()
        val previousYear = sortedYears[sortedYears.size - 2]

        val currentYearDate = yearlyFirstFloweringDates[currentYear] ?: return Pair(null, null)
        val previousYearDate = yearlyFirstFloweringDates[previousYear] ?: return Pair(null, null)

        // Convertir les dates en jours de l'année pour une comparaison pertinente
        val currentCal = Calendar.getInstance().apply { timeInMillis = currentYearDate }
        val previousCal = Calendar.getInstance().apply { timeInMillis = previousYearDate }

        val currentDayOfYear = currentCal.get(Calendar.DAY_OF_YEAR)
        val previousDayOfYear = previousCal.get(Calendar.DAY_OF_YEAR)

        val daysDifference = currentDayOfYear - previousDayOfYear

        val comparisonText = context.getString(
            when {
                daysDifference < -7 -> R.string.flowering_earlier
                daysDifference > 7 -> R.string.flowering_later
                else -> R.string.flowering_similar
            }
        )

        return Pair(comparisonText, daysDifference)
    }

    /**
     * Calcule le taux de croissance des récoltes d'année en année
     */
    private fun calculateYearlyGrowthRate(yearlyHarvests: Map<Int, Float>): Float? {
        if (yearlyHarvests.size < 2) return null

        val sortedYears = yearlyHarvests.keys.sorted()
        val lastYear = sortedYears.last()
        val previousYear = sortedYears[sortedYears.size - 2]

        val lastYearHarvest = yearlyHarvests[lastYear] ?: return null
        val previousYearHarvest = yearlyHarvests[previousYear] ?: return null

        if (previousYearHarvest == 0f) return null

        return ((lastYearHarvest - previousYearHarvest) / previousYearHarvest) * 100f
    }

    /**
     * Calcule le niveau d'entretien basé sur la fréquence des activités
     */
    private fun calculateMaintenanceLevel(activities: List<GardenActivity>): Pair<MaintenanceLevel, Int> {
        if (activities.isEmpty()) return Pair(MaintenanceLevel.UNKNOWN, 0)

        // Pondération de chaque type d'activité
        val typeWeights = mapOf(
            ActivityType.WATERING.storageKey to 1,
            ActivityType.PRUNING.storageKey to 2,
            ActivityType.TREATMENT.storageKey to 3,
            ActivityType.AMENDMENT.storageKey to 2,
            ActivityType.REPOTTING.storageKey to 3
        )

        // Calcul du score total pondéré
        var totalScore = 0
        activities.forEach { activity ->
            totalScore += typeWeights[activity.typeKey] ?: 0
        }

        // Normalisation du score (0-100)
        val normalizedScore =
            (totalScore * 100.0 / activities.size / 3.0).coerceIn(0.0, 100.0).toInt()

        // Détermination du niveau
        val level = when {
            normalizedScore < 30 -> MaintenanceLevel.LOW
            normalizedScore < 70 -> MaintenanceLevel.MEDIUM
            else -> MaintenanceLevel.HIGH
        }

        return Pair(level, normalizedScore)
    }

    /**
     * Calcule le nombre d'activités par mois
     */
    private fun calculateMonthlyActivities(activities: List<GardenActivity>): Map<Int, Int> {
        if (activities.isEmpty()) return emptyMap()

        return activities
            .groupBy { activity ->
                val calendar = Calendar.getInstance().apply { timeInMillis = activity.date }
                calendar.get(Calendar.MONTH) + 1 // +1 pour que janvier soit 1 au lieu de 0
            }
            .mapValues { (_, monthActivities) -> monthActivities.size }
    }

    /**
     * Estime la prochaine date de semis basée sur les semis passés
     */
    private fun estimateNextSowingDate(sowingActivities: List<GardenActivity>): Long? {
        if (sowingActivities.size < 2) return null

        val now = System.currentTimeMillis()
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val currentYear = calendar.get(Calendar.YEAR)
        val currentMonth = calendar.get(Calendar.MONTH)

        // Rechercher les semis de l'année précédente, organisés par mois
        val lastYearSowingsByMonth = sowingActivities
            .filter {
                val sowingCalendar = Calendar.getInstance().apply { timeInMillis = it.date }
                sowingCalendar.get(Calendar.YEAR) == currentYear - 1
            }
            .groupBy {
                val sowingCalendar = Calendar.getInstance().apply { timeInMillis = it.date }
                sowingCalendar.get(Calendar.MONTH)
            }
            .toSortedMap()

        // Si aucun semis l'année dernière, on ne peut pas faire de prédiction
        if (lastYearSowingsByMonth.isEmpty()) return null

        // Trouver le prochain mois de semis basé sur l'année précédente
        for (monthEntry in lastYearSowingsByMonth) {
            val month = monthEntry.key

            // Si ce mois est après le mois actuel, c'est notre prochain mois de semis
            if (month > currentMonth) {
                val sowingsInMonth = monthEntry.value.sortedBy { it.date }
                val firstSowingInMonth = sowingsInMonth.first()

                val nextSowingCalendar = Calendar.getInstance()
                nextSowingCalendar.set(Calendar.YEAR, currentYear)
                nextSowingCalendar.set(Calendar.MONTH, month)

                // Prendre le jour du semis de l'année précédente
                val sowingCalendar = Calendar.getInstance().apply { timeInMillis = firstSowingInMonth.date }
                nextSowingCalendar.set(Calendar.DAY_OF_MONTH, sowingCalendar.get(Calendar.DAY_OF_MONTH))

                return nextSowingCalendar.timeInMillis
            }
        }

        // Si nous n'avons pas trouvé de mois de semis futur cette année,
        // nous recherchons le premier mois de semis de l'année précédente pour l'année suivante
        val firstMonthSowing = lastYearSowingsByMonth.entries.first().value.minByOrNull { it.date }
        if (firstMonthSowing != null) {
            val sowingCalendar = Calendar.getInstance().apply { timeInMillis = firstMonthSowing.date }

            val nextSowingCalendar = Calendar.getInstance()
            nextSowingCalendar.set(Calendar.YEAR, currentYear + 1)
            nextSowingCalendar.set(Calendar.MONTH, sowingCalendar.get(Calendar.MONTH))
            nextSowingCalendar.set(Calendar.DAY_OF_MONTH, sowingCalendar.get(Calendar.DAY_OF_MONTH))

            return nextSowingCalendar.timeInMillis
        }

        return null
    }

    /**
     * Estime la prochaine date de récolte en tenant compte du type de culture
     * (récolte unique ou récoltes multiples/continues)
     */
    private fun estimateNextHarvestDate(
        harvestActivities: List<GardenActivity>,
        daysSowingToHarvest: Int?
    ): Long? {
        if (harvestActivities.isEmpty()) return null

        val sortedHarvestActivities = harvestActivities.sortedBy { it.date }
        val lastHarvestDate = sortedHarvestActivities.lastOrNull()?.date ?: return null

        // 1. Détection du type de culture (récolte unique ou récoltes continues)
        val isContinuousHarvestCrop = isContinuousHarvestCrop(sortedHarvestActivities)

        // 2. Approche pour les cultures à récoltes continues
        if (isContinuousHarvestCrop) {
            val now = System.currentTimeMillis()

            // S'il y a eu une récolte récente (dans les 30 derniers jours),
            // on calcule l'intervalle moyen entre récoltes
            if (now - lastHarvestDate < TimeUnit.DAYS.toMillis(30)) {
                val harvestIntervals = calculateHarvestIntervals(sortedHarvestActivities)
                if (harvestIntervals.isNotEmpty()) {
                    val averageInterval = harvestIntervals.average().toLong()

                    // Si l'intervalle moyen est trop court (moins de 3 jours),
                    // on utilise une valeur minimum
                    val intervalToUse = maxOf(averageInterval, TimeUnit.DAYS.toMillis(3))

                    return lastHarvestDate + intervalToUse
                }
            }

            // Pour les récoltes saisonnières, on tient compte de la même période l'année dernière
            return estimateNextHarvestBySeasonality(sortedHarvestActivities)
        }

        // 3. Approche pour les cultures à récolte unique (approche originale)
        val estimatedSowingDate = estimateNextSowingDate(sortedHarvestActivities) ?: return null

        if (daysSowingToHarvest == null) {
            // Fallback si le cycle n'est pas connu: on calcule le délai moyen
            // entre le premier semis et la première récolte dans les données existantes
            val firstSowingLastYear =
                estimateLastYearFirstSowing(sortedHarvestActivities) ?: return null
            val firstHarvestLastYear =
                findFirstHarvestAfterDate(sortedHarvestActivities, firstSowingLastYear)

            if (firstHarvestLastYear != null) {
                val daysToHarvest =
                    TimeUnit.MILLISECONDS.toDays(firstHarvestLastYear - firstSowingLastYear).toInt()
                val calendar = Calendar.getInstance().apply { timeInMillis = estimatedSowingDate }
                calendar.add(Calendar.DAY_OF_YEAR, daysToHarvest)
                return calendar.timeInMillis
            }
        } else {
            val calendar = Calendar.getInstance().apply { timeInMillis = estimatedSowingDate }
            calendar.add(Calendar.DAY_OF_YEAR, daysSowingToHarvest)
            return calendar.timeInMillis
        }

        return null
    }

    /**
     * Détermine si une plante est à récoltes continues/multiples
     * en analysant le pattern de ses récoltes passées
     */
    private fun isContinuousHarvestCrop(harvestActivities: List<GardenActivity>): Boolean {
        if (harvestActivities.size < 3) return false

        // Trier les récoltes par date
        val sortedHarvests = harvestActivities.sortedBy { it.date }

        // 1. Analyser la fréquence des récoltes (si plusieurs récoltes rapprochées)
        val intervals = calculateHarvestIntervals(sortedHarvests)
        if (intervals.isEmpty()) return false

        // Si interval médian est inférieur à 30 jours, c'est probablement une culture continue
        val medianInterval = intervals.sorted()[intervals.size / 2]
        if (medianInterval < TimeUnit.DAYS.toMillis(30)) return true

        // 2. Examiner la durée des périodes de récolte actives
        val harvestPeriods = findHarvestPeriods(sortedHarvests)

        // Si une période de récolte dure plus de 45 jours, c'est probablement une culture continue
        for (period in harvestPeriods) {
            val periodDuration = period.second - period.first
            if (periodDuration > TimeUnit.DAYS.toMillis(45)) return true
        }

        return false
    }

    /**
     * Calcule les intervalles entre récoltes successives
     */
    private fun calculateHarvestIntervals(sortedHarvests: List<GardenActivity>): List<Long> {
        val intervals = mutableListOf<Long>()

        for (i in 1 until sortedHarvests.size) {
            val interval = sortedHarvests[i].date - sortedHarvests[i - 1].date

            // On ne prend en compte que les intervalles raisonnables (moins de 120 jours)
            // pour éviter d'inclure des saisons différentes
            if (interval < TimeUnit.DAYS.toMillis(120)) {
                intervals.add(interval)
            }
        }

        return intervals
    }

    /**
     * Identifie les périodes de récolte active
     * Retourne une liste de paires (début de période, fin de période)
     */
    private fun findHarvestPeriods(sortedHarvests: List<GardenActivity>): List<Pair<Long, Long>> {
        if (sortedHarvests.isEmpty()) return emptyList()

        val periods = mutableListOf<Pair<Long, Long>>()
        var periodStart = sortedHarvests.first().date
        var previousDate = periodStart

        for (i in 1 until sortedHarvests.size) {
            val currentDate = sortedHarvests[i].date
            val gap = currentDate - previousDate

            // Si plus de 45 jours entre deux récoltes, considérer comme nouvelle période
            if (gap > TimeUnit.DAYS.toMillis(45)) {
                periods.add(Pair(periodStart, previousDate))
                periodStart = currentDate
            }

            previousDate = currentDate
        }

        // Ajouter la dernière période
        periods.add(Pair(periodStart, previousDate))

        return periods
    }

    /**
     * Estime la prochaine date de récolte en se basant sur la saisonnalité
     * (en examinant les récoltes de l'année précédente à la même période)
     */
    private fun estimateNextHarvestBySeasonality(harvestActivities: List<GardenActivity>): Long? {
        val now = System.currentTimeMillis()
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val currentYear = calendar.get(Calendar.YEAR)
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentDay = calendar.get(Calendar.DAY_OF_MONTH)

        // Chercher les récoltes de l'année précédente, même mois ou mois suivant
        val lastYearHarvests = harvestActivities.filter {
            val harvestCal = Calendar.getInstance().apply { timeInMillis = it.date }
            val harvestYear = harvestCal.get(Calendar.YEAR)
            val harvestMonth = harvestCal.get(Calendar.MONTH)

            (harvestYear == currentYear - 1) &&
                    (harvestMonth == currentMonth || harvestMonth == (currentMonth + 1) % 12)
        }.sortedBy { it.date }

        if (lastYearHarvests.isEmpty()) return null

        // Trouver la première récolte après la date correspondante de l'année dernière
        for (harvest in lastYearHarvests) {
            val harvestCal = Calendar.getInstance().apply { timeInMillis = harvest.date }
            val harvestMonth = harvestCal.get(Calendar.MONTH)
            val harvestDay = harvestCal.get(Calendar.DAY_OF_MONTH)

            if ((harvestMonth > currentMonth) ||
                (harvestMonth == currentMonth && harvestDay >= currentDay)
            ) {
                // Transposer cette date à l'année courante
                val nextHarvestCal = Calendar.getInstance()
                nextHarvestCal.set(Calendar.YEAR, currentYear)
                nextHarvestCal.set(Calendar.MONTH, harvestCal.get(Calendar.MONTH))
                nextHarvestCal.set(Calendar.DAY_OF_MONTH, harvestCal.get(Calendar.DAY_OF_MONTH))

                return nextHarvestCal.timeInMillis
            }
        }

        return null
    }

    /**
     * Trouve la première récolte après une date donnée
     */
    private fun findFirstHarvestAfterDate(
        harvestActivities: List<GardenActivity>,
        referenceDate: Long
    ): Long? {
        return harvestActivities
            .sortedBy { it.date }
            .firstOrNull { it.date > referenceDate }
            ?.date
    }

    /**
     * Estime le premier semis de l'année précédente
     */
    private fun estimateLastYearFirstSowing(harvestActivities: List<GardenActivity>): Long? {
        val calendar = Calendar.getInstance()
        val currentYear = calendar.get(Calendar.YEAR)

        // Filtrer les semis de l'année précédente
        val lastYearSowings = harvestActivities
            .filter {
                val sowingCalendar = Calendar.getInstance().apply { timeInMillis = it.date }
                sowingCalendar.get(Calendar.YEAR) == currentYear - 1
            }
            .sortedBy { it.date }

        return lastYearSowings.firstOrNull()?.date
    }

    /**
     * Estime le rendement futur en prenant en compte different facteurs
     */
    private fun estimateYield(
        harvestActivities: List<GardenActivity>,
        totalPlantsPlanted: Int
    ): Float? {
        if (harvestActivities.isEmpty() || totalPlantsPlanted == 0) return null

        // Déterminer si c'est une culture à récolte continue
        val isContinuousHarvest = isContinuousHarvestCrop(harvestActivities)

        if (isContinuousHarvest) {
            // Pour les cultures à récoltes continues, utiliser une moyenne par plante sur les 4 dernières récoltes
            val recentHarvests = harvestActivities.sortedByDescending { it.date }.take(4)

            if (recentHarvests.isNotEmpty()) {
                val recentYieldTotal = recentHarvests.sumOf { it.quantity?.toDouble() ?: 0.0 }
                val averageRecentYield = recentYieldTotal / recentHarvests.size

                // Estimer le nombre de récoltes futures (en général 1 pour la prochaine récolte)
                return (averageRecentYield).toFloat() * totalPlantsPlanted
            }
        }

        // Approche originale pour les cultures à récolte unique
        val totalHarvested = harvestActivities.sumOf { it.quantity?.toDouble() ?: 0.0 }
        val averageYieldPerPlant = totalHarvested / totalPlantsPlanted

        return (averageYieldPerPlant * totalPlantsPlanted).toFloat()
    }

    /**
     * Calcule la fenêtre de récolte pour une saison (durée entre première et dernière récolte)
     */
    private fun calculateHarvestWindow(harvestActivities: List<GardenActivity>): Int? {
        if (harvestActivities.size < 2) return null

        // On récupère l'année en cours
        val calendar = Calendar.getInstance()
        val currentYear = calendar.get(Calendar.YEAR)

        // On filtre les récoltes de l'année en cours
        val currentYearHarvests = harvestActivities.filter {
            val harvestCalendar = Calendar.getInstance().apply { timeInMillis = it.date }
            harvestCalendar.get(Calendar.YEAR) == currentYear
        }.sortedBy { it.date }

        // S'il n'y a pas assez de récoltes cette année, on regarde l'année dernière
        val harvestsToUse = if (currentYearHarvests.size < 2) {
            val lastYear = currentYear - 1
            harvestActivities.filter {
                val harvestCalendar = Calendar.getInstance().apply { timeInMillis = it.date }
                harvestCalendar.get(Calendar.YEAR) == lastYear
            }.sortedBy { it.date }
        } else {
            currentYearHarvests
        }

        if (harvestsToUse.size < 2) return null

        val firstHarvest = harvestsToUse.first().date
        val lastHarvest = harvestsToUse.last().date

        return TimeUnit.MILLISECONDS.toDays(lastHarvest - firstHarvest).toInt()
    }

    /**
     * Calcule le percentile de rendement par rapport à d'autres plantes de la même espèce
     */
    private fun calculateYieldPercentile(
        yieldPerPlant: Float,
        plantName: String,
        averageYields: Map<String, Float>
    ): Int? {
        if (yieldPerPlant <= 0f || !averageYields.containsKey(plantName)) return null

        val averageYield = averageYields[plantName] ?: return null

        // Estimation simple basée sur l'écart par rapport à la moyenne
        // En réalité, il faudrait plus de données pour un vrai percentile
        return when {
            yieldPerPlant > averageYield * 1.5 -> 90  // Top 10%
            yieldPerPlant > averageYield * 1.2 -> 75  // Top 25%
            yieldPerPlant > averageYield -> 60        // Au-dessus de la moyenne
            yieldPerPlant > averageYield * 0.8 -> 40  // En-dessous mais proche
            yieldPerPlant > averageYield * 0.5 -> 25  // Bottom 25%
            else -> 10                                // Bottom 10%
        }
    }
    
    /**
     * Calcule l'analyse de proximité basée sur les placements et les rendements
     */
    @Suppress("UNUSED_PARAMETER") // context et plantName pour futures améliorations
    private suspend fun calculateProximityAnalysis(
        context: Context,
        plantId: Int,
        plantName: String,
        isPerennial: Boolean,
        activities: List<GardenActivity>,
        database: GardenDatabase
    ): ProximityAnalysis? {
        try {
            // Récupérer l'historique des placements pour cette plante
            val placements = database.plantPlacementDao().getPlacementHistoryForPlant(
                seedId = if (!isPerennial) plantId else null,
                perennialId = if (isPerennial) plantId else null
            )
            
            if (placements.isEmpty()) return null
            
            val neighborImpacts = mutableMapOf<String, MutableList<Float>>()
            val proximityData = mutableMapOf<String, MutableList<Float>>() // Pour les distances
            
            // Pour chaque placement, analyser les voisins et les rendements
            for (placement in placements) {
                // Récupérer les rendements pour ce placement (via activityId ou période)
                val placementYield = getYieldForPlacement(placement, activities)
                if (placementYield == null || placementYield <= 0) continue
                
                // Récupérer les voisins dans la même parcelle à la même période
                val neighbors = getNearbyPlacements(placement, database)
                
                for (neighbor in neighbors) {
                    val distance = calculateDistance(placement, neighbor)
                    if (distance <= 200) { // Considérer les voisins dans un rayon de 2m
                        neighborImpacts.getOrPut(neighbor.name) { mutableListOf() }.add(placementYield)
                        proximityData.getOrPut(neighbor.name) { mutableListOf() }.add(distance)
                    }
                }
            }
            
            // Calculer la moyenne sans voisins comme référence
            val baselineYield = calculateBaselineYield(placements, activities, database) ?: return null

            // Analyser les impacts
            val favorableNeighbors = mutableListOf<ProximityAnalysis.NeighborImpact>()
            val unfavorableNeighbors = mutableListOf<ProximityAnalysis.NeighborImpact>()
            
            for ((neighborName, yields) in neighborImpacts) {
                if (yields.size < 2) continue // Pas assez de données
                
                val averageYieldWithNeighbor = yields.average().toFloat()
                val impactPercent = ((averageYieldWithNeighbor - baselineYield) / baselineYield * 100).toInt()
                val averageDistance = proximityData[neighborName]?.average()?.toFloat()
                
                val neighborImpact = ProximityAnalysis.NeighborImpact(
                    neighborName = neighborName,
                    yieldImpactPercent = impactPercent,
                    sampleSize = yields.size,
                    averageDistance = averageDistance
                )
                
                if (impactPercent >= 5) { // Impact positif significatif
                    favorableNeighbors.add(neighborImpact)
                } else if (impactPercent <= -5) { // Impact négatif significatif
                    unfavorableNeighbors.add(neighborImpact)
                }
            }
            
            // Trier par impact
            favorableNeighbors.sortByDescending { it.yieldImpactPercent }
            unfavorableNeighbors.sortBy { it.yieldImpactPercent }
            
            return ProximityAnalysis(
                favorableNeighbors = favorableNeighbors.take(5), // Top 5
                unfavorableNeighbors = unfavorableNeighbors.take(5), // Top 5 pires
                optimalSpacing = calculateOptimalSpacing(proximityData, neighborImpacts),
                averageYieldWithGoodNeighbors = favorableNeighbors.takeIf { it.isNotEmpty() }?.let { baselineYield * (1 + it.first().yieldImpactPercent / 100f) },
                averageYieldWithBadNeighbors = unfavorableNeighbors.takeIf { it.isNotEmpty() }?.let { baselineYield * (1 + it.first().yieldImpactPercent / 100f) }
            )
            
        } catch (e: Exception) {
            return null // En cas d'erreur, pas d'analyse de proximité
        }
    }
    
    /**
     * Calcule l'analyse de densité basée sur les placements et les rendements
     */
    @Suppress("UNUSED_PARAMETER") // context et plantName pour futures améliorations
    private suspend fun calculateDensityAnalysis(
        context: Context,
        plantId: Int,
        plantName: String,
        isPerennial: Boolean,
        activities: List<GardenActivity>,
        database: GardenDatabase
    ): DensityAnalysis? {
        try {
            // Récupérer l'historique des placements pour cette plante
            val placements = database.plantPlacementDao().getPlacementHistoryForPlant(
                seedId = if (!isPerennial) plantId else null,
                perennialId = if (isPerennial) plantId else null
            )
            
            if (placements.isEmpty()) return null
            
            val densityTrials = mutableListOf<DensityAnalysis.DensityTrial>()
            
            // Grouper par parcelle et année pour calculer les densités
            val groupedPlacements = placements
                .filter { it.plantingDate != null }
                .groupBy { placement ->
                    val calendar = Calendar.getInstance().apply { timeInMillis = placement.plantingDate!! }
                    "${placement.gardenPlotId}-${calendar.get(Calendar.YEAR)}"
                }
            
            for ((_, plotPlacements) in groupedPlacements) {
                if (plotPlacements.size < 2) continue // Pas assez de plants pour calculer la densité
                
                val plotId = plotPlacements.first().gardenPlotId
                val calendar = Calendar.getInstance().apply { timeInMillis = plotPlacements.first().plantingDate!! }
                val year = calendar.get(Calendar.YEAR)
                
                // Calculer la surface de la parcelle en m²
                val plotAreaM2 = (plotPlacements.first().plotWidth * plotPlacements.first().plotHeight) / 10000f
                
                // Calculer la densité (plants par m²)
                val density = plotPlacements.size / plotAreaM2
                
                // Calculer le rendement moyen pour ces plants
                val averageYield = calculateAverageYieldForPlacements(plotPlacements, activities)
                if (averageYield != null && averageYield > 0) {
                    densityTrials.add(
                        DensityAnalysis.DensityTrial(
                            density = density,
                            yieldPerPlant = averageYield,
                            plotId = plotId,
                            year = year,
                            sampleSize = plotPlacements.size
                        )
                    )
                }
            }
            
            if (densityTrials.isEmpty()) return null
            
            // Trouver la densité optimale (rendement maximal)
            val optimalTrial = densityTrials.maxByOrNull { it.yieldPerPlant }
                ?: return null
            
            // Calculer l'espacement recommandé basé sur la densité optimale
            val recommendedSpacing = if (optimalTrial.density > 0) {
                // Espacement = racine carrée de (10000 / densité) pour un arrangement carré
                kotlin.math.sqrt(10000f / optimalTrial.density)
            } else null
            
            // Calculer la densité et le rendement actuels (données les plus récentes)
            val currentTrial = densityTrials.maxByOrNull { it.year }
            
            return DensityAnalysis(
                optimalDensity = optimalTrial.density,
                optimalYieldPerPlant = optimalTrial.yieldPerPlant,
                currentDensity = currentTrial?.density,
                currentYieldPerPlant = currentTrial?.yieldPerPlant,
                densityTrials = densityTrials.sortedByDescending { it.year },
                recommendedSpacing = recommendedSpacing
            )
            
        } catch (e: Exception) {
            return null // En cas d'erreur, pas d'analyse de densité
        }
    }
    
    // Méthodes utilitaires privées
    
    private fun getYieldForPlacement(
        placement: PlantPlacementWithPlotInfo, 
        activities: List<GardenActivity>
    ): Float? {
        // Chercher les récoltes liées à ce placement (via activityId ou période)
        if (placement.activityId != null) {
            return activities
                .filter { it.id == placement.activityId && it.typeKey == ActivityType.HARVEST.storageKey }
                .sumOf { it.quantity?.toDouble() ?: 0.0 }
                .toFloat()
                .takeIf { it > 0 }
        }
        
        // Sinon, chercher les récoltes dans une fenêtre temporelle après la plantation
        placement.plantingDate?.let { plantingDate ->
            val harvestWindow = 365L * 24 * 60 * 60 * 1000 // 1 an
            return activities
                .filter { 
                    it.typeKey == ActivityType.HARVEST.storageKey && 
                    it.date >= plantingDate && 
                    it.date <= plantingDate + harvestWindow &&
                    it.gardenPlotId?.toInt() == placement.gardenPlotId
                }
                .sumOf { it.quantity?.toDouble() ?: 0.0 }
                .toFloat()
                .takeIf { it > 0 }
        }
        
        return null
    }
    
    private suspend fun getNearbyPlacements(
        placement: PlantPlacementWithPlotInfo,
        database: GardenDatabase
    ): List<PlantPlacementWithPlotInfo> {
        placement.plantingDate?.let { plantingDate ->
            val timeWindow = 90L * 24 * 60 * 60 * 1000 // 3 mois
            return database.plantPlacementDao().getPlacementsInPlotBetweenDates(
                placement.gardenPlotId,
                plantingDate - timeWindow,
                plantingDate + timeWindow
            ).filter { it.id != placement.id } // Exclure le placement lui-même
        }
        return emptyList()
    }
    
    private fun calculateDistance(
        placement1: PlantPlacementWithPlotInfo,
        placement2: PlantPlacementWithPlotInfo
    ): Float {
        val dx = placement1.xPosition - placement2.xPosition
        val dy = placement1.yPosition - placement2.yPosition
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
    
    private suspend fun calculateBaselineYield(
        placements: List<PlantPlacementWithPlotInfo>,
        activities: List<GardenActivity>,
        database: GardenDatabase
    ): Float? {
        // Calculer le rendement moyen des placements isolés (sans voisins proches)
        val isolatedYields = mutableListOf<Float>()
        
        for (placement in placements) {
            val neighbors = getNearbyPlacements(placement, database)
            if (neighbors.isEmpty()) { // Placement isolé
                val yield = getYieldForPlacement(placement, activities)
                if (yield != null && yield > 0) {
                    isolatedYields.add(yield)
                }
            }
        }
        
        return if (isolatedYields.isNotEmpty()) {
            isolatedYields.average().toFloat()
        } else {
            // Fallback: moyenne de tous les rendements
            val allYields = placements.mapNotNull { getYieldForPlacement(it, activities) }
            if (allYields.isNotEmpty()) allYields.average().toFloat() else null
        }
    }
    
    private fun calculateOptimalSpacing(
        proximityData: Map<String, List<Float>>,
        neighborImpacts: Map<String, List<Float>>
    ): Float? {
        // Calculer l'espacement optimal basé sur les voisins favorables
        val favorableDistances = mutableListOf<Float>()
        
        for ((neighborName, distances) in proximityData) {
            val yields = neighborImpacts[neighborName] ?: continue
            if (yields.size >= 2) {
                val averageYield = yields.average()
                // Si le voisin est bénéfique, inclure ses distances
                if (averageYield > 0) {
                    favorableDistances.addAll(distances)
                }
            }
        }
        
        return if (favorableDistances.isNotEmpty()) {
            favorableDistances.average().toFloat()
        } else null
    }
    
    private fun calculateAverageYieldForPlacements(
        placements: List<PlantPlacementWithPlotInfo>,
        activities: List<GardenActivity>
    ): Float? {
        val yields = placements.mapNotNull { getYieldForPlacement(it, activities) }
        return if (yields.isNotEmpty()) yields.average().toFloat() else null
    }
}