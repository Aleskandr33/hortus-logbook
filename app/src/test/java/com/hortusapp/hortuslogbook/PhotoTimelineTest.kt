package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.PhotoTimeline.Subject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Frise photo (phase 10.6).
 */
class PhotoTimelineTest {

    private val zone = ZoneId.of("Europe/Paris")

    private fun note(
        id: Int, year: Int, month: Int, day: Int, photo: String? = "p$id.jpg",
        seeds: List<Int> = emptyList(), perennials: List<Int> = emptyList(), plot: Int? = null
    ) = Note(
        id = id, title = "Note $id", content = "",
        date = LocalDateTime.of(year, month, day, 10, 0).atZone(zone).toInstant().toEpochMilli(),
        photoPath = photo, seedIds = seeds, perennialIds = perennials, gardenPlotId = plot
    )

    private val notes = listOf(
        note(1, 2025, 6, 10, seeds = listOf(7)),
        note(2, 2026, 6, 2, seeds = listOf(7, 8), plot = 3),
        note(3, 2026, 8, 20, seeds = listOf(7)),
        note(4, 2026, 6, 25, seeds = listOf(7), photo = null),   // sans photo : ignorée
        note(5, 2026, 5, 1, seeds = listOf(8)),                  // autre plante
        note(6, 2024, 6, 15, perennials = listOf(7), plot = 3)   // vivace n° 7, pas la graine n° 7
    )

    @Test
    fun entries_onlyNotesWithPhotoConcerningTheSubject() {
        assertEquals(listOf(1, 2, 3), PhotoTimeline.entries(notes, Subject.OfSeed(7)).map { it.noteId })
        assertEquals(listOf(6), PhotoTimeline.entries(notes, Subject.OfPerennial(7)).map { it.noteId })
        assertEquals(listOf(6, 2), PhotoTimeline.entries(notes, Subject.OfPlot(3)).map { it.noteId })
    }

    @Test
    fun byYear_mostRecentYearFirst_photosInDateOrder() {
        val rows = PhotoTimeline.byYear(PhotoTimeline.entries(notes, Subject.OfSeed(7)), zone = zone)
        assertEquals(listOf(2026, 2025), rows.map { it.year })
        assertEquals(listOf(2, 3), rows[0].entries.map { it.noteId })
    }

    @Test
    fun byYear_withMonth_comparesTheSamePeriodAcrossYears() {
        val entries = PhotoTimeline.entries(notes, Subject.OfSeed(7))
        assertEquals(listOf(6, 8), PhotoTimeline.monthsWithPhotos(entries, zone))
        val june = PhotoTimeline.byYear(entries, month = 6, zone = zone)
        assertEquals(listOf(2026 to listOf(2), 2025 to listOf(1)), june.map { it.year to it.entries.map { e -> e.noteId } })
    }

    @Test
    fun idListConverter_roundTripAndToleratesBadValues() {
        val converters = Converters()
        assertEquals(listOf(3, 12), converters.toIdList(converters.fromIdList(listOf(3, 12))))
        assertEquals(emptyList<Int>(), converters.toIdList("[]"))
        assertEquals(emptyList<Int>(), converters.toIdList("pas du json"))
    }
}
