package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.PeriodType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.MonthDay

/**
 * Dates moyennes de gel et plantes frileuses (phase 10.10).
 */
class FrostDatesTest {

    /** Saisons du 1er juillet au 30 juin, 5 °C partout sauf les jours de gel indiqués. */
    private fun temperatures(firstSeason: Int, seasons: Int, frostDays: List<LocalDate>): Map<LocalDate, Double> {
        val start = LocalDate.of(firstSeason, 7, 1)
        val end = LocalDate.of(firstSeason + seasons, 6, 30)
        val frost = frostDays.toSet()
        return generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }
            .associateWith { if (it in frost) -2.0 else 5.0 }
    }

    @Test
    fun compute_medianOfFirstAndLastFrostOfEachSeason_acrossNewYear() {
        // 3 saisons : premières gelées 20/10, 1/11, 10/11 ; dernières 30/03, 15/04, 25/04
        val data = temperatures(
            2020, 3, listOf(
                LocalDate.of(2020, 10, 20), LocalDate.of(2021, 1, 10), LocalDate.of(2021, 3, 30),
                LocalDate.of(2021, 11, 1), LocalDate.of(2022, 4, 25),
                LocalDate.of(2022, 11, 10), LocalDate.of(2023, 4, 15)
            )
        )
        val dates = FrostDates.compute(data)
        assertEquals(MonthDay.of(4, 15), dates.lastSpringFrost)
        assertEquals(MonthDay.of(11, 1), dates.firstAutumnFrost)
        assertEquals(3, dates.seasons)
        assertEquals(3, dates.seasonsWithFrost)
    }

    @Test
    fun compute_incompleteSeasonsIgnored_andRareFrostGivesNoDate() {
        // Données du 1er janvier : la première demi-saison est ignorée ; gel 1 saison sur 3
        val data = temperatures(2020, 3, listOf(LocalDate.of(2021, 2, 1))) +
            (1..181).associate { LocalDate.of(2020, 1, 1).plusDays(it - 1L) to -5.0 }
        val dates = FrostDates.compute(data)
        assertEquals(3, dates.seasons)
        assertEquals(1, dates.seasonsWithFrost)
        assertNull(dates.lastSpringFrost)
        assertNull(dates.firstAutumnFrost)
    }

    @Test
    fun frostSensitivePlants_inSixLanguages_withHardyExceptions() {
        listOf("Tomate cerise", "Courgettes", "Haricot vert", "Basilic", "Bohnen", "Zucchine", "Pimiento", "Feijão", "Patate douce", "Sweet potato")
            .forEach { assertTrue(it, FrostSensitivePlants.isFrostSensitive(it)) }
        listOf("Fève", "Dicke Bohne", "Pomme de terre", "Batata", "Laitue", "Ail", "Pois")
            .forEach { assertFalse(it, FrostSensitivePlants.isFrostSensitive(it)) }
    }

    private fun seed(name: String, vararg periods: SeedPeriod) =
        Seed(name = name, categoryKey = "VEGETABLE", periods = periods.toList())

    private fun period(type: PeriodType, from: MonthDay, to: MonthDay) =
        SeedPeriod(type, from.atYear(2026), to.atYear(2026))

    @Test
    fun spring_holdBackFrostTenderPlantsWhosePlantingFallsBeforeLastFrost() {
        val frost = FrostDates(lastSpringFrost = MonthDay.of(4, 20), firstAutumnFrost = MonthDay.of(10, 25))
        val tomato = seed("Tomate", period(PeriodType.PLANTING, MonthDay.of(4, 1), MonthDay.of(5, 31)))
        val lateBean = seed("Haricot", period(PeriodType.PLANTING, MonthDay.of(5, 15), MonthDay.of(6, 30)))
        val lettuce = seed("Laitue", period(PeriodType.PLANTING, MonthDay.of(3, 1), MonthDay.of(5, 31)))
        val seeds = listOf(tomato, lateBean, lettuce)

        assertEquals(listOf(tomato), FrostAdvice.plantsToHoldBack(seeds, frost, LocalDate.of(2026, 4, 5)))
        // Trop tôt (plus de 45 jours avant) ou déjà passé : rien
        assertTrue(FrostAdvice.plantsToHoldBack(seeds, frost, LocalDate.of(2026, 2, 20)).isEmpty())
        assertTrue(FrostAdvice.plantsToHoldBack(seeds, frost, LocalDate.of(2026, 4, 21)).isEmpty())

        assertTrue(FrostAdvice.plantingStartsBeforeLastFrost(tomato.periods, frost))
        assertFalse(FrostAdvice.plantingStartsBeforeLastFrost(lateBean.periods, frost))
    }

    @Test
    fun autumn_protectFrostTenderPlantsStillHarvested() {
        val frost = FrostDates(lastSpringFrost = MonthDay.of(4, 20), firstAutumnFrost = MonthDay.of(10, 25))
        val tomato = seed("Tomate", period(PeriodType.HARVEST, MonthDay.of(7, 15), MonthDay.of(10, 31)))
        val leek = seed("Poireau", period(PeriodType.HARVEST, MonthDay.of(9, 1), MonthDay.of(3, 31)))
        assertEquals(listOf(tomato), FrostAdvice.plantsToProtect(listOf(tomato, leek), frost, LocalDate.of(2026, 10, 10)))
        assertTrue(FrostAdvice.plantsToProtect(listOf(tomato), frost, LocalDate.of(2026, 9, 1)).isEmpty())
    }

    @Test
    fun coordinatesAreRoundedToAboutTenKilometres() {
        assertEquals("44.8", OpenMeteoClient.roundCoordinate(44.84124))
        assertEquals("-0.6", OpenMeteoClient.roundCoordinate(-0.58046))
    }
}
