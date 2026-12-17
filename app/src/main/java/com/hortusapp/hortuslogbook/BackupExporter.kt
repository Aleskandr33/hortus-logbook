package com.hortusapp.hortuslogbook

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedWriter

class BackupExporter(
    private val context: Context,
    private val database: GardenDatabase,
    private val json: Json,
    private val validator: BackupValidator,
    private val photoBackupHelper: PhotoBackupHelper = PhotoBackupHelper(context)
) {

    suspend fun createFullBackup(): BackupManager.BackupData = withContext(Dispatchers.IO) {
        val activities = database.gardenActivityDao().getAllActivities().first()

        val seeds = database.seedDao().getAllSeeds().first()
            .map { it.copy(photoPath = null) }

        val perennials = database.perennialDao().getAllPerennials().first()
            .map { it.copy(photoPath = null) }

        val notes = database.noteDao().getAllNotes().first()
            .map { it.copy(photoPath = null) }

        val activitySeedAssociations = try {
            database.activityPlantAssociationDao().getAllActivitySeedAssociations().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des associations activity-seed", e)
            emptyList()
        }

        val activityPerennialAssociations = try {
            database.activityPlantAssociationDao().getAllActivityPerennialAssociations().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des associations activity-perennial", e)
            emptyList()
        }

        val gardenPlans = try {
            database.gardenPlanDao().getAllGardenPlans().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des plans de jardin", e)
            emptyList()
        }

        val gardenPlots = try {
            database.gardenPlotDao().getAllPlots().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des parcelles", e)
            emptyList()
        }

        val plantPlacements = try {
            database.plantPlacementDao().getAllPlacements().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des placements de plantes", e)
            emptyList()
        }

        BackupManager.BackupData(
            version = getAppVersionCode(),
            activities = activities,
            seeds = seeds,
            perennials = perennials,
            notes = notes,
            activitySeedAssociations = activitySeedAssociations,
            activityPerennialAssociations = activityPerennialAssociations,
            gardenPlans = gardenPlans,
            gardenPlots = gardenPlots,
            plantPlacements = plantPlacements,
            plantProblems = database.plantProblemDao().getAllProblems().first()
        )
    }

    suspend fun createSelectiveBackup(selectedCategories: Set<BackupDataCategory>): BackupManager.BackupData = withContext(Dispatchers.IO) {
        BackupManager.BackupData(
            version = getAppVersionCode(),
            activities = if (BackupDataCategory.ACTIVITIES in selectedCategories) {
                database.gardenActivityDao().getAllActivities().first()
            } else emptyList(),
            seeds = if (BackupDataCategory.SEEDS in selectedCategories) {
                database.seedDao().getAllSeeds().first().map { it.copy(photoPath = null) }
            } else emptyList(),
            perennials = if (BackupDataCategory.PERENNIALS in selectedCategories) {
                database.perennialDao().getAllPerennials().first().map { it.copy(photoPath = null) }
            } else emptyList(),
            notes = if (BackupDataCategory.NOTES in selectedCategories) {
                database.noteDao().getAllNotes().first().map { it.copy(photoPath = null) }
            } else emptyList(),
            activitySeedAssociations = if (BackupDataCategory.ASSOCIATIONS in selectedCategories) {
                try {
                    database.activityPlantAssociationDao().getAllActivitySeedAssociations().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des associations activity-seed", e)
                    emptyList()
                }
            } else emptyList(),
            activityPerennialAssociations = if (BackupDataCategory.ASSOCIATIONS in selectedCategories) {
                try {
                    database.activityPlantAssociationDao().getAllActivityPerennialAssociations().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des associations activity-perennial", e)
                    emptyList()
                }
            } else emptyList(),
            gardenPlans = if (BackupDataCategory.GARDEN_PLANS in selectedCategories) {
                try {
                    database.gardenPlanDao().getAllGardenPlans().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des plans de jardin", e)
                    emptyList()
                }
            } else emptyList(),
            gardenPlots = if (BackupDataCategory.GARDEN_PLOTS in selectedCategories) {
                try {
                    database.gardenPlotDao().getAllPlots().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des parcelles", e)
                    emptyList()
                }
            } else emptyList(),
            plantPlacements = if (BackupDataCategory.PLANT_PLACEMENTS in selectedCategories) {
                try {
                    database.plantPlacementDao().getAllPlacements().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des placements de plantes", e)
                    emptyList()
                }
            } else emptyList(),
            plantProblems = if (BackupDataCategory.PLANT_PROBLEMS in selectedCategories) {
                database.plantProblemDao().getAllProblems().first()
            } else emptyList()
        )
    }

    suspend fun exportToUri(uri: Uri, rawBackup: BackupManager.BackupData): Boolean = withContext(Dispatchers.IO) {
        try {
            val checksum = validator.computeChecksum(rawBackup)
            val backup = rawBackup.copy(checksum = checksum)

            try {
                val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            } catch (_: Exception) {
            }

            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.bufferedWriter().use { writer ->
                    writeBackupChunked(writer, backup)
                    writer.flush()
                }
            } ?: run {
                return@withContext false
            }

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun writeBackupChunked(writer: BufferedWriter, backup: BackupManager.BackupData) {
        writer.write("{\"version\":")
        writer.write(backup.version.toString())
        writer.write(",\"timestamp\":")
        writer.write(backup.timestamp.toString())
        writer.write(",\"activities\":")
        writer.write(json.encodeToString(backup.activities))
        writer.write(",\"seeds\":")
        writer.write(json.encodeToString(backup.seeds))
        writer.write(",\"perennials\":")
        writer.write(json.encodeToString(backup.perennials))
        writer.write(",\"notes\":")
        writer.write(json.encodeToString(backup.notes))
        writer.write(",\"activitySeedAssociations\":")
        writer.write(json.encodeToString(backup.activitySeedAssociations))
        writer.write(",\"activityPerennialAssociations\":")
        writer.write(json.encodeToString(backup.activityPerennialAssociations))
        writer.write(",\"gardenPlans\":")
        writer.write(json.encodeToString(backup.gardenPlans))
        writer.write(",\"gardenPlots\":")
        writer.write(json.encodeToString(backup.gardenPlots))
        writer.write(",\"plantPlacements\":")
        writer.write(json.encodeToString(backup.plantPlacements))
        writer.write(",\"plantProblems\":")
        writer.write(json.encodeToString(backup.plantProblems))
        writer.write(",\"checksum\":")
        writer.write(json.encodeToString(backup.checksum))
        writer.write("}")
    }

    suspend fun createFullBackupWithPhotos(): BackupManager.BackupData = withContext(Dispatchers.IO) {
        val activities = database.gardenActivityDao().getAllActivities().first()
        val seeds = database.seedDao().getAllSeeds().first()
        val perennials = database.perennialDao().getAllPerennials().first()
        val notes = database.noteDao().getAllNotes().first()

        val activitySeedAssociations = try {
            database.activityPlantAssociationDao().getAllActivitySeedAssociations().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des associations activity-seed", e)
            emptyList()
        }

        val activityPerennialAssociations = try {
            database.activityPlantAssociationDao().getAllActivityPerennialAssociations().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des associations activity-perennial", e)
            emptyList()
        }

        val gardenPlans = try {
            database.gardenPlanDao().getAllGardenPlans().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des plans de jardin", e)
            emptyList()
        }

        val gardenPlots = try {
            database.gardenPlotDao().getAllPlots().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des parcelles", e)
            emptyList()
        }

        val plantPlacements = try {
            database.plantPlacementDao().getAllPlacements().first()
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de la récupération des placements de plantes", e)
            emptyList()
        }

        BackupManager.BackupData(
            version = getAppVersionCode(),
            activities = activities,
            seeds = seeds,
            perennials = perennials,
            notes = notes,
            activitySeedAssociations = activitySeedAssociations,
            activityPerennialAssociations = activityPerennialAssociations,
            gardenPlans = gardenPlans,
            gardenPlots = gardenPlots,
            plantPlacements = plantPlacements,
            plantProblems = database.plantProblemDao().getAllProblems().first()
        )
    }

    suspend fun createSelectiveBackupWithPhotos(selectedCategories: Set<BackupDataCategory>): BackupManager.BackupData = withContext(Dispatchers.IO) {
        BackupManager.BackupData(
            version = getAppVersionCode(),
            activities = if (BackupDataCategory.ACTIVITIES in selectedCategories) {
                database.gardenActivityDao().getAllActivities().first()
            } else emptyList(),
            seeds = if (BackupDataCategory.SEEDS in selectedCategories) {
                database.seedDao().getAllSeeds().first()
            } else emptyList(),
            perennials = if (BackupDataCategory.PERENNIALS in selectedCategories) {
                database.perennialDao().getAllPerennials().first()
            } else emptyList(),
            notes = if (BackupDataCategory.NOTES in selectedCategories) {
                database.noteDao().getAllNotes().first()
            } else emptyList(),
            activitySeedAssociations = if (BackupDataCategory.ASSOCIATIONS in selectedCategories) {
                try {
                    database.activityPlantAssociationDao().getAllActivitySeedAssociations().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des associations activity-seed", e)
                    emptyList()
                }
            } else emptyList(),
            activityPerennialAssociations = if (BackupDataCategory.ASSOCIATIONS in selectedCategories) {
                try {
                    database.activityPlantAssociationDao().getAllActivityPerennialAssociations().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des associations activity-perennial", e)
                    emptyList()
                }
            } else emptyList(),
            gardenPlans = if (BackupDataCategory.GARDEN_PLANS in selectedCategories) {
                try {
                    database.gardenPlanDao().getAllGardenPlans().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des plans de jardin", e)
                    emptyList()
                }
            } else emptyList(),
            gardenPlots = if (BackupDataCategory.GARDEN_PLOTS in selectedCategories) {
                try {
                    database.gardenPlotDao().getAllPlots().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des parcelles", e)
                    emptyList()
                }
            } else emptyList(),
            plantPlacements = if (BackupDataCategory.PLANT_PLACEMENTS in selectedCategories) {
                try {
                    database.plantPlacementDao().getAllPlacements().first()
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de la récupération des placements de plantes", e)
                    emptyList()
                }
            } else emptyList(),
            plantProblems = if (BackupDataCategory.PLANT_PROBLEMS in selectedCategories) {
                database.plantProblemDao().getAllProblems().first()
            } else emptyList()
        )
    }

    suspend fun exportWithPhotosToUri(uri: Uri, rawBackup: BackupManager.BackupData): Boolean = withContext(Dispatchers.IO) {
        try {
            val checksum = validator.computeChecksum(rawBackup)
            val backup = rawBackup.copy(checksum = checksum)
            val jsonString = json.encodeToString(backup)

            val photoPaths = photoBackupHelper.collectPhotoPaths(backup)
            val jsonWithRelativePaths = photoBackupHelper.replaceAbsolutePathsWithRelative(jsonString, photoPaths)

            try {
                val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            } catch (_: Exception) {
            }

            photoBackupHelper.createZipBackup(uri, jsonWithRelativePaths, photoPaths)
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de l'export avec photos", e)
            false
        }
    }

    fun getAppVersionCode(): Int {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode
        }
    }
}
