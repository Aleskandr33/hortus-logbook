package com.hortusapp.hortuslogbook

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

/**
 * Tests d'intégration pour GeneralStatisticsCalculator avec une base Room in-memory.
 */
@RunWith(AndroidJUnit4::class)
class GeneralStatisticsCalculatorTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var database: GardenDatabase
    private lateinit var context: android.content.Context

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, GardenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun dateForYearMonth(year: Int, month: Int, day: Int = 15): Long {
        return Calendar.getInstance().apply {
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun emptyDatabase_returnsZeroStats() = runTest {
        val stats = GeneralStatisticsCalculator.calculateGeneralStatistics(context, database)

        assertEquals(0, stats.gardenOverview.totalActivities)
        assertEquals(0, stats.gardenOverview.totalPlants)
        assertEquals(0, stats.gardenOverview.biodiversityCount)
        assertEquals(0f, stats.gardenOverview.annualProduction, 0.01f)
        assertEquals(0, stats.gardenOverview.totalNotes)
    }

    @Test
    fun withActivities_countsTotalActivities() = runTest {
        val activityDao = database.gardenActivityDao()
        for (i in 1..5) {
            activityDao.insertActivity(GardenActivity(
                typeKey = "PLANTING",
                date = dateForYearMonth(2025, i),
                description = "Activité $i"
            ))
        }

        val stats = GeneralStatisticsCalculator.calculateGeneralStatistics(context, database)
        assertEquals(5, stats.gardenOverview.totalActivities)
    }

    @Test
    fun withHarvests_calculatesProduction() = runTest {
        val activityDao = database.gardenActivityDao()
        val seedDao = database.seedDao()
        val assocDao = database.activityPlantAssociationDao()

        val seedId = seedDao.insertSeed(Seed(
            name = "Tomate",
            categoryKey = "VEGETABLE",
            periods = emptyList(),
            syncToCalendar = false
        )).toInt()

        val activityId = activityDao.insertActivity(GardenActivity(
            typeKey = "HARVEST",
            date = dateForYearMonth(2025, 7),
            description = "Récolte tomates",
            categoryKey = "VEGETABLE",
            quantity = 5.5f
        ))

        assocDao.insertActivitySeedAssociation(ActivitySeedAssociation(
            activityId = activityId,
            seedId = seedId
        ))

        val stats = GeneralStatisticsCalculator.calculateGeneralStatistics(context, database)
        assertTrue("Annual production should be > 0", stats.gardenOverview.annualProduction > 0f)
    }

    @Test
    fun withSeedsAndPerennials_countsBiodiversity() = runTest {
        val seedDao = database.seedDao()
        val perennialDao = database.perennialDao()
        val activityDao = database.gardenActivityDao()
        val associationDao = database.activityPlantAssociationDao()

        val tomatoId = seedDao.insertSeed(Seed(name = "Tomate", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false)).toInt()
        val carrotId = seedDao.insertSeed(Seed(name = "Carotte", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false)).toInt()
        val appleId = perennialDao.insertPerennial(Perennial(name = "Pommier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false)).toInt()

        // Sans année sélectionnée, la biodiversité est le maximum d'espèces
        // cultivées (liées à une activité) sur une même année.
        // 2025 : 3 espèces
        val planting2025 = activityDao.insertActivity(GardenActivity(
            typeKey = "PLANTING", date = dateForYearMonth(2025, 4), description = "Plantations 2025"
        ))
        associationDao.insertActivitySeedAssociation(ActivitySeedAssociation(activityId = planting2025, seedId = tomatoId))
        associationDao.insertActivitySeedAssociation(ActivitySeedAssociation(activityId = planting2025, seedId = carrotId))
        associationDao.insertActivityPerennialAssociation(ActivityPerennialAssociation(activityId = planting2025, perennialId = appleId))

        // 2024 : 1 seule espèce
        val sowing2024 = activityDao.insertActivity(GardenActivity(
            typeKey = "SOWING", date = dateForYearMonth(2024, 3), description = "Semis 2024"
        ))
        associationDao.insertActivitySeedAssociation(ActivitySeedAssociation(activityId = sowing2024, seedId = tomatoId))

        val stats = GeneralStatisticsCalculator.calculateGeneralStatistics(context, database)
        assertEquals(3, stats.gardenOverview.biodiversityCount)
    }

    @Test
    fun withYearFilter_filtersCorrectly() = runTest {
        val activityDao = database.gardenActivityDao()

        activityDao.insertActivity(GardenActivity(
            typeKey = "PLANTING",
            date = dateForYearMonth(2024, 5),
            description = "Plantation 2024"
        ))
        activityDao.insertActivity(GardenActivity(
            typeKey = "PLANTING",
            date = dateForYearMonth(2025, 3),
            description = "Plantation 2025 A"
        ))
        activityDao.insertActivity(GardenActivity(
            typeKey = "WATERING",
            date = dateForYearMonth(2025, 6),
            description = "Arrosage 2025"
        ))

        val stats2025 = GeneralStatisticsCalculator.calculateGeneralStatistics(context, database, selectedYear = 2025)
        assertEquals(2, stats2025.gardenOverview.totalActivities)
    }

    @Test
    fun withHarvests_calculatesMonthlyActivity() = runTest {
        val activityDao = database.gardenActivityDao()

        activityDao.insertActivity(GardenActivity(
            typeKey = "PLANTING",
            date = dateForYearMonth(2025, 3),
            description = "Plantation mars"
        ))
        activityDao.insertActivity(GardenActivity(
            typeKey = "PLANTING",
            date = dateForYearMonth(2025, 3),
            description = "Plantation mars 2"
        ))
        activityDao.insertActivity(GardenActivity(
            typeKey = "HARVEST",
            date = dateForYearMonth(2025, 7),
            description = "Récolte juillet"
        ))

        val stats = GeneralStatisticsCalculator.calculateGeneralStatistics(context, database, selectedYear = 2025)
        val monthlyActivity = stats.trends.monthlyActivity
        assertTrue("March should have activities", (monthlyActivity[3] ?: 0) >= 2)
        assertTrue("July should have activities", (monthlyActivity[7] ?: 0) >= 1)
    }

    @Test
    fun withMultipleHarvests_ranksProduction() = runTest {
        val activityDao = database.gardenActivityDao()
        val seedDao = database.seedDao()
        val assocDao = database.activityPlantAssociationDao()

        val tomatoId = seedDao.insertSeed(Seed(
            name = "Tomate",
            categoryKey = "VEGETABLE",
            periods = emptyList(),
            syncToCalendar = false
        )).toInt()
        val carrotId = seedDao.insertSeed(Seed(
            name = "Carotte",
            categoryKey = "VEGETABLE",
            periods = emptyList(),
            syncToCalendar = false
        )).toInt()

        val harvest1Id = activityDao.insertActivity(GardenActivity(
            typeKey = "HARVEST",
            date = dateForYearMonth(2025, 7),
            description = "Récolte tomates",
            categoryKey = "VEGETABLE",
            quantity = 10f
        ))
        assocDao.insertActivitySeedAssociation(ActivitySeedAssociation(activityId = harvest1Id, seedId = tomatoId))

        val harvest2Id = activityDao.insertActivity(GardenActivity(
            typeKey = "HARVEST",
            date = dateForYearMonth(2025, 8),
            description = "Récolte carottes",
            categoryKey = "VEGETABLE",
            quantity = 3f
        ))
        assocDao.insertActivitySeedAssociation(ActivitySeedAssociation(activityId = harvest2Id, seedId = carrotId))

        val stats = GeneralStatisticsCalculator.calculateGeneralStatistics(context, database)
        val topPlants = stats.rankings.topProductivePlants
        assertTrue("Should have ranked plants", topPlants.isNotEmpty())
        assertEquals("Tomate should be top producer", "Tomate", topPlants[0].plantName)
    }

    @Test
    fun withNotes_countsNotes() = runTest {
        val noteDao = database.noteDao()

        noteDao.insertNote(Note(title = "Note 1", content = "Contenu 1", date = dateForYearMonth(2025, 4)))
        noteDao.insertNote(Note(title = "Note 2", content = "Contenu 2", date = dateForYearMonth(2025, 5)))
        noteDao.insertNote(Note(title = "Note 3", content = "Contenu 3", date = dateForYearMonth(2025, 6)))

        val stats = GeneralStatisticsCalculator.calculateGeneralStatistics(context, database)
        assertEquals(3, stats.gardenOverview.totalNotes)
    }
}
