package com.hortusapp.hortuslogbook

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests instrumentalisés pour GardenActivityDao avec une base Room in-memory.
 */
@RunWith(AndroidJUnit4::class)
class GardenActivityDaoTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var database: GardenDatabase
    private lateinit var dao: GardenActivityDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, GardenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.gardenActivityDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertActivity_andRetrieveById() = runTest {
        val activity = GardenActivity(
            typeKey = "SOWING",
            date = System.currentTimeMillis(),
            description = "Semis de tomates"
        )

        val id = dao.insertActivity(activity)
        assertTrue("Inserted ID should be > 0", id > 0)

        val retrieved = dao.getActivityById(id)
        assertNotNull("Activity should be retrievable by ID", retrieved)
        assertEquals("Semis de tomates", retrieved!!.description)
        assertEquals("SOWING", retrieved.typeKey)
    }

    @Test
    fun getAllActivities_returnsInsertedActivities() = runTest {
        dao.insertActivity(GardenActivity(typeKey = "SOWING", date = 1000L, description = "Activity 1"))
        dao.insertActivity(GardenActivity(typeKey = "PLANTING", date = 2000L, description = "Activity 2"))
        dao.insertActivity(GardenActivity(typeKey = "HARVEST", date = 3000L, description = "Activity 3"))

        val activities = dao.getAllActivities().first()
        assertEquals(3, activities.size)
    }

    @Test
    fun deleteActivity_removesFromDatabase() = runTest {
        val activity = GardenActivity(typeKey = "SOWING", date = 1000L, description = "To delete")
        val id = dao.insertActivity(activity)

        val inserted = dao.getActivityById(id)!!
        dao.deleteActivity(inserted)

        val afterDelete = dao.getActivityById(id)
        assertNull("Activity should be deleted", afterDelete)
    }

    @Test
    fun updateActivity_modifiesExistingRecord() = runTest {
        val activity = GardenActivity(typeKey = "SOWING", date = 1000L, description = "Original")
        val id = dao.insertActivity(activity)

        val toUpdate = dao.getActivityById(id)!!
        dao.updateActivity(toUpdate.copy(description = "Updated"))

        val updated = dao.getActivityById(id)!!
        assertEquals("Updated", updated.description)
    }

    @Test
    fun markActivityAsCompleted_setsCompletedFields() = runTest {
        val activity = GardenActivity(typeKey = "SOWING", date = 1000L, description = "To complete")
        val id = dao.insertActivity(activity)

        val completedDate = System.currentTimeMillis()
        dao.markActivityAsCompleted(id, completedDate)

        val completed = dao.getActivityById(id)!!
        assertTrue("Activity should be marked completed", completed.isCompleted)
        assertEquals(completedDate, completed.completedDate)
    }

    @Test
    fun getActivitiesBetweenDates_filtersCorrectly() = runTest {
        dao.insertActivity(GardenActivity(typeKey = "SOWING", date = 1000L, description = "Before range"))
        dao.insertActivity(GardenActivity(typeKey = "SOWING", date = 5000L, description = "In range"))
        dao.insertActivity(GardenActivity(typeKey = "SOWING", date = 9000L, description = "After range"))

        val filtered = dao.getActivitiesBetweenDates(3000L, 7000L).first()
        assertEquals(1, filtered.size)
        assertEquals("In range", filtered[0].description)
    }

    @Test
    fun harvestTotals_aggregatesCorrectly() = runTest {
        dao.insertActivity(GardenActivity(
            typeKey = "HARVEST", date = 5000L, description = "Tomates",
            categoryKey = "VEGETABLE", quantity = 2.5f
        ))
        dao.insertActivity(GardenActivity(
            typeKey = "HARVEST", date = 6000L, description = "Carottes",
            categoryKey = "VEGETABLE", quantity = 1.5f
        ))
        dao.insertActivity(GardenActivity(
            typeKey = "HARVEST", date = 7000L, description = "Roses",
            categoryKey = "FLOWER", quantity = 10.0f
        ))

        val totals = dao.getHarvestTotalsByCategory("HARVEST", 0L, 10000L).first()
        assertTrue("Should have at least 1 category", totals.isNotEmpty())

        val vegetableTotal = totals.find { it.categoryKey == "VEGETABLE" }
        assertNotNull("Should have VEGETABLE category", vegetableTotal)
        assertEquals(4.0f, vegetableTotal!!.totalQuantity, 0.01f)
    }

    @Test
    fun insertActivities_batch_insertsMultiple() = runTest {
        val activities = listOf(
            GardenActivity(typeKey = "SOWING", date = 1000L, description = "Batch 1"),
            GardenActivity(typeKey = "PLANTING", date = 2000L, description = "Batch 2"),
            GardenActivity(typeKey = "HARVEST", date = 3000L, description = "Batch 3")
        )

        dao.insertActivities(activities)

        val all = dao.getAllActivities().first()
        assertEquals(3, all.size)
    }

    /** Une parcelle supprimée ne doit plus apparaître dans l'onglet Rotation de l'assistant. */
    @Test
    fun getActivitiesOnExistingPlots_ignoresDeletedPlots() = runTest {
        val planId = database.gardenPlanDao()
            .insertGardenPlan(GardenPlan(name = "Jardin", widthCm = 500, heightCm = 300)).toInt()
        suspend fun plot(name: String): Long = database.gardenPlotDao().insertPlot(
            GardenPlot(gardenPlanId = planId, name = name, shapeKey = "RECTANGLE",
                xPosition = 0f, yPosition = 0f, widthCm = 100, heightCm = 100)
        )
        val kept = plot("A")
        val deleted = plot("B")
        dao.insertActivity(GardenActivity(typeKey = "PLANTING", date = 2000L, description = "Tomate", gardenPlotId = kept))
        dao.insertActivity(GardenActivity(typeKey = "SOWING", date = 2000L, description = "Chou", gardenPlotId = deleted))
        dao.insertActivity(GardenActivity(typeKey = "HARVEST", date = 2000L, description = "Tomate", gardenPlotId = kept))
        suspend fun plotIds() = dao.getActivitiesOnExistingPlots(listOf("PLANTING", "SOWING")).map { it.gardenPlotId }
        assertEquals(setOf(kept, deleted), plotIds().toSet())

        database.gardenPlotDao().deletePlot(database.gardenPlotDao().getPlotByIdDirect(deleted.toInt())!!)

        assertEquals(listOf<Long?>(kept), plotIds())
        // L'activité reste dans l'historique
        assertEquals(3, dao.getAllActivities().first().size)
    }
}
