package com.hortusapp.hortuslogbook

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests instrumentalisés pour les migrations de la base de données Room.
 * Vérifie que chaque migration critique préserve l'intégrité des données.
 */
@RunWith(AndroidJUnit4::class)
class GardenDatabaseMigrationTest {

    private val testDbName = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        GardenDatabase::class.java.canonicalName!!,
        FrameworkSQLiteOpenHelperFactory()
    )

    /**
     * Migration 9 -> 10 : Création des tables d'association activités-plantes.
     */
    @Test
    fun migrate9To10_createsAssociationTables() {
        // Créer la base en version 9
        helper.createDatabase(testDbName, 9).apply {
            // Insérer une activité et un seed de test
            execSQL("""
                INSERT INTO activities (id, type_key, date, description)
                VALUES (1, 'SOWING', 1700000000000, 'Test sowing')
            """)
            execSQL("""
                INSERT INTO seeds (id, name, category_key, periods, sync_to_calendar)
                VALUES (1, 'Tomate', 'VEGETABLE', '[]', 0)
            """)
            close()
        }

        // Exécuter la migration
        val db = helper.runMigrationsAndValidate(testDbName, 10, true)

        // Vérifier que les tables d'association existent
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='activity_seed_associations'").use { cursor ->
            assertTrue("Table activity_seed_associations should exist", cursor.moveToFirst())
        }
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='activity_perennial_associations'").use { cursor ->
            assertTrue("Table activity_perennial_associations should exist", cursor.moveToFirst())
        }

        // Vérifier qu'on peut insérer une association
        db.execSQL("INSERT INTO activity_seed_associations (activity_id, seed_id) VALUES (1, 1)")
        db.query("SELECT * FROM activity_seed_associations").use { cursor ->
            assertTrue("Should have 1 association", cursor.moveToFirst())
            assertEquals(1L, cursor.getLong(cursor.getColumnIndexOrThrow("activity_id")))
            assertEquals(1L, cursor.getLong(cursor.getColumnIndexOrThrow("seed_id")))
        }

        // Vérifier que les données originales sont préservées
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
                INSERT INTO activities (id, type_key, date, description)
                VALUES (1, 'SOWING', 1700000000000, 'Test')
            """)
            execSQL("""
                INSERT INTO seeds (id, name, category_key, periods, sync_to_calendar)
                VALUES (1, 'Tomate', 'VEGETABLE', '[]', 0)
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 11, true)

        // Vérifier que les tables existent après recréation
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='activity_seed_associations'").use { cursor ->
            assertTrue("Table should exist after recreation", cursor.moveToFirst())
        }

        // Vérifier que l'index unique existe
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
                INSERT INTO activities (id, type_key, date, description)
                VALUES (1, 'PLANTING', 1700000000000, 'Planting test')
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 12, true)

        // Vérifier que la colonne plants_count existe
        db.query("SELECT plants_count FROM activities WHERE id = 1").use { cursor ->
            assertTrue("Should find the activity", cursor.moveToFirst())
            assertTrue("plants_count should be null by default", cursor.isNull(0))
        }

        // Vérifier qu'on peut mettre à jour plants_count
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

        val db = helper.runMigrationsAndValidate(testDbName, 14, true)

        // Vérifier que les 3 tables de plan existent
        val expectedTables = listOf("garden_plans", "garden_plots", "plant_placements")
        for (tableName in expectedTables) {
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$tableName'").use { cursor ->
                assertTrue("Table $tableName should exist", cursor.moveToFirst())
            }
        }

        // Insérer un plan de test
        val now = System.currentTimeMillis()
        db.execSQL("""
            INSERT INTO garden_plans (id, name, width_cm, height_cm, grid_size_cm, is_default, created_date, last_modified_date)
            VALUES (1, 'Mon Potager', 500, 300, 10, 1, $now, $now)
        """)

        // Insérer une parcelle liée au plan
        db.execSQL("""
            INSERT INTO garden_plots (id, garden_plan_id, name, shape_key, x_position, y_position, width_cm, height_cm)
            VALUES (1, 1, 'Parcelle A', 'RECTANGLE', 0.0, 0.0, 200, 100)
        """)

        // Vérifier l'insertion
        db.query("SELECT * FROM garden_plans").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Mon Potager", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        }

        db.query("SELECT * FROM garden_plots WHERE garden_plan_id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Parcelle A", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        }

        db.close()
    }

    /**
     * Migration 18 -> 19 : Ajout de la colonne multiplication_method_key.
     */
    @Test
    fun migrate18To19_addsMultiplicationMethodColumn() {
        helper.createDatabase(testDbName, 18).apply {
            execSQL("""
                INSERT INTO activities (id, type_key, date, description)
                VALUES (1, 'MULTIPLICATION', 1700000000000, 'Bouturage test')
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 19, true)

        // Vérifier que la colonne existe et est nullable
        db.query("SELECT multiplication_method_key FROM activities WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue("multiplication_method_key should be null by default", cursor.isNull(0))
        }

        // Vérifier qu'on peut assigner une méthode
        db.execSQL("UPDATE activities SET multiplication_method_key = 'CUTTING' WHERE id = 1")
        db.query("SELECT multiplication_method_key FROM activities WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("CUTTING", cursor.getString(0))
        }

        db.close()
    }

    /**
     * Migration 20 -> 21 : Migration des catégories FRUIT vers les bonnes catégories.
     */
    @Test
    fun migrate20To21_migratesFruitCategory() {
        helper.createDatabase(testDbName, 20).apply {
            // Insérer des activités avec la catégorie FRUIT
            execSQL("""
                INSERT INTO activities (id, type_key, date, description, category_key)
                VALUES (1, 'HARVEST', 1700000000000, 'Récolte pommes', 'FRUIT')
            """)
            execSQL("""
                INSERT INTO activities (id, type_key, date, description, category_key)
                VALUES (2, 'HARVEST', 1700000000000, 'Récolte tomates', 'VEGETABLE')
            """)
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 21, true)

        // Vérifier que la catégorie FRUIT a été migrée vers TREE_FRUIT
        db.query("SELECT category_key FROM activities WHERE id = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("TREE_FRUIT", cursor.getString(0))
        }

        // Vérifier que les autres catégories ne sont pas affectées
        db.query("SELECT category_key FROM activities WHERE id = 2").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("VEGETABLE", cursor.getString(0))
        }

        db.close()
    }

    /**
     * Test de la chaîne complète de migration 9 -> 21.
     * Vérifie que toutes les migrations s'exécutent en séquence sans erreur.
     */
    @Test
    fun migrateAll_from9To21_succeeds() {
        helper.createDatabase(testDbName, 9).apply {
            execSQL("""
                INSERT INTO activities (id, type_key, date, description)
                VALUES (1, 'SOWING', 1700000000000, 'Test migration complète')
            """)
            execSQL("""
                INSERT INTO seeds (id, name, category_key, periods, sync_to_calendar)
                VALUES (1, 'Tomate Roma', 'VEGETABLE', '[]', 1)
            """)
            close()
        }

        // Exécuter toutes les migrations d'un coup
        val db = helper.runMigrationsAndValidate(testDbName, 21, true)

        // Vérifier que les données originales sont préservées
        db.query("SELECT description FROM activities WHERE id = 1").use { cursor ->
            assertTrue("Activity should survive all migrations", cursor.moveToFirst())
            assertEquals("Test migration complète", cursor.getString(0))
        }

        db.query("SELECT name, sync_to_calendar FROM seeds WHERE id = 1").use { cursor ->
            assertTrue("Seed should survive all migrations", cursor.moveToFirst())
            assertEquals("Tomate Roma", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
        }

        // Vérifier que toutes les nouvelles tables existent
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
}
