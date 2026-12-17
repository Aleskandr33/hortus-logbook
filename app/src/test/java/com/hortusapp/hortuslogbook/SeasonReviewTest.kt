package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Bilan de saison (phase 10.8).
 */
class SeasonReviewTest {

    private val zone = ZoneId.of("Europe/Paris")
    private var nextId = 1L

    private fun millis(year: Int, month: Int, day: Int) =
        LocalDateTime.of(year, month, day, 10, 0).atZone(zone).toInstant().toEpochMilli()

    private fun activity(
        type: ActivityType, year: Int, month: Int, quantity: Float? = null,
        category: HarvestCategory? = null, cost: Float? = null, done: Boolean = false,
        sown: Int? = null, emerged: Int? = null
    ) = GardenActivity(
        id = nextId++, typeKey = type.storageKey, date = millis(year, month, 15), description = "",
        quantity = quantity, categoryKey = category?.storageKey, cost = cost, isCompleted = done,
        seedsSown = sown, emergedCount = emerged
    )

    private val tomate = Seed(id = 1, name = "Tomate", variety = "Cœur de bœuf", categoryKey = "VEGETABLE", periods = emptyList(), pricePerKg = 4f)
    private val courgette = Seed(id = 2, name = "Courgette", categoryKey = "VEGETABLE", periods = emptyList())
    private val radis = Seed(id = 3, name = "Radis", categoryKey = "VEGETABLE", periods = emptyList(), pricePerKg = 6f)
    private val pommier = Perennial(id = 1, name = "Pommier", typeKey = "TREE", pricePerKg = 2f)

    @Test
    fun compute_sumsHarvestsSharesMixedHarvestsAndRanksPlants() {
        val tomates = activity(ActivityType.HARVEST, 2026, 8, 10f, HarvestCategory.VEGETABLE, done = true)
        val melange = activity(ActivityType.HARVEST, 2026, 7, 4f, HarvestCategory.VEGETABLE, done = true) // tomate + courgette
        val pommes = activity(ActivityType.HARVEST, 2026, 9, 6f, HarvestCategory.FRUIT, done = true)
        val sansPlante = activity(ActivityType.HARVEST, 2026, 6, 1f, null, done = true)
        val ancienne = activity(ActivityType.HARVEST, 2025, 8, 16f, HarvestCategory.VEGETABLE)
        val achat = activity(ActivityType.PURCHASE, 2026, 3, cost = 30f)
        val activities = listOf(tomates, melange, pommes, sansPlante, ancienne, achat)

        val review = SeasonReviewCalculator.compute(
            2026, activities, listOf(tomate, courgette), listOf(pommier),
            seedAssociations = listOf(
                ActivitySeedAssociation(activityId = tomates.id, seedId = 1),
                ActivitySeedAssociation(activityId = melange.id, seedId = 1),
                ActivitySeedAssociation(activityId = melange.id, seedId = 2),
                ActivitySeedAssociation(activityId = ancienne.id, seedId = 1)
            ),
            perennialAssociations = listOf(ActivityPerennialAssociation(activityId = pommes.id, perennialId = 1)),
            zone = zone
        )

        assertEquals(21.0, review.harvestedKg, 0.001)
        assertEquals(4, review.harvestCount)
        assertEquals(16.0, review.previousYearKg!!, 0.001)
        assertEquals(31.25, review.changeVsPreviousYear!!, 0.001)
        assertEquals(8, review.bestMonth)
        // Une récolte sans catégorie compte dans « Autre »
        assertEquals(
            listOf(HarvestCategory.VEGETABLE to 14.0, HarvestCategory.FRUIT to 6.0, HarvestCategory.OTHER to 1.0),
            review.kgByCategory
        )
        // Le mélange de 4 kg est partagé : 2 kg de tomates, 2 kg de courgettes
        assertEquals(
            listOf(
                SeasonReview.PlantResult("Tomate (Cœur de bœuf)", 12.0),
                SeasonReview.PlantResult("Pommier", 6.0),
                SeasonReview.PlantResult("Courgette", 2.0)
            ),
            review.topPlants
        )
        // Valeur : 12 kg × 4 + 6 kg × 2 (courgette sans prix) ; économies = valeur − achats
        assertEquals(60.0, review.producedValue!!, 0.001)
        assertEquals(30.0, review.purchaseCost!!, 0.001)
        assertEquals(30.0, review.savings!!, 0.001)
        assertEquals(4, review.completedCount)
    }

    @Test
    fun compute_newPlantsAreThoseFirstUsedThisYear() {
        val semisTomate2025 = activity(ActivityType.SOWING, 2025, 4)
        val semisTomate2026 = activity(ActivityType.SOWING, 2026, 4, sown = 20, emerged = 15)
        val semisRadis2026 = activity(ActivityType.SOWING, 2026, 3, sown = 20, emerged = 19)
        val plantation = activity(ActivityType.PLANTING, 2026, 5)

        val review = SeasonReviewCalculator.compute(
            2026, listOf(semisTomate2025, semisTomate2026, semisRadis2026, plantation), listOf(tomate, radis), emptyList(),
            seedAssociations = listOf(
                ActivitySeedAssociation(activityId = semisTomate2025.id, seedId = 1),
                ActivitySeedAssociation(activityId = semisTomate2026.id, seedId = 1),
                ActivitySeedAssociation(activityId = semisRadis2026.id, seedId = 3)
            ),
            perennialAssociations = emptyList(),
            zone = zone
        )
        assertEquals(listOf("Radis"), review.newPlants)
        assertEquals(2, review.sowingCount)
        assertEquals(1, review.plantingCount)
        assertEquals(85.0, review.germinationRate!!, 0.001)
        assertEquals(0.0, review.harvestedKg, 0.001)
        assertNull(review.previousYearKg)
        assertNull(review.producedValue)
        assertNull(review.savings)
        assertFalse(review.isEmpty)
    }

    @Test
    fun compute_emptyYearAndYearsList() {
        val activities = listOf(activity(ActivityType.SOWING, 2024, 4), activity(ActivityType.HARVEST, 2026, 7, 1f))
        assertTrue(SeasonReviewCalculator.compute(2025, activities, emptyList(), emptyList(), emptyList(), emptyList(), zone).isEmpty)
        assertEquals(listOf(2026, 2024), SeasonReviewCalculator.yearsWithActivity(activities, zone))
    }
}
