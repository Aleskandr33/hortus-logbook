package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.PhotoTimeline.Subject
import com.hortusapp.hortuslogbook.constants.PlantProblemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Journal des maladies et ravageurs (phase 10.5) : problèmes récurrents et alerte.
 */
class PlantProblemStatsTest {

    private val zone = ZoneId.of("Europe/Paris")

    private fun problem(
        key: PlantProblemType, date: LocalDate, seeds: List<Int> = emptyList(),
        plot: Int? = null, custom: String? = null
    ) = PlantProblem(
        problemKey = key.storageKey, customName = custom,
        date = date.atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
        seedIds = seeds, gardenPlotId = plot
    )

    private val history = listOf(
        // Mildiou sur la tomate (graine 1) trois étés de suite, parcelle 5 les deux dernières années
        problem(PlantProblemType.DOWNY_MILDEW, LocalDate.of(2023, 7, 20), seeds = listOf(1)),
        problem(PlantProblemType.DOWNY_MILDEW, LocalDate.of(2024, 7, 28), seeds = listOf(1), plot = 5),
        problem(PlantProblemType.DOWNY_MILDEW, LocalDate.of(2024, 8, 15), seeds = listOf(1)), // même année : ignoré
        problem(PlantProblemType.DOWNY_MILDEW, LocalDate.of(2025, 7, 25), seeds = listOf(1), plot = 5),
        // Pucerons une seule année : pas récurrent
        problem(PlantProblemType.APHIDS, LocalDate.of(2025, 5, 2), seeds = listOf(1)),
        // Saisie libre, casse différente : même problème
        problem(PlantProblemType.OTHER, LocalDate.of(2024, 6, 1), seeds = listOf(2), custom = "Mouche du chou"),
        problem(PlantProblemType.OTHER, LocalDate.of(2025, 6, 3), seeds = listOf(2), custom = " mouche du CHOU ")
    )

    @Test
    fun recurrences_sameProblemOnSameSubjectAtLeastTwoYears() {
        val recurrences = PlantProblemStats.recurrences(history, zone)
        val bySubject = recurrences.associate { (it.problem.type to it.subject) to it.years }

        assertEquals(listOf(2023, 2024, 2025), bySubject[PlantProblemType.DOWNY_MILDEW to Subject.OfSeed(1)])
        assertEquals(listOf(2024, 2025), bySubject[PlantProblemType.DOWNY_MILDEW to Subject.OfPlot(5)])
        assertEquals(listOf(2024, 2025), bySubject[PlantProblemType.OTHER to Subject.OfSeed(2)])
        assertTrue(recurrences.none { it.problem.type == PlantProblemType.APHIDS })
        // La plus fréquente en premier
        assertEquals(3, recurrences.first().years.size)
    }

    @Test
    fun recurrence_typicalDateIsTheMedianOfTheFirstObservationOfEachYear() {
        val tomato = PlantProblemStats.recurrences(history, zone)
            .single { it.problem.type == PlantProblemType.DOWNY_MILDEW && it.subject == Subject.OfSeed(1) }
        // 20/07, 28/07, 25/07 -> médiane 25 juillet
        assertEquals(LocalDate.of(2026, 7, 25), tomato.nextTypicalDate(LocalDate.of(2026, 7, 1)))
        // Passée cette année : l'an prochain
        assertEquals(LocalDate.of(2027, 7, 25), tomato.nextTypicalDate(LocalDate.of(2026, 8, 1)))
    }

    @Test
    fun upcoming_withinThreeWeeks_andNotAlreadySeenThisYear() {
        val inTime = PlantProblemStats.upcoming(history, LocalDate.of(2026, 7, 10), zone)
        assertEquals(
            setOf(Subject.OfSeed(1), Subject.OfPlot(5)),
            inTime.filter { it.problem.type == PlantProblemType.DOWNY_MILDEW }.map { it.subject }.toSet()
        )
        // Trop tôt
        assertTrue(PlantProblemStats.upcoming(history, LocalDate.of(2026, 6, 20), zone)
            .none { it.problem.type == PlantProblemType.DOWNY_MILDEW })
        // Déjà noté cette année sur la tomate : plus d'alerte pour elle, toujours pour la parcelle
        val seenThisYear = history + problem(PlantProblemType.DOWNY_MILDEW, LocalDate.of(2026, 7, 5), seeds = listOf(1))
        assertEquals(
            listOf<Subject>(Subject.OfPlot(5)),
            PlantProblemStats.upcoming(seenThisYear, LocalDate.of(2026, 7, 10), zone)
                .filter { it.problem.type == PlantProblemType.DOWNY_MILDEW }.map { it.subject }
        )
    }

    @Test
    fun unknownKey_fromANewerBackup_isTreatedAsFreeText() {
        assertEquals(PlantProblemType.OTHER, PlantProblemType.fromStorageKey("SOMETHING_NEW"))
    }
}
