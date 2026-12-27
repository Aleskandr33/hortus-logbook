package com.hortusapp.hortuslogbook

import java.time.LocalDate

/**
 * Où en est une plante dans sa période de semis, plantation, récolte, taille… : à faire, bientôt
 * trop tard ou fait. Une tâche est faite si elle a été notée pendant la période en cours.
 */
object PeriodTasks {

    enum class State { TODO, LATE, DONE }

    /** Période annuelle : seuls le jour et le mois comptent, elle peut chevaucher le 1er janvier. */
    data class Period(val start: LocalDate, val end: LocalDate)

    data class Task(val state: State, val periodEnd: LocalDate)

    data class Sowing(val date: LocalDate, val onPlot: Boolean)

    /** Une activité notée un peu avant le début de la période compte pour cette période. */
    private const val EARLY_DAYS = 15L

    /** En retard : dans les 15 derniers jours, et pas avant 15 jours pour une période courte. */
    private const val LAST_DAYS = 15L

    /** Au-delà, un semis n'est plus considéré comme attendant sa plantation. */
    private const val NURSERY_MONTHS = 9L

    private const val HARVEST_PAUSE_MONTHS = 1L

    /** Période en cours, avec ses dates réelles ; la dernière à finir s'il y en a plusieurs. */
    fun current(periods: List<Period>, today: LocalDate): Period? =
        periods.flatMap { period ->
            listOf(today.year - 1, today.year).map { year ->
                val start = period.start.withYear(year)
                val end = period.end.withYear(year)
                Period(start, if (end < start) period.end.withYear(year + 1) else end)
            }
        }.filter { today in it.start..it.end }.maxByOrNull { it.end }

    private fun pending(period: Period, today: LocalDate): Task {
        val late = today >= period.start.plusDays(LAST_DAYS) && today > period.end.minusDays(LAST_DAYS)
        return Task(if (late) State.LATE else State.TODO, period.end)
    }

    private fun isDone(period: Period, dates: List<LocalDate>, today: LocalDate): Boolean =
        dates.any { it <= today && it >= period.start.minusDays(EARLY_DAYS) }

    /** Semis, floraison, taille ou multiplication ; null hors période. */
    fun task(periods: List<Period>, doneDates: List<LocalDate>, today: LocalDate): Task? {
        val period = current(periods, today) ?: return null
        return if (isDone(period, doneDates, today)) Task(State.DONE, period.end) else pending(period, today)
    }

    /**
     * Plantation : à faire pour un semis qui n'est pas en place et n'a pas encore été planté, ou
     * pour une plante qui ne se sème pas (ail, pomme de terre…). Null s'il n'y a rien à planter.
     */
    fun planting(
        periods: List<Period>, canBeSown: Boolean, sowings: List<Sowing>, plantings: List<LocalDate>, today: LocalDate
    ): Task? {
        val period = current(periods, today) ?: return null
        val waitingSowing = sowings
            .filter { !it.onPlot && it.date <= today && it.date >= today.minusMonths(NURSERY_MONTHS) }
            .maxOfOrNull { it.date }
        val lastPlanting = plantings.filter { it <= today }.maxOrNull()
        return when {
            waitingSowing != null && (lastPlanting == null || lastPlanting < waitingSowing) -> pending(period, today)
            isDone(period, plantings, today) -> Task(State.DONE, period.end)
            !canBeSown && sowings.none { it.onPlot && it.date <= today && it.date >= period.start.minusDays(EARLY_DAYS) } ->
                pending(period, today)
            else -> null
        }
    }

    /**
     * Récolte. [cropDates] : semis et plantations d'une annuelle, null pour une vivace. Une culture
     * concerne cette récolte si elle a commencé après le début de la récolte précédente.
     * [State.LATE] : la période de récolte se termine bientôt.
     */
    fun harvest(
        periods: List<Period>, cropDates: List<LocalDate>?, harvests: List<LocalDate>, today: LocalDate
    ): Task? {
        val period = current(periods, today) ?: return null
        if (cropDates != null && cropDates.none { it <= today && it > period.start.minusYears(1) }) return null
        val recent = harvests.any { it <= today && it >= today.minusMonths(HARVEST_PAUSE_MONTHS) }
        return if (recent) Task(State.DONE, period.end) else pending(period, today)
    }
}
