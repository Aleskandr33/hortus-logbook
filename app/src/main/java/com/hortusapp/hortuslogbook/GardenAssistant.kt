package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.PlantFamily
import com.hortusapp.hortuslogbook.constants.toLocalizedString
import com.hortusapp.hortuslogbook.constants.getNutritionLevel
import com.hortusapp.hortuslogbook.constants.NutritionLevel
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
    
    private suspend fun getRotationAdvice(): List<AdviceItem> {
        val advice = mutableListOf<AdviceItem>()
        
        try {
            // Get all plots with plantings in the last 5 years for better rotation analysis
            val fiveYearsAgo = LocalDate.now().minusYears(5)
            val fiveYearsAgoTimestamp = fiveYearsAgo.toEpochDay() * 24 * 60 * 60 * 1000
            
            val plotsWithPlantings = gardenRepository.getPlotsWithPlantings(fiveYearsAgoTimestamp)
            
            if (plotsWithPlantings.isEmpty()) {
                // No planting data, give general rotation advice
                advice.add(
                    AdviceItem(
                        title = context.getString(R.string.advice_rotation_title),
                        description = context.getString(R.string.advice_rotation_desc),
                        priority = AdvicePriority.LOW,
                        type = AdviceType.ROTATION
                    )
                )
                return advice
            }
            
            // Data class to hold plot recommendation info for sorting
            data class PlotRecommendationInfo(
                val plotAnalysis: PlotRotationHistory,
                val recommendation: PlantInfo,
                val isCurrentlyEmpty: Boolean, // true = empty (current season), false = occupied (next year)
                val sortOrder: Int // For fine-grained sorting within each category
            )
            
            // Collect all plot recommendations with sorting information
            val plotRecommendations = mutableListOf<PlotRecommendationInfo>()
            
            for (plotId in plotsWithPlantings) {
                val plotAnalysis = analyzePlotRotationHistory(plotId, fiveYearsAgoTimestamp)
                val recommendation = generatePlotRotationRecommendation(plotAnalysis)
                
                if (recommendation != null) {
                    val lastPlanting = plotAnalysis.plantingHistory.firstOrNull()
                    val isCurrentlyEmpty = lastPlanting?.yearsSinceNow?.let { it >= 1 } ?: true
                    
                    // Determine sort order within category (higher urgency = lower number = sorted first)
                    val sortOrder = when {
                        recommendation.name.startsWith("[URGENT]") -> 1
                        recommendation.name.startsWith("[WARN]") -> 2
                        recommendation.name.startsWith("[SPRING]") -> 3
                        recommendation.name.startsWith("[SUMMER]") -> 4
                        recommendation.name.startsWith("[AUTUMN]") -> 5
                        recommendation.name.startsWith("[WINTER]") -> 6
                        recommendation.name.startsWith("[TIP]") -> 7
                        recommendation.name.startsWith("[PLAN]") -> 8
                        else -> 9
                    }
                    
                    plotRecommendations.add(
                        PlotRecommendationInfo(
                            plotAnalysis = plotAnalysis,
                            recommendation = recommendation,
                            isCurrentlyEmpty = isCurrentlyEmpty,
                            sortOrder = sortOrder
                        )
                    )
                }
            }
            
            // Sort: Empty plots first (current season), then occupied plots (next year)
            // Within each category, sort by urgency/season priority
            val sortedRecommendations = plotRecommendations.sortedWith(
                compareBy<PlotRecommendationInfo> { !it.isCurrentlyEmpty } // false (empty) before true (occupied)
                    .thenBy { it.sortOrder } // Then by urgency/season within each category
            )
            
            // Create AdviceItems from sorted recommendations
            for (plotInfo in sortedRecommendations) {
                val recommendation = plotInfo.recommendation
                val plotAnalysis = plotInfo.plotAnalysis
                
                // Determine priority based on urgency indicators in the recommendation content
                val advicePriority = when {
                    recommendation.name.startsWith("[URGENT]") -> AdvicePriority.HIGH
                    recommendation.name.startsWith("[WARN]") -> AdvicePriority.HIGH
                    recommendation.name.startsWith("[TIP]") -> AdvicePriority.MEDIUM
                    else -> AdvicePriority.LOW
                }

                // Create individual card for this plot with clean title
                advice.add(
                    AdviceItem(
                        title = plotAnalysis.plotName,
                        description = recommendation.variety ?: recommendation.getDisplayName(),
                        priority = advicePriority,
                        type = AdviceType.ROTATION,
                        plants = listOf(recommendation),
                        isGroupedPlantActivity = false // Individual plot card
                    )
                )
            }
            
            if (advice.isEmpty()) {
                // Fallback to general advice
                advice.add(
                    AdviceItem(
                        title = context.getString(R.string.rotation_no_plots_title),
                        description = context.getString(R.string.rotation_general_advice),
                        priority = AdvicePriority.LOW,
                        type = AdviceType.ROTATION
                    )
                )
            }
            
        } catch (e: Exception) {
            // Fallback to general rotation advice on error
            advice.add(
                AdviceItem(
                    title = context.getString(R.string.rotation_no_plots_title),
                    description = context.getString(R.string.rotation_general_advice),
                    priority = AdvicePriority.LOW,
                    type = AdviceType.ROTATION
                )
            )
        }
        
        return advice
    }
    
    
    // Rotation analysis data classes
    data class PlotRotationHistory(
        val plotId: Long,
        val plotName: String,
        val plantingHistory: List<PlantingRecord>,
        val familyRotationMap: Map<PlantFamily, Long>, // Family -> last planting timestamp
        val rotationScore: Int // 0-100, higher = more urgent rotation needed
    )
    
    data class PlantingRecord(
        val plantName: String,
        val family: PlantFamily,
        val plantingDate: Long,
        val yearsSinceNow: Int
    )
    
    private suspend fun analyzePlotRotationHistory(plotId: Long, sinceTimestamp: Long): PlotRotationHistory {
        val plantingActivities = gardenRepository.getPlantingActivitiesForPlot(plotId, sinceTimestamp)
        
        val plotName = try {
            val plot = gardenPlotDao.getPlotByIdDirect(plotId.toInt())
            plot?.name ?: context.getString(R.string.default_plot_name_card, plotId)
        } catch (e: Exception) {
            context.getString(R.string.default_plot_name_card, plotId)
        }
        
        val now = LocalDate.now()
        val plantingHistory = mutableListOf<PlantingRecord>()
        val familyLastPlanting = mutableMapOf<PlantFamily, Long>()
        
        // Process all planting activities for this plot
        for (activity in plantingActivities) {
            val foundFamilies = extractPlantFamiliesFromDescription(activity.description)
            val plantingDate = activity.date
            val plantingLocalDate = LocalDate.ofEpochDay(plantingDate / (24 * 60 * 60 * 1000))
            val yearsSince = now.year - plantingLocalDate.year
            
            // Handle multiple families found in the same activity
            foundFamilies.forEach { (plantName, family) ->
                plantingHistory.add(
                    PlantingRecord(
                        plantName = plantName,
                        family = family,
                        plantingDate = plantingDate,
                        yearsSinceNow = yearsSince
                    )
                )
                
                // Track the most recent planting for each family
                if (!familyLastPlanting.containsKey(family) || plantingDate > familyLastPlanting[family]!!) {
                    familyLastPlanting[family] = plantingDate
                }
            }
        }
        
        // Calculate rotation score (0-100, higher = more urgent)
        val rotationScore = calculateRotationUrgencyScore(familyLastPlanting, plantingHistory)
        
        return PlotRotationHistory(
            plotId = plotId,
            plotName = plotName,
            plantingHistory = plantingHistory.sortedByDescending { it.plantingDate },
            familyRotationMap = familyLastPlanting,
            rotationScore = rotationScore
        )
    }
    
    private fun calculateRotationUrgencyScore(
        familyLastPlanting: Map<PlantFamily, Long>, 
        plantingHistory: List<PlantingRecord>
    ): Int {
        if (familyLastPlanting.isEmpty()) return 0
        
        val now = LocalDate.now()
        var score = 0
        
        // Check for families planted too recently (same family in consecutive years)
        for ((_, lastPlantingTimestamp) in familyLastPlanting) {
            val lastPlantingDate = LocalDate.ofEpochDay(lastPlantingTimestamp / (24 * 60 * 60 * 1000))
            val yearsSinceLastPlanting = now.year - lastPlantingDate.year

            when (yearsSinceLastPlanting) {
                0 -> score += 50 // Same year - very urgent to rotate
                1 -> score += 30 // Last year - urgent
                2 -> score += 15 // 2 years ago - moderate urgency
                // 3+ years is good for rotation
            }
        }
        
        // Check for mono-culture (same family repeatedly)
        val recentFamilies = plantingHistory
            .filter { it.yearsSinceNow <= 3 }
            .map { it.family }
        
        val familyFrequency = recentFamilies.groupingBy { it }.eachCount()
        val maxFrequency = familyFrequency.values.maxOrNull() ?: 0
        
        if (maxFrequency >= 3) {
            score += 25 // Same family 3+ times in 3 years
        }
        
        return minOf(100, score)
    }
    
    /**
     * Generate smart rotation advice for a specific plot
     */
    private fun generatePlotRotationRecommendation(
        analysis: PlotRotationHistory
    ): PlantInfo? {
        if (analysis.plantingHistory.isEmpty()) return null
        
        val lastPlanting = analysis.plantingHistory.first()
        val currentSeason = Season.getCurrentSeason()
        
        // Determine the most significant family for rotation advice
        val significantFamily = determineMostSignificantFamily(analysis)
        
        return when {
            // Case 1: Crop still in place (planted this year)
            lastPlanting.yearsSinceNow == 0 -> {
                generateNextYearRecommendation(significantFamily, analysis.plotName)
            }
            
            // Case 2: Plot is free, advice for current season
            lastPlanting.yearsSinceNow >= 1 -> {
                generateCurrentSeasonRecommendation(significantFamily, currentSeason, analysis.plotName, analysis)
            }
            
            else -> null
        }
    }
    
    /**
     * Generate recommendation for next year when plot currently has crops
     */
    private fun generateNextYearRecommendation(currentFamily: PlantFamily, plotName: String): PlantInfo {
        // Handle OTHER family case
        if (currentFamily == PlantFamily.OTHER) {
            return PlantInfo("[TIP] $plotName", context.getString(R.string.rotation_general_advice))
        }

        val recommendedFamilies = CropRotationHelper.getBestSuccessionFamilies(currentFamily)
        val suggestedCrops = recommendedFamilies.flatMap {
            CropRotationHelper.getSuitableCropsForFamilyAndSeason(it, Season.SPRING, context)
        }.take(3)

        val familyName = currentFamily.toLocalizedString(context)
        val description = if (suggestedCrops.isNotEmpty()) {
            // Concise format: "Après Solanacées → Haricot, Pois, Fève"
            context.getString(R.string.rotation_succession_advice, familyName, suggestedCrops.joinToString(", "))
        } else {
            context.getString(R.string.rotation_change_family, familyName)
        }

        return PlantInfo("[PLAN] $plotName", description)
    }
    
    /**
     * Generate recommendation for current season
     */
    private fun generateCurrentSeasonRecommendation(
        lastFamily: PlantFamily,
        season: Season,
        plotName: String,
        analysis: PlotRotationHistory
    ): PlantInfo {
        val problems = detectRotationProblems(analysis)
        val isUrgent = problems.isNotEmpty()

        val tag = if (isUrgent) "[URGENT]" else when (season) {
            Season.SPRING -> "[SPRING]"
            Season.SUMMER -> "[SUMMER]"
            Season.AUTUMN -> "[AUTUMN]"
            Season.WINTER -> "[WINTER]"
        }

        // Build concise description
        val lines = mutableListOf<String>()

        // Line 1: what to plant now
        if (lastFamily != PlantFamily.OTHER) {
            val recommendedFamilies = CropRotationHelper.getBestSuccessionFamilies(lastFamily)
            val seasonalCrops = recommendedFamilies.flatMap {
                CropRotationHelper.getSuitableCropsForFamilyAndSeason(it, season, context)
            }.take(3)

            if (seasonalCrops.isNotEmpty()) {
                lines.add(context.getString(
                    R.string.rotation_succession_advice,
                    lastFamily.toLocalizedString(context),
                    seasonalCrops.joinToString(", ")
                ))
            } else {
                lines.add(context.getString(R.string.rotation_change_family, lastFamily.toLocalizedString(context)))
            }
        } else {
            lines.add(context.getString(R.string.rotation_general_advice))
        }

        // Line 2 (optional): problems detected
        if (problems.isNotEmpty()) {
            lines.add(problems.joinToString(" · "))
        }

        return PlantInfo("$tag $plotName", lines.joinToString("\n"))
    }
    
    /**
     * Detect rotation problems in plot history
     */
    private fun detectRotationProblems(analysis: PlotRotationHistory): List<String> {
        val problems = mutableListOf<String>()
        val recentHistory = analysis.plantingHistory.take(3) // Last 3 years
        
        // Detect monoculture (same family multiple times)
        val familyCounts = recentHistory.groupingBy { it.family }.eachCount()
        familyCounts.forEach { (family, count) ->
            if (count >= 2) {
                problems.add(
                    context.getString(
                        R.string.rotation_monoculture_detected,
                        family.toLocalizedString(context)
                    )
                )
            }
        }
        
        // Detect bad successions
        if (recentHistory.size >= 2) {
            val current = recentHistory[0].family
            val previous = recentHistory[1].family
            
            val familiesToAvoid = CropRotationHelper.getFamiliesToAvoid(previous)
            if (current in familiesToAvoid) {
                problems.add(
                    context.getString(
                        R.string.rotation_bad_succession,
                        previous.toLocalizedString(context),
                        current.toLocalizedString(context)
                    )
                )
            }
        }
        
        return problems
    }
    
    /**
     * Determine the most significant plant family for rotation advice
     * when multiple families are present in the plot history
     */
    private fun determineMostSignificantFamily(analysis: PlotRotationHistory): PlantFamily {
        if (analysis.plantingHistory.isEmpty()) return PlantFamily.OTHER
        
        // Get the most recent year's plantings
        val mostRecentYear = analysis.plantingHistory.first().yearsSinceNow
        val mostRecentPlantings = analysis.plantingHistory.filter { 
            it.yearsSinceNow == mostRecentYear 
        }
        
        // Count families in the most recent plantings
        val familyCounts = mostRecentPlantings.groupBy { it.family }
            .mapValues { (_, plantings) -> plantings.size }
        
        // Remove OTHER family from consideration if there are other families
        val validFamilies = if (familyCounts.size > 1) {
            familyCounts.filterKeys { it != PlantFamily.OTHER }
        } else {
            familyCounts
        }
        
        if (validFamilies.isEmpty()) return PlantFamily.OTHER
        
        // If only one family, return it
        if (validFamilies.size == 1) {
            return validFamilies.keys.first()
        }
        
        // Multiple families: prioritize by rotation impact
        val prioritizedFamilies = listOf(
            PlantFamily.SOLANACEAE,    // High impact on soil - most important for rotation
            PlantFamily.BRASSICACEAE,  // Heavy feeders - important to rotate
            PlantFamily.CUCURBITACEAE, // Heavy feeders - important to rotate
            PlantFamily.CHENOPODIACEAE, // Heavy feeders - important to rotate  
            PlantFamily.POACEAE,       // Grasses - important for soil structure
            PlantFamily.FABACEAE,      // Nitrogen fixers - beneficial but less critical
            PlantFamily.AMARANTHACEAE, // Pseudo-cereals - moderate impact
            PlantFamily.POLYGONACEAE,  // Buckwheats - moderate impact
            PlantFamily.APIACEAE,      // Light feeders - less impact
            PlantFamily.ALLIUM,        // Soil improvers - less impact
            PlantFamily.LAMIACEAE,     // Aromatics - beneficial but less critical
            PlantFamily.ROSACEAE,      // Fruits - less critical for rotation
            PlantFamily.ASTERACEAE     // Light feeders - least impact
        )
        
        // Return the highest priority family that's present
        for (family in prioritizedFamilies) {
            if (family in validFamilies.keys) {
                return family
            }
        }
        
        // Fallback: return the family with the most plantings
        return validFamilies.maxByOrNull { it.value }?.key ?: PlantFamily.OTHER
    }
    
    /**
     * Extract all plant families from activity description by finding all matches
     * with known plant names in PlantFamily definitions
     * Returns a list of (plantName, family) pairs for multi-crop activities
     */
    private fun extractPlantFamiliesFromDescription(description: String): List<Pair<String, PlantFamily>> {
        val foundPlants = mutableListOf<Pair<String, PlantFamily>>()
        
        // Find all known plant names within the description using word boundary matching
        PlantFamily.entries.forEach { family ->
            if (family != PlantFamily.OTHER) { // Skip OTHER family
                family.plantNames.forEach { plantName ->
                    if (isPlantNameInDescription(description, plantName)) {
                        // Use the centralized getPlantFamily function to verify
                        val detectedFamily = PlantFamily.getPlantFamily(plantName)
                        if (detectedFamily != PlantFamily.OTHER) {
                            foundPlants.add(Pair(plantName, detectedFamily))
                        }
                    }
                }
            }
        }
        
        // Remove duplicates (same family found multiple times)
        val uniqueFamilies = foundPlants.groupBy { it.second }
            .map { (_, matches) -> matches.first() } // Take first match for each family
        
        // If multiple plants found, prioritize by family importance for rotation
        if (uniqueFamilies.size > 1) {
            val prioritizedFamilies = listOf(
                PlantFamily.SOLANACEAE,    // High impact on soil
                PlantFamily.BRASSICACEAE,  // Heavy feeders
                PlantFamily.CUCURBITACEAE, // Heavy feeders
                PlantFamily.CHENOPODIACEAE, // Heavy feeders
                PlantFamily.POACEAE,       // Grasses - important for soil structure
                PlantFamily.FABACEAE,      // Nitrogen fixers
                PlantFamily.AMARANTHACEAE, // Pseudo-cereals
                PlantFamily.POLYGONACEAE,  // Buckwheats
                PlantFamily.APIACEAE,      // Light feeders
                PlantFamily.ALLIUM,        // Soil improvers
                PlantFamily.LAMIACEAE,     // Aromatics
                PlantFamily.ROSACEAE,      // Fruits
                PlantFamily.ASTERACEAE     // Light feeders
            )
            
            // Sort by family priority and take the most important one
            val sortedPlants = uniqueFamilies.sortedBy { (_, family) ->
                val index = prioritizedFamilies.indexOf(family)
                if (index == -1) Int.MAX_VALUE else index
            }
            
            return listOf(sortedPlants.first())
        }
        
        // If no match found, return original description with OTHER family
        return uniqueFamilies.ifEmpty {
            listOf(Pair(description, PlantFamily.OTHER))
        }
    }
    
    /**
     * Check if a plant name is present in the description using improved matching
     * Supports word boundaries, plural forms, and common variations
     */
    private fun isPlantNameInDescription(description: String, plantName: String): Boolean {
        val normalizedDesc = description.lowercase().trim()
        val normalizedPlant = plantName.lowercase().trim()
        
        // Direct word boundary match
        val wordBoundaryPattern = "\\b${Regex.escape(normalizedPlant)}s?\\b".toRegex()
        if (wordBoundaryPattern.containsMatchIn(normalizedDesc)) {
            return true
        }
        
        // Handle compound words (like "pomme de terre")
        if (normalizedPlant.contains(" ")) {
            // For compound names, check if all words are present nearby
            val words = normalizedPlant.split(" ")
            var lastIndex = -1
            var allWordsFound = true
            
            for (word in words) {
                val wordPattern = "\\b${Regex.escape(word)}s?\\b".toRegex()
                val match = wordPattern.find(normalizedDesc, lastIndex + 1)
                if (match != null) {
                    lastIndex = match.range.last
                } else {
                    allWordsFound = false
                    break
                }
            }
            
            if (allWordsFound) {
                return true
            }
        }
        
        // Handle common variations and abbreviations
        val variations = getPlantNameVariations(normalizedPlant)
        return variations.any { variation ->
            val variationPattern = "\\b${Regex.escape(variation)}s?\\b".toRegex()
            variationPattern.containsMatchIn(normalizedDesc)
        }
    }
    
    /**
     * Get common variations and abbreviations for plant names in all supported languages
     */
    private fun getPlantNameVariations(plantName: String): List<String> {
        return when (plantName.lowercase()) {
            "tomate" -> listOf("tomate", "tomates", "tomato", "tomatoes", "pomodoro", "pomodori", "tomate") // ES/PT: tomate
            "tomato" -> listOf("tomato", "tomatoes", "tomate", "tomates", "pomodoro", "pomodori")
            "pomodoro" -> listOf("pomodoro", "pomodori", "tomate", "tomates", "tomato", "tomatoes")

            "poivron" -> listOf("poivron", "poivrons", "pepper", "peppers", "peperone", "peperoni", "paprika", "pimiento", "pimientos", "pimentão", "pimentões") // ES: pimiento, PT: pimentão
            "pepper" -> listOf("pepper", "peppers", "poivron", "poivrons", "peperone", "peperoni", "paprika", "pimiento", "pimientos", "pimentão", "pimentões")
            "peperone" -> listOf("peperone", "peperoni", "poivron", "poivrons", "pepper", "peppers", "paprika", "pimiento", "pimientos", "pimentão", "pimentões")
            "paprika" -> listOf("paprika", "poivron", "poivrons", "pepper", "peppers", "peperone", "peperoni", "pimiento", "pimientos", "pimentão", "pimentões")
            "pimiento" -> listOf("pimiento", "pimientos", "poivron", "poivrons", "pepper", "peppers", "peperone", "peperoni", "paprika", "pimentão", "pimentões")
            "pimentão" -> listOf("pimentão", "pimentões", "poivron", "poivrons", "pepper", "peppers", "peperone", "peperoni", "paprika", "pimiento", "pimientos")

            "aubergine" -> listOf("aubergine", "aubergines", "eggplant", "eggplants", "melanzana", "melanzane", "berenjena", "berenjenas", "berinjela", "berinjelas") // ES: berenjena, PT: berinjela
            "eggplant" -> listOf("eggplant", "eggplants", "aubergine", "aubergines", "melanzana", "melanzane", "berenjena", "berenjenas", "berinjela", "berinjelas")
            "melanzana" -> listOf("melanzana", "melanzane", "aubergine", "aubergines", "eggplant", "eggplants", "berenjena", "berenjenas", "berinjela", "berinjelas")
            "berenjena" -> listOf("berenjena", "berenjenas", "aubergine", "aubergines", "eggplant", "eggplants", "melanzana", "melanzane", "berinjela", "berinjelas")
            "berinjela" -> listOf("berinjela", "berinjelas", "aubergine", "aubergines", "eggplant", "eggplants", "melanzana", "melanzane", "berenjena", "berenjenas")

            "pomme de terre" -> listOf("pomme de terre", "pommes de terre", "potato", "potatoes", "patata", "patate", "kartoffel", "kartoffeln", "papa", "papas", "batata", "batatas") // ES: papa/patata, PT: batata
            "potato" -> listOf("potato", "potatoes", "pomme de terre", "pommes de terre", "patata", "patate", "kartoffel", "kartoffeln", "papa", "papas", "batata", "batatas")
            "patata" -> listOf("patata", "patate", "pomme de terre", "pommes de terre", "potato", "potatoes", "kartoffel", "kartoffeln", "papa", "papas", "batata", "batatas")
            "kartoffel" -> listOf("kartoffel", "kartoffeln", "pomme de terre", "pommes de terre", "potato", "potatoes", "patata", "patate", "papa", "papas", "batata", "batatas")
            "papa" -> listOf("papa", "papas", "pomme de terre", "pommes de terre", "potato", "potatoes", "patata", "patate", "kartoffel", "kartoffeln", "batata", "batatas")
            "batata" -> listOf("batata", "batatas", "pomme de terre", "pommes de terre", "potato", "potatoes", "patata", "patate", "kartoffel", "kartoffeln", "papa", "papas")

            "chou" -> listOf("chou", "choux", "cabbage", "cabbages", "cavolo", "cavoli", "kohl", "col", "coles", "repolho", "repolhos") // ES: col, PT: repolho
            "cabbage" -> listOf("cabbage", "cabbages", "chou", "choux", "cavolo", "cavoli", "kohl", "col", "coles", "repolho", "repolhos")
            "cavolo" -> listOf("cavolo", "cavoli", "chou", "choux", "cabbage", "cabbages", "kohl", "col", "coles", "repolho", "repolhos")
            "kohl" -> listOf("kohl", "chou", "choux", "cabbage", "cabbages", "cavolo", "cavoli", "col", "coles", "repolho", "repolhos")
            "col" -> listOf("col", "coles", "chou", "choux", "cabbage", "cabbages", "cavolo", "cavoli", "kohl", "repolho", "repolhos")
            "repolho" -> listOf("repolho", "repolhos", "chou", "choux", "cabbage", "cabbages", "cavolo", "cavoli", "kohl", "col", "coles")

            "radis" -> listOf("radis", "radish", "radishes", "ravanello", "ravanelli", "radieschen", "rábano", "rábanos", "rabanete", "rabanetes") // ES: rábano, PT: rabanete
            "radish" -> listOf("radish", "radishes", "radis", "ravanello", "ravanelli", "radieschen", "rábano", "rábanos", "rabanete", "rabanetes")
            "ravanello" -> listOf("ravanello", "ravanelli", "radis", "radish", "radishes", "radieschen", "rábano", "rábanos", "rabanete", "rabanetes")
            "radieschen" -> listOf("radieschen", "radis", "radish", "radishes", "ravanello", "ravanelli", "rábano", "rábanos", "rabanete", "rabanetes")
            "rábano" -> listOf("rábano", "rábanos", "radis", "radish", "radishes", "ravanello", "ravanelli", "radieschen", "rabanete", "rabanetes")
            "rabanete" -> listOf("rabanete", "rabanetes", "radis", "radish", "radishes", "ravanello", "ravanelli", "radieschen", "rábano", "rábanos")

            "carotte" -> listOf("carotte", "carottes", "carrot", "carrots", "carota", "carote", "karotte", "karotten", "zanahoria", "zanahorias", "cenoura", "cenouras") // ES: zanahoria, PT: cenoura
            "carrot" -> listOf("carrot", "carrots", "carotte", "carottes", "carota", "carote", "karotte", "karotten", "zanahoria", "zanahorias", "cenoura", "cenouras")
            "carota" -> listOf("carota", "carote", "carotte", "carottes", "carrot", "carrots", "karotte", "karotten", "zanahoria", "zanahorias", "cenoura", "cenouras")
            "karotte" -> listOf("karotte", "karotten", "carotte", "carottes", "carrot", "carrots", "carota", "carote", "zanahoria", "zanahorias", "cenoura", "cenouras")
            "zanahoria" -> listOf("zanahoria", "zanahorias", "carotte", "carottes", "carrot", "carrots", "carota", "carote", "karotte", "karotten", "cenoura", "cenouras")
            "cenoura" -> listOf("cenoura", "cenouras", "carotte", "carottes", "carrot", "carrots", "carota", "carote", "karotte", "karotten", "zanahoria", "zanahorias")

            "haricot" -> listOf("haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "bohne", "bohnen", "judía", "judías", "alubia", "alubias", "feijão", "feijões") // ES: judía/alubia, PT: feijão
            "bean" -> listOf("bean", "beans", "haricot", "haricots", "fagiolo", "fagioli", "bohne", "bohnen", "judía", "judías", "alubia", "alubias", "feijão", "feijões")
            "fagiolo" -> listOf("fagiolo", "fagioli", "haricot", "haricots", "bean", "beans", "bohne", "bohnen", "judía", "judías", "alubia", "alubias", "feijão", "feijões")
            "bohne" -> listOf("bohne", "bohnen", "haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "judía", "judías", "alubia", "alubias", "feijão", "feijões")
            "judía" -> listOf("judía", "judías", "haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "bohne", "bohnen", "alubia", "alubias", "feijão", "feijões")
            "alubia" -> listOf("alubia", "alubias", "haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "bohne", "bohnen", "judía", "judías", "feijão", "feijões")
            "feijão" -> listOf("feijão", "feijões", "haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "bohne", "bohnen", "judía", "judías", "alubia", "alubias")

            "petit pois" -> listOf("petit pois", "petits pois", "pois", "pea", "peas", "pisello", "piselli", "erbse", "erbsen", "guisante", "guisantes", "ervilha", "ervilhas") // ES: guisante, PT: ervilha
            "pea" -> listOf("pea", "peas", "petit pois", "petits pois", "pois", "pisello", "piselli", "erbse", "erbsen", "guisante", "guisantes", "ervilha", "ervilhas")
            "pisello" -> listOf("pisello", "piselli", "petit pois", "petits pois", "pois", "pea", "peas", "erbse", "erbsen", "guisante", "guisantes", "ervilha", "ervilhas")
            "erbse" -> listOf("erbse", "erbsen", "petit pois", "petits pois", "pois", "pea", "peas", "pisello", "piselli", "guisante", "guisantes", "ervilha", "ervilhas")
            "guisante" -> listOf("guisante", "guisantes", "petit pois", "petits pois", "pois", "pea", "peas", "pisello", "piselli", "erbse", "erbsen", "ervilha", "ervilhas")
            "ervilha" -> listOf("ervilha", "ervilhas", "petit pois", "petits pois", "pois", "pea", "peas", "pisello", "piselli", "erbse", "erbsen", "guisante", "guisantes")

            "courgette" -> listOf("courgette", "courgettes", "zucchini", "zucchinis", "zucchina", "zucchine", "calabacín", "calabacines", "abobrinha", "abobrinhas") // ES: calabacín, PT: abobrinha
            "zucchini" -> listOf("zucchini", "zucchinis", "courgette", "courgettes", "zucchina", "zucchine", "calabacín", "calabacines", "abobrinha", "abobrinhas")
            "zucchina" -> listOf("zucchina", "zucchine", "courgette", "courgettes", "zucchini", "zucchinis", "calabacín", "calabacines", "abobrinha", "abobrinhas")
            "calabacín" -> listOf("calabacín", "calabacines", "courgette", "courgettes", "zucchini", "zucchinis", "zucchina", "zucchine", "abobrinha", "abobrinhas")
            "abobrinha" -> listOf("abobrinha", "abobrinhas", "courgette", "courgettes", "zucchini", "zucchinis", "zucchina", "zucchine", "calabacín", "calabacines")

            "concombre" -> listOf("concombre", "concombres", "cucumber", "cucumbers", "cetriolo", "cetrioli", "gurke", "gurken", "pepino", "pepinos") // ES/PT: pepino
            "cucumber" -> listOf("cucumber", "cucumbers", "concombre", "concombres", "cetriolo", "cetrioli", "gurke", "gurken", "pepino", "pepinos")
            "cetriolo" -> listOf("cetriolo", "cetrioli", "concombre", "concombres", "cucumber", "cucumbers", "gurke", "gurken", "pepino", "pepinos")
            "gurke" -> listOf("gurke", "gurken", "concombre", "concombres", "cucumber", "cucumbers", "cetrioli", "cetrioli", "pepino", "pepinos")
            "pepino" -> listOf("pepino", "pepinos", "concombre", "concombres", "cucumber", "cucumbers", "cetriolo", "cetrioli", "gurke", "gurken")

            "pastèque" -> listOf("pastèque", "pastèques", "watermelon", "watermelons", "anguria", "angurie", "wassermelone", "wassermelonen", "sandía", "sandías", "melancia", "melancias") // ES: sandía, PT: melancia
            "watermelon" -> listOf("watermelon", "watermelons", "pastèque", "pastèques", "anguria", "angurie", "wassermelone", "wassermelonen", "sandía", "sandías", "melancia", "melancias")
            "anguria" -> listOf("anguria", "angurie", "pastèque", "pastèques", "watermelon", "watermelons", "wassermelone", "wassermelonen", "sandía", "sandías", "melancia", "melancias")
            "wassermelone" -> listOf("wassermelone", "wassermelonen", "pastèque", "pastèques", "watermelon", "watermelons", "anguria", "angurie", "sandía", "sandías", "melancia", "melancias")
            "sandía" -> listOf("sandía", "sandías", "pastèque", "pastèques", "watermelon", "watermelons", "anguria", "angurie", "wassermelone", "wassermelonen", "melancia", "melancias")
            "melancia" -> listOf("melancia", "melancias", "pastèque", "pastèques", "watermelon", "watermelons", "anguria", "angurie", "wassermelone", "wassermelonen", "sandía", "sandías")

            "laitue" -> listOf("laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "lattuga", "lattughe", "salat", "lechuga", "lechugas", "alface", "alfaces") // ES: lechuga, PT: alface
            "lettuce" -> listOf("lettuce", "lettuces", "laitue", "laitues", "salade", "salades", "lattuga", "lattughe", "salat", "lechuga", "lechugas", "alface", "alfaces")
            "lattuga" -> listOf("lattuga", "lattughe", "laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "salat", "lechuga", "lechugas", "alface", "alfaces")
            "salat" -> listOf("salat", "laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "lattuga", "lattughe", "lechuga", "lechugas", "alface", "alfaces")
            "lechuga" -> listOf("lechuga", "lechugas", "laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "lattuga", "lattughe", "salat", "alface", "alfaces")
            "alface" -> listOf("alface", "alfaces", "laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "lattuga", "lattughe", "salat", "lechuga", "lechugas")

            "épinard" -> listOf("épinard", "épinards", "spinach", "spinaci", "spinat", "espinaca", "espinacas", "espinafre", "espinafres") // ES: espinaca, PT: espinafre
            "spinach" -> listOf("spinach", "épinard", "épinards", "spinaci", "spinat", "espinaca", "espinacas", "espinafre", "espinafres")
            "spinaci" -> listOf("spinaci", "épinard", "épinards", "spinach", "spinat", "espinaca", "espinacas", "espinafre", "espinafres")
            "spinat" -> listOf("spinat", "épinard", "épinards", "spinach", "spinaci", "espinaca", "espinacas", "espinafre", "espinafres")
            "espinaca" -> listOf("espinaca", "espinacas", "épinard", "épinards", "spinach", "spinaci", "spinat", "espinafre", "espinafres")
            "espinafre" -> listOf("espinafre", "espinafres", "épinard", "épinards", "spinach", "spinaci", "spinat", "espinaca", "espinacas")

            "oignon" -> listOf("oignon", "oignons", "onion", "onions", "cipolla", "cipolle", "zwiebel", "zwiebeln", "cebolla", "cebollas", "cebola", "cebolas") // ES: cebolla, PT: cebola
            "onion" -> listOf("onion", "onions", "oignon", "oignons", "cipolla", "cipolle", "zwiebel", "zwiebeln", "cebolla", "cebollas", "cebola", "cebolas")
            "cipolla" -> listOf("cipolla", "cipolle", "oignon", "oignons", "onion", "onions", "zwiebel", "zwiebeln", "cebolla", "cebollas", "cebola", "cebolas")
            "zwiebel" -> listOf("zwiebel", "zwiebeln", "oignon", "oignons", "onion", "onions", "cipolla", "cipolle", "cebolla", "cebollas", "cebola", "cebolas")
            "cebolla" -> listOf("cebolla", "cebollas", "oignon", "oignons", "onion", "onions", "cipolla", "cipolle", "zwiebel", "zwiebeln", "cebola", "cebolas")
            "cebola" -> listOf("cebola", "cebolas", "oignon", "oignons", "onion", "onions", "cipolla", "cipolle", "zwiebel", "zwiebeln", "cebolla", "cebollas")

            "ail" -> listOf("ail", "garlic", "aglio", "knoblauch", "ajo", "alho") // ES: ajo, PT: alho
            "garlic" -> listOf("garlic", "ail", "aglio", "knoblauch", "ajo", "alho")
            "aglio" -> listOf("aglio", "ail", "garlic", "knoblauch", "ajo", "alho")
            "knoblauch" -> listOf("knoblauch", "ail", "garlic", "aglio", "ajo", "alho")
            "ajo" -> listOf("ajo", "ail", "garlic", "aglio", "knoblauch", "alho")
            "alho" -> listOf("alho", "ail", "garlic", "aglio", "knoblauch", "ajo")

            else -> listOf(plantName) // Return the original name if no variations defined
        }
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