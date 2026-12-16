package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.ActivityType
import java.text.NumberFormat

/**
 * Textes du suivi de la germination (carte d'activité et statistiques).
 */
object GerminationText {

    private const val SEPARATOR = " · "

    fun percent(value: Double): String =
        NumberFormat.getPercentInstance().apply { maximumFractionDigits = 0 }.format(value / 100.0)

    /** Résumé d'un semis : levés / semés (taux), délai de levée ; null si rien n'est noté. */
    fun summary(context: Context, activity: GardenActivity): String? {
        if (activity.type != ActivityType.SOWING) return null
        val res = context.resources
        val parts = mutableListOf<String>()
        val sown = activity.seedsSown
        val emerged = activity.emergedCount
        val rate = Germination.ratePercent(activity)

        when {
            emerged != null && rate != null && sown != null ->
                parts += context.getString(R.string.germination_card_rate, emerged, sown, percent(rate))
            emerged != null -> parts += res.getQuantityString(R.plurals.germination_card_emerged, emerged, emerged)
            sown != null -> parts += res.getQuantityString(R.plurals.germination_card_sown, sown, sown)
        }
        Germination.delayDays(activity)?.toInt()?.let { days ->
            parts += res.getQuantityString(R.plurals.germination_card_delay, days, days)
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(SEPARATOR)
    }

    /** Ligne d'une année dans les statistiques : taux, délai moyen, nombre de semis. */
    fun yearLine(context: Context, summary: Germination.YearSummary): String {
        val res = context.resources
        val parts = mutableListOf<String>()
        summary.ratePercent?.let { rate ->
            parts += context.getString(R.string.germination_card_rate, summary.emergedCount, summary.seedsSown, percent(rate))
        }
        summary.averageDelayDays?.let { delay ->
            val days = Math.round(delay).toInt()
            parts += res.getQuantityString(R.plurals.germination_stats_average_delay, days, days)
        }
        parts += res.getQuantityString(R.plurals.germination_stats_sowings, summary.sowingCount, summary.sowingCount)
        return context.getString(R.string.germination_stats_year_format, summary.year, parts.joinToString(SEPARATOR))
    }
}
