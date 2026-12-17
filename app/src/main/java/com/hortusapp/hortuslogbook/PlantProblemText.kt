package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.PhotoTimeline.Subject
import com.hortusapp.hortuslogbook.constants.PlantProblemType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Textes du journal des maladies et ravageurs, partagés par l'écran et l'assistant. */
object PlantProblemText {

    fun name(context: Context, problem: PlantProblem): String {
        val type = PlantProblemType.fromStorageKey(problem.problemKey)
        return if (type == PlantProblemType.OTHER) {
            problem.customName?.takeIf { it.isNotBlank() } ?: type.toLocalizedString(context)
        } else type.toLocalizedString(context)
    }

    fun name(context: Context, recurrence: PlantProblemStats.Recurrence): String =
        if (recurrence.problem.type == PlantProblemType.OTHER) {
            recurrence.displayCustomName ?: recurrence.problem.type.toLocalizedString(context)
        } else recurrence.problem.type.toLocalizedString(context)

    fun plantLabel(name: String, variety: String?): String =
        variety?.takeIf { it.isNotBlank() }?.let { "$name ($it)" } ?: name

    /** Nom d'une plante ou d'une parcelle ; null si elle a été supprimée. */
    fun subjectName(subject: Subject, seeds: List<Seed>, perennials: List<Perennial>, plots: List<GardenPlot>): String? =
        when (subject) {
            is Subject.OfSeed -> seeds.firstOrNull { it.id == subject.id }?.let { plantLabel(it.name, it.variety) }
            is Subject.OfPerennial -> perennials.firstOrNull { it.id == subject.id }?.let { plantLabel(it.name, it.variety) }
            is Subject.OfPlot -> plots.firstOrNull { it.id == subject.id }?.name
        }

    /** « 25 juillet » : jour et mois, dans la langue de l'appareil. */
    fun dayAndMonth(date: LocalDate): String {
        val locale = Locale.getDefault()
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "d MMMM")
        return date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }
}
