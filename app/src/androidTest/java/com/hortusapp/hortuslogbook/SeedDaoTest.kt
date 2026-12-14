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
 * Tests instrumentalisés pour SeedDao avec une base Room in-memory.
 */
@RunWith(AndroidJUnit4::class)
class SeedDaoTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var database: GardenDatabase
    private lateinit var dao: SeedDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, GardenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.seedDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertSeed_andRetrieveAll() = runTest {
        val seed = Seed(
            name = "Tomate Roma",
            variety = "Roma VF",
            categoryKey = "VEGETABLE",
            periods = emptyList(),
            syncToCalendar = false
        )

        val id = dao.insertSeed(seed)
        assertTrue("Inserted ID should be > 0", id > 0)

        val allSeeds = dao.getAllSeeds().first()
        assertEquals(1, allSeeds.size)
        assertEquals("Tomate Roma", allSeeds[0].name)
        assertEquals("Roma VF", allSeeds[0].variety)
    }

    @Test
    fun getSeedById_returnsCorrectSeed() = runTest {
        val id = dao.insertSeed(Seed(
            name = "Basilic",
            categoryKey = "AROMATIC",
            periods = emptyList(),
            syncToCalendar = true
        )).toInt()

        val seed = dao.getSeedById(id).first()
        assertNotNull(seed)
        assertEquals("Basilic", seed!!.name)
        assertTrue(seed.syncToCalendar)
    }

    @Test
    fun getSeedsByCategory_filtersCorrectly() = runTest {
        dao.insertSeed(Seed(name = "Tomate", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false))
        dao.insertSeed(Seed(name = "Carotte", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false))
        dao.insertSeed(Seed(name = "Rose", categoryKey = "FLOWER", periods = emptyList(), syncToCalendar = false))

        val vegetables = dao.getSeedsByCategory("VEGETABLE").first()
        assertEquals(2, vegetables.size)
        assertTrue(vegetables.all { it.categoryKey == "VEGETABLE" })

        val flowers = dao.getSeedsByCategory("FLOWER").first()
        assertEquals(1, flowers.size)
    }

    @Test
    fun updateSeed_modifiesExistingRecord() = runTest {
        val id = dao.insertSeed(Seed(
            name = "Tomate",
            variety = "Original",
            categoryKey = "VEGETABLE",
            periods = emptyList(),
            syncToCalendar = false
        )).toInt()

        val seed = dao.getSeedById(id).first()!!
        dao.updateSeed(seed.copy(variety = "Coeur de Boeuf"))

        val updated = dao.getSeedById(id).first()!!
        assertEquals("Coeur de Boeuf", updated.variety)
    }

    @Test
    fun deleteSeed_removesFromDatabase() = runTest {
        val id = dao.insertSeed(Seed(
            name = "To delete",
            categoryKey = "VEGETABLE",
            periods = emptyList(),
            syncToCalendar = false
        )).toInt()

        val seed = dao.getSeedById(id).first()!!
        dao.deleteSeed(seed)

        val afterDelete = dao.getSeedById(id).first()
        assertNull("Seed should be deleted", afterDelete)
    }

    @Test
    fun insertSeeds_batch_insertsMultiple() = runTest {
        val seeds = listOf(
            Seed(name = "Tomate", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false),
            Seed(name = "Basilic", categoryKey = "AROMATIC", periods = emptyList(), syncToCalendar = true),
            Seed(name = "Rose", categoryKey = "FLOWER", periods = emptyList(), syncToCalendar = false)
        )

        dao.insertSeeds(seeds)

        val all = dao.getAllSeeds().first()
        assertEquals(3, all.size)
    }

    @Test
    fun getAllCategories_returnsDistinctCategories() = runTest {
        dao.insertSeed(Seed(name = "Tomate", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false))
        dao.insertSeed(Seed(name = "Carotte", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false))
        dao.insertSeed(Seed(name = "Rose", categoryKey = "FLOWER", periods = emptyList(), syncToCalendar = false))

        val categories = dao.getAllCategories().first()
        assertEquals(2, categories.size)
        assertTrue(categories.contains("VEGETABLE"))
        assertTrue(categories.contains("FLOWER"))
    }
}
