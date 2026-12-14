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
 * Tests instrumentalisés pour PerennialDao avec une base Room in-memory.
 */
@RunWith(AndroidJUnit4::class)
class PerennialDaoTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var database: GardenDatabase
    private lateinit var dao: PerennialDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, GardenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.perennialDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertPerennial_andRetrieveAll() = runTest {
        val perennial = Perennial(
            name = "Pommier",
            variety = "Golden",
            typeKey = "TREE",
            periods = emptyList(),
            syncToCalendar = false
        )

        val id = dao.insertPerennial(perennial)
        assertTrue("Inserted ID should be > 0", id > 0)

        val all = dao.getAllPerennials().first()
        assertEquals(1, all.size)
        assertEquals("Pommier", all[0].name)
        assertEquals("Golden", all[0].variety)
    }

    @Test
    fun getPerennialById_returnsCorrectPerennial() = runTest {
        val id = dao.insertPerennial(Perennial(
            name = "Lavande",
            typeKey = "SHRUB",
            periods = emptyList(),
            syncToCalendar = true
        )).toInt()

        val perennial = dao.getPerennialById(id).first()
        assertNotNull(perennial)
        assertEquals("Lavande", perennial!!.name)
        assertTrue(perennial.syncToCalendar)
    }

    @Test
    fun getPerennialsByType_filtersCorrectly() = runTest {
        dao.insertPerennial(Perennial(name = "Pommier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false))
        dao.insertPerennial(Perennial(name = "Cerisier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false))
        dao.insertPerennial(Perennial(name = "Lavande", typeKey = "SHRUB", periods = emptyList(), syncToCalendar = false))
        dao.insertPerennial(Perennial(name = "Vigne", typeKey = "VINE", periods = emptyList(), syncToCalendar = false))

        val trees = dao.getPerennialsByType("TREE").first()
        assertEquals(2, trees.size)
        assertTrue(trees.all { it.typeKey == "TREE" })

        val shrubs = dao.getPerennialsByType("SHRUB").first()
        assertEquals(1, shrubs.size)

        val vines = dao.getPerennialsByType("VINE").first()
        assertEquals(1, vines.size)
    }

    @Test
    fun updatePerennial_modifiesExistingRecord() = runTest {
        val id = dao.insertPerennial(Perennial(
            name = "Pommier",
            variety = "Original",
            typeKey = "TREE",
            periods = emptyList(),
            syncToCalendar = false
        )).toInt()

        val perennial = dao.getPerennialById(id).first()!!
        dao.updatePerennial(perennial.copy(variety = "Reinette"))

        val updated = dao.getPerennialById(id).first()!!
        assertEquals("Reinette", updated.variety)
    }

    @Test
    fun deletePerennial_removesFromDatabase() = runTest {
        val id = dao.insertPerennial(Perennial(
            name = "À supprimer",
            typeKey = "TREE",
            periods = emptyList(),
            syncToCalendar = false
        )).toInt()

        val perennial = dao.getPerennialById(id).first()!!
        dao.deletePerennial(perennial)

        val afterDelete = dao.getPerennialById(id).first()
        assertNull("Perennial should be deleted", afterDelete)
    }

    @Test
    fun insertPerennials_batch_insertsMultiple() = runTest {
        val perennials = listOf(
            Perennial(name = "Pommier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false),
            Perennial(name = "Lavande", typeKey = "SHRUB", periods = emptyList(), syncToCalendar = true),
            Perennial(name = "Vigne", typeKey = "VINE", periods = emptyList(), syncToCalendar = false)
        )

        dao.insertPerennials(perennials)

        val all = dao.getAllPerennials().first()
        assertEquals(3, all.size)
    }

    @Test
    fun getAllTypes_returnsDistinctTypes() = runTest {
        dao.insertPerennial(Perennial(name = "Pommier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false))
        dao.insertPerennial(Perennial(name = "Cerisier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false))
        dao.insertPerennial(Perennial(name = "Lavande", typeKey = "SHRUB", periods = emptyList(), syncToCalendar = false))

        val types = dao.getAllTypes().first()
        assertEquals(2, types.size)
        assertTrue(types.contains("TREE"))
        assertTrue(types.contains("SHRUB"))
    }

    @Test
    fun perennial_withOptionalFields() = runTest {
        val id = dao.insertPerennial(Perennial(
            name = "Romarin",
            variety = "Officinalis",
            typeKey = "SHRUB",
            periods = emptyList(),
            multiplicationMethod = "CUTTING",
            syncToCalendar = true,
            photoPath = "/photos/romarin.jpg",
            notes = "Plante aromatique méditerranéenne"
        )).toInt()

        val perennial = dao.getPerennialById(id).first()!!
        assertEquals("Romarin", perennial.name)
        assertEquals("Officinalis", perennial.variety)
        assertEquals("CUTTING", perennial.multiplicationMethod)
        assertEquals("/photos/romarin.jpg", perennial.photoPath)
        assertEquals("Plante aromatique méditerranéenne", perennial.notes)
        assertTrue(perennial.syncToCalendar)
    }

    @Test
    fun deletePerennialAndPlacements_removesItFromGardenPlan() = runTest {
        val placementDao = database.plantPlacementDao()
        val planId = database.gardenPlanDao().insertGardenPlan(
            GardenPlan(name = "Jardin", widthCm = 500, heightCm = 300)
        ).toInt()
        val plotId = database.gardenPlotDao().insertPlot(
            GardenPlot(
                gardenPlanId = planId, name = "Verger", shapeKey = "RECTANGLE",
                xPosition = 0f, yPosition = 0f, widthCm = 400, heightCm = 200
            )
        ).toInt()

        val appleId = dao.insertPerennial(
            Perennial(name = "Pommier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false)
        ).toInt()
        val pearId = dao.insertPerennial(
            Perennial(name = "Poirier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false)
        ).toInt()

        fun placementFor(perennialId: Int, name: String, x: Float) = PlantPlacement(
            gardenPlotId = plotId, perennialId = perennialId, name = name,
            xPosition = x, yPosition = 50f, widthCm = 100, heightCm = 100
        )
        placementDao.insertPlacement(placementFor(appleId, "Pommier", 50f))
        placementDao.insertPlacement(placementFor(appleId, "Pommier", 200f))
        placementDao.insertPlacement(placementFor(pearId, "Poirier", 300f))

        val apple = dao.getPerennialById(appleId).first()!!
        dao.deletePerennialAndPlacements(apple)

        assertNull("La vivace doit être supprimée", dao.getPerennialById(appleId).first())
        assertTrue(
            "Tous ses emplacements doivent être retirés du plan",
            placementDao.getPlacementsForPerennial(appleId).first().isEmpty()
        )
        assertEquals(
            "Les autres vivaces restent sur le plan",
            1, placementDao.getPlacementsForPerennial(pearId).first().size
        )
    }
}
