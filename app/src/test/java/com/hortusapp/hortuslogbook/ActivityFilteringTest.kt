package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.ActivityType
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests unitaires pour la logique de filtrage des activités.
 * Teste la logique métier indépendamment du ViewModel/Android.
 */
class ActivityFilteringTest {

    private fun createActivity(
        id: Long = 0,
        typeKey: String = "SOWING",
        date: Long = System.currentTimeMillis(),
        description: String = "Test",
        categoryKey: String? = null,
        quantity: Float? = null,
        isCompleted: Boolean = false
    ) = GardenActivity(
        id = id,
        typeKey = typeKey,
        date = date,
        description = description,
        categoryKey = categoryKey,
        quantity = quantity,
        isCompleted = isCompleted
    )

    // --- Tests de filtrage par type ---

    @Test
    fun filterByType_emptyFilter_returnsAll() {
        val activities = listOf(
            createActivity(typeKey = "SOWING"),
            createActivity(typeKey = "HARVEST"),
            createActivity(typeKey = "PRUNING")
        )
        val filter = emptySet<ActivityType>()

        val result = applyTypeFilter(activities, filter)
        assertEquals(3, result.size)
    }

    @Test
    fun filterByType_singleType_filtersCorrectly() {
        val activities = listOf(
            createActivity(typeKey = "SOWING"),
            createActivity(typeKey = "HARVEST"),
            createActivity(typeKey = "SOWING")
        )
        val filter = setOf(ActivityType.SOWING)

        val result = applyTypeFilter(activities, filter)
        assertEquals(2, result.size)
        assertTrue(result.all { it.typeKey == "SOWING" })
    }

    @Test
    fun filterByType_multipleTypes_returnsMatchingActivities() {
        val activities = listOf(
            createActivity(typeKey = "SOWING"),
            createActivity(typeKey = "HARVEST"),
            createActivity(typeKey = "PRUNING"),
            createActivity(typeKey = "WATERING")
        )
        val filter = setOf(ActivityType.SOWING, ActivityType.HARVEST)

        val result = applyTypeFilter(activities, filter)
        assertEquals(2, result.size)
    }

    @Test
    fun filterByType_noMatch_returnsEmpty() {
        val activities = listOf(
            createActivity(typeKey = "SOWING"),
            createActivity(typeKey = "HARVEST")
        )
        val filter = setOf(ActivityType.PRUNING)

        val result = applyTypeFilter(activities, filter)
        assertTrue(result.isEmpty())
    }

    // --- Tests de filtrage par date ---

    @Test
    fun filterByDateRange_includesActivitiesInRange() {
        val activities = listOf(
            createActivity(date = 1000L),
            createActivity(date = 5000L),
            createActivity(date = 9000L)
        )

        val result = activities.filter { it.date in 3000L..7000L }
        assertEquals(1, result.size)
        assertEquals(5000L, result[0].date)
    }

    @Test
    fun filterByDateRange_emptyWhenNoMatch() {
        val activities = listOf(
            createActivity(date = 1000L),
            createActivity(date = 2000L)
        )

        val result = activities.filter { it.date in 5000L..9000L }
        assertTrue(result.isEmpty())
    }

    // --- Tests de séparation Todo / Log ---

    @Test
    fun todoFilter_returnsFutureActivitiesOnly() {
        val now = System.currentTimeMillis()
        val activities = listOf(
            createActivity(date = now - 100000L, description = "Past"),
            createActivity(date = now + 100000L, description = "Future 1"),
            createActivity(date = now + 200000L, description = "Future 2")
        )

        val todo = activities.filter { it.date > now }
        assertEquals(2, todo.size)
        assertTrue(todo.all { it.date > now })
    }

    @Test
    fun logFilter_returnsPastActivitiesOnly() {
        val now = System.currentTimeMillis()
        val activities = listOf(
            createActivity(date = now - 200000L, description = "Past 1"),
            createActivity(date = now - 100000L, description = "Past 2"),
            createActivity(date = now + 100000L, description = "Future")
        )

        val log = activities.filter { it.date <= now }
        assertEquals(2, log.size)
        assertTrue(log.all { it.date <= now })
    }

    @Test
    fun todoActivities_sortedByDateAscending() {
        val now = System.currentTimeMillis()
        val activities = listOf(
            createActivity(date = now + 300000L, description = "C"),
            createActivity(date = now + 100000L, description = "A"),
            createActivity(date = now + 200000L, description = "B")
        )

        val sorted = activities.filter { it.date > now }.sortedBy { it.date }
        assertEquals("A", sorted[0].description)
        assertEquals("B", sorted[1].description)
        assertEquals("C", sorted[2].description)
    }

    @Test
    fun logActivities_sortedByDateDescending() {
        val now = System.currentTimeMillis()
        val activities = listOf(
            createActivity(date = now - 100000L, description = "A"),
            createActivity(date = now - 300000L, description = "C"),
            createActivity(date = now - 200000L, description = "B")
        )

        val sorted = activities.filter { it.date <= now }.sortedByDescending { it.date }
        assertEquals("A", sorted[0].description)
        assertEquals("B", sorted[1].description)
        assertEquals("C", sorted[2].description)
    }

    // --- Tests ActivityType ---

    @Test
    fun activityType_fromStorageKey_returnsCorrectType() {
        assertEquals(ActivityType.SOWING, ActivityType.fromStorageKey("SOWING"))
        assertEquals(ActivityType.HARVEST, ActivityType.fromStorageKey("HARVEST"))
        assertEquals(ActivityType.PRUNING, ActivityType.fromStorageKey("PRUNING"))
    }

    @Test
    fun activityType_fromStorageKey_legacyCutting_returnsMulitplication() {
        assertEquals(ActivityType.MULTIPLICATION, ActivityType.fromStorageKey("CUTTING"))
    }

    @Test
    fun activityType_fromStorageKey_legacyGrafting_returnsMultiplication() {
        assertEquals(ActivityType.MULTIPLICATION, ActivityType.fromStorageKey("GRAFTING"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun activityType_fromStorageKey_invalid_throwsException() {
        ActivityType.fromStorageKey("INVALID_TYPE")
    }

    // --- Tests GardenActivity entity ---

    @Test
    fun gardenActivity_typeProperty_computesFromTypeKey() {
        val activity = createActivity(typeKey = "HARVEST")
        assertEquals(ActivityType.HARVEST, activity.type)
    }

    @Test
    fun gardenActivity_defaultValues() {
        val activity = GardenActivity(
            typeKey = "SOWING",
            date = 1000L,
            description = "Test"
        )
        assertEquals(0L, activity.id)
        assertNull(activity.categoryKey)
        assertNull(activity.quantity)
        assertNull(activity.plantsCount)
        assertNull(activity.gardenPlotId)
        assertFalse(activity.isCompleted)
        assertNull(activity.completedDate)
    }

    // --- Helper ---

    /**
     * Reproduit la logique de filtrage par type du GardenViewModel.
     */
    private fun applyTypeFilter(
        activities: List<GardenActivity>,
        types: Set<ActivityType>
    ): List<GardenActivity> {
        return if (types.isEmpty()) activities
        else activities.filter { activity ->
            types.contains(ActivityType.fromStorageKey(activity.typeKey))
        }
    }
}
