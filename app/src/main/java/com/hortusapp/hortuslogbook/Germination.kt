package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.ActivityType
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Suivi de la germination des semis (phase 10.2) : délai de levée et taux de germination.
 */
object Germination {

    /** Bilan de germination d'une année de semis. */
    data class YearSummary(
        val year: Int,
        val sowingCount: Int,
        val seedsSown: Int,
        val emergedCount: Int,
        val averageDelayDays: Double?
    ) {
        /** Taux de germination en pourcentage, ou null sans graines semées connues. */
        val ratePercent: Double?
            get() = if (seedsSown > 0) emergedCount * 100.0 / seedsSown else null
    }

    private fun localDate(millis: Long, zone: ZoneId) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** Jours entre le semis et la levée, ou null si la levée n'est pas notée (ou incohérente). */
    fun delayDays(activity: GardenActivity, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val emergence = activity.emergenceDate ?: return null
        val days = ChronoUnit.DAYS.between(localDate(activity.date, zone), localDate(emergence, zone))
        return days.takeIf { it >= 0 }
    }

    /** Taux de germination d'un semis (%), ou null si incomplet. */
    fun ratePercent(activity: GardenActivity): Double? {
        val sown = activity.seedsSown?.takeIf { it > 0 } ?: return null
        val emerged = activity.emergedCount ?: return null
        return emerged * 100.0 / sown
    }

    /** Semis dont il reste à noter la levée (graines semées connues, levée non notée). */
    fun awaitsEmergence(activity: GardenActivity): Boolean =
        activity.type == ActivityType.SOWING && activity.seedsSown != null &&
            activity.emergenceDate == null && activity.emergedCount == null

    /**
     * Bilan par année des semis qui ont des données de germination, de la plus récente à la plus ancienne.
     * Le taux ne compte que les semis où graines semées et plants levés sont tous deux connus.
     */
    fun summaryByYear(activities: List<GardenActivity>, zone: ZoneId = ZoneId.systemDefault()): List<YearSummary> =
        activities
            .filter { it.type == ActivityType.SOWING }
            .filter { it.seedsSown != null || it.emergedCount != null || it.emergenceDate != null }
            .groupBy { localDate(it.date, zone).year }
            .map { (year, sowings) ->
                val complete = sowings.filter { (it.seedsSown ?: 0) > 0 && it.emergedCount != null }
                val delays = sowings.mapNotNull { delayDays(it, zone) }
                YearSummary(
                    year = year,
                    sowingCount = sowings.size,
                    seedsSown = complete.sumOf { it.seedsSown ?: 0 },
                    emergedCount = complete.sumOf { it.emergedCount ?: 0 },
                    averageDelayDays = delays.takeIf { it.isNotEmpty() }?.average()
                )
            }
            .sortedByDescending { it.year }
}
