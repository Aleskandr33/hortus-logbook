package com.hortusapp.hortuslogbook

import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Semis échelonnés (phase 10.3) : une série d'activités répétées toutes les N semaines.
 */
object ActivitySeries {

    val INTERVAL_WEEKS_RANGE = 1..12
    val COUNT_RANGE = 2..20

    fun newSeriesId(): String = UUID.randomUUID().toString()

    /**
     * Les [count] activités de la série, la première à la date de [first], les suivantes
     * toutes les [intervalWeeks] semaines, à la même heure locale (changement d'heure compris).
     */
    fun occurrences(
        first: GardenActivity,
        intervalWeeks: Int,
        count: Int,
        seriesId: String = newSeriesId(),
        zone: ZoneId = ZoneId.systemDefault()
    ): List<GardenActivity> {
        require(intervalWeeks in INTERVAL_WEEKS_RANGE) { "intervalWeeks: $intervalWeeks" }
        require(count in COUNT_RANGE) { "count: $count" }
        val start = Instant.ofEpochMilli(first.date).atZone(zone)
        return (0 until count).map { i ->
            first.copy(
                id = 0,
                date = start.plusWeeks(i.toLong() * intervalWeeks).toInstant().toEpochMilli(),
                isCompleted = false,
                completedDate = null,
                calendarEventId = null,
                emergenceDate = null,
                emergedCount = null,
                seriesId = seriesId,
                seriesIndex = i + 1,
                seriesSize = count
            )
        }
    }

    /** Activités de la série qui suivent [from] (même date comprise) et ne sont pas encore faites. */
    fun following(members: List<GardenActivity>, from: GardenActivity): List<GardenActivity> =
        members
            .filter { it.id != from.id && it.seriesId == from.seriesId && !it.isCompleted && it.date >= from.date }
            .sortedBy { it.date }

    /**
     * Reporte sur une activité suivante ce qui est commun à la série ; sa date, son état
     * et ses données de levée restent les siens.
     */
    fun applyEdit(follower: GardenActivity, edited: GardenActivity): GardenActivity =
        follower.copy(
            description = edited.description,
            gardenPlotId = edited.gardenPlotId,
            seedsSown = edited.seedsSown
        )
}
