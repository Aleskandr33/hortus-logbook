package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import java.time.Instant
import java.time.ZoneId

/**
 * Bilan de saison (phase 10.8) : récapitulatif d'une année du jardin.
 */
data class SeasonReview(
    val year: Int,
    val harvestedKg: Double,
    val previousYearKg: Double?,
    val harvestCount: Int,
    val kgByCategory: List<Pair<HarvestCategory, Double>>,
    val topPlants: List<PlantResult>,
    val bestMonth: Int?,
    val producedValue: Double?,
    val purchaseCost: Double?,
    val sowingCount: Int,
    val plantingCount: Int,
    val completedCount: Int,
    val newPlants: List<String>,
    val germinationRate: Double?
) {
    data class PlantResult(val name: String, val kg: Double)

    /** Évolution des récoltes par rapport à l'année précédente (%), si elle avait des récoltes. */
    val changeVsPreviousYear: Double?
        get() = previousYearKg?.takeIf { it > 0 }?.let { (harvestedKg - it) * 100.0 / it }

    /** Économies : valeur des récoltes moins les achats (null sans aucune des deux). */
    val savings: Double?
        get() = if (producedValue == null && purchaseCost == null) null else (producedValue ?: 0.0) - (purchaseCost ?: 0.0)

    val isEmpty: Boolean
        get() = harvestCount == 0 && sowingCount == 0 && plantingCount == 0 && completedCount == 0 && purchaseCost == null
}

object SeasonReviewCalculator {

    private const val TOP_PLANTS = 3

    private data class Plant(val name: String, val pricePerKg: Float?)

    private fun plantName(name: String, variety: String?) =
        variety?.takeIf { it.isNotBlank() }?.let { "$name ($it)" } ?: name

    /** Années qui ont au moins une activité, de la plus récente à la plus ancienne. */
    fun yearsWithActivity(activities: List<GardenActivity>, zone: ZoneId = ZoneId.systemDefault()): List<Int> =
        activities.map { yearOf(it.date, zone) }.distinct().sortedDescending()

    private fun yearOf(millis: Long, zone: ZoneId) = Instant.ofEpochMilli(millis).atZone(zone).year

    /**
     * Calcule le bilan de [year]. Une récolte associée à plusieurs plantes est partagée
     * à parts égales entre elles (comme dans les statistiques générales).
     */
    fun compute(
        year: Int,
        activities: List<GardenActivity>,
        seeds: List<Seed>,
        perennials: List<Perennial>,
        seedAssociations: List<ActivitySeedAssociation>,
        perennialAssociations: List<ActivityPerennialAssociation>,
        zone: ZoneId = ZoneId.systemDefault()
    ): SeasonReview {
        val seedsById = seeds.associate { it.id to Plant(plantName(it.name, it.variety), it.pricePerKg) }
        val perennialsById = perennials.associate { it.id to Plant(plantName(it.name, it.variety), it.pricePerKg) }
        val plantsByActivity: Map<Long, List<Plant>> =
            (seedAssociations.mapNotNull { a -> seedsById[a.seedId]?.let { a.activityId to it } } +
                perennialAssociations.mapNotNull { a -> perennialsById[a.perennialId]?.let { a.activityId to it } })
                .groupBy({ it.first }, { it.second })

        val byYear = activities.groupBy { yearOf(it.date, zone) }
        val ofYear = byYear[year].orEmpty()
        fun harvests(list: List<GardenActivity>) = list.filter { it.type == ActivityType.HARVEST && it.quantity != null }
        val harvests = harvests(ofYear)

        // Kilos et valeur par plante
        val kgByPlant = mutableMapOf<String, Double>()
        var producedValue: Double? = null
        harvests.forEach { harvest ->
            val plants = plantsByActivity[harvest.id].orEmpty()
            if (plants.isEmpty()) return@forEach
            val share = harvest.quantity!!.toDouble() / plants.size
            plants.forEach { plant ->
                kgByPlant[plant.name] = (kgByPlant[plant.name] ?: 0.0) + share
                plant.pricePerKg?.let { producedValue = (producedValue ?: 0.0) + share * it }
            }
        }

        val kgByMonth = harvests.groupBy { Instant.ofEpochMilli(it.date).atZone(zone).monthValue }
            .mapValues { (_, list) -> list.sumOf { it.quantity!!.toDouble() } }

        val purchases = ofYear.filter { it.type == ActivityType.PURCHASE && it.cost != null }

        // Nouvelles plantes : leur première activité date de cette année
        val firstYearByPlant = mutableMapOf<String, Int>()
        activities.forEach { activity ->
            val activityYear = yearOf(activity.date, zone)
            plantsByActivity[activity.id].orEmpty().forEach { plant ->
                val known = firstYearByPlant[plant.name]
                if (known == null || activityYear < known) firstYearByPlant[plant.name] = activityYear
            }
        }

        val germination = Germination.summaryByYear(ofYear, zone).firstOrNull()

        return SeasonReview(
            year = year,
            harvestedKg = harvests.sumOf { it.quantity!!.toDouble() },
            previousYearKg = harvests(byYear[year - 1].orEmpty()).takeIf { it.isNotEmpty() }?.sumOf { it.quantity!!.toDouble() },
            harvestCount = harvests.size,
            kgByCategory = harvests.groupBy { it.category ?: HarvestCategory.OTHER }
                .map { (category, list) -> category to list.sumOf { it.quantity!!.toDouble() } }
                .sortedByDescending { it.second },
            topPlants = kgByPlant.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
                .take(TOP_PLANTS).map { SeasonReview.PlantResult(it.key, it.value) },
            bestMonth = kgByMonth.maxByOrNull { it.value }?.key,
            producedValue = producedValue,
            purchaseCost = purchases.takeIf { it.isNotEmpty() }?.sumOf { it.cost!!.toDouble() },
            sowingCount = ofYear.count { it.type == ActivityType.SOWING },
            plantingCount = ofYear.count { it.type == ActivityType.PLANTING },
            completedCount = ofYear.count { it.isCompleted },
            newPlants = firstYearByPlant.filterValues { it == year }.keys.sortedBy { it.lowercase() },
            germinationRate = germination?.ratePercent
        )
    }
}
