package com.hortusapp.hortuslogbook

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests instrumentalisés pour les migrations de la base de données Room.
 * Vérifie que chaque migration critique préserve l'intégrité des données
 * et produit exactement le schéma exporté (app/schemas/).
 */
@RunWith(AndroidJUnit4::class)
class GardenDatabaseMigrationTest {

    private val testDbName = "migration-test"
    // Dernier schéma exporté (généré depuis @Database) : ne reste jamais en retard sur l'application
    private val latestVersion = InstrumentationRegistry.getInstrumentation().context.assets
        .list(GardenDatabase::class.java.canonicalName!!)!!
        .mapNotNull { it.removeSuffix(".json").toIntOrNull() }
        .max()
    private val migrations = DatabaseMigrations.ALL_MIGRATIONS

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        GardenDatabase::class.java
    )

    /**
     * Migrations 9 -> 10 -> 11 : création des tables d'association activités-plantes.
     * La version 10 seule ne correspond pas exactement à son schéma exporté
     * (contraintes d'unicité écrites différemment) ; la migration 10 -> 11
     * recrée ces tables proprement, on valide donc le résultat en version 11.
     */
    @Test
    fun migrate9To11_createsAssociationTables() {
        helper.createDatabase(testDbName, 9).apply {
            execSQL("""
                INSERT INTO activities (id, type, date, description)
                VALUES (1, 'SOWING', 1700000000000, 'Test sowing')
            """)
            execSQL("""
                INSERT INTO seeds (id, name, category_key, periods, sync_to_calendar)
                VALUES (1, 'Tomate', 'VEGETABLE', '[]', 0)
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 11, true, *migrations)

        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='activity_seed_associations'").use { cursor ->
            assertTrue("Table activity_seed_associations should exist", cursor.moveToFirst())
        }
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='activity_perennial_associations'").use { cursor ->
            assertTrue("Table activity_perennial_associations should exist", cursor.moveToFirst())
        }

        // On peut lier l'activité à la graine
        db.execSQL("INSERT INTO activity_seed_associations (activity_id, seed_id) VALUES (1, 1)")
        db.query("SELECT * FROM activity_seed_associations").use { cursor ->
            assertTrue("Should have 1 association", cursor.moveToFirst())
            assertEquals(1L, cursor.getLong(cursor.getColumnIndexOrThrow("activity_id")))
            assertEquals(1L, cursor.getLong(cursor.getColumnIndexOrThrow("seed_id")))
        }

        // Les données d'origine sont préservées
        db.query("SELECT * FROM activities WHERE id = 1").use { cursor ->
            assertTrue("Original activity should still exist", cursor.moveToFirst())
            assertEquals("Test sowing", cursor.getString(cursor.getColumnIndexOrThrow("description")))
        }

        db.close()
    }

    /**
     * Migration 10 -> 11 : Recréation des tables d'association avec index uniques.
     */
    @Test
    fun migrate10To11_recreatesAssociationTablesWithUniqueIndex() {
        helper.createDatabase(testDbName, 10).apply {
            execSQL("""
                INSERT INTO activities (id, type, date, description)
                VALUES (1, 'SOWING', 1700000000000, 'Test')
            """)
            execSQL("""
                INSERT INTO seeds (id, name, category_key, periods, sync_to_calendar)
                VALUES (1, 'Tomate', 'VEGETABLE', '[]', 0)
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 11, true, *migrations)

        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='activity_seed_associations'").use { cursor ->
            assertTrue("Table should exist after recreation", cursor.moveToFirst())
        }
        db.query("SELECT name FROM sqlite_master WHERE type='index' AND name='index_activity_seed_associations_activity_id_seed_id'").use { cursor ->
            assertTrue("Unique index should exist", cursor.moveToFirst())
        }

        db.close()
    }

    /**
     * Migration 11 -> 12 : Ajout de la colonne plants_count.
     */
    @Test
    fun migrate11To12_addsPlantCountColumn() {
        helper.createDatabase(testDbName, 11).apply {
            execSQL("""
                INSERT INTO activities (id, type, date, description)
                VALUES (1, 'PLANTING', 1700000000000, 'Planting test')
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 12, true, *migrations)

        db.query("SELECT plants_count FROM activities WHERE id = 1").use { cursor ->
            assertTrue("Should find the activity", cursor.moveToFirst())
            assertTrue("plants_count should be null by default", cursor.isNull(0))
        }

        db.execSQL("UPDATE activities SET plants_count = 5 WHERE id = 1")
        db.query("SELECT plants_count FROM activities WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(5, cursor.getInt(0))
        }

        db.close()
    }

    /**
     * Migration 13 -> 14 : Création des tables de plan de jardin.
     */
    @Test
    fun migrate13To14_createsGardenPlanTables() {
        helper.createDatabase(testDbName, 13).apply {
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 14, true, *migrations)

        val expectedTables = listOf("garden_plans", "garden_plots", "plant_placements")
        for (tableName in expectedTables) {
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$tableName'").use { cursor ->
                assertTrue("Table $tableName should exist", cursor.moveToFirst())
            }
        }

        db.close()
    }

    /**
     * Migration 18 -> 19 : Ajout de la colonne multiplication_method.
     */
    @Test
    fun migrate18To19_addsMultiplicationMethodColumn() {
        helper.createDatabase(testDbName, 18).apply {
            execSQL("""
                INSERT INTO activities (id, type, date, description, is_completed)
                VALUES (1, 'CUTTING', 1700000000000, 'Bouturage test', 0)
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 19, true, *migrations)

        db.query("SELECT multiplication_method FROM activities WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue("multiplication_method should be null by default", cursor.isNull(0))
        }

        db.close()
    }

    /**
     * Migration 19 -> 20 : les anciens types CUTTING / GRAFTING deviennent
     * MULTIPLICATION avec la méthode correspondante.
     */
    @Test
    fun migrate19To20_convertsCuttingAndGraftingToMultiplication() {
        helper.createDatabase(testDbName, 19).apply {
            execSQL("""
                INSERT INTO activities (id, type, date, description, is_completed)
                VALUES (1, 'CUTTING', 1700000000000, 'Bouture rosier', 0)
            """)
            execSQL("""
                INSERT INTO activities (id, type, date, description, is_completed)
                VALUES (2, 'GRAFTING', 1700000000000, 'Greffe pommier', 0)
            """)
            execSQL("""
                INSERT INTO activities (id, type, date, description, is_completed)
                VALUES (3, 'SOWING', 1700000000000, 'Semis tomates', 0)
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 20, true, *migrations)

        db.query("SELECT type, multiplication_method FROM activities ORDER BY id").use { cursor ->
            assertTrue(cursor.moveToNext())
            assertEquals("MULTIPLICATION", cursor.getString(0))
            assertEquals("CUTTING", cursor.getString(1))

            assertTrue(cursor.moveToNext())
            assertEquals("MULTIPLICATION", cursor.getString(0))
            assertEquals("GRAFTING", cursor.getString(1))

            assertTrue(cursor.moveToNext())
            assertEquals("SOWING", cursor.getString(0))
            assertTrue("Other activities keep a null method", cursor.isNull(1))
        }

        db.close()
    }

    /**
     * Migration 20 -> 21 : les graines de catégorie FRUIT passent en VEGETABLE.
     */
    @Test
    fun migrate20To21_migratesFruitSeedsToVegetable() {
        helper.createDatabase(testDbName, 20).apply {
            execSQL("""
                INSERT INTO seeds (id, name, category_key, periods, sync_to_calendar)
                VALUES (1, 'Tomate', 'FRUIT', '[]', 0)
            """)
            execSQL("""
                INSERT INTO seeds (id, name, category_key, periods, sync_to_calendar)
                VALUES (2, 'Capucine', 'FLOWER', '[]', 0)
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 21, true, *migrations)

        db.query("SELECT category_key FROM seeds WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("VEGETABLE", cursor.getString(0))
        }
        db.query("SELECT category_key FROM seeds WHERE id = 2").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Other categories are unchanged", "FLOWER", cursor.getString(0))
        }

        db.close()
    }

    /**
     * 24 -> 25 : catégorie de récolte portée par la plante.
     * Priorité à l'historique des récoltes, sinon déduction depuis la catégorie ou le type.
     */
    @Test
    fun migrate24To25_fillsHarvestCategoryFromHistoryThenFromCategory() {
        helper.createDatabase(testDbName, 24).apply {
            // Annuelles
            execSQL("INSERT INTO seeds (id, name, category_key) VALUES (1, 'Melon', 'VEGETABLE')")
            execSQL("INSERT INTO seeds (id, name, category_key) VALUES (2, 'Basilic', 'HERB')")
            execSQL("INSERT INTO seeds (id, name, category_key) VALUES (3, 'Phacélie', 'GREEN_MANURE')")
            // Vivaces
            execSQL("INSERT INTO perennials (id, name, type_key) VALUES (1, 'Pommier', 'TREE')")
            execSQL("INSERT INTO perennials (id, name, type_key) VALUES (2, 'Pleurote', 'MUSHROOM')")
            execSQL("INSERT INTO perennials (id, name, type_key) VALUES (3, 'Lavande', 'BUSH')")
            // Récoltes : melon 2 x FRUIT et 1 x VEGETABLE, pommier 1 x FRUIT
            execSQL("INSERT INTO activities (id, type, date, description, category, is_completed) VALUES (1, 'HARVEST', 1, 'Melon', 'FRUIT', 1)")
            execSQL("INSERT INTO activities (id, type, date, description, category, is_completed) VALUES (2, 'HARVEST', 2, 'Melon', 'FRUIT', 1)")
            execSQL("INSERT INTO activities (id, type, date, description, category, is_completed) VALUES (3, 'HARVEST', 3, 'Melon', 'VEGETABLE', 1)")
            execSQL("INSERT INTO activities (id, type, date, description, category, is_completed) VALUES (4, 'HARVEST', 4, 'Pommes', 'FRUIT', 1)")
            // Une activité qui n'est pas une récolte est ignorée
            execSQL("INSERT INTO activities (id, type, date, description, category, is_completed) VALUES (5, 'SOWING', 5, 'Basilic', 'OTHER', 1)")
            execSQL("INSERT INTO activity_seed_associations (activity_id, seed_id) VALUES (1, 1)")
            execSQL("INSERT INTO activity_seed_associations (activity_id, seed_id) VALUES (2, 1)")
            execSQL("INSERT INTO activity_seed_associations (activity_id, seed_id) VALUES (3, 1)")
            execSQL("INSERT INTO activity_seed_associations (activity_id, seed_id) VALUES (5, 2)")
            execSQL("INSERT INTO activity_perennial_associations (activity_id, perennial_id) VALUES (4, 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 25, true, *migrations)

        fun harvestCategory(table: String, id: Int): String? =
            db.query("SELECT harvest_category_key FROM $table WHERE id = $id").use { cursor ->
                assertTrue(cursor.moveToFirst())
                if (cursor.isNull(0)) null else cursor.getString(0)
            }

        assertEquals("Melon : catégorie la plus fréquente de ses récoltes", "FRUIT", harvestCategory("seeds", 1))
        assertEquals("Basilic : déduit de la catégorie", "HERB", harvestCategory("seeds", 2))
        assertNull("Engrais vert : pas de récolte", harvestCategory("seeds", 3))
        assertEquals("Pommier : d'après ses récoltes", "FRUIT", harvestCategory("perennials", 1))
        assertEquals("Champignon : déduit du type", "MUSHROOM", harvestCategory("perennials", 2))
        assertNull("Buisson sans récolte : à choisir par l'utilisateur", harvestCategory("perennials", 3))

        db.close()
    }

    @Test
    fun migrate25To26_addsSeedYearAndStockLevelEmpty() {
        helper.createDatabase(testDbName, 25).apply {
            execSQL("INSERT INTO seeds (id, name, category_key) VALUES (1, 'Panais', 'VEGETABLE')")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 26, true, *migrations)
        db.query("SELECT seed_year, stock_level_key FROM seeds WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue("Année non renseignée", cursor.isNull(0))
            assertTrue("Stock non renseigné", cursor.isNull(1))
        }
        db.close()
    }

    @Test
    fun migrate26To27_addsEmptyGerminationColumns() {
        helper.createDatabase(testDbName, 26).apply {
            execSQL("INSERT INTO activities (id, type, date, description, is_completed) VALUES (1, 'SOWING', 1, 'Carottes', 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 27, true, *migrations)
        db.query("SELECT seeds_sown, emergence_date, emerged_count FROM activities WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
            assertTrue(cursor.isNull(1))
            assertTrue(cursor.isNull(2))
        }
        db.close()
    }

    @Test
    fun migrate27To28_addsEmptySeriesColumns() {
        helper.createDatabase(testDbName, 27).apply {
            execSQL("INSERT INTO activities (id, type, date, description, is_completed) VALUES (1, 'SOWING', 1, 'Radis', 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 28, true, *migrations)
        db.query("SELECT series_id, series_index, series_size FROM activities WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
            assertTrue(cursor.isNull(1))
            assertTrue(cursor.isNull(2))
        }
        db.close()
    }

    @Test
    fun migrate28To29_addsSeedOriginAndExchangeFlag() {
        helper.createDatabase(testDbName, 28).apply {
            execSQL("INSERT INTO seeds (id, name, category_key) VALUES (1, 'Tomate', 'VEGETABLE')")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 29, true, *migrations)
        db.query("SELECT origin_key, origin_source, for_exchange FROM seeds WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
            assertTrue(cursor.isNull(1))
            assertEquals("Pas à l'échange par défaut", 0, cursor.getInt(2))
        }
        db.close()
    }

    @Test
    fun migrate29To30_notesGetEmptyPlantAndPlotLinks() {
        helper.createDatabase(testDbName, 29).apply {
            execSQL("INSERT INTO notes (id, title, content, date, photo_path) VALUES (1, 'Mildiou', 'Taches', 1700000000000, '/p.jpg')")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 30, true, *migrations)
        db.query("SELECT seed_ids, perennial_ids, garden_plot_id, photo_path FROM notes WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("[]", cursor.getString(0))
            assertEquals("[]", cursor.getString(1))
            assertTrue(cursor.isNull(2))
            assertEquals("/p.jpg", cursor.getString(3))
        }
        db.close()
    }

    @Test
    fun migrate30To31_createsEmptyProblemJournal() {
        helper.createDatabase(testDbName, 30).close()

        val db = helper.runMigrationsAndValidate(testDbName, 31, true, *migrations)
        db.execSQL("INSERT INTO plant_problems (problem_key, date) VALUES ('APHIDS', 1700000000000)")
        db.query("SELECT seed_ids, perennial_ids, garden_plot_id, treatment, outcome_key, notes, custom_name FROM plant_problems").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("[]", cursor.getString(0))
            assertEquals("[]", cursor.getString(1))
            assertTrue(cursor.isNull(2))
            assertEquals("", cursor.getString(3))
            assertEquals("ONGOING", cursor.getString(4))
            assertEquals("", cursor.getString(5))
            assertTrue(cursor.isNull(6))
        }
        db.close()
    }

    /**
     * Chaîne complète de migration 9 -> version actuelle.
     * Vérifie que toutes les migrations s'enchaînent et que le résultat
     * correspond exactement au schéma actuel de l'application.
     */
    @Test
    fun migrateAll_from9ToLatest_succeeds() {
        helper.createDatabase(testDbName, 9).apply {
            execSQL("""
                INSERT INTO activities (id, type, date, description)
                VALUES (1, 'SOWING', 1700000000000, 'Test migration complète')
            """)
            execSQL("""
                INSERT INTO seeds (id, name, category_key, periods, sync_to_calendar)
                VALUES (1, 'Tomate Roma', 'VEGETABLE', '[]', 1)
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, latestVersion, true, *migrations)

        db.query("SELECT description FROM activities WHERE id = 1").use { cursor ->
            assertTrue("Activity should survive all migrations", cursor.moveToFirst())
            assertEquals("Test migration complète", cursor.getString(0))
        }

        db.query("SELECT name, sync_to_calendar FROM seeds WHERE id = 1").use { cursor ->
            assertTrue("Seed should survive all migrations", cursor.moveToFirst())
            assertEquals("Tomate Roma", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
        }

        val expectedTables = listOf(
            "activities", "seeds", "perennials", "notes",
            "activity_seed_associations", "activity_perennial_associations",
            "garden_plans", "garden_plots", "plant_placements"
        )
        for (tableName in expectedTables) {
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$tableName'").use { cursor ->
                assertTrue("Table $tableName should exist after full migration", cursor.moveToFirst())
            }
        }

        db.close()
    }

    /**
     * Mise à jour depuis la 1.5.5 (base en version 25) jusqu'à la dernière version :
     * les données existantes sont conservées, les nouveaux champs sont vides, et
     * l'application relit tout normalement avec Room.
     */
    @Test
    fun migrateFrom155_keepsUserDataAndAppReadsIt() {
        helper.createDatabase(testDbName, 25).apply {
            execSQL("INSERT INTO seeds (id, name, variety, category_key, periods, price_per_kg, harvest_category_key) VALUES (1, 'Tomate', 'Cœur de bœuf', 'VEGETABLE', '[]', 4.5, 'VEGETABLE')")
            execSQL("INSERT INTO perennials (id, name, type_key, harvest_category_key) VALUES (1, 'Pommier', 'TREE', 'FRUIT')")
            execSQL("INSERT INTO activities (id, type, date, description, is_completed, completed_date, calendar_event_id) VALUES (1, 'SOWING', 1700000000000, 'Semis de tomates', 1, 1700000100000, 77)")
            execSQL("INSERT INTO activities (id, type, date, description, category, quantity, is_completed) VALUES (2, 'HARVEST', 1710000000000, 'Pommes', 'FRUIT', 3.5, 1)")
            execSQL("INSERT INTO activity_seed_associations (activity_id, seed_id) VALUES (1, 1)")
            execSQL("INSERT INTO activity_perennial_associations (activity_id, perennial_id) VALUES (2, 1)")
            execSQL("INSERT INTO notes (id, title, content, date, photo_path) VALUES (1, 'Floraison', 'Belle année', 1715000000000, '/n.jpg')")
            close()
        }

        helper.runMigrationsAndValidate(testDbName, latestVersion, true, *migrations).close()

        // Relecture par l'application elle-même (entités et convertisseurs Room)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val room = Room.databaseBuilder(context, GardenDatabase::class.java, testDbName)
            .addMigrations(*migrations)
            .build()
        try {
            runBlocking {
                val seed = room.seedDao().getAllSeeds().first().single()
                assertEquals("Tomate", seed.name)
                assertEquals("Cœur de bœuf", seed.variety)
                assertEquals(4.5f, seed.pricePerKg!!, 0.001f)
                assertEquals("VEGETABLE", seed.harvestCategoryKey)
                assertNull(seed.seedYear)
                assertNull(seed.stockLevelKey)
                assertNull(seed.originKey)
                assertFalse(seed.forExchange)

                val activities = room.gardenActivityDao().getAllActivities().first().associateBy { it.id }
                val sowing = activities.getValue(1L)
                assertTrue(sowing.isCompleted)
                assertEquals(1700000100000L, sowing.completedDate)
                assertEquals(77L, sowing.calendarEventId)
                assertNull(sowing.seedsSown)
                assertNull(sowing.seriesId)
                assertEquals(3.5f, activities.getValue(2L).quantity!!, 0.001f)

                val note = room.noteDao().getAllNotes().first().single()
                assertEquals("Floraison", note.title)
                assertEquals(1715000000000L, note.date)
                assertEquals(emptyList<Int>(), note.seedIds)
                assertNull(note.gardenPlotId)

                val associations = room.activityPlantAssociationDao()
                assertEquals(1, associations.getAllActivitySeedAssociations().first().size)
                assertEquals(1, associations.getAllActivityPerennialAssociations().first().size)
            }
        } finally {
            room.close()
        }
    }
}
