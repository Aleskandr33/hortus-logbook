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
 * Tests de la restauration complète d'une sauvegarde (remplacement des données)
 * et de la fusion avec les données existantes.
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
        plantProblems = listOf(PlantProblem(id = 70, problemKey = "APHIDS", seedIds = listOf(20))),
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
        assertEquals(listOf(20), database.plantProblemDao().getAllProblems().first().single().seedIds)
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

    /**
     * Fusion dans une base déjà remplie dont les identifiants recouvrent ceux de la sauvegarde :
     * chaque lien doit suivre le nouvel identifiant, jamais l'ancien.
     */
    @Test
    fun merge_remapsEveryLinkToTheNewIds_andDoesNotDuplicateOnSecondMerge() = runBlocking {
        // Données locales avec les mêmes identifiants que la sauvegarde
        database.gardenPlanDao().insertGardenPlan(GardenPlan(id = 50, name = "Potager", widthCm = 500, heightCm = 300))
        database.gardenPlotDao().insertPlot(
            GardenPlot(id = 60, gardenPlanId = 50, name = "Serre", shapeKey = "RECTANGLE",
                xPosition = 0f, yPosition = 0f, widthCm = 200, heightCm = 100)
        )
        database.seedDao().insertSeed(Seed(id = 20, name = "Courgette", categoryKey = "VEGETABLE", periods = emptyList()))
        database.seedDao().insertSeed(Seed(id = 21, name = "Tomate", categoryKey = "VEGETABLE", periods = emptyList()))
        database.gardenActivityDao().insertActivity(
            GardenActivity(id = 10, typeKey = "WATERING", date = 1_600_000_000_000, description = "Arrosage")
        )

        val base = fullBackup()
        val backup = base.copy(
            activities = base.activities.map { if (it.id == 10L) it.copy(gardenPlotId = 60, calendarEventId = 99) else it },
            notes = listOf(
                Note(id = 40, title = "Note", content = "Contenu", photoPath = "/p.jpg",
                    seedIds = listOf(20), perennialIds = listOf(30), gardenPlotId = 60)
            ),
            plantProblems = listOf(
                PlantProblem(id = 70, problemKey = "DOWNY_MILDEW", date = 1_700_200_000_000,
                    seedIds = listOf(20), perennialIds = listOf(30), gardenPlotId = 60, treatment = "Bouillie bordelaise")
            )
        )
        importer.mergeBackupInTransaction(backup)

        val plans = database.gardenPlanDao().getAllGardenPlans().first()
        val jardin = plans.single { it.name == "Jardin" }
        val verger = database.gardenPlotDao().getAllPlots().first().single { it.name == "Verger" }
        val seeds = database.seedDao().getAllSeeds().first()
        val pommier = database.perennialDao().getAllPerennials().first().single()
        val activities = database.gardenActivityDao().getAllActivities().first()
        val plantation = activities.single { it.description == "Plantation" }
        val recolte = activities.single { it.description == "Récolte" }
        val seedLinks = database.activityPlantAssociationDao().getAllActivitySeedAssociations().first()
        val perennialLinks = database.activityPlantAssociationDao().getAllActivityPerennialAssociations().first()

        // Plan et parcelle de la sauvegarde ajoutés, rattachés entre eux
        assertEquals(2, plans.size)
        assertEquals(jardin.id, verger.gardenPlanId)
        // « Tomate » reconnue : pas de doublon
        assertEquals(listOf("Courgette", "Tomate"), seeds.map { it.name }.sorted())
        val tomateId = seeds.single { it.name == "Tomate" }.id
        assertEquals(21, tomateId)

        // Activité de la sauvegarde : nouvel identifiant, parcelle suivie, agenda d'origine oublié
        assertNotEquals(10L, plantation.id)
        assertEquals(verger.id.toLong(), plantation.gardenPlotId)
        assertNull(plantation.calendarEventId)

        // Liens refaits vers les bons éléments ; l'« Arrosage » local (id 10) n'a rien reçu
        assertEquals(setOf(plantation.id to tomateId), seedLinks.map { it.activityId to it.seedId }.toSet())
        assertEquals(setOf(recolte.id to pommier.id), perennialLinks.map { it.activityId to it.perennialId }.toSet())

        // Note : plantes et parcelle suivies
        val note = database.noteDao().getAllNotes().first().single()
        assertEquals(listOf(tomateId), note.seedIds)
        assertEquals(listOf(pommier.id), note.perennialIds)
        assertEquals(verger.id, note.gardenPlotId)

        // Problème : mêmes liens que la note
        val problem = database.plantProblemDao().getAllProblems().first().single()
        assertEquals(listOf(tomateId), problem.seedIds)
        assertEquals(listOf(pommier.id), problem.perennialIds)
        assertEquals(verger.id, problem.gardenPlotId)
        assertEquals("Bouillie bordelaise", problem.treatment)

        // Emplacement dans la bonne parcelle, avec la bonne vivace
        val placement = database.plantPlacementDao().getAllPlacements().first().single()
        assertEquals(verger.id, placement.gardenPlotId)
        assertEquals(pommier.id, placement.perennialId)

        // Deuxième fusion de la même sauvegarde : rien n'est dupliqué
        importer.mergeBackupInTransaction(backup)
        assertEquals(3, database.gardenActivityDao().getAllActivities().first().size)
        assertEquals(2, database.seedDao().getAllSeeds().first().size)
        assertEquals(1, database.perennialDao().getAllPerennials().first().size)
        assertEquals(1, database.noteDao().getAllNotes().first().size)
        assertEquals(1, database.plantProblemDao().getAllProblems().first().size)
        assertEquals(2, database.gardenPlotDao().getAllPlots().first().size)
        assertEquals(1, database.plantPlacementDao().getAllPlacements().first().size)
        assertEquals(1, database.activityPlantAssociationDao().getAllActivitySeedAssociations().first().size)
    }
}
