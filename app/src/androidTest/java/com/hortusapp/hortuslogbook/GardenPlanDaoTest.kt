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
 * Tests instrumentalisés pour GardenPlanDao, GardenPlotDao et PlantPlacementDao
 * avec une base Room in-memory.
 */
@RunWith(AndroidJUnit4::class)
class GardenPlanDaoTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var database: GardenDatabase
    private lateinit var planDao: GardenPlanDao
    private lateinit var plotDao: GardenPlotDao
    private lateinit var placementDao: PlantPlacementDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, GardenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        planDao = database.gardenPlanDao()
        plotDao = database.gardenPlotDao()
        placementDao = database.plantPlacementDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    // ---- GardenPlanDao ----

    @Test
    fun insertPlan_andRetrieveAll() = runTest {
        val plan = GardenPlan(
            name = "Mon jardin",
            widthCm = 500,
            heightCm = 300
        )

        val id = planDao.insertGardenPlan(plan)
        assertTrue("Inserted ID should be > 0", id > 0)

        val all = planDao.getAllGardenPlans().first()
        assertEquals(1, all.size)
        assertEquals("Mon jardin", all[0].name)
        assertEquals(500, all[0].widthCm)
        assertEquals(300, all[0].heightCm)
    }

    @Test
    fun getPlanById_returnsCorrectPlan() = runTest {
        val id = planDao.insertGardenPlan(GardenPlan(
            name = "Potager",
            widthCm = 400,
            heightCm = 200
        )).toInt()

        val plan = planDao.getGardenPlanById(id).first()
        assertNotNull(plan)
        assertEquals("Potager", plan!!.name)
        assertEquals(400, plan.widthCm)
    }

    @Test
    fun setDefaultPlan_updatesDefaultFlag() = runTest {
        val id1 = planDao.insertGardenPlan(GardenPlan(
            name = "Plan 1",
            widthCm = 400,
            heightCm = 200,
            isDefault = true
        )).toInt()
        val id2 = planDao.insertGardenPlan(GardenPlan(
            name = "Plan 2",
            widthCm = 300,
            heightCm = 150
        )).toInt()

        planDao.setDefaultPlan(id2)

        val plan1 = planDao.getGardenPlanById(id1).first()!!
        val plan2 = planDao.getGardenPlanById(id2).first()!!
        assertFalse("Plan 1 should no longer be default", plan1.isDefault)
        assertTrue("Plan 2 should be default", plan2.isDefault)
    }

    @Test
    fun deletePlan_removesFromDatabase() = runTest {
        val id = planDao.insertGardenPlan(GardenPlan(
            name = "À supprimer",
            widthCm = 100,
            heightCm = 100
        )).toInt()

        val plan = planDao.getGardenPlanById(id).first()!!
        planDao.deleteGardenPlan(plan)

        val afterDelete = planDao.getGardenPlanById(id).first()
        assertNull("Plan should be deleted", afterDelete)
    }

    // ---- GardenPlotDao ----

    private suspend fun insertTestPlan(name: String = "Test Plan"): Int {
        return planDao.insertGardenPlan(GardenPlan(
            name = name,
            widthCm = 500,
            heightCm = 300
        )).toInt()
    }

    private fun createPlot(planId: Int, name: String = "Parcelle"): GardenPlot {
        return GardenPlot(
            gardenPlanId = planId,
            name = name,
            shapeKey = "RECTANGLE",
            xPosition = 0f,
            yPosition = 0f,
            widthCm = 100,
            heightCm = 50
        )
    }

    @Test
    fun insertPlot_andRetrieveForPlan() = runTest {
        val planId = insertTestPlan()

        val plotId = plotDao.insertPlot(createPlot(planId, "Potager A"))
        assertTrue("Inserted plot ID should be > 0", plotId > 0)

        val plots = plotDao.getPlotsForPlan(planId).first()
        assertEquals(1, plots.size)
        assertEquals("Potager A", plots[0].name)
        assertEquals(planId, plots[0].gardenPlanId)
    }

    @Test
    fun getPlotById_returnsCorrectPlot() = runTest {
        val planId = insertTestPlan()
        val plotId = plotDao.insertPlot(createPlot(planId, "Carré B")).toInt()

        val plot = plotDao.getPlotById(plotId).first()
        assertNotNull(plot)
        assertEquals("Carré B", plot!!.name)
        assertEquals("RECTANGLE", plot.shapeKey)
    }

    @Test
    fun updatePlot_modifiesExisting() = runTest {
        val planId = insertTestPlan()
        val plotId = plotDao.insertPlot(createPlot(planId, "Original")).toInt()

        val plot = plotDao.getPlotById(plotId).first()!!
        plotDao.updatePlot(plot.copy(name = "Modifié", widthCm = 200, heightCm = 100))

        val updated = plotDao.getPlotById(plotId).first()!!
        assertEquals("Modifié", updated.name)
        assertEquals(200, updated.widthCm)
        assertEquals(100, updated.heightCm)
    }

    @Test
    fun deletePlot_removesFromDatabase() = runTest {
        val planId = insertTestPlan()
        val plotId = plotDao.insertPlot(createPlot(planId, "À supprimer")).toInt()

        val plot = plotDao.getPlotById(plotId).first()!!
        plotDao.deletePlot(plot)

        val afterDelete = plotDao.getPlotById(plotId).first()
        assertNull("Plot should be deleted", afterDelete)
    }

    // ---- PlantPlacementDao ----

    private fun createPlacement(plotId: Int, name: String = "Placement"): PlantPlacement {
        return PlantPlacement(
            gardenPlotId = plotId,
            name = name,
            xPosition = 10f,
            yPosition = 10f,
            widthCm = 20,
            heightCm = 20
        )
    }

    @Test
    fun insertPlacement_andRetrieveForPlot() = runTest {
        val planId = insertTestPlan()
        val plotId = plotDao.insertPlot(createPlot(planId)).toInt()

        val placementId = placementDao.insertPlacement(createPlacement(plotId, "Tomate"))
        assertTrue("Inserted placement ID should be > 0", placementId > 0)

        val placements = placementDao.getPlacementsForPlot(plotId).first()
        assertEquals(1, placements.size)
        assertEquals("Tomate", placements[0].name)
    }

    @Test
    fun markPlacementCompleted_updatesStatus() = runTest {
        val planId = insertTestPlan()
        val plotId = plotDao.insertPlot(createPlot(planId)).toInt()
        val placementId = placementDao.insertPlacement(createPlacement(plotId, "Carotte")).toInt()

        val before = placementDao.getPlacementById(placementId).first()!!
        assertFalse("Should not be completed initially", before.completed)

        val completionDate = System.currentTimeMillis()
        placementDao.markPlacementCompleted(placementId, completionDate)

        val after = placementDao.getPlacementById(placementId).first()!!
        assertTrue("Should be completed after marking", after.completed)
        assertEquals(completionDate, after.completedDate)
    }

    @Test
    fun deletePlacement_removesFromDatabase() = runTest {
        val planId = insertTestPlan()
        val plotId = plotDao.insertPlot(createPlot(planId)).toInt()
        val placementId = placementDao.insertPlacement(createPlacement(plotId, "À supprimer")).toInt()

        val placement = placementDao.getPlacementById(placementId).first()!!
        placementDao.deletePlacement(placement)

        val afterDelete = placementDao.getPlacementById(placementId).first()
        assertNull("Placement should be deleted", afterDelete)
    }

    @Test
    fun getAllPlacementsForPlan_acrossPlots() = runTest {
        val planId = insertTestPlan()
        val plotId1 = plotDao.insertPlot(createPlot(planId, "Parcelle 1")).toInt()
        val plotId2 = plotDao.insertPlot(createPlot(planId, "Parcelle 2")).toInt()

        placementDao.insertPlacement(createPlacement(plotId1, "Tomate"))
        placementDao.insertPlacement(createPlacement(plotId1, "Basilic"))
        placementDao.insertPlacement(createPlacement(plotId2, "Carotte"))

        val allForPlan = placementDao.getAllPlacementsForPlan(planId).first()
        assertEquals(3, allForPlan.size)
    }
}
