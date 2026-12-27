package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.constants.SeedStockLevel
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
        val isOverdue: Boolean = false,
        /** Activité que l'on peut noter en touchant une plante de la carte. */
        val action: ActivityType? = null
    )
    
    data class PlantInfo(
        val name: String,
        val variety: String? = null,
        /** Plante du jardinier : sa fiche peut s'ouvrir depuis la carte. */
        val seedId: Int? = null,
        val perennialId: Int? = null,
        /** Date de début d'une tâche à venir. */
        val startsOn: String? = null
    ) {
        val hasSheet: Boolean get() = seedId != null || perennialId != null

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
        advice.addAll(getCompanionPlantingAdvice(today))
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
        fun plantInfos(list: List<Seed>) = list.map { PlantInfo(it.name, it.variety, seedId = it.id) }.sortedBy { it.getDisplayName() }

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

    private class PlantTask(
        val plant: PlantInfo,
        val type: AdviceType,
        val task: PeriodTasks.Task,
        /** Graines épuisées : à racheter avant de pouvoir le faire. */
        val outOfStock: Boolean = false
    )

    /**
     * Semis, plantations, floraisons, récoltes, tailles et multiplications de la période en cours
     * (voir [PeriodTasks]). Chaque plante n'est que dans une carte par type de tâche : en retard,
     * à faire, à racheter, à venir ou faite. Seul ce qui se termine bientôt est en priorité haute.
     */
    private suspend fun getPeriodAdvice(today: LocalDate): List<AdviceItem> {
        val (toBuy, tasks) = (seedTasks(today) + perennialTasks(today))
            .sortedBy { it.plant.getDisplayName() }
            .partition { it.outOfStock }

        fun card(
            type: AdviceType, from: List<PlantTask>, title: Int, desc: Int, priority: AdvicePriority,
            canRecord: Boolean = true
        ): AdviceItem? {
            val plants = from.filter { it.type == type }.map { it.plant }.distinctBy { it.getDisplayName() }
            return if (plants.isEmpty()) null else AdviceItem(
                title = context.getString(title),
                description = context.getString(desc),
                priority = priority,
                type = type,
                plants = plants,
                isGroupedPlantActivity = true,
                action = if (canRecord) type.toActivityType() else null
            )
        }

        val byState = tasks.groupBy { it.task.state }
        val (harvestsEnding, late) = byState[PeriodTasks.State.LATE].orEmpty().partition { it.type == AdviceType.HARVEST }
        val upcoming = byState[PeriodTasks.State.UPCOMING].orEmpty().sortedBy { it.task.period.start }.map {
            PlantTask(it.plant.copy(startsOn = PlantProblemText.dayAndMonth(it.task.period.start)), it.type, it.task)
        }
        val cards = cardTexts.flatMap { (type, texts) ->
            listOfNotNull(
                card(
                    type, byState[PeriodTasks.State.TODO].orEmpty(), texts.todoTitle, texts.todoDesc,
                    // Une floraison s'observe, rien ne presse
                    if (type == AdviceType.FLOWERING) AdvicePriority.LOW else AdvicePriority.MEDIUM
                ),
                card(type, toBuy, R.string.advice_out_of_stock_title, R.string.advice_out_of_stock_desc, AdvicePriority.MEDIUM, canRecord = false),
                card(type, upcoming, R.string.advice_upcoming_title, R.string.advice_upcoming_desc, AdvicePriority.LOW),
                card(type, byState[PeriodTasks.State.DONE].orEmpty(), texts.doneTitle, texts.doneDesc, AdvicePriority.LOW)
            )
        }
        return late.sortedBy { it.task.period.end }.map { lateAdvice(it) } +
            listOfNotNull(
                card(
                    AdviceType.HARVEST, harvestsEnding,
                    R.string.advice_harvest_ending_title, R.string.advice_harvest_ending_desc, AdvicePriority.HIGH
                )
            ) + cards
    }

    private fun AdviceType.toActivityType(): ActivityType? = when (this) {
        AdviceType.SOWING -> ActivityType.SOWING
        AdviceType.PLANTING -> ActivityType.PLANTING
        AdviceType.FLOWERING -> ActivityType.FLOWERING
        AdviceType.HARVEST -> ActivityType.HARVEST
        AdviceType.PRUNING -> ActivityType.PRUNING
        AdviceType.MULTIPLICATION -> ActivityType.MULTIPLICATION
        AdviceType.COMPANION_PLANTING, AdviceType.ROTATION, AdviceType.PROBLEMS -> null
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
                R.string.assistant_overdue_desc, action, PlantProblemText.dayAndMonth(late.task.period.end)
            ),
            priority = AdvicePriority.HIGH,
            type = late.type,
            plants = listOf(late.plant),
            isOverdue = true,
            action = late.type.toActivityType()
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
                .filter { DateUtils.millisToLocalDate(it.date) <= today }
            fun periods(type: PeriodType) =
                seed.periods.filter { it.type == type }.map { PeriodTasks.Period(it.startDate, it.endDate) }
            val sowings = done.filter { it.typeKey == ActivityType.SOWING.storageKey }
                .map { PeriodTasks.Sowing(DateUtils.millisToLocalDate(it.date), onPlot = it.gardenPlotId != null) }
            val plantings = done.datesOf(ActivityType.PLANTING)

            val plant = PlantInfo(seed.name, seed.variety, seedId = seed.id)
            val canBeSown = periods(PeriodType.SOWING).isNotEmpty()
            val isEmpty = seed.stockLevelKey == SeedStockLevel.EMPTY.storageKey
            fun outOfStock(task: PeriodTasks.Task) = isEmpty && task.state != PeriodTasks.State.DONE
            fun task(type: PeriodType, taskAt: (List<PeriodTasks.Period>, LocalDate) -> PeriodTasks.Task?) =
                periods(type).let { PeriodTasks.withUpcoming(it, today) { date -> taskAt(it, date) } }

            listOfNotNull(
                task(PeriodType.SOWING) { periods, date -> PeriodTasks.task(periods, sowings.map { it.date }, date) }
                    ?.let { PlantTask(plant, AdviceType.SOWING, it, outOfStock(it)) },
                task(PeriodType.PLANTING) { periods, date ->
                    PeriodTasks.planting(periods, canBeSown, sowings, plantings, date)
                }?.takeIf { it.state == PeriodTasks.State.DONE || seed.id !in heldBackIds }
                    // Un semis déjà levé se plante même si le sachet est vide
                    ?.let { PlantTask(plant, AdviceType.PLANTING, it, !canBeSown && outOfStock(it)) },
                task(PeriodType.HARVEST) { periods, date ->
                    PeriodTasks.harvest(periods, sowings.map { it.date } + plantings, done.datesOf(ActivityType.HARVEST), date)
                }?.let { PlantTask(plant, AdviceType.HARVEST, it) }
            )
        }
    }

    private suspend fun perennialTasks(today: LocalDate): List<PlantTask> {
        val activities = gardenActivityDao.getAllActivities().first().associateBy { it.id }
        val activitiesByPerennial = activityPlantAssociationDao.getAllActivityPerennialAssociations().first()
            .groupBy({ it.perennialId }, { activities[it.activityId] })

        return perennialRepository.getAllPerennials().first().flatMap { perennial ->
            val done = activitiesByPerennial[perennial.id].orEmpty().filterNotNull()
                .filter { DateUtils.millisToLocalDate(it.date) <= today }
            fun periods(type: PeriodType) =
                perennial.periods.filter { it.type == type }.map { PeriodTasks.Period(it.startDate, it.endDate) }
            val plant = PlantInfo(perennial.name, perennial.variety, perennialId = perennial.id)

            fun task(type: PeriodType, activityType: ActivityType) = periods(type).let {
                PeriodTasks.withUpcoming(it, today) { date -> PeriodTasks.task(it, done.datesOf(activityType), date) }
            }

            val flowering = task(PeriodType.FLOWERING, ActivityType.FLOWERING)
                // Une floraison s'observe : elle n'est jamais en retard
                ?.let { if (it.state == PeriodTasks.State.LATE) it.copy(state = PeriodTasks.State.TODO) else it }
            val harvest = periods(PeriodType.HARVEST).let {
                PeriodTasks.withUpcoming(it, today) { date ->
                    PeriodTasks.harvest(it, null, done.datesOf(ActivityType.HARVEST), date)
                }
            }
            listOfNotNull(
                flowering?.let { PlantTask(plant, AdviceType.FLOWERING, it) },
                harvest?.let { PlantTask(plant, AdviceType.HARVEST, it) },
                task(PeriodType.PRUNING, ActivityType.PRUNING)?.let { PlantTask(plant, AdviceType.PRUNING, it) },
                task(PeriodType.MULTIPLICATION, ActivityType.MULTIPLICATION)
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
        val perennialsByPlot = perennialPlacementsByPlot(plots)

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
                perennialActivities.isNotEmpty() || perennialsByPlot[plot.id].orEmpty().isNotEmpty()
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

        val labels = plotLabels(shown.map { it.plot }, plans)
        return shown
            .sortedWith(
                compareBy<PlotAnalysis> { it.analysis.status == PlotRotation.Status.OCCUPIED } // libres d'abord
                    .thenBy { !it.analysis.hasProblem }
                    .thenBy { it.plot.name }
            )
            .map { (plot, analysis, _) ->
                AdviceItem(
                    title = labels.getValue(plot.id),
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

    /** Vivaces dessinées dans chaque parcelle. Elles sont toutes rattachées à la première parcelle
     *  du plan, où qu'elles soient posées : seule leur position dit où elles se trouvent. */
    private suspend fun perennialPlacementsByPlot(plots: List<GardenPlot>): Map<Int, List<PlantPlacement>> {
        val planIdByPlot = plots.associate { it.id to it.gardenPlanId }
        val placements = plantPlacementDao.getAllPlacements().first().filter { it.perennialId != null && !it.completed }
        return plots.associate { plot ->
            plot.id to placements.filter {
                planIdByPlot[it.gardenPlotId] == plot.gardenPlanId && PlotRotation.isInside(plot, it.xPosition, it.yPosition)
            }
        }
    }

    /** Nom de chaque parcelle, suivi de celui de son plan quand il y en a plusieurs. */
    private fun plotLabels(plots: List<GardenPlot>, plans: Map<Int, GardenPlan>): Map<Int, String> {
        val severalPlans = plots.map { it.gardenPlanId }.distinct().size > 1
        return plots.associate { plot ->
            val planName = plans[plot.gardenPlanId]?.name
            plot.id to if (severalPlans && planName != null) "${plot.name} – $planName" else plot.name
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
     * Associations : entre les plantes en place dans une même parcelle, ou à défaut entre toutes
     * les plantes du jardinier.
     */
    private suspend fun getCompanionPlantingAdvice(today: LocalDate): List<AdviceItem> =
        getPlotCompanionAdvice(today) ?: getGeneralCompanionAdvice()

    /** Null si aucune parcelle ne contient de plante connue. */
    private suspend fun getPlotCompanionAdvice(today: LocalDate): List<AdviceItem>? {
        val plots = gardenPlotDao.getAllPlots().first()
        val plans = gardenPlanDao.getAllGardenPlans().first().associateBy { it.id }
        val seedNames = seedRepository.getAllSeeds().first().associate { it.id to it.name }
        val perennialNames = perennialRepository.getAllPerennials().first().associate { it.id to it.name }
        val seedsByActivity = activityPlantAssociationDao.getAllActivitySeedAssociations().first()
            .groupBy({ it.activityId }, { seedNames[it.seedId] })
        val perennialsByActivity = activityPlantAssociationDao.getAllActivityPerennialAssociations().first()
            .groupBy({ it.activityId }, { perennialNames[it.perennialId] })
        val perennialsByPlot = perennialPlacementsByPlot(plots)

        // En place : comme sur le plan, tant que la culture n'est pas marquée terminée. Les vivaces
        // restent, une annuelle oubliée ne compte plus au bout d'un an
        val activitiesByPlot = gardenRepository.getCropActivitiesOnPlots()
            .filter { activity ->
                val date = DateUtils.millisToLocalDate(activity.date)
                !activity.isCompleted && date <= today &&
                    (date > today.minusYears(1) || activity.id in perennialsByActivity)
            }
            .groupBy { it.gardenPlotId?.toInt() }

        val owned = (seedNames.values + perennialNames.values).map { CompanionPlantNames.normalize(it) }.toSet()
        val analyses = plots.mapNotNull { plot ->
            val activities = activitiesByPlot[plot.id].orEmpty()
            // Copie de plan sans culture : ses vivaces sont celles du plan d'origine
            if (activities.isEmpty() && plans[plot.gardenPlanId]?.isDefault != true) return@mapNotNull null
            val names = activities.flatMap { activity ->
                (seedsByActivity[activity.id].orEmpty() + perennialsByActivity[activity.id].orEmpty())
                    .filterNotNull().ifEmpty { listOf(activity.description) }
            } + perennialsByPlot[plot.id].orEmpty().mapNotNull { perennialNames[it.perennialId] }
            val inPlace = names.map { CompanionPlantNames.normalize(it) }.filter { PlotCompanions.isKnown(it) }.toSet()
            if (inPlace.isEmpty()) null else plot to PlotCompanions.analyze(inPlace, owned)
        }.sortedBy { it.first.name }
        if (analyses.isEmpty()) return null

        val labels = plotLabels(analyses.map { it.first }, plans)
        fun card(title: Int, desc: Int, priority: AdvicePriority, details: (PlotCompanions.Analysis) -> String): AdviceItem? {
            val rows = analyses.map { (plot, analysis) -> PlantInfo(labels.getValue(plot.id), details(analysis)) }
                .filter { !it.variety.isNullOrEmpty() }
            return if (rows.isEmpty()) null else AdviceItem(
                title = context.getString(title),
                description = context.getString(desc),
                priority = priority,
                type = AdviceType.COMPANION_PLANTING,
                plants = rows,
                isGroupedPlantActivity = true
            )
        }
        fun pairs(list: List<PlotCompanions.Pair>) = list.joinToString("\n") {
            "${companionPlantingService.translatePlant(it.first)} + ${companionPlantingService.translatePlant(it.second)}"
        }
        return listOfNotNull(
            card(R.string.advice_companion_bad_title_grouped, R.string.advice_companion_bad_plot_desc, AdvicePriority.HIGH) {
                pairs(it.bad)
            },
            card(R.string.advice_companion_suggestions_title_grouped, R.string.advice_companion_suggestions_plot_desc, AdvicePriority.LOW) {
                it.suggestions.take(4).joinToString(", ") { name -> companionPlantingService.translatePlant(name) }
            },
            card(R.string.advice_companion_good_title_grouped, R.string.advice_companion_good_plot_desc, AdvicePriority.LOW) {
                pairs(it.good)
            }
        )
    }

    private suspend fun getGeneralCompanionAdvice(): List<AdviceItem> {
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
                    priority = AdvicePriority.MEDIUM,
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
        
        // La première carte dit comment obtenir des conseils sur les vrais voisinages
        return advice.mapIndexed { index, item ->
            if (index == 0) item.copy(description = context.getString(R.string.advice_companion_general_desc)) else item
        }
    }
}
