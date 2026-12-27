package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.toLocalizedString
import kotlinx.coroutines.flow.first
import java.time.LocalDate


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

        // Semis, plantations, récoltes… : les retards d'abord
        advice.addAll(getPeriodAdvice(today))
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
        val holdBack = seedsHeldBackByFrost(today)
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

    private class CardTexts(val todoTitle: Int, val todoDesc: Int, val doneTitle: Int, val doneDesc: Int)

    private val cardTexts = mapOf(
        AdviceType.SOWING to CardTexts(
            R.string.advice_sowing_pending_title_grouped, R.string.advice_sowing_pending_desc_grouped,
            R.string.advice_sowing_completed_title_grouped, R.string.advice_sowing_completed_desc_grouped
        ),
        AdviceType.PLANTING to CardTexts(
            R.string.advice_planting_pending_title_grouped, R.string.advice_planting_pending_desc_grouped,
            R.string.advice_planting_completed_title_grouped, R.string.advice_planting_completed_desc_grouped
        ),
        AdviceType.FLOWERING to CardTexts(
            R.string.advice_flowering_pending_title_grouped, R.string.advice_flowering_pending_desc_grouped,
            R.string.advice_flowering_observed_title_grouped, R.string.advice_flowering_observed_desc_grouped
        ),
        AdviceType.HARVEST to CardTexts(
            R.string.advice_harvest_pending_title_grouped, R.string.advice_harvest_pending_desc_grouped,
            R.string.advice_harvest_recent_title_grouped, R.string.advice_harvest_recent_desc_grouped
        ),
        AdviceType.PRUNING to CardTexts(
            R.string.advice_pruning_pending_title_grouped, R.string.advice_pruning_pending_desc_grouped,
            R.string.advice_pruning_recent_title_grouped, R.string.advice_pruning_recent_desc_grouped
        ),
        AdviceType.MULTIPLICATION to CardTexts(
            R.string.advice_multiplication_pending_title_grouped, R.string.advice_multiplication_pending_desc_grouped,
            R.string.advice_multiplication_recent_title_grouped, R.string.advice_multiplication_recent_desc_grouped
        )
    )

    private class PlantTask(val plant: PlantInfo, val type: AdviceType, val task: PeriodTasks.Task)

    /**
     * Semis, plantations, floraisons, récoltes, tailles et multiplications de la période en cours
     * (voir [PeriodTasks]). Chaque plante n'est que dans une carte par type de tâche : en retard,
     * à faire ou faite.
     */
    private suspend fun getPeriodAdvice(today: LocalDate): List<AdviceItem> {
        val tasks = (seedTasks(today) + perennialTasks(today)).sortedBy { it.plant.getDisplayName() }

        val late = tasks.filter { it.task.state == PeriodTasks.State.LATE }
            .sortedBy { it.task.periodEnd }
            .map { lateAdvice(it) }
        val cards = cardTexts.flatMap { (type, texts) ->
            fun card(state: PeriodTasks.State, title: Int, desc: Int, priority: AdvicePriority): AdviceItem? {
                val plants = tasks.filter { it.type == type && it.task.state == state }.map { it.plant }.distinct()
                return if (plants.isEmpty()) null else AdviceItem(
                    title = context.getString(title),
                    description = context.getString(desc),
                    priority = priority,
                    type = type,
                    plants = plants,
                    isGroupedPlantActivity = true
                )
            }
            listOfNotNull(
                card(PeriodTasks.State.TODO, texts.todoTitle, texts.todoDesc, AdvicePriority.HIGH),
                card(PeriodTasks.State.DONE, texts.doneTitle, texts.doneDesc, AdvicePriority.LOW)
            )
        }
        return late + cards
    }

    private fun lateAdvice(late: PlantTask): AdviceItem {
        val action = context.getString(
            when (late.type) {
                AdviceType.SOWING -> R.string.assistant_tab_sowing
                AdviceType.PLANTING -> R.string.assistant_tab_planting
                AdviceType.PRUNING -> R.string.assistant_tab_pruning
                else -> R.string.assistant_tab_multiplication
            }
        ).lowercase()
        val plantLabel = PlantProblemText.plantLabel(late.plant.name, late.plant.variety)
        return AdviceItem(
            title = "$plantLabel — $action ${context.getString(R.string.assistant_overdue_suffix)}",
            description = context.getString(
                R.string.assistant_overdue_desc, action, PlantProblemText.dayAndMonth(late.task.periodEnd)
            ),
            priority = AdvicePriority.HIGH,
            type = late.type,
            plants = listOf(late.plant),
            isOverdue = true
        )
    }

    private suspend fun seedTasks(today: LocalDate): List<PlantTask> {
        val activities = gardenActivityDao.getAllActivities().first().associateBy { it.id }
        val activitiesBySeed = activityPlantAssociationDao.getAllActivitySeedAssociations().first()
            .groupBy({ it.seedId }, { activities[it.activityId] })
        // Ne pas conseiller de planter ce que l'alerte de gel dit de retenir
        val heldBackIds = seedsHeldBackByFrost(today).map { it.id }.toSet()

        return seedRepository.getAllSeeds().first().flatMap { seed ->
            val done = activitiesBySeed[seed.id].orEmpty().filterNotNull()
            fun periods(type: PeriodType) =
                seed.periods.filter { it.type == type }.map { PeriodTasks.Period(it.startDate, it.endDate) }
            val sowings = done.filter { it.typeKey == ActivityType.SOWING.storageKey }
                .map { PeriodTasks.Sowing(DateUtils.millisToLocalDate(it.date), onPlot = it.gardenPlotId != null) }
            val plantings = done.datesOf(ActivityType.PLANTING)

            val plant = PlantInfo(seed.name, seed.variety)
            listOfNotNull(
                PeriodTasks.task(periods(PeriodType.SOWING), sowings.map { it.date }, today)
                    ?.let { PlantTask(plant, AdviceType.SOWING, it) },
                PeriodTasks.planting(
                    periods(PeriodType.PLANTING), periods(PeriodType.SOWING).isNotEmpty(), sowings, plantings, today
                )?.takeIf { it.state == PeriodTasks.State.DONE || seed.id !in heldBackIds }
                    ?.let { PlantTask(plant, AdviceType.PLANTING, it) },
                PeriodTasks.harvest(
                    periods(PeriodType.HARVEST), sowings.map { it.date } + plantings,
                    done.datesOf(ActivityType.HARVEST), today
                )?.let { PlantTask(plant, AdviceType.HARVEST, it) }
            )
        }
    }

    private suspend fun perennialTasks(today: LocalDate): List<PlantTask> {
        val activities = gardenActivityDao.getAllActivities().first().associateBy { it.id }
        val activitiesByPerennial = activityPlantAssociationDao.getAllActivityPerennialAssociations().first()
            .groupBy({ it.perennialId }, { activities[it.activityId] })

        return perennialRepository.getAllPerennials().first().flatMap { perennial ->
            val done = activitiesByPerennial[perennial.id].orEmpty().filterNotNull()
            fun periods(type: PeriodType) =
                perennial.periods.filter { it.type == type }.map { PeriodTasks.Period(it.startDate, it.endDate) }
            val plant = PlantInfo(perennial.name, perennial.variety)

            val flowering = PeriodTasks.task(periods(PeriodType.FLOWERING), done.datesOf(ActivityType.FLOWERING), today)
                // Une floraison s'observe : elle n'est jamais en retard
                ?.let { if (it.state == PeriodTasks.State.LATE) it.copy(state = PeriodTasks.State.TODO) else it }
            listOfNotNull(
                flowering?.let { PlantTask(plant, AdviceType.FLOWERING, it) },
                PeriodTasks.harvest(periods(PeriodType.HARVEST), null, done.datesOf(ActivityType.HARVEST), today)
                    ?.let { PlantTask(plant, AdviceType.HARVEST, it) },
                PeriodTasks.task(periods(PeriodType.PRUNING), done.datesOf(ActivityType.PRUNING), today)
                    ?.let { PlantTask(plant, AdviceType.PRUNING, it) },
                PeriodTasks.task(periods(PeriodType.MULTIPLICATION), done.datesOf(ActivityType.MULTIPLICATION), today)
                    ?.let { PlantTask(plant, AdviceType.MULTIPLICATION, it) }
            )
        }
    }

    private fun List<GardenActivity>.datesOf(type: ActivityType): List<LocalDate> =
        filter { it.typeKey == type.storageKey }.map { DateUtils.millisToLocalDate(it.date) }

    private suspend fun seedsHeldBackByFrost(today: LocalDate): List<Seed> {
        val frost = settingsManager.frostSettings.first()?.dates ?: return emptyList()
        return FrostAdvice.plantsToHoldBack(seedRepository.getAllSeeds().first(), frost, today)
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
        val plantNames = rawPlantNames.map { companionPlantingService.normalizePlantName(it) }.distinct()
        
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
