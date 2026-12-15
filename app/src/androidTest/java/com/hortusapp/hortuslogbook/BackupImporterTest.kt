package com.hortusapp.hortuslogbook

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests de la restauration complète d'une sauvegarde (remplacement des données).
 */
@RunWith(AndroidJUnit4::class)
class BackupImporterTest {

    private lateinit var context: Context
    private lateinit var database: GardenDatabase
    private lateinit var importer: BackupImporter

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, GardenDatabase::class.java).build()
        val json = Json { ignoreUnknownKeys = true }
        importer = BackupImporter(context, database, json, BackupValidator(json))
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** Sauvegarde complète avec des données qui dépendent les unes des autres. */
    private fun fullBackup() = BackupManager.BackupData(
        version = 24,
        activities = listOf(
            GardenActivity(id = 10, typeKey = "PLANTING", date = 1_700_000_000_000, description = "Plantation"),
            GardenActivity(id = 11, typeKey = "HARVEST", date = 1_700_100_000_000, description = "Récolte")
        ),
        seeds = listOf(
            Seed(id = 20, name = "Tomate", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false)
        ),
        perennials = listOf(
            Perennial(id = 30, name = "Pommier", typeKey = "TREE", periods = emptyList(), syncToCalendar = false)
        ),
        notes = listOf(Note(id = 40, title = "Note", content = "Contenu")),
        activitySeedAssociations = listOf(ActivitySeedAssociation(activityId = 10, seedId = 20)),
        activityPerennialAssociations = listOf(ActivityPerennialAssociation(activityId = 11, perennialId = 30)),
        gardenPlans = listOf(GardenPlan(id = 50, name = "Jardin", widthCm = 500, heightCm = 300)),
        gardenPlots = listOf(
            GardenPlot(
                id = 60, gardenPlanId = 50, name = "Verger", shapeKey = "RECTANGLE",
                xPosition = 0f, yPosition = 0f, widthCm = 400, heightCm = 200
            )
        ),
        plantPlacements = listOf(
            PlantPlacement(
                gardenPlotId = 60, perennialId = 30, name = "Pommier",
                xPosition = 100f, yPosition = 100f, widthCm = 100, heightCm = 100
            )
        )
    )

    private suspend fun insertExistingData() {
        database.seedDao().insertSeed(
            Seed(id = 1, name = "Ancienne graine", categoryKey = "VEGETABLE", periods = emptyList(), syncToCalendar = false)
        )
        database.noteDao().insertNote(Note(id = 2, title = "Ancienne note", content = "À conserver si échec"))
    }

    @Test
    fun restore_replacesAllDataIncludingDependentRows() = runBlocking {
        insertExistingData()

        importer.restoreBackupInTransaction(fullBackup())

        assertEquals(listOf("Tomate"), database.seedDao().getAllSeeds().first().map { it.name })
        assertEquals(1, database.perennialDao().getAllPerennials().first().size)
        assertEquals(2, database.gardenActivityDao().getAllActivities().first().size)
        assertEquals(listOf("Note"), database.noteDao().getAllNotes().first().map { it.title })
        val associations = database.activityPlantAssociationDao()
        assertEquals(1, associations.getAllActivitySeedAssociations().first().size)
        assertEquals(1, associations.getAllActivityPerennialAssociations().first().size)
        assertEquals(1, database.gardenPlanDao().getAllGardenPlans().first().size)
        assertEquals(1, database.plantPlacementDao().getAllPlacements().first().size)
    }

    @Test
    fun restore_withInvalidReference_keepsExistingData() = runBlocking {
        insertExistingData()

        // Association vers une activité absente de la sauvegarde : l'insertion échoue
        val brokenBackup = fullBackup().copy(
            activitySeedAssociations = listOf(ActivitySeedAssociation(activityId = 999, seedId = 20))
        )

        val failed = runCatching { importer.restoreBackupInTransaction(brokenBackup) }.isFailure
        assertTrue("La restauration d'une sauvegarde incohérente doit échouer", failed)

        // La transaction est annulée : rien n'a été effacé ni ajouté
        assertEquals(listOf("Ancienne graine"), database.seedDao().getAllSeeds().first().map { it.name })
        assertEquals(listOf("Ancienne note"), database.noteDao().getAllNotes().first().map { it.title })
        assertTrue(database.gardenActivityDao().getAllActivities().first().isEmpty())
    }
}
