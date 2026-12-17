package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.PhotoTimeline.Subject
import com.hortusapp.hortuslogbook.constants.PlantProblemType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Problèmes récurrents (phase 10.5) : un même problème observé au moins deux années
 * sur la même plante ou la même parcelle, avec la période où il revient d'habitude.
 */
object PlantProblemStats {

    /** Fenêtre de l'alerte de l'assistant : le problème revient dans moins de 3 semaines. */
    const val ALERT_WINDOW_DAYS = 21L

    /**
     * Identité d'un problème : sa clé, ou le nom saisi librement (sans casse ni espaces
     * superflus) pour les problèmes hors liste.
     */
    data class ProblemId(val type: PlantProblemType, val customName: String?) {
        companion object {
            fun of(problem: PlantProblem): ProblemId {
                val type = PlantProblemType.fromStorageKey(problem.problemKey)
                val custom = if (type == PlantProblemType.OTHER) {
                    problem.customName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
                } else null
                return ProblemId(type, custom)
            }
        }
    }

    data class Recurrence(
        val problem: ProblemId,
        /** Nom à afficher pour un problème hors liste (tel que saisi la dernière fois) */
        val displayCustomName: String?,
        val subject: Subject,
        val years: List<Int>,
        /** Jour de l'année (1..366) où le problème apparaît d'habitude : médiane des observations */
        val typicalDayOfYear: Int
    ) {
        /** Prochaine date habituelle, aujourd'hui compris. */
        fun nextTypicalDate(today: LocalDate): LocalDate {
            val thisYear = dayInYear(today.year)
            return if (thisYear.isBefore(today)) dayInYear(today.year + 1) else thisYear
        }

        private fun dayInYear(year: Int): LocalDate =
            LocalDate.ofYearDay(year, typicalDayOfYear.coerceAtMost(LocalDate.of(year, 12, 31).dayOfYear))
    }

    private fun subjectsOf(problem: PlantProblem): List<Subject> =
        problem.seedIds.distinct().map { Subject.OfSeed(it) } +
            problem.perennialIds.distinct().map { Subject.OfPerennial(it) } +
            listOfNotNull(problem.gardenPlotId?.let { Subject.OfPlot(it) })

    /**
     * Problèmes observés au moins [minYears] années différentes sur une même plante ou
     * parcelle, du plus fréquent au moins fréquent.
     */
    fun recurrences(
        problems: List<PlantProblem>,
        zone: ZoneId = ZoneId.systemDefault(),
        minYears: Int = 2
    ): List<Recurrence> {
        data class Observation(val problem: PlantProblem, val date: LocalDate)

        val groups = mutableMapOf<Pair<ProblemId, Subject>, MutableList<Observation>>()
        problems.forEach { problem ->
            val id = ProblemId.of(problem)
            if (id.type == PlantProblemType.OTHER && id.customName == null) return@forEach
            val date = Instant.ofEpochMilli(problem.date).atZone(zone).toLocalDate()
            subjectsOf(problem).forEach { subject ->
                groups.getOrPut(id to subject) { mutableListOf() } += Observation(problem, date)
            }
        }

        return groups.mapNotNull { (key, observations) ->
            // Une observation par année : la première de l'année
            val firstByYear = observations.groupBy { it.date.year }
                .mapValues { (_, list) -> list.minBy { it.date } }
            if (firstByYear.size < minYears) return@mapNotNull null
            val days = firstByYear.values.map { it.date.dayOfYear }.sorted()
            Recurrence(
                problem = key.first,
                displayCustomName = observations.maxBy { it.date }.problem.customName?.trim(),
                subject = key.second,
                years = firstByYear.keys.sorted(),
                typicalDayOfYear = days[(days.size - 1) / 2]
            )
        }.sortedWith(compareByDescending<Recurrence> { it.years.size }.thenBy { it.typicalDayOfYear })
    }

    /**
     * Récurrences dont la date habituelle tombe dans les [windowDays] prochains jours,
     * de la plus proche à la plus lointaine. Un problème déjà noté cette année pour la
     * même plante ou parcelle ne déclenche plus d'alerte.
     */
    fun upcoming(
        problems: List<PlantProblem>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
        windowDays: Long = ALERT_WINDOW_DAYS
    ): List<Recurrence> {
        val alreadySeenThisYear = problems
            .filter { Instant.ofEpochMilli(it.date).atZone(zone).year == today.year }
            .flatMap { problem -> subjectsOf(problem).map { ProblemId.of(problem) to it } }
            .toSet()
        return recurrences(problems, zone)
            .filter { (it.problem to it.subject) !in alreadySeenThisYear }
            .filter { ChronoUnit.DAYS.between(today, it.nextTypicalDate(today)) in 0..windowDays }
            .sortedBy { it.nextTypicalDate(today) }
    }
}
