package com.hortusapp.hortuslogbook

import java.util.Locale

/**
 * Formate un badge de comparaison N vs N−1.
 * Retourne "+12%", "−8%" ou null si la comparaison n'est pas possible
 * (pas de données pour l'année précédente, ou division par zéro).
 */
fun formatYearComparison(current: Float, previous: Float?): String? {
    if (previous == null || previous == 0f) return null
    val pct = ((current - previous) / previous) * 100f
    val sign = if (pct >= 0f) "+" else ""
    return String.format(Locale.getDefault(), "${sign}%.0f%%", pct)
}
