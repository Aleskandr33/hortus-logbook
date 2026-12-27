package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.PlantFamily
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Rotation des cultures d'une parcelle, raisonnée par année de culture.
 *
 * Une plantation ou un semis fait à partir d'octobre compte pour l'année suivante : l'ail planté
 * en novembre 2025 occupe la parcelle en 2026.
 */
object PlotRotation {

    private const val FIRST_MONTH_OF_NEXT_CROP_YEAR = 10

    fun cropYear(date: LocalDate): Int =
        if (date.monthValue >= FIRST_MONTH_OF_NEXT_CROP_YEAR) date.year + 1 else date.year

    /** Une plantation ou un semis en place, avec les familles reconnues (vide si aucune). */
    data class Crop(val date: LocalDate, val families: Set<PlantFamily>)

    enum class Status { NEVER_CULTIVATED, OCCUPIED, FREE }

    /** Famille à ne pas remettre avant [allowedFrom]. */
    data class Waiting(val family: PlantFamily, val allowedFrom: Int)

    /** Famille revenue avant la fin de son délai. */
    data class TooSoon(val family: PlantFamily, val previousYear: Int, val year: Int)

    data class BadSuccession(val previous: PlantFamily, val next: PlantFamily)

    data class Analysis(
        val status: Status,
        /** Dernière année cultivée ; null si la parcelle n'a jamais été cultivée. */
        val lastYear: Int?,
        /** Familles de cette dernière année, par importance pour la rotation. */
        val lastFamilies: List<PlantFamily>,
        /** Au moins une année entière sans culture depuis [lastYear]. */
        val isResting: Boolean,
        val waiting: List<Waiting>,
        val tooSoon: List<TooSoon>,
        val badSuccessions: List<BadSuccession>,
        /** Familles possibles pour la prochaine culture, les plus conseillées d'abord. */
        val suggestedFamilies: List<PlantFamily>
    ) {
        val hasProblem: Boolean get() = tooSoon.isNotEmpty() || badSuccessions.isNotEmpty()
    }

    /** Familles par importance pour la rotation : les plus exigeantes et sensibles d'abord. */
    private val familiesByImportance = listOf(
        PlantFamily.SOLANACEAE, PlantFamily.BRASSICACEAE, PlantFamily.CUCURBITACEAE,
        PlantFamily.CHENOPODIACEAE, PlantFamily.POACEAE, PlantFamily.FABACEAE,
        PlantFamily.AMARANTHACEAE, PlantFamily.POLYGONACEAE, PlantFamily.APIACEAE,
        PlantFamily.ALLIUM, PlantFamily.LAMIACEAE, PlantFamily.ROSACEAE,
        PlantFamily.ASTERACEAE, PlantFamily.OTHER
    )

    /** Nombre d'années conseillé entre deux cultures de la même famille au même endroit. */
    fun returnDelayYears(family: PlantFamily): Int = when (family) {
        PlantFamily.SOLANACEAE, PlantFamily.BRASSICACEAE,
        PlantFamily.ALLIUM, PlantFamily.ROSACEAE -> 4
        PlantFamily.CUCURBITACEAE, PlantFamily.APIACEAE,
        PlantFamily.FABACEAE, PlantFamily.CHENOPODIACEAE -> 3
        PlantFamily.ASTERACEAE, PlantFamily.POACEAE, PlantFamily.AMARANTHACEAE,
        PlantFamily.LAMIACEAE, PlantFamily.POLYGONACEAE -> 2
        PlantFamily.OTHER -> 0
    }

    /** Un point du plan (cm) est-il dans la parcelle ? La position d'une parcelle est son centre. */
    fun isInside(plot: GardenPlot, x: Float, y: Float): Boolean {
        val angle = Math.toRadians(-plot.rotationDegrees.toDouble())
        val dx = (x - plot.xPosition).toDouble()
        val dy = (y - plot.yPosition).toDouble()
        val localX = dx * cos(angle) - dy * sin(angle)
        val localY = dx * sin(angle) + dy * cos(angle)
        return abs(localX) <= plot.widthCm / 2.0 && abs(localY) <= plot.heightCm / 2.0
    }

    fun analyze(crops: List<Crop>, today: LocalDate): Analysis {
        val currentYear = cropYear(today)
        val familiesByYear = crops
            .filter { !it.date.isAfter(today) } // les cultures prévues ne comptent pas encore
            .groupBy { cropYear(it.date) }
            .mapValues { (_, yearCrops) ->
                val families = yearCrops.flatMap { it.families }.toSet() - PlantFamily.OTHER
                families.ifEmpty { setOf(PlantFamily.OTHER) }
            }
        val lastYear = familiesByYear.keys.maxOrNull()
        val lastFamilies = lastYear?.let { familiesByYear.getValue(it) }.orEmpty()
            .sortedBy { familiesByImportance.indexOf(it) }

        val status = when (lastYear) {
            null -> Status.NEVER_CULTIVATED
            currentYear -> Status.OCCUPIED
            else -> Status.FREE
        }
        // Année de la prochaine culture à conseiller
        val targetYear = if (status == Status.OCCUPIED) currentYear + 1 else currentYear

        val waiting = familiesByImportance.mapNotNull { family ->
            val lastGrown = familiesByYear.filterValues { family in it }.keys.maxOrNull() ?: return@mapNotNull null
            val allowedFrom = lastGrown + returnDelayYears(family)
            if (allowedFrom > targetYear) Waiting(family, allowedFrom) else null
        }

        // Les erreurs ne sont signalées que sur la culture en cours ou celle de l'an dernier
        val checkedYear = lastYear?.takeIf { it >= currentYear - 1 }
        val tooSoon = if (checkedYear == null) emptyList() else lastFamilies.mapNotNull { family ->
            val previous = familiesByYear.filter { (year, families) -> year < checkedYear && family in families }
                .keys.maxOrNull() ?: return@mapNotNull null
            if (checkedYear - previous < returnDelayYears(family)) TooSoon(family, previous, checkedYear) else null
        }
        val badSuccessions = if (checkedYear == null) emptyList() else
            familiesByYear[checkedYear - 1].orEmpty().flatMap { previous ->
                lastFamilies
                    .filter { it != previous && it in CropRotationHelper.getFamiliesToAvoid(previous) }
                    .map { BadSuccession(previous, it) }
            }

        val justBefore = familiesByYear[targetYear - 1].orEmpty()
        val excluded = waiting.map { it.family }.toSet() +
            justBefore.flatMap { CropRotationHelper.getFamiliesToAvoid(it) }
        val best = lastFamilies.ifEmpty { listOf(PlantFamily.OTHER) }
            .flatMap { CropRotationHelper.getBestSuccessionFamilies(it) }

        return Analysis(
            status = status,
            lastYear = lastYear,
            lastFamilies = lastFamilies,
            isResting = lastYear != null && currentYear - lastYear >= 2,
            waiting = waiting,
            tooSoon = tooSoon,
            badSuccessions = badSuccessions,
            suggestedFamilies = (best + familiesByImportance).distinct()
                .filter { it != PlantFamily.OTHER && it !in excluded }
        )
    }
}
