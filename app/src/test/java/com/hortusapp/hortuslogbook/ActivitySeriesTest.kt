package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.ActivityType
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Semis échelonnés (phase 10.3).
 */
class ActivitySeriesTest {

    private val zone = ZoneId.of("Europe/Paris")

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 9) =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun local(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    private val radis = GardenActivity(
        id = 42, typeKey = ActivityType.SOWING.storageKey, date = millis(2027, 3, 14),
        description = "Radis", gardenPlotId = 3, seedsSown = 30,
        isCompleted = true, completedDate = 1L, calendarEventId = 7L, emergenceDate = 2L, emergedCount = 28
    )

    @Test
    fun occurrences_spacedByWeeksAtSameLocalTimeAcrossDst() {
        // Passage à l'heure d'été le 28 mars 2027 : l'heure locale reste 9 h
        val series = ActivitySeries.occurrences(radis, intervalWeeks = 2, count = 4, seriesId = "s", zone = zone)
        assertEquals(
            listOf(
                LocalDateTime.of(2027, 3, 14, 9, 0), LocalDateTime.of(2027, 3, 28, 9, 0),
                LocalDateTime.of(2027, 4, 11, 9, 0), LocalDateTime.of(2027, 4, 25, 9, 0)
            ),
            series.map { local(it.date) }
        )
    }

    @Test
    fun occurrences_areNewPlannedActivitiesOfTheSameSeries() {
        val series = ActivitySeries.occurrences(radis, intervalWeeks = 1, count = 3, seriesId = "s", zone = zone)
        assertEquals(listOf(1, 2, 3), series.map { it.seriesIndex })
        series.forEach {
            assertEquals("s", it.seriesId)
            assertEquals(3, it.seriesSize)
            assertEquals(0L, it.id)
            assertFalse(it.isCompleted)
            assertNull(it.completedDate)
            assertNull(it.calendarEventId)
            assertNull(it.emergenceDate)
            assertNull(it.emergedCount)
            // Ce qui est commun à la série est recopié
            assertEquals("Radis", it.description)
            assertEquals(3L, it.gardenPlotId)
            assertEquals(30, it.seedsSown)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun occurrences_rejectsCountOutOfRange() {
        ActivitySeries.occurrences(radis, intervalWeeks = 2, count = 1)
    }

    @Test
    fun following_onlyLaterNotDoneMembersOfTheSameSeries() {
        fun member(id: Long, day: Int, done: Boolean = false, series: String = "s") = GardenActivity(
            id = id, typeKey = ActivityType.SOWING.storageKey, date = millis(2027, 4, day),
            description = "", isCompleted = done, seriesId = series
        )
        val from = member(2, 10)
        val members = listOf(
            member(1, 3),                 // avant : non
            from,                         // elle-même : non
            member(4, 24),
            member(3, 17, done = true),   // déjà fait : non
            member(5, 10),                // même date : oui
            member(6, 30, series = "x")   // autre série : non
        )
        assertEquals(listOf(5L, 4L), ActivitySeries.following(members, from).map { it.id })
    }

    @Test
    fun applyEdit_keepsDateStateAndEmergenceOfTheFollower() {
        val follower = radis.copy(id = 43, date = millis(2027, 3, 28), isCompleted = false, seriesId = "s", seriesIndex = 2, seriesSize = 4)
        val edited = radis.copy(description = "Radis de 18 jours", gardenPlotId = 5, seedsSown = 40, date = millis(2027, 3, 15))
        val result = ActivitySeries.applyEdit(follower, edited)
        assertEquals("Radis de 18 jours", result.description)
        assertEquals(5L, result.gardenPlotId)
        assertEquals(40, result.seedsSown)
        assertEquals(follower.date, result.date)
        assertEquals(43L, result.id)
        assertEquals(2, result.seriesIndex)
        assertEquals(follower.emergedCount, result.emergedCount)
    }
}
