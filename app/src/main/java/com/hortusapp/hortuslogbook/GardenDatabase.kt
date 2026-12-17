package com.hortusapp.hortuslogbook

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.concurrent.TimeUnit


@Database(
    entities = [
        GardenActivity::class,
        Seed::class,
        Perennial::class,
        Note::class,
        ActivitySeedAssociation::class,
        ActivityPerennialAssociation::class,
        GardenPlan::class,
        GardenPlot::class,
        PlantPlacement::class,
        PlantProblem::class
               ],
    version = 31,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class GardenDatabase : RoomDatabase() {
    abstract fun gardenActivityDao(): GardenActivityDao
    abstract fun seedDao(): SeedDao
    abstract fun perennialDao(): PerennialDao
    abstract fun noteDao(): NoteDao
    abstract fun activityPlantAssociationDao(): ActivityPlantAssociationDao
    abstract fun gardenPlanDao(): GardenPlanDao
    abstract fun gardenPlotDao(): GardenPlotDao
    abstract fun plantPlacementDao(): PlantPlacementDao
    abstract fun plantProblemDao(): PlantProblemDao

    companion object {
        private const val DATABASE_NAME = "garden_database"

        @Volatile
        private var INSTANCE: GardenDatabase? = null

        // Gestionnaire d'erreurs pour les migrations
        private fun handleMigrationError(context: Context, e: Exception): GardenDatabase {
            android.util.Log.e("GardenDatabase", "Migration error: ${e.message}")

            // Créer un nom de fichier pour sauvegarder la base
            val timestamp = System.currentTimeMillis()
            val backupDbName = "${DATABASE_NAME}_backup_$timestamp.db"

            try {
                // Copier la base de données existante dans un fichier de sauvegarde
                val originalFile = context.getDatabasePath(DATABASE_NAME)
                val backupFile = context.getDatabasePath(backupDbName)

                if (originalFile.exists()) {
                    originalFile.copyTo(backupFile, overwrite = true)
                    android.util.Log.i("GardenDatabase", "Database backed up to $backupDbName")
                }

                // Créer une nouvelle base de données (cela supprimera l'ancienne)
                context.deleteDatabase(DATABASE_NAME)
                android.util.Log.w("GardenDatabase", "Created new database after migration failure")

            } catch (copyError: Exception) {
                android.util.Log.e("GardenDatabase", "Failed to backup database: ${copyError.message}")
            }

            // Retourner une nouvelle instance de base de données
            return Room.databaseBuilder(context.applicationContext, GardenDatabase::class.java, DATABASE_NAME).build()
        }

        fun getInstance(context: Context): GardenDatabase {
            return INSTANCE ?: synchronized(this) {
                try {
                    // Tenter de construire la base de données avec toutes les migrations
                    val instance = Room.databaseBuilder(
                        context.applicationContext,
                        GardenDatabase::class.java,
                        DATABASE_NAME
                    )
                        .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
                        // Utilisation d'un RoomDatabase.Callback pour gérer les erreurs de migration
                        .addCallback(object : Callback() {
                            override fun onOpen(db: SupportSQLiteDatabase) {
                                super.onOpen(db)
                                // Vérification d'intégrité conditionnelle :
                                // seulement si crash détecté ou 7+ jours depuis le dernier check
                                val prefs = context.applicationContext.getSharedPreferences("db_health", Context.MODE_PRIVATE)
                                val lastCheck = prefs.getLong("last_integrity_check", 0L)
                                val cleanShutdown = prefs.getBoolean("clean_shutdown", true)
                                val now = System.currentTimeMillis()
                                val sevenDays = TimeUnit.DAYS.toMillis(7)

                                if (!cleanShutdown || (now - lastCheck > sevenDays)) {
                                    android.util.Log.i("GardenDatabase", "Running integrity check (cleanShutdown=$cleanShutdown, daysSinceLastCheck=${TimeUnit.MILLISECONDS.toDays(now - lastCheck)})")
                                    db.query("PRAGMA integrity_check").use { cursor ->
                                        if (cursor.moveToFirst()) {
                                            val result = cursor.getString(0)
                                            if (result != "ok") {
                                                android.util.Log.e("GardenDatabase", "Integrity check failed: $result")
                                            }
                                        }
                                    }
                                    prefs.edit()
                                        .putLong("last_integrity_check", now)
                                        .putBoolean("clean_shutdown", false)
                                        .apply()
                                } else {
                                    android.util.Log.d("GardenDatabase", "Skipping integrity check (clean shutdown, last check ${TimeUnit.MILLISECONDS.toDays(now - lastCheck)} days ago)")
                                }
                            }
                        })
                        .build()

                    INSTANCE = instance
                    instance
                } catch (e: Exception) {
                    // En cas d'erreur de migration, gérer de manière sécurisée
                    android.util.Log.e("GardenDatabase", "Error opening database: ${e.message}")
                    val recoveryInstance = handleMigrationError(context, e)
                    INSTANCE = recoveryInstance
                    recoveryInstance
                }
            }
        }
    }
}
