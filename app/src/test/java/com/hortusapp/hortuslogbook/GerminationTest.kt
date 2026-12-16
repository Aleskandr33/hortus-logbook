package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.ActivityType
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Suivi de la germination des semis (phase 10.2).
 */
class GerminationTest {

    private val zone = ZoneId.of("Europe/Paris")

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 12) =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun sowing(
        date: Long,
        sown: Int? = null,
        emergence: Long? = null,
        emerged: Int? = null,
        type: ActivityType = ActivityType.SOWING
    ) = GardenActivity(
        typeKey = type.storageKey, date = date, description = "",
        seedsSown = sown, emergenceDate = emergence, emergedCount = emerged
    )

    @Test
    fun delayDays_countsCalendarDaysWhateverTheHour() {
        // Semé tard le soir, levé tôt le matin : 7 jours de calendrier
        val activity = sowing(millis(2026, 3, 1, 23), emergence = millis(2026, 3, 8, 6))
        assertEquals(7L, Germination.delayDays(activity, zone))
        assertEquals(0L, Germination.delayDays(sowing(millis(2026, 3, 1), emergence = millis(2026, 3, 1, 20)), zone))
    }

    @Test
    fun delayDays_nullWithoutEmergenceOrBeforeSowing() {
        assertNull(Germination.delayDays(sowing(millis(2026, 3, 1)), zone))
        assertNull(Germination.delayDays(sowing(millis(2026, 3, 10), emergence = millis(2026, 3, 1)), zone))
    }

    @Test
    fun ratePercent_needsSeedsSownAndEmerged() {
        assertEquals(90.0, Germination.ratePercent(sowing(0, sown = 20, emerged = 18))!!, 0.001)
        assertNull(Germination.ratePercent(sowing(0, sown = 20)))
        assertNull(Germination.ratePercent(sowing(0, emerged = 18)))
        assertNull(Germination.ratePercent(sowing(0, sown = 0, emerged = 0)))
    }

    @Test
    fun awaitsEmergence_onlySowingsWithSeedsAndNoEmergence() {
        assertTrue(Germination.awaitsEmergence(sowing(0, sown = 20)))
        assertFalse(Germination.awaitsEmergence(sowing(0, sown = 20, emerged = 18)))
        assertFalse(Germination.awaitsEmergence(sowing(0, sown = 20, emergence = 1)))
        assertFalse("Sans graines semées notées", Germination.awaitsEmergence(sowing(0)))
        assertFalse(Germination.awaitsEmergence(sowing(0, sown = 20, type = ActivityType.PLANTING)))
    }

    @Test
    fun summaryByYear_groupsSowingsAndIgnoresIncompleteRates() {
        val activities = listOf(
            sowing(millis(2025, 4, 1), sown = 10, emergence = millis(2025, 4, 9), emerged = 5),
            sowing(millis(2026, 3, 1), sown = 20, emergence = millis(2026, 3, 8), emerged = 18),
            sowing(millis(2026, 4, 1), sown = 30, emergence = millis(2026, 4, 6), emerged = 27),
            // Levée notée sans comptage : compte pour le délai, pas pour le taux
            sowing(millis(2026, 5, 1), sown = 50, emergence = millis(2026, 5, 4)),
            // Semis sans aucune donnée de germination : ignoré
            sowing(millis(2026, 6, 1)),
            // Pas un semis : ignoré
            sowing(millis(2026, 6, 1), sown = 5, emerged = 5, type = ActivityType.PLANTING)
        )

        val summary = Germination.summaryByYear(activities, zone)
        assertEquals(listOf(2026, 2025), summary.map { it.year })

        val y2026 = summary[0]
        assertEquals(3, y2026.sowingCount)
        assertEquals(50, y2026.seedsSown)
        assertEquals(45, y2026.emergedCount)
        assertEquals(90.0, y2026.ratePercent!!, 0.001)
        assertEquals(5.0, y2026.averageDelayDays!!, 0.001) // (7 + 5 + 3) / 3

        val y2025 = summary[1]
        assertEquals(50.0, y2025.ratePercent!!, 0.001)
        assertEquals(8.0, y2025.averageDelayDays!!, 0.001)
    }
}
