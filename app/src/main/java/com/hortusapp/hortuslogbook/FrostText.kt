package com.hortusapp.hortuslogbook

import android.content.Context
import java.time.MonthDay

/** Textes des dates moyennes de gel (phase 10.10). */
object FrostText {

    /** « 20 avril » (année non bissextile, sans importance pour l'affichage). */
    fun format(day: MonthDay): String = PlantProblemText.dayAndMonth(day.atYear(2001))

    fun summary(context: Context, settings: SettingsManager.FrostSettings?): String {
        if (settings == null) return context.getString(R.string.frost_not_set)
        val dates = settings.dates
        val lines = mutableListOf<String>()
        if (dates.lastSpringFrost == null && dates.firstAutumnFrost == null) {
            lines += context.getString(R.string.frost_rare)
        } else {
            dates.lastSpringFrost?.let { lines += context.getString(R.string.frost_last_spring_value, format(it)) }
            dates.firstAutumnFrost?.let { lines += context.getString(R.string.frost_first_autumn_value, format(it)) }
        }
        lines += if (settings.place != null && dates.seasons > 0) {
            context.getString(R.string.frost_source_computed, settings.place, dates.seasons, dates.seasonsWithFrost)
        } else {
            context.getString(R.string.frost_source_manual)
        }
        return lines.joinToString("\n")
    }
}
