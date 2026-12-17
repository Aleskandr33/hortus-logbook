package com.hortusapp.hortuslogbook

import java.time.Instant
import java.time.ZoneId

/**
 * Frise photo (phase 10.6) : photos des notes rattachées à une plante ou à une parcelle.
 */
object PhotoTimeline {

    /** Ce dont on affiche la frise. */
    sealed class Subject {
        data class OfSeed(val id: Int) : Subject()
        data class OfPerennial(val id: Int) : Subject()
        data class OfPlot(val id: Int) : Subject()
    }

    data class Entry(val noteId: Int, val date: Long, val photoPath: String, val title: String)

    data class YearRow(val year: Int, val entries: List<Entry>)

    fun concerns(note: Note, subject: Subject): Boolean = when (subject) {
        is Subject.OfSeed -> subject.id in note.seedIds
        is Subject.OfPerennial -> subject.id in note.perennialIds
        is Subject.OfPlot -> note.gardenPlotId == subject.id
    }

    /** Notes avec photo qui concernent [subject], de la plus ancienne à la plus récente. */
    fun entries(notes: List<Note>, subject: Subject): List<Entry> =
        notes.filter { !it.photoPath.isNullOrBlank() && concerns(it, subject) }
            .map { Entry(it.id, it.date, it.photoPath!!, it.title) }
            .sortedBy { it.date }

    private fun month(entry: Entry, zone: ZoneId) = Instant.ofEpochMilli(entry.date).atZone(zone).monthValue
    private fun year(entry: Entry, zone: ZoneId) = Instant.ofEpochMilli(entry.date).atZone(zone).year

    /** Mois (1-12) qui ont au moins une photo, toutes années confondues. */
    fun monthsWithPhotos(entries: List<Entry>, zone: ZoneId = ZoneId.systemDefault()): List<Int> =
        entries.map { month(it, zone) }.distinct().sorted()

    /**
     * Une ligne par année, la plus récente en haut ; dans une ligne, photos dans l'ordre chronologique.
     * Avec [month], seules les photos de ce mois sont gardées : les lignes se comparent alors
     * d'une année à l'autre à la même période.
     */
    fun byYear(entries: List<Entry>, month: Int? = null, zone: ZoneId = ZoneId.systemDefault()): List<YearRow> =
        entries.filter { month == null || month(it, zone) == month }
            .groupBy { year(it, zone) }
            .map { (year, list) -> YearRow(year, list.sortedBy { it.date }) }
            .sortedByDescending { it.year }
}
