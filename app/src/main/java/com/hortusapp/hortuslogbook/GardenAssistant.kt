package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.toLocalizedString
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit


/**
 * Class that provides smart gardening advice based on user data
 */
class GardenAssistant(
    private val context: Context,
    private val gardenRepository: GardenRepository,
    private val seedRepository: SeedRepository,
    private val perennialRepository: PerennialRepository,
    private val gardenActivityDao: GardenActivityDao,
    private val activityPlantAssociationDao: ActivityPlantAssociationDao,
    private val gardenPlotDao: GardenPlotDao,
    private val gardenPlanDao: GardenPlanDao,
    private val plantPlacementDao: PlantPlacementDao,
    private val plantProblemDao: PlantProblemDao,
    private val settingsManager: SettingsManager
) {
    // Initialize companion planting service
    private val companionPlantingService = CompanionPlantingService(context)
    
    data class AdviceItem(
        val title: String,
        val description: String,
        val priority: AdvicePriority,
        val type: AdviceType,
        val plants: List<PlantInfo> = emptyList(),
        val isGroupedPlantActivity: Boolean = false,
        val isOverdue: Boolean = false
    )
    
    data class PlantInfo(
        val name: String,
        val variety: String? = null
    ) {
        private fun cleanName(): String =
            name.replace(Regex("^\\[\\w+] "), "")

        fun getDisplayName(): String {
            val clean = cleanName()
            return if (variety != null) "$clean - $variety" else clean
        }
    }
    
    enum class AdvicePriority { LOW, MEDIUM, HIGH }
    
    enum class AdviceType { 
        SOWING, PLANTING, FLOWERING, HARVEST, PRUNING, MULTIPLICATION, COMPANION_PLANTING, ROTATION, PROBLEMS
    }
    
    /**
     * Generate gardening advice based on user data and current season
     */
    suspend fun generateAdvice(): List<AdviceItem> {
        val today = LocalDate.now()
        val advice = mutableListOf<AdviceItem>()

        // Overdue tasks first (highest priority)
        advice.addAll(getOverdueAdvice(today))

        // Add activity-specific advice
        advice.addAll(getSowingAdvice(today))
        advice.addAll(getPlantingAdvice(today))
        advice.addAll(getFloweringAdvice(today))
        advice.addAll(getHarvestAdvice(today))
        advice.addAll(getPruningAdvice(today))
        advice.addAll(getMultiplicationAdvice(today))
        advice.addAll(getCompanionPlantingAdvice())
        advice.addAll(getRotationAdvice())
        advice.addAll(getProblemAdvice(today))
        advice.addAll(getFrostAdvice(today))

        return advice.sortedByDescending { it.priority }
    }

    /**
     * Dates moyennes de gel (phase 10.10) : retenir les plantes frileuses avant la dernière
     * gelée, récolter ou protéger celles encore en place avant la première.
     */
    private suspend fun getFrostAdvice(today: LocalDate): List<AdviceItem> {
        val frost = settingsManager.frostSettings.first()?.dates ?: return emptyList()
        val seeds = seedRepository.getAllSeeds().first()
        fun plantInfos(list: List<Seed>) = list.map { PlantInfo(it.name, it.variety) }.sortedBy { it.getDisplayName() }

        val advice = mutableListOf<AdviceItem>()
        val holdBack = FrostAdvice.plantsToHoldBack(seeds, frost, today)
        if (holdBack.isNotEmpty()) {
            advice += AdviceItem(
                title = context.getString(R.string.advice_frost_spring_title, FrostText.format(frost.lastSpringFrost!!)),
                description = context.getString(R.string.advice_frost_spring_desc),
                priority = AdvicePriority.HIGH,
                type = AdviceType.PLANTING,
                plants = plantInfos(holdBack),
                isGroupedPlantActivity = true
            )
        }
        val protect = FrostAdvice.plantsToProtect(seeds, frost, today)
        if (protect.isNotEmpty()) {
            advice += AdviceItem(
                title = context.getString(R.string.advice_frost_autumn_title, FrostText.format(frost.firstAutumnFrost!!)),
                description = context.getString(R.string.advice_frost_autumn_desc),
                priority = AdvicePriority.HIGH,
                type = AdviceType.HARVEST,
                plants = plantInfos(protect),
                isGroupedPlantActivity = true
            )
        }
        return advice
    }

    /**
     * Maladies et ravageurs (phase 10.5) : un problème noté au moins deux années sur la même
     * plante ou parcelle, dont la période habituelle arrive dans les 3 semaines.
     */
    private suspend fun getProblemAdvice(today: LocalDate): List<AdviceItem> {
        val problems = plantProblemDao.getAllProblems().first()
        if (problems.isEmpty()) return emptyList()
        val seeds = seedRepository.getAllSeeds().first()
        val perennials = perennialRepository.getAllPerennials().first()
        val plots = gardenPlotDao.getAllPlots().first()

        // Une carte par problème et par date habituelle, avec toutes les plantes et parcelles concernées
        return PlantProblemStats.upcoming(problems, today)
            .groupBy { it.problem to it.nextTypicalDate(today) }
            .mapNotNull { (key, recurrences) ->
                val subjects = recurrences.mapNotNull { recurrence ->
                    PlantProblemText.subjectName(recurrence.subject, seeds, perennials, plots)
                }.distinct().sorted()
                if (subjects.isEmpty()) return@mapNotNull null
                val maxYears = recurrences.maxOf { it.years.size }
                AdviceItem(
                    title = context.getString(
                        R.string.advice_problem_title,
                        PlantProblemText.name(context, recurrences.first()),
                        PlantProblemText.dayAndMonth(key.second)
                    ),
                    description = context.resources.getQuantityString(R.plurals.advice_problem_desc, maxYears, maxYears),
                    priority = AdvicePriority.MEDIUM,
                    type = AdviceType.PROBLEMS,
                    plants = subjects.map { PlantInfo(it) },
                    isGroupedPlantActivity = true
                )
            }
    }

    /**
     * Detect overdue tasks: plants whose period started > 15 days ago
     * with no corresponding activity recorded this season
     */
    private suspend fun getOverdueAdvice(today: LocalDate): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        val seeds = seedRepository.getAllSeeds().first()
        val perennials = perennialRepository.getAllPerennials().first()

        // Check periods for overdue detection
        val overdueThreshold = 15L // days

        // Map PeriodType to ActivityType for checking recorded activities
        val periodToActivity = mapOf(
            PeriodType.SOWING to ActivityType.SOWING,
            PeriodType.PLANTING to ActivityType.PLANTING,
            PeriodType.PRUNING to ActivityType.PRUNING,
            PeriodType.MULTIPLICATION to ActivityType.MULTIPLICATION
        )

        val periodToAdviceType = mapOf(
            PeriodType.SOWING to AdviceType.SOWING,
            PeriodType.PLANTING to AdviceType.PLANTING,
            PeriodType.PRUNING to AdviceType.PRUNING,
            PeriodType.MULTIPLICATION to AdviceType.MULTIPLICATION
        )

        val periodToActionName = mapOf(
            PeriodType.SOWING to context.getString(R.string.assistant_tab_sowing).lowercase(),
            PeriodType.PLANTING to context.getString(R.string.assistant_tab_planting).lowercase(),
            PeriodType.PRUNING to context.getString(R.string.assistant_tab_pruning).lowercase(),
            PeriodType.MULTIPLICATION to context.getString(R.string.assistant_tab_multiplication).lowercase()
        )

        // Get recent activities for each type (last 6 months)
        val sixMonthsAgoTimestamp = today.minusMonths(6).toEpochDay() * 24 * 60 * 60 * 1000
        val nowTimestamp = System.currentTimeMillis()

        // Cache activity-to-plant associations
        val activitySeedIds = mutableMapOf<String, Set<Int>>()
        val activityPerennialIds = mutableMapOf<String, Set<Int>>()

        for ((periodType, activityType) in periodToActivity) {
            val activities = gardenActivityDao.getActivitiesByTypeInDateRange(
                activityType.name, sixMonthsAgoTimestamp, nowTimestamp
            )
            val seedIds = mutableSetOf<Int>()
            val perennialIds = mutableSetOf<Int>()
            for (activity in activities) {
                seedIds.addAll(activityPlantAssociationDao.getSeedIdsForActivity(activity.id).first())
                perennialIds.addAll(activityPlantAssociationDao.getPerennialIdsForActivity(activity.id).first())
            }
            activitySeedIds[periodType.name] = seedIds
            activityPerennialIds[periodType.name] = perennialIds
        }

        // Check seeds for overdue periods
        for (seed in seeds) {
            for (period in seed.periods) {
                val periodType = period.type
                if (periodType !in periodToActivity) continue

                if (!isDateInPeriod(today, period.startDate, period.endDate)) continue

                // Check if period started > 15 days ago
                val periodStartThisYear = period.startDate.withYear(today.year)
                val adjustedStart = if (periodStartThisYear.isAfter(today) && period.startDate.monthValue > today.monthValue) {
                    period.startDate.withYear(today.year - 1)
                } else {
                    periodStartThisYear
                }

                val daysSinceStart = ChronoUnit.DAYS.between(adjustedStart, today)
                if (daysSinceStart < overdueThreshold) continue

                // Check if activity was already recorded
                val recordedSeedIds = activitySeedIds[periodType.name] ?: emptySet()
                if (seed.id in recordedSeedIds) continue

                val actionName = periodToActionName[periodType] ?: continue
                val adviceType = periodToAdviceType[periodType] ?: continue
                val startDateFormatted = DateTimeFormatter.ofPattern("d MMMM").format(adjustedStart)

                advice.add(
                    AdviceItem(
                        title = "${seed.name} — $actionName ${context.getString(R.string.assistant_overdue_suffix)}",
                        description = context.getString(R.string.assistant_overdue_desc, actionName, startDateFormatted),
                        priority = AdvicePriority.HIGH,
                        type = adviceType,
                        plants = listOf(PlantInfo(seed.name, seed.variety)),
                        isOverdue = true
                    )
                )
            }
        }

        // Check perennials for overdue periods
        for (perennial in perennials) {
            for (period in perennial.periods) {
                val periodType = period.type
                if (periodType !in periodToActivity) continue

                if (!isDateInPeriod(today, period.startDate, period.endDate)) continue

                val periodStartThisYear = period.startDate.withYear(today.year)
                val adjustedStart = if (periodStartThisYear.isAfter(today) && period.startDate.monthValue > today.monthValue) {
                    period.startDate.withYear(today.year - 1)
                } else {
                    periodStartThisYear
                }

                val daysSinceStart = ChronoUnit.DAYS.between(adjustedStart, today)
                if (daysSinceStart < overdueThreshold) continue

                val recordedPerennialIds = activityPerennialIds[periodType.name] ?: emptySet()
                if (perennial.id in recordedPerennialIds) continue

                val actionName = periodToActionName[periodType] ?: continue
                val adviceType = periodToAdviceType[periodType] ?: continue
                val startDateFormatted = DateTimeFormatter.ofPattern("d MMMM").format(adjustedStart)

                advice.add(
                    AdviceItem(
                        title = "${perennial.name} — $actionName ${context.getString(R.string.assistant_overdue_suffix)}",
                        description = context.getString(R.string.assistant_overdue_desc, actionName, startDateFormatted),
                        priority = AdvicePriority.HIGH,
                        type = adviceType,
                        plants = listOf(PlantInfo(perennial.name, perennial.variety)),
                        isOverdue = true
                    )
                )
            }
        }

        return advice
    }
    
    private suspend fun getSowingAdvice(today: LocalDate): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        val seeds = seedRepository.getAllSeeds().first()
        
        // Current sowings (seeds that should be sown around now)
        val currentSowings = seeds.filter { seed ->
            seed.periods.any { period ->
                period.type == PeriodType.SOWING && 
                isDateInPeriod(today, period.startDate, period.endDate)
            }
        }
        
        // Get sowing activities from the past 3 months (shorter period than planting)
        val threeMonthsAgo = today.minusMonths(3)
        val threeMonthsAgoTimestamp = threeMonthsAgo.toEpochDay() * 24 * 60 * 60 * 1000
        
        // Get all sowing activities from the past 3 months
        val sowingActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.SOWING.name, 
            threeMonthsAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all seeds that were sown recently
        val sownSeedIds = mutableSetOf<Int>()
        val sownSeedsInfo = mutableListOf<PlantInfo>()
        for (activity in sowingActivities) {
            val seedIds = activityPlantAssociationDao.getSeedIdsForActivity(activity.id).first()
            sownSeedIds.addAll(seedIds)
            
            // Get seed details for sown seeds that are still in current sowing period
            for (seedId in seedIds) {
                val seed = seeds.find { it.id == seedId }
                if (seed != null && currentSowings.contains(seed)) {
                    sownSeedsInfo.add(PlantInfo(seed.name, seed.variety))
                }
            }
        }
        
        // Filter current sowings to only include seeds that haven't been sown yet
        val sowingsToMake = currentSowings.filter { seed ->
            !sownSeedIds.contains(seed.id)
        }
        
        // Card 1: Semis à faire (seeds in current period not yet sown) - priorité HIGH pour apparaître en premier
        if (sowingsToMake.isNotEmpty()) {
            val plants = sowingsToMake.map { PlantInfo(it.name, it.variety) }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_sowing_pending_title_grouped),
                    description = context.getString(R.string.advice_sowing_pending_desc_grouped),
                    priority = AdvicePriority.HIGH,
                    type = AdviceType.SOWING,
                    plants = plants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        // Card 2: Semis déjà effectués (recently sown seeds still in current period) - priorité LOW pour apparaître en second
        if (sownSeedsInfo.isNotEmpty()) {
            // Remove duplicates and sort alphabetically
            val uniqueSownSeeds = sownSeedsInfo.distinctBy { "${it.name}-${it.variety}" }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_sowing_completed_title_grouped),
                    description = context.getString(R.string.advice_sowing_completed_desc_grouped),
                    priority = AdvicePriority.LOW,
                    type = AdviceType.SOWING,
                    plants = uniqueSownSeeds,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        return advice
    }
    
    private suspend fun getPlantingAdvice(today: LocalDate): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        val seeds = seedRepository.getAllSeeds().first()
        
        // Look for seeds that should be planted (transplanted) now
        val plantsToTransplant = seeds.filter { seed ->
            seed.periods.any { period ->
                period.type == PeriodType.PLANTING && 
                isDateInPeriod(today, period.startDate, period.endDate)
            }
        }
        
        // Filter to only include seeds that have been sown in the past 6 months
        val sixMonthsAgo = today.minusMonths(6)
        val sixMonthsAgoTimestamp = sixMonthsAgo.toEpochDay() * 24 * 60 * 60 * 1000
        
        // Get all sowing activities from the past 6 months
        val sowingActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.SOWING.name, 
            sixMonthsAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all planting activities from the past 6 months
        val plantingActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.PLANTING.name, 
            sixMonthsAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all seeds that were sown in these activities
        val sownSeedIds = mutableSetOf<Int>()
        for (activity in sowingActivities) {
            val seedIds = activityPlantAssociationDao.getSeedIdsForActivity(activity.id).first()
            sownSeedIds.addAll(seedIds)
        }
        
        // Get all seeds that were already planted
        val plantedSeedIds = mutableSetOf<Int>()
        val plantedSeedsInfo = mutableListOf<PlantInfo>()
        for (activity in plantingActivities) {
            val seedIds = activityPlantAssociationDao.getSeedIdsForActivity(activity.id).first()
            plantedSeedIds.addAll(seedIds)
            
            // Get seed details for planted seeds
            for (seedId in seedIds) {
                val seed = seeds.find { it.id == seedId }
                if (seed != null) {
                    plantedSeedsInfo.add(PlantInfo(seed.name, seed.variety))
                }
            }
        }
        
        // Filter plantation recommendations to only include sown seeds that haven't been planted yet
        val sownPlantsToTransplant = plantsToTransplant.filter { seed ->
            sownSeedIds.contains(seed.id) && !plantedSeedIds.contains(seed.id)
        }
        
        // Card 1: Plantations à faire (sown seeds ready for transplanting) - priorité HIGH pour apparaître en premier
        if (sownPlantsToTransplant.isNotEmpty()) {
            val plants = sownPlantsToTransplant.map { PlantInfo(it.name, it.variety) }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_planting_pending_title_grouped),
                    description = context.getString(R.string.advice_planting_pending_desc_grouped),
                    priority = AdvicePriority.HIGH,
                    type = AdviceType.PLANTING,
                    plants = plants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        // Card 2: Plantations déjà effectuées (recently completed plantings) - priorité LOW pour apparaître en second
        if (plantedSeedsInfo.isNotEmpty()) {
            // Remove duplicates and sort alphabetically
            val uniquePlantedSeeds = plantedSeedsInfo.distinctBy { "${it.name}-${it.variety}" }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_planting_completed_title_grouped),
                    description = context.getString(R.string.advice_planting_completed_desc_grouped),
                    priority = AdvicePriority.LOW,
                    type = AdviceType.PLANTING,
                    plants = uniquePlantedSeeds,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        return advice
    }
    
    private suspend fun getFloweringAdvice(today: LocalDate): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        val perennials = perennialRepository.getAllPerennials().first()
        
        // Look for plants currently flowering
        val floweringPlants = perennials.filter { perennial ->
            perennial.periods.any { period ->
                period.type == PeriodType.FLOWERING && 
                isDateInPeriod(today, period.startDate, period.endDate)
            }
        }
        
        // Get flowering activities from the past 2 months (flowering period is shorter)
        val twoMonthsAgo = today.minusMonths(2)
        val twoMonthsAgoTimestamp = twoMonthsAgo.toEpochDay() * 24 * 60 * 60 * 1000
        
        // Get all flowering activities from the past 2 months
        val floweringActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.FLOWERING.name, 
            twoMonthsAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all perennials that had flowering activities recently
        val observedPerennialIds = mutableSetOf<Int>()
        val observedPerennialsInfo = mutableListOf<PlantInfo>()
        for (activity in floweringActivities) {
            val perennialIds = activityPlantAssociationDao.getPerennialIdsForActivity(activity.id).first()
            observedPerennialIds.addAll(perennialIds)
            
            // Get perennial details for observed flowerings that are still in current flowering period
            for (perennialId in perennialIds) {
                val perennial = perennials.find { it.id == perennialId }
                if (perennial != null && floweringPlants.contains(perennial)) {
                    observedPerennialsInfo.add(PlantInfo(perennial.name, perennial.variety))
                }
            }
        }
        
        // Filter flowering plants to only include those not yet observed
        val floweringsToObserve = floweringPlants.filter { perennial ->
            !observedPerennialIds.contains(perennial.id)
        }
        
        // Card 1: Floraisons à observer (plants in flowering period not yet observed) - priorité HIGH pour apparaître en premier
        if (floweringsToObserve.isNotEmpty()) {
            val plants = floweringsToObserve.map { PlantInfo(it.name, it.variety) }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_flowering_pending_title_grouped),
                    description = context.getString(R.string.advice_flowering_pending_desc_grouped),
                    priority = AdvicePriority.HIGH,
                    type = AdviceType.FLOWERING,
                    plants = plants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        // Card 2: Floraisons observées (recently observed flowerings still in current period) - priorité LOW pour apparaître en second
        if (observedPerennialsInfo.isNotEmpty()) {
            // Remove duplicates and sort alphabetically
            val uniqueObservedPerennials = observedPerennialsInfo.distinctBy { "${it.name}-${it.variety}" }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_flowering_observed_title_grouped),
                    description = context.getString(R.string.advice_flowering_observed_desc_grouped),
                    priority = AdvicePriority.LOW,
                    type = AdviceType.FLOWERING,
                    plants = uniqueObservedPerennials,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        return advice
    }
    
    private suspend fun getHarvestAdvice(today: LocalDate): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        val seeds = seedRepository.getAllSeeds().first()
        val perennials = perennialRepository.getAllPerennials().first()
        
        // Consider annual plants (seeds) that are currently in harvest period
        val harvestableSeeds = seeds.filter { seed ->
            seed.periods.any { period ->
                period.type == PeriodType.HARVEST && 
                isDateInPeriod(today, period.startDate, period.endDate)
            }
        }
        
        // Consider perennial plants that are currently in harvest period
        val harvestablePerennials = perennials.filter { perennial ->
            perennial.periods.any { period ->
                period.type == PeriodType.HARVEST && 
                isDateInPeriod(today, period.startDate, period.endDate)
            }
        }
        
        // Get planting and sowing activities from the past 10 months (to include autumn sowing from previous year)
        val tenMonthsAgo = today.minusMonths(10)
        val tenMonthsAgoTimestamp = tenMonthsAgo.toEpochDay() * 24 * 60 * 60 * 1000
        
        // Get all planting activities from the past 10 months
        val plantingActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.PLANTING.name, 
            tenMonthsAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all sowing activities from the past 10 months (for direct sowing like spinach, beans, winter fava beans, etc.)
        val sowingActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.SOWING.name, 
            tenMonthsAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all seeds that were planted OR sown in the past 10 months
        val plantedOrSownRecentlySeedIds = mutableSetOf<Int>()
        
        // From planting activities (transplanted plants)
        for (activity in plantingActivities) {
            val seedIds = activityPlantAssociationDao.getSeedIdsForActivity(activity.id).first()
            plantedOrSownRecentlySeedIds.addAll(seedIds)
        }
        
        // From sowing activities (direct sown plants)
        for (activity in sowingActivities) {
            val seedIds = activityPlantAssociationDao.getSeedIdsForActivity(activity.id).first()
            plantedOrSownRecentlySeedIds.addAll(seedIds)
        }
        
        // Filter harvestable seeds to only include those planted OR sown in the past 10 months
        val harvestableAndPlantedSeeds = harvestableSeeds.filter { seed ->
            plantedOrSownRecentlySeedIds.contains(seed.id)
        }
        
        // Get harvest activities from the past month (harvest period is shorter)
        val oneMonthAgo = today.minusMonths(1)
        val oneMonthAgoTimestamp = oneMonthAgo.toEpochDay() * 24 * 60 * 60 * 1000
        
        // Get all harvest activities from the past month
        val harvestActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.HARVEST.name, 
            oneMonthAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all seeds and perennials that were harvested recently
        val recentlyHarvestedSeedIds = mutableSetOf<Int>()
        val recentlyHarvestedPerennialIds = mutableSetOf<Int>()
        val recentlyHarvestedInfo = mutableListOf<PlantInfo>()
        
        for (activity in harvestActivities) {
            // Handle seeds (annuals)
            val seedIds = activityPlantAssociationDao.getSeedIdsForActivity(activity.id).first()
            recentlyHarvestedSeedIds.addAll(seedIds)
            
            // Handle perennials
            val perennialIds = activityPlantAssociationDao.getPerennialIdsForActivity(activity.id).first()
            recentlyHarvestedPerennialIds.addAll(perennialIds)
            
            // Get seed details for recently harvested seeds that are still in harvest period
            for (seedId in seedIds) {
                val seed = seeds.find { it.id == seedId }
                if (seed != null && harvestableAndPlantedSeeds.contains(seed)) {
                    recentlyHarvestedInfo.add(PlantInfo(seed.name, seed.variety))
                }
            }
            
            // Get perennial details for recently harvested perennials that are still in harvest period
            for (perennialId in perennialIds) {
                val perennial = perennials.find { it.id == perennialId }
                if (perennial != null && harvestablePerennials.contains(perennial)) {
                    recentlyHarvestedInfo.add(PlantInfo(perennial.name, perennial.variety))
                }
            }
        }
        
        // Filter harvestable seeds to only include those not recently harvested (to avoid over-harvesting)
        val seedsToHarvest = harvestableAndPlantedSeeds.filter { seed ->
            !recentlyHarvestedSeedIds.contains(seed.id)
        }
        
        // Filter harvestable perennials to only include those not recently harvested
        val perennialsToHarvest = harvestablePerennials.filter { perennial ->
            !recentlyHarvestedPerennialIds.contains(perennial.id)
        }
        
        // Combine all plants ready for harvest
        val allPlantsToHarvest = mutableListOf<PlantInfo>()
        allPlantsToHarvest.addAll(seedsToHarvest.map { PlantInfo(it.name, it.variety) })
        allPlantsToHarvest.addAll(perennialsToHarvest.map { PlantInfo(it.name, it.variety) })
        
        // Card 1: Récoltes à faire (annuals planted this year + perennials ready for harvest) - priorité HIGH pour apparaître en premier
        if (allPlantsToHarvest.isNotEmpty()) {
            val plants = allPlantsToHarvest.sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_harvest_pending_title_grouped),
                    description = context.getString(R.string.advice_harvest_pending_desc_grouped),
                    priority = AdvicePriority.HIGH,
                    type = AdviceType.HARVEST,
                    plants = plants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        // Card 2: Récemment récoltées (recently harvested plants still in harvest period) - priorité LOW pour apparaître en second
        if (recentlyHarvestedInfo.isNotEmpty()) {
            // Remove duplicates and sort alphabetically
            val uniqueRecentlyHarvested = recentlyHarvestedInfo.distinctBy { "${it.name}-${it.variety}" }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_harvest_recent_title_grouped),
                    description = context.getString(R.string.advice_harvest_recent_desc_grouped),
                    priority = AdvicePriority.LOW,
                    type = AdviceType.HARVEST,
                    plants = uniqueRecentlyHarvested,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        return advice
    }
    
    private suspend fun getPruningAdvice(today: LocalDate): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        val perennials = perennialRepository.getAllPerennials().first()
        
        // Look for perennials that need pruning
        val plantsToPrune = perennials.filter { perennial ->
            perennial.periods.any { period ->
                period.type == PeriodType.PRUNING && 
                isDateInPeriod(today, period.startDate, period.endDate)
            }
        }
        
        // Get pruning activities from the past 3 months (pruning period is moderate)
        val threeMonthsAgo = today.minusMonths(3)
        val threeMonthsAgoTimestamp = threeMonthsAgo.toEpochDay() * 24 * 60 * 60 * 1000
        
        // Get all pruning activities from the past 3 months
        val pruningActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.PRUNING.name, 
            threeMonthsAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all perennials that were pruned recently
        val recentlyPrunedPerennialIds = mutableSetOf<Int>()
        val recentlyPrunedPerennialsInfo = mutableListOf<PlantInfo>()
        for (activity in pruningActivities) {
            val perennialIds = activityPlantAssociationDao.getPerennialIdsForActivity(activity.id).first()
            recentlyPrunedPerennialIds.addAll(perennialIds)
            
            // Get perennial details for recently pruned perennials that are still in pruning period
            for (perennialId in perennialIds) {
                val perennial = perennials.find { it.id == perennialId }
                if (perennial != null && plantsToPrune.contains(perennial)) {
                    recentlyPrunedPerennialsInfo.add(PlantInfo(perennial.name, perennial.variety))
                }
            }
        }
        
        // Filter pruning perennials to only include those not recently pruned
        val pruningsToMake = plantsToPrune.filter { perennial ->
            !recentlyPrunedPerennialIds.contains(perennial.id)
        }
        
        // Card 1: Tailles à faire (perennials in pruning period not recently pruned) - priorité HIGH pour apparaître en premier
        if (pruningsToMake.isNotEmpty()) {
            val plants = pruningsToMake.map { PlantInfo(it.name, it.variety) }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_pruning_pending_title_grouped),
                    description = context.getString(R.string.advice_pruning_pending_desc_grouped),
                    priority = AdvicePriority.HIGH,
                    type = AdviceType.PRUNING,
                    plants = plants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        // Card 2: Récemment taillées (recently pruned perennials still in pruning period) - priorité LOW pour apparaître en second
        if (recentlyPrunedPerennialsInfo.isNotEmpty()) {
            // Remove duplicates and sort alphabetically
            val uniqueRecentlyPruned = recentlyPrunedPerennialsInfo.distinctBy { "${it.name}-${it.variety}" }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_pruning_recent_title_grouped),
                    description = context.getString(R.string.advice_pruning_recent_desc_grouped),
                    priority = AdvicePriority.LOW,
                    type = AdviceType.PRUNING,
                    plants = uniqueRecentlyPruned,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        return advice
    }
    
    private suspend fun getMultiplicationAdvice(today: LocalDate): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        val perennials = perennialRepository.getAllPerennials().first()
        
        // Look for perennials ready for multiplication
        val plantsToMultiply = perennials.filter { perennial ->
            perennial.periods.any { period ->
                period.type == PeriodType.MULTIPLICATION && 
                isDateInPeriod(today, period.startDate, period.endDate)
            }
        }
        
        // Get multiplication activities from the past 6 months (multiplication is less frequent)
        val sixMonthsAgo = today.minusMonths(6)
        val sixMonthsAgoTimestamp = sixMonthsAgo.toEpochDay() * 24 * 60 * 60 * 1000
        
        // Get all multiplication activities from the past 6 months
        val multiplicationActivities = gardenActivityDao.getActivitiesByTypeInDateRange(
            ActivityType.MULTIPLICATION.name, 
            sixMonthsAgoTimestamp,
            System.currentTimeMillis()
        )
        
        // Get all perennials that were multiplied recently
        val recentlyMultipliedPerennialIds = mutableSetOf<Int>()
        val recentlyMultipliedPerennialsInfo = mutableListOf<PlantInfo>()
        for (activity in multiplicationActivities) {
            val perennialIds = activityPlantAssociationDao.getPerennialIdsForActivity(activity.id).first()
            recentlyMultipliedPerennialIds.addAll(perennialIds)
            
            // Get perennial details for recently multiplied perennials that are still in multiplication period
            for (perennialId in perennialIds) {
                val perennial = perennials.find { it.id == perennialId }
                if (perennial != null && plantsToMultiply.contains(perennial)) {
                    recentlyMultipliedPerennialsInfo.add(PlantInfo(perennial.name, perennial.variety))
                }
            }
        }
        
        // Filter multiplication perennials to only include those not recently multiplied
        val multiplicationsToMake = plantsToMultiply.filter { perennial ->
            !recentlyMultipliedPerennialIds.contains(perennial.id)
        }
        
        // Card 1: Multiplications à faire (perennials in multiplication period not recently multiplied) - priorité HIGH pour apparaître en premier
        if (multiplicationsToMake.isNotEmpty()) {
            val plants = multiplicationsToMake.map { PlantInfo(it.name, it.variety) }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_multiplication_pending_title_grouped),
                    description = context.getString(R.string.advice_multiplication_pending_desc_grouped),
                    priority = AdvicePriority.HIGH,
                    type = AdviceType.MULTIPLICATION,
                    plants = plants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        // Card 2: Récemment multipliées (recently multiplied perennials still in multiplication period) - priorité LOW pour apparaître en second
        if (recentlyMultipliedPerennialsInfo.isNotEmpty()) {
            // Remove duplicates and sort alphabetically
            val uniqueRecentlyMultiplied = recentlyMultipliedPerennialsInfo.distinctBy { "${it.name}-${it.variety}" }
                .sortedBy { it.getDisplayName() } // Tri alphabétique
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_multiplication_recent_title_grouped),
                    description = context.getString(R.string.advice_multiplication_recent_desc_grouped),
                    priority = AdvicePriority.LOW,
                    type = AdviceType.MULTIPLICATION,
                    plants = uniqueRecentlyMultiplied,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        return advice
    }
    
    /**
     * Rotation des cultures : une carte par parcelle existante, d'après les plantations et les
     * semis en place déjà faits (voir [PlotRotation]).
     */
    private suspend fun getRotationAdvice(): List<AdviceItem> {
        val today = LocalDate.now()
        val plots = gardenPlotDao.getAllPlots().first()
        val activitiesByPlot = gardenRepository.getCropActivitiesOnPlots().groupBy { it.gardenPlotId?.toInt() }
        val seedsById = seedRepository.getAllSeeds().first().associateBy { it.id }
        val seedNamesByActivity = activityPlantAssociationDao.getAllActivitySeedAssociations().first()
            .groupBy({ it.activityId }, { seedsById[it.seedId]?.name })
        val perennialActivityIds = activityPlantAssociationDao.getAllActivityPerennialAssociations().first()
            .map { it.activityId }.toSet()
        // Une vivace dessinée est rattachée à la première parcelle du plan, où qu'elle soit posée :
        // seule sa position dit dans quelle parcelle elle se trouve
        val planIdByPlot = plots.associate { it.id to it.gardenPlanId }
        val perennialPlacements = plantPlacementDao.getAllPlacements().first().filter { it.perennialId != null }
        fun hasPerennialInside(plot: GardenPlot) = perennialPlacements.any {
            planIdByPlot[it.gardenPlotId] == plot.gardenPlanId && PlotRotation.isInside(plot, it.xPosition, it.yPosition)
        }

        data class PlotAnalysis(val plot: GardenPlot, val analysis: PlotRotation.Analysis, val hasPerennials: Boolean)

        val analyses = plots.map { plot ->
            // Les vivaces restent en place : elles n'entrent pas dans la rotation
            val (perennialActivities, cropActivities) = activitiesByPlot[plot.id].orEmpty().partition {
                it.id in perennialActivityIds && it.id !in seedNamesByActivity
            }
            val crops = cropActivities.map { activity ->
                val seedNames = seedNamesByActivity[activity.id].orEmpty().filterNotNull()
                PlotRotation.Crop(
                    date = DateUtils.millisToLocalDate(activity.date),
                    families = if (seedNames.isNotEmpty()) {
                        seedNames.map { PlantFamilyFinder.ofPlant(it) }.toSet()
                    } else PlantFamilyFinder.inText(activity.description)
                )
            }
            PlotAnalysis(
                plot, PlotRotation.analyze(crops, today),
                perennialActivities.isNotEmpty() || hasPerennialInside(plot)
            )
        }

        // Une parcelle jamais cultivée n'est utile que sur un plan dont on se sert, pas sur une
        // copie de plan ; une parcelle de vivaces n'a pas de rotation
        val plans = gardenPlanDao.getAllGardenPlans().first().associateBy { it.id }
        val usedPlanIds = analyses.filter { it.analysis.status != PlotRotation.Status.NEVER_CULTIVATED }
            .map { it.plot.gardenPlanId }.toSet()
        val shown = analyses.filter {
            it.analysis.status != PlotRotation.Status.NEVER_CULTIVATED ||
                (!it.hasPerennials && (plans[it.plot.gardenPlanId]?.isDefault == true || it.plot.gardenPlanId in usedPlanIds))
        }
        if (shown.isEmpty()) {
            return listOf(
                AdviceItem(
                    title = context.getString(R.string.advice_rotation_title),
                    description = context.getString(R.string.advice_rotation_desc),
                    priority = AdvicePriority.LOW,
                    type = AdviceType.ROTATION
                )
            )
        }

        val severalPlans = shown.map { it.plot.gardenPlanId }.distinct().size > 1
        return shown
            .sortedWith(
                compareBy<PlotAnalysis> { it.analysis.status == PlotRotation.Status.OCCUPIED } // libres d'abord
                    .thenBy { !it.analysis.hasProblem }
                    .thenBy { it.plot.name }
            )
            .map { (plot, analysis, _) ->
                val planName = plans[plot.gardenPlanId]?.name
                AdviceItem(
                    title = if (severalPlans && planName != null) "${plot.name} – $planName" else plot.name,
                    description = describeRotation(analysis),
                    priority = when {
                        !analysis.hasProblem -> AdvicePriority.LOW
                        analysis.status == PlotRotation.Status.OCCUPIED -> AdvicePriority.MEDIUM
                        else -> AdvicePriority.HIGH
                    },
                    type = AdviceType.ROTATION
                )
            }
    }

    private fun describeRotation(analysis: PlotRotation.Analysis): String {
        val occupied = analysis.status == PlotRotation.Status.OCCUPIED
        val lastFamilies = analysis.lastFamilies.joinToString(", ") { it.toLocalizedString(context) }
        val lines = mutableListOf<String>()

        lines += when {
            analysis.lastYear == null -> context.getString(R.string.rotation_never_cultivated)
            occupied -> context.getString(R.string.rotation_current_crop, lastFamilies)
            analysis.isResting ->
                context.getString(R.string.rotation_resting, analysis.lastYear.toString(), lastFamilies)
            else -> context.getString(R.string.rotation_last_crop, analysis.lastYear.toString(), lastFamilies)
        }
        analysis.tooSoon.forEach {
            lines += context.getString(
                R.string.rotation_too_soon, it.family.toLocalizedString(context),
                it.previousYear.toString(), it.year.toString(), PlotRotation.returnDelayYears(it.family)
            )
        }
        analysis.badSuccessions.forEach {
            lines += context.getString(
                R.string.rotation_bad_succession,
                it.previous.toLocalizedString(context), it.next.toLocalizedString(context)
            )
        }

        val season = if (occupied) Season.SPRING else Season.getCurrentSeason()
        val crops = analysis.suggestedFamilies
            .flatMap { CropRotationHelper.getSuitableCropsForFamilyAndSeason(it, season, context).take(2) }
            .distinct().take(4)
        if (crops.isNotEmpty()) {
            lines += context.getString(
                if (occupied) R.string.rotation_suggest_next else R.string.rotation_suggest_now,
                crops.joinToString(", ")
            )
        }
        if (analysis.waiting.isNotEmpty()) {
            lines += context.getString(
                R.string.rotation_waiting,
                analysis.waiting.joinToString(", ") {
                    context.getString(
                        R.string.rotation_waiting_item, it.family.toLocalizedString(context), it.allowedFrom.toString()
                    )
                }
            )
        }
        return lines.joinToString("\n")
    }

    // Helpers
    
    private fun isDateInPeriod(today: LocalDate, startDate: LocalDate, endDate: LocalDate): Boolean {
        // Check if the specific date (ignoring year) is within the period
        val monthDay = today.monthValue * 100 + today.dayOfMonth
        val startMonthDay = startDate.monthValue * 100 + startDate.dayOfMonth
        val endMonthDay = endDate.monthValue * 100 + endDate.dayOfMonth
        
        // If period wraps around the year (e.g., Nov-Feb)
        return if (startMonthDay > endMonthDay) {
            monthDay >= startMonthDay || monthDay <= endMonthDay
        } else {
            monthDay in startMonthDay..endMonthDay
        }
    }
    
    private fun isDateInPeriodForNextWeek(today: LocalDate, nextWeek: LocalDate, periodStart: LocalDate): Boolean {
        val periodStartThisYear = periodStart.withYear(today.year)
        return (periodStartThisYear.isEqual(today) || periodStartThisYear.isAfter(today)) && 
               (periodStartThisYear.isEqual(nextWeek) || periodStartThisYear.isBefore(nextWeek))
    }
    
    /**
     * Generate companion planting advice based on user's plants
     */
    private suspend fun getCompanionPlantingAdvice(): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        
        // Get all plant names from user's garden
        val seeds = seedRepository.getAllSeeds().first()
        val perennials = perennialRepository.getAllPerennials().first()
        
        // Extract unique normalized plant names (ignore varieties and duplicates)
        val rawPlantNames = (seeds.map { it.name } + perennials.map { it.name })
        val normalizedNames = rawPlantNames.map { companionPlantingService.normalizePlantName(it) }.distinct()
        val plantNames = normalizedNames.map { companionPlantingService.translatePlant(it) }.distinct()
        
        if (plantNames.isEmpty()) {
            // No plants to work with
            return emptyList()
        }
        
        // Find good companionships and group by plant
        val goodCompanionsByPlant = companionPlantingService.findGoodCompanionshipsByPlant(plantNames)
        if (goodCompanionsByPlant.isNotEmpty()) {
            val companionPlants = goodCompanionsByPlant.map { (plant, companions) ->
                PlantInfo(plant, companions.joinToString(", "))
            }
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_companion_good_title_grouped),
                    description = context.getString(R.string.advice_companion_good_desc_grouped),
                    priority = AdvicePriority.MEDIUM,
                    type = AdviceType.COMPANION_PLANTING,
                    plants = companionPlants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        // Find bad companionships and group by plant
        val badCompanionsByPlant = companionPlantingService.findBadCompanionshipsByPlant(plantNames)
        if (badCompanionsByPlant.isNotEmpty()) {
            val antagonistPlants = badCompanionsByPlant.map { (plant, antagonists) ->
                PlantInfo(plant, antagonists.joinToString(", "))
            }
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_companion_bad_title_grouped),
                    description = context.getString(R.string.advice_companion_bad_desc_grouped),
                    priority = AdvicePriority.HIGH,
                    type = AdviceType.COMPANION_PLANTING,
                    plants = antagonistPlants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        // Suggest companion plants grouped by existing plant
        val companionSuggestions = companionPlantingService.suggestCompanionPlants(plantNames)
        if (companionSuggestions.isNotEmpty()) {
            val suggestionPlants = companionSuggestions.map { (plant, suggestions) ->
                PlantInfo(plant, suggestions.take(3).joinToString(", "))
            }
            
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.advice_companion_suggestions_title_grouped),
                    description = context.getString(R.string.advice_companion_suggestions_desc_grouped),
                    priority = AdvicePriority.MEDIUM,
                    type = AdviceType.COMPANION_PLANTING,
                    plants = suggestionPlants,
                    isGroupedPlantActivity = true
                )
            )
        }
        
        return advice
    }
    
    
    
}