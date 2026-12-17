package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.PeriodType
import java.time.LocalDate
import java.time.MonthDay
import java.time.temporal.ChronoUnit

/**
 * Dates moyennes de gel (phase 10.10).
 *
 * @property lastSpringFrost dernière gelée de printemps, une année sur deux (médiane) ; null si le gel est rare
 * @property firstAutumnFrost première gelée d'automne, une année sur deux (médiane) ; null si le gel est rare
 */
data class FrostDates(
    val lastSpringFrost: MonthDay?,
    val firstAutumnFrost: MonthDay?,
    /** Saisons froides avec au moins une gelée, sur [seasons] analysées (0/0 pour une saisie manuelle) */
    val seasonsWithFrost: Int = 0,
    val seasons: Int = 0
) {
    /** Le jour donné est-il avant la dernière gelée moyenne de son année ? */
    fun isBeforeLastSpringFrost(day: MonthDay): Boolean = lastSpringFrost?.let { day.isBefore(it) } ?: false

    companion object {
        /**
         * Seuil de « gelée au sol » sur la température minimale à 2 m : par nuit claire, il gèle
         * au ras du sol alors que l'air reste à +2 ou +3 °C, et les données Open-Meteo (ERA5)
         * sont lissées sur une maille d'une dizaine de kilomètres. À 0 °C, les dates obtenues
         * sont trop optimistes pour le jardin (début mars à Bordeaux au lieu de début avril).
         */
        const val FROST_THRESHOLD_C = 3.0

        /**
         * Calcule les dates à partir des températures minimales quotidiennes.
         *
         * Les saisons froides vont d'un été à l'autre (1er juillet au 30 juin, ou 1er janvier
         * au 31 décembre dans l'hémisphère sud) ; seules les saisons complètes sont comptées.
         * Pour chacune : première et dernière journée à [FROST_THRESHOLD_C] ou moins. La date retenue est la
         * médiane : une année sur deux, il gèle encore après la dernière gelée moyenne.
         * Si moins d'une saison sur deux connaît le gel, les dates restent null.
         */
        fun compute(minTemperatures: Map<LocalDate, Double>, southernHemisphere: Boolean = false): FrostDates {
            if (minTemperatures.isEmpty()) return FrostDates(null, null)
            val seasonStartMonth = if (southernHemisphere) 1 else 7
            fun seasonStart(date: LocalDate): LocalDate {
                val start = LocalDate.of(date.year, seasonStartMonth, 1)
                return if (date.isBefore(start)) start.minusYears(1) else start
            }

            val firstDay = minTemperatures.keys.min()
            val lastDay = minTemperatures.keys.max()
            val bySeason = minTemperatures.entries.groupBy { seasonStart(it.key) }
                .filterKeys { start -> !start.isBefore(firstDay) && !start.plusYears(1).minusDays(1).isAfter(lastDay) }
            if (bySeason.isEmpty()) return FrostDates(null, null)

            // Décalages en jours depuis le début de la saison, pour une médiane qui traverse le 1er janvier
            val firstOffsets = mutableListOf<Long>()
            val lastOffsets = mutableListOf<Long>()
            bySeason.forEach { (start, days) ->
                val frostDays = days.filter { it.value <= FROST_THRESHOLD_C }.map { it.key }
                if (frostDays.isNotEmpty()) {
                    firstOffsets += ChronoUnit.DAYS.between(start, frostDays.min())
                    lastOffsets += ChronoUnit.DAYS.between(start, frostDays.max())
                }
            }
            val seasons = bySeason.size
            if (firstOffsets.size * 2 < seasons) return FrostDates(null, null, firstOffsets.size, seasons)

            // Saison de référence non bissextile pour revenir à un jour et un mois
            val reference = LocalDate.of(2001, seasonStartMonth, 1)
            fun median(values: List<Long>) = values.sorted()[(values.size - 1) / 2]
            return FrostDates(
                lastSpringFrost = MonthDay.from(reference.plusDays(median(lastOffsets))),
                firstAutumnFrost = MonthDay.from(reference.plusDays(median(firstOffsets))),
                seasonsWithFrost = firstOffsets.size,
                seasons = seasons
            )
        }
    }
}

/**
 * Plantes frileuses (phase 10.10) : à ne pas planter en pleine terre avant la dernière gelée.
 * Reconnues d'après le nom, dans les 6 langues, comme pour la durée de germination.
 */
object FrostSensitivePlants {

    // Noms sans accents, en minuscules ; pluriels simples acceptés
    private val names = listOf(
        "tomate", "tomato", "tomatoes", "pomodoro", "pomodori", "tomatillo",
        "poivron", "piment", "pepper", "chili", "paprika", "pimiento", "pimenton", "peperone", "peperoni", "peperoncino", "pimento", "pimentao", "malagueta",
        "aubergine", "eggplant", "melanzana", "melanzane", "berenjena", "beringela",
        "courgette", "zucchini", "zucchina", "zucchine", "calabacin", "abobrinha", "curgete",
        "courge", "potiron", "citrouille", "potimarron", "butternut", "squash", "pumpkin", "kurbis", "zucca", "calabaza", "abobora",
        "concombre", "cornichon", "cucumber", "gherkin", "gurke", "cetriolo", "cetrioli", "pepino",
        "melon", "melone", "meloni", "melao", "pasteque", "watermelon", "wassermelone", "anguria", "sandia", "melancia",
        "haricot", "bean", "bohne", "fagiolo", "fagioli", "fagiolino", "judia", "alubia", "feijao", "vagem",
        "mais", "corn", "maize", "maiz", "milho",
        "basilic", "basil", "basilikum", "basilico", "albahaca", "manjericao",
        "patate douce", "sweet potato", "susskartoffel", "patata dolce", "batata doce", "boniato",
        "physalis", "alkekenge", "gombo", "okra", "quiabo"
    )

