package com.hortusapp.hortuslogbook

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

sealed class ImportResult {
    data class Success(val warnings: List<String> = emptyList()) : ImportResult()
    data class Error(val message: String) : ImportResult()

    val isSuccess: Boolean get() = this is Success
    val skippedEntities: List<String> get() = (this as? Success)?.warnings.orEmpty()
}

class BackupImporter(
    private val context: Context,
    private val database: GardenDatabase,
    private val json: Json,
    private val validator: BackupValidator,
    private val photoBackupHelper: PhotoBackupHelper = PhotoBackupHelper(context)
) {

    private fun readJsonFromUri(uri: Uri): String? {
        // Check if file is a ZIP (contains photos)
        if (photoBackupHelper.isZipFile(uri)) {
            return photoBackupHelper.extractZipBackup(uri)
        }
        // Plain JSON
        return context.contentResolver.openInputStream(uri)?.use { inputStream ->
            inputStream.bufferedReader().use { it.readText() }
        }
    }

    suspend fun importFromFile(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        try {
            val jsonString = readJsonFromUri(uri)
                ?: return@withContext ImportResult.Error("Cannot open file")

            val backup = json.decodeFromString<BackupManager.BackupData>(jsonString)

            if (!validator.verifyChecksum(backup)) {
                Log.e("BackupManager", "Checksum invalide : la sauvegarde est corrompue ou a été modifiée")
                return@withContext ImportResult.Error("Checksum invalid")
            }
            if (!validator.validateBackupStructure(backup)) {
                Log.e("BackupManager", "Structure de sauvegarde invalide")
                return@withContext ImportResult.Error("Invalid structure")
            }

            restoreBackup(backup)
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors de l'import de la sauvegarde", e)
            ImportResult.Error(e.localizedMessage ?: "Unknown error")
        }
    }

    suspend fun mergeFromFile(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        try {
            val jsonString = readJsonFromUri(uri)
                ?: return@withContext ImportResult.Error("Cannot open file")

            val backup = json.decodeFromString<BackupManager.BackupData>(jsonString)

            if (!validator.verifyChecksum(backup)) {
                Log.e("BackupManager", "Checksum invalide : la sauvegarde est corrompue ou a été modifiée")
                return@withContext ImportResult.Error("Checksum invalid")
            }
            if (!validator.validateBackupStructure(backup)) {
                Log.e("BackupManager", "Structure de sauvegarde invalide")
                return@withContext ImportResult.Error("Invalid structure")
            }

            mergeBackup(backup)
        } catch (e: Exception) {
            Log.e("BackupManager", "Erreur lors du merge de la sauvegarde", e)
            ImportResult.Error(e.localizedMessage ?: "Unknown error")
        }
    }

    private suspend fun restoreBackup(backupData: BackupManager.BackupData): ImportResult = withContext(Dispatchers.IO) {
        try {
            coroutineScope {
                database.runInTransaction {
                    // Vider les tables existantes
                    database.clearAllTables()

                    // Restaurer toutes les données
                    backupData.activities.forEach { activity ->
                        launch {
                            database.gardenActivityDao().insertActivity(activity)
                        }
                    }

                    backupData.seeds.forEach { seed ->
                        launch {
                            database.seedDao().insertSeed(seed)
                        }
                    }

                    backupData.perennials.forEach { perennial ->
                        launch {
                            database.perennialDao().insertPerennial(perennial)
                        }
                    }

                    backupData.notes.forEach { note ->
                        launch {
                            database.noteDao().insertNote(note)
                        }
                    }

                    // Restaurer les associations activités-plantes
                    backupData.activitySeedAssociations.forEach { association ->
                        launch {
                            database.activityPlantAssociationDao().insertActivitySeedAssociation(association)
                        }
                    }

                    backupData.activityPerennialAssociations.forEach { association ->
                        launch {
                            database.activityPlantAssociationDao().insertActivityPerennialAssociation(association)
                        }
                    }

                    // Restaurer les plans de jardin
                    backupData.gardenPlans.forEach { plan ->
                        launch {
                            database.gardenPlanDao().insertGardenPlan(plan)
                        }
                    }

                    // Restaurer les parcelles
                    backupData.gardenPlots.forEach { plot ->
                        launch {
                            database.gardenPlotDao().insertPlot(plot)
                        }
                    }

                    // Restaurer les placements de plantes
                    backupData.plantPlacements.forEach { placement ->
                        launch {
                            database.plantPlacementDao().insertPlacement(placement)
                        }
                    }
                }
            }
            ImportResult.Success()
        } catch (e: Exception) {
            e.printStackTrace()
            ImportResult.Error(e.localizedMessage ?: "Unknown error")
        }
    }

    private suspend fun mergeBackup(backupData: BackupManager.BackupData): ImportResult = withContext(Dispatchers.IO) {
        try {
            val warnings = mutableListOf<String>()
            // Récupérer les données existantes
            val existingSeeds = database.seedDao().getAllSeeds().first()
            val existingPerennials = database.perennialDao().getAllPerennials().first()
            val existingActivities = database.gardenActivityDao().getAllActivities().first()
            val existingNotes = database.noteDao().getAllNotes().first()

            // Récupérer les associations existantes
            val existingSeedAssociations = database.activityPlantAssociationDao().getAllActivitySeedAssociations().first()
            val existingPerennialAssociations = database.activityPlantAssociationDao().getAllActivityPerennialAssociations().first()

            // Récupérer les données de plans existantes
            val existingGardenPlans = database.gardenPlanDao().getAllGardenPlans().first()
            val existingGardenPlots = database.gardenPlotDao().getAllPlots().first()
            val existingPlantPlacements = database.plantPlacementDao().getAllPlacements().first()

            Log.d("BackupManager", context.getString(R.string.backup_existing_data,
                existingSeeds.size, existingActivities.size, existingPerennials.size, existingNotes.size))
            Log.d("BackupManager", context.getString(R.string.backup_import_data,
                backupData.activities.size, backupData.seeds.size, backupData.perennials.size, backupData.notes.size))
            Log.d("BackupManager", "Associations existantes : seeds=${existingSeedAssociations.size}, perennials=${existingPerennialAssociations.size}")
            Log.d("BackupManager", "Associations à importer : seeds=${backupData.activitySeedAssociations.size}, perennials=${backupData.activityPerennialAssociations.size}")
            Log.d("BackupManager", context.getString(R.string.backup_garden_data_info,
                existingGardenPlans.size, existingGardenPlots.size, existingPlantPlacements.size,
                backupData.gardenPlans.size, backupData.gardenPlots.size, backupData.plantPlacements.size))

            // Cartes de correspondance pour les IDs
            val activityIdMap = mutableMapOf<Long, Long>()
            val seedIdMap = mutableMapOf<Int, Int>()
            val perennialIdMap = mutableMapOf<Int, Int>()
            val planIdMap = mutableMapOf<Int, Int>()
            val plotIdMap = mutableMapOf<Int, Int>()

            // Préparer les listes en réinitialisant les IDs
            val activitiesToInsert = backupData.activities
                .filter { activity -> activity.id !in existingActivities.map { it.id } }
                .map { it.copy(id = 0) }

            val seedsToInsert = backupData.seeds
                .filter { seed -> !existingSeeds.any { it.name == seed.name && it.variety == seed.variety } }
                .map { it.copy(id = 0) }

            val perennialsToInsert = backupData.perennials
                .filter { perennial -> !existingPerennials.any { it.name == perennial.name && it.variety == perennial.variety } }
                .map { it.copy(id = 0) }

            val notesToInsert = backupData.notes
                .filter { note -> note.id !in existingNotes.map { it.id } }
                .map { it.copy(id = 0) }

            // Filtrer les plans de jardin (par nom pour éviter les doublons)
            val plansToInsert = backupData.gardenPlans
                .filter { plan -> !existingGardenPlans.any { it.name == plan.name } }
                .map { it.copy(id = 0) }

            // Filtrer les parcelles (par nom pour éviter les doublons basiques)
            val plotsToInsert = backupData.gardenPlots
                .filter { plot ->
                    !existingGardenPlots.any { existing ->
                        existing.name == plot.name
                    }
                }
                .map { it.copy(id = 0) }

            // Filtrer les placements (éviter les doublons par nom)
            val placementsToInsert = backupData.plantPlacements
                .filter { placement ->
                    !existingPlantPlacements.any { existing ->
                        existing.name == placement.name
                    }
                }
                .map { it.copy(id = 0) }

            // Insertion des activités avec suivi des IDs
            if (activitiesToInsert.isNotEmpty()) {
                activitiesToInsert.forEach { activity ->
                    val originalId = activity.id
                    val newId = database.gardenActivityDao().insertActivity(activity)
                    if (originalId != 0L) {
                        activityIdMap[originalId] = newId
                    }
                }
                Log.d("BackupManager", context.getString(R.string.backup_activities_inserted, activitiesToInsert.size))
            }

            // Insertion des seeds avec suivi des IDs
            if (seedsToInsert.isNotEmpty()) {
                seedsToInsert.forEach { seed ->
                    val originalId = seed.id
                    val newSeed = seed.copy(id = 0)  // Assurez-vous que l'ID est 0 pour générer un nouvel ID
                    val newId = database.seedDao().insertSeed(newSeed).toInt()
                    if (originalId != 0) {
                        seedIdMap[originalId] = newId
                    }
                }
                Log.d("BackupManager", context.getString(R.string.backup_seeds_inserted, seedsToInsert.size))
            }

            // Insertion des perennials avec suivi des IDs
            if (perennialsToInsert.isNotEmpty()) {
                perennialsToInsert.forEach { perennial ->
                    val originalId = perennial.id
                    val newPerennial = perennial.copy(id = 0)  // Assurez-vous que l'ID est 0
                    val newId = database.perennialDao().insertPerennial(newPerennial).toInt()
                    if (originalId != 0) {
                        perennialIdMap[originalId] = newId
                    }
                }
                Log.d("BackupManager", context.getString(R.string.backup_perennials_inserted, perennialsToInsert.size))
            }

            if (notesToInsert.isNotEmpty()) {
                database.noteDao().insertNotes(notesToInsert)
                Log.d("BackupManager", context.getString(R.string.backup_notes_inserted, notesToInsert.size))
            }

            // Insertion des plans de jardin avec suivi des IDs
            if (plansToInsert.isNotEmpty()) {
                try {
                    plansToInsert.forEach { plan ->
                        val originalId = plan.id
                        val newPlan = plan.copy(id = 0)
                        val newId = database.gardenPlanDao().insertGardenPlan(newPlan).toInt()
                        if (originalId != 0) {
                            planIdMap[originalId] = newId
                        }
                    }
                    Log.d("BackupManager", context.getString(R.string.backup_garden_plans_inserted, plansToInsert.size))
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de l'insertion des plans de jardin: ${e.message}", e)
                }
            }

            // Insertion des parcelles avec mise à jour des références aux plans
            if (plotsToInsert.isNotEmpty()) {
                try {
                    plotsToInsert.forEach { plot ->
                        val originalId = plot.id
                        val originalPlanId = plot.gardenPlanId
                        val newPlanId = planIdMap[originalPlanId] ?: run {
                            // Si le plan n'est pas dans le mapping, vérifier s'il existe déjà
                            val existingPlan = existingGardenPlans.find { it.id == originalPlanId }
                            existingPlan?.id ?: run {
                                Log.w("BackupManager", "Plan $originalPlanId introuvable pour la parcelle ${plot.name}, parcelle ignorée")
                                warnings.add(context.getString(R.string.import_warning_plot_skipped, plot.name))
                                return@forEach
                            }
                        }

                        val newPlot = plot.copy(id = 0, gardenPlanId = newPlanId)
                        val newId = database.gardenPlotDao().insertPlot(newPlot).toInt()
                        if (originalId != 0) {
                            plotIdMap[originalId] = newId
                        }
                    }
                    Log.d("BackupManager", context.getString(R.string.backup_garden_plots_inserted, plotsToInsert.size))
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de l'insertion des parcelles: ${e.message}", e)
                }
            }

            // Insertion des placements avec mise à jour des références aux parcelles
            if (placementsToInsert.isNotEmpty()) {
                try {
                    placementsToInsert.forEach { placement ->
                        val originalPlotId = placement.gardenPlotId
                        val newPlotId = plotIdMap[originalPlotId] ?: run {
                            // Si la parcelle n'est pas dans le mapping, vérifier si elle existe déjà
                            val existingPlot = existingGardenPlots.find { it.id == originalPlotId }
                            existingPlot?.id ?: run {
                                Log.w("BackupManager", "Parcelle $originalPlotId introuvable pour le placement ${placement.name}, placement ignoré")
                                warnings.add(context.getString(R.string.import_warning_placement_skipped, placement.name))
                                return@forEach
                            }
                        }

                        val newPlacement = placement.copy(id = 0, gardenPlotId = newPlotId)
                        database.plantPlacementDao().insertPlacement(newPlacement)
                    }
                    Log.d("BackupManager", context.getString(R.string.backup_plant_placements_inserted, placementsToInsert.size))
                } catch (e: Exception) {
                    Log.e("BackupManager", "Erreur lors de l'insertion des placements: ${e.message}", e)
                }
            }

            // Créer des ensembles pour une recherche efficace des associations existantes
            val existingSeedAssociationSet = existingSeedAssociations.map {
                Pair(it.activityId, it.seedId)
            }.toSet()

            val existingPerennialAssociationSet = existingPerennialAssociations.map {
                Pair(it.activityId, it.perennialId)
            }.toSet()

            // Traitement des associations seed
            for (assoc in backupData.activitySeedAssociations) {
                val newActivityId = activityIdMap[assoc.activityId] ?: assoc.activityId
                val newSeedId = seedIdMap[assoc.seedId] ?: assoc.seedId

                // Vérifier que les IDs existent et que l'association n'existe pas déjà
                val activityExists = existingActivities.any { it.id == newActivityId } ||
                        activityIdMap.containsValue(newActivityId)

                val seedExists = existingSeeds.any { it.id == newSeedId } ||
                        seedIdMap.containsValue(newSeedId)

                val associationExists = existingSeedAssociationSet.contains(Pair(newActivityId, newSeedId))

                if (activityExists && seedExists && !associationExists) {
                    val newAssoc = ActivitySeedAssociation(
                        activityId = newActivityId,
                        seedId = newSeedId
                    )
                    try {
                        database.activityPlantAssociationDao().insertActivitySeedAssociation(newAssoc)
                    } catch (e: Exception) {
                        Log.e("BackupManager", "Erreur lors de l'insertion de l'association activity-seed", e)
                    }
                }
            }

            // Traitement des associations perennial
            for (assoc in backupData.activityPerennialAssociations) {
                val newActivityId = activityIdMap[assoc.activityId] ?: assoc.activityId
                val newPerennialId = perennialIdMap[assoc.perennialId] ?: assoc.perennialId

                // Vérifier que les IDs existent et que l'association n'existe pas déjà
                val activityExists = existingActivities.any { it.id == newActivityId } ||
                        activityIdMap.containsValue(newActivityId)

                val perennialExists = existingPerennials.any { it.id == newPerennialId } ||
                        perennialIdMap.containsValue(newPerennialId)

                val associationExists = existingPerennialAssociationSet.contains(Pair(newActivityId, newPerennialId))

                if (activityExists && perennialExists && !associationExists) {
                    val newAssoc = ActivityPerennialAssociation(
                        activityId = newActivityId,
                        perennialId = newPerennialId
                    )
                    try {
                        database.activityPlantAssociationDao().insertActivityPerennialAssociation(newAssoc)
                    } catch (e: Exception) {
                        Log.e("BackupManager", "Erreur lors de l'insertion de l'association activity-perennial", e)
                    }
                }
            }

            Log.d("BackupManager", context.getString(R.string.backup_merge_success))
            ImportResult.Success(warnings)
        } catch (e: Exception) {
            Log.e("BackupManager", context.getString(R.string.backup_merge_error), e)
            e.printStackTrace()
            ImportResult.Error(e.localizedMessage ?: "Unknown error")
        }
    }
}