    // Exceptions résistantes au froid dont le nom contient un mot ci-dessus
    private val hardy = listOf(
        "dicke bohne", "puffbohne", "broad bean", "fava bean", "feve", "fava", "fave", "haba",
        "pomme de terre", "potato", "kartoffel", "patata", "batata"
    )

    private fun regex(name: String) = Regex("(^|[^a-z])${Regex.escape(name)}(s|es|x|n|en|i|e)?($|[^a-z])")
    private val sensitivePatterns = names.map { regex(SeedViability.normalize(it)) }
    private val hardyPatterns = hardy.map { regex(SeedViability.normalize(it)) }

    fun isFrostSensitive(plantName: String): Boolean {
        val name = SeedViability.normalize(plantName)
        // « Patate douce » prime sur l'exception « patata » (pomme de terre en espagnol et en italien)
        if (Regex("patate douce|sweet potato|susskartoffel|patata dolce|batata doce").containsMatchIn(name)) return true
        if (hardyPatterns.any { it.containsMatchIn(name) }) return false
        return sensitivePatterns.any { it.containsMatchIn(name) }
    }
}

/**
 * Alertes de gel pour les plantes frileuses (phase 10.10), sans contexte Android.
 */
object FrostAdvice {

    /** Avant la dernière gelée moyenne, prévenir jusqu'à 45 jours à l'avance. */
    const val SPRING_WINDOW_DAYS = 45L

    /** Avant la première gelée moyenne, prévenir 3 semaines à l'avance. */
    const val AUTUMN_WINDOW_DAYS = 21L

    private const val REFERENCE_YEAR = 2001 // non bissextile

    private fun dayOfYear(day: MonthDay) = day.atYear(REFERENCE_YEAR).dayOfYear
    private fun dayOfYear(date: LocalDate) = MonthDay.from(date).atYear(REFERENCE_YEAR).dayOfYear

    /** Jours inclus de la période (jour et mois seulement ; une période peut chevaucher le 1er janvier). */
    private fun covers(period: SeedPeriod, day: Int): Boolean {
        val start = dayOfYear(period.startDate)
        val end = dayOfYear(period.endDate)
        return if (start <= end) day in start..end else day >= start || day <= end
    }

    /** Une période touche-t-elle l'intervalle [from, to] (jours de l'année, from <= to) ? */
    private fun overlaps(period: SeedPeriod, from: Int, to: Int): Boolean =
        (from..to).any { covers(period, it) }

    /** Nombre de jours d'aujourd'hui à la date donnée de cette année (négatif si elle est passée). */
    private fun daysUntil(today: LocalDate, target: MonthDay): Long {
        val thisYear = target.atYear(today.year)
        return java.time.temporal.ChronoUnit.DAYS.between(today, thisYear)
    }

    /**
     * Plantes frileuses dont la plantation tombe avant la dernière gelée moyenne, quand
     * celle-ci approche (dans les [SPRING_WINDOW_DAYS] jours). Vide en dehors de cette fenêtre.
     */
    fun plantsToHoldBack(seeds: List<Seed>, frost: FrostDates, today: LocalDate): List<Seed> {
        val lastFrost = frost.lastSpringFrost ?: return emptyList()
        val days = daysUntil(today, lastFrost)
        if (days !in 1..SPRING_WINDOW_DAYS) return emptyList()
        val from = dayOfYear(today)
        val to = dayOfYear(lastFrost) - 1
        return seeds.filter { seed ->
            FrostSensitivePlants.isFrostSensitive(seed.name) &&
                seed.periods.any { it.type == PeriodType.PLANTING && overlaps(it, from, to) }
        }
    }

    /**
     * Plantes frileuses encore en récolte quand la première gelée moyenne approche
     * (dans les [AUTUMN_WINDOW_DAYS] jours). Vide en dehors de cette fenêtre.
     */
    fun plantsToProtect(seeds: List<Seed>, frost: FrostDates, today: LocalDate): List<Seed> {
        val firstFrost = frost.firstAutumnFrost ?: return emptyList()
        val days = daysUntil(today, firstFrost)
        if (days !in 0..AUTUMN_WINDOW_DAYS) return emptyList()
        val todayDay = dayOfYear(today)
        return seeds.filter { seed ->
            FrostSensitivePlants.isFrostSensitive(seed.name) &&
                seed.periods.any { it.type == PeriodType.HARVEST && covers(it, todayDay) }
        }
    }

    /** Une période de plantation commence-t-elle avant la dernière gelée moyenne ? (fiche d'une plante) */
    fun plantingStartsBeforeLastFrost(periods: List<SeedPeriod>, frost: FrostDates): Boolean {
        val lastFrost = frost.lastSpringFrost ?: return false
        val limit = dayOfYear(lastFrost)
        // Plantations de printemps seulement (début entre le 1er janvier et la dernière gelée)
        return periods.any { it.type == PeriodType.PLANTING && dayOfYear(it.startDate) < limit }
    }
}
