package com.hortusapp.hortuslogbook

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
            restoreBackupInTransaction(backupData)
            ImportResult.Success()
        } catch (e: Exception) {
            // La transaction est annulée : les données existantes sont conservées
            Log.e("BackupManager", "Erreur lors de la restauration de la sauvegarde", e)
            ImportResult.Error(e.localizedMessage ?: "Unknown error")
        }
    }

    /**
     * Remplace tout le contenu de la base par celui de la sauvegarde, en une seule
     * transaction : si une insertion échoue, rien n'est effacé.
     *
     * L'ordre compte à cause des clés étrangères : les parents (plans, parcelles,
     * plantes, activités) sont insérés avant ce qui en dépend (associations,
     * emplacements), et supprimés après.
     */
    internal suspend fun restoreBackupInTransaction(backupData: BackupManager.BackupData) {
        database.withTransaction {
            val db = database.openHelper.writableDatabase
            listOf(
                "plant_placements", "garden_plots", "garden_plans",
                "activity_seed_associations", "activity_perennial_associations",
                "notes", "plant_problems", "activities", "seeds", "perennials"
            ).forEach { table -> db.execSQL("DELETE FROM $table") }

            backupData.gardenPlans.forEach { database.gardenPlanDao().insertGardenPlan(it) }
            backupData.gardenPlots.forEach { database.gardenPlotDao().insertPlot(it) }
            backupData.seeds.forEach { database.seedDao().insertSeed(it) }
            backupData.perennials.forEach { database.perennialDao().insertPerennial(it) }
            backupData.activities.forEach { database.gardenActivityDao().insertActivity(it) }
            backupData.notes.forEach { database.noteDao().insertNote(it) }
            backupData.activitySeedAssociations.forEach {
                database.activityPlantAssociationDao().insertActivitySeedAssociation(it)
            }
            backupData.activityPerennialAssociations.forEach {
                database.activityPlantAssociationDao().insertActivityPerennialAssociation(it)
            }
            backupData.plantPlacements.forEach { database.plantPlacementDao().insertPlacement(it) }
            backupData.plantProblems.forEach { database.plantProblemDao().insertProblem(it) }
        }
    }

    private suspend fun mergeBackup(backupData: BackupManager.BackupData): ImportResult = withContext(Dispatchers.IO) {
        try {
            val warnings = mergeBackupInTransaction(backupData)
            Log.d("BackupManager", context.getString(R.string.backup_merge_success))
            ImportResult.Success(warnings)
        } catch (e: Exception) {
            // La transaction est annulée : la base reste telle qu'avant la fusion
            Log.e("BackupManager", context.getString(R.string.backup_merge_error), e)
            ImportResult.Error(e.localizedMessage ?: "Unknown error")
        }
    }

    /**
     * Ajoute le contenu de la sauvegarde aux données existantes, en une seule transaction.
     *
     * Les identifiants de la sauvegarde ne veulent rien dire sur cet appareil : chaque élément
     * est soit reconnu parmi les données existantes (même contenu), soit inséré avec un nouvel
     * identifiant, et une table de correspondance (identifiant de la sauvegarde → identifiant
     * local) sert à refaire tous les liens. Un lien vers un élément absent de la sauvegarde
     * est abandonné plutôt que rattaché au hasard.
     *
     * @return les avertissements à montrer (éléments ignorés)
     */
    internal suspend fun mergeBackupInTransaction(backupData: BackupManager.BackupData): List<String> {
        val warnings = mutableListOf<String>()

        // Données existantes, lues avant la transaction
        val existingPlans = database.gardenPlanDao().getAllGardenPlans().first()
        val existingPlots = database.gardenPlotDao().getAllPlots().first()
        val existingSeeds = database.seedDao().getAllSeeds().first()
        val existingPerennials = database.perennialDao().getAllPerennials().first()
        val existingActivities = database.gardenActivityDao().getAllActivities().first()
        val existingNotes = database.noteDao().getAllNotes().first()
        val existingPlacements = database.plantPlacementDao().getAllPlacements().first()
        val existingProblems = database.plantProblemDao().getAllProblems().first()
        val associationDao = database.activityPlantAssociationDao()
        val seedLinks = associationDao.getAllActivitySeedAssociations().first()
            .map { it.activityId to it.seedId }.toMutableSet()
        val perennialLinks = associationDao.getAllActivityPerennialAssociations().first()
            .map { it.activityId to it.perennialId }.toMutableSet()

        Log.d("BackupManager", "Merge: ${backupData.activities.size} activities, ${backupData.seeds.size} seeds, " +
            "${backupData.perennials.size} perennials, ${backupData.notes.size} notes")

        // Correspondances : identifiant dans la sauvegarde -> identifiant local
        val planIds = mutableMapOf<Int, Int>()
        val plotIds = mutableMapOf<Int, Int>()
        val seedIds = mutableMapOf<Int, Int>()
        val perennialIds = mutableMapOf<Int, Int>()
        val activityIds = mutableMapOf<Long, Long>()

        // Clés de reconnaissance d'un élément déjà présent
        fun activityKey(a: GardenActivity) = listOf(a.typeKey, a.date, a.description, a.quantity, a.plantsCount, a.cost)
        fun noteKey(n: Note) = listOf(n.title, n.date, n.content)
        fun placementKey(p: PlantPlacement) = listOf(p.gardenPlotId, p.name, p.xPosition, p.yPosition)
        fun problemKey(p: PlantProblem) = listOf(p.problemKey, p.customName, p.date)

        database.withTransaction {
            // 1. Plans (reconnus par leur nom)
            backupData.gardenPlans.forEach { plan ->
                planIds[plan.id] = existingPlans.firstOrNull { it.name == plan.name }?.id
                    ?: database.gardenPlanDao().insertGardenPlan(plan.copy(id = 0)).toInt()
            }

            // 2. Parcelles (reconnues par leur nom dans le même plan)
            backupData.gardenPlots.forEach { plot ->
                val planId = planIds[plot.gardenPlanId]
                if (planId == null) {
                    warnings += context.getString(R.string.import_warning_plot_skipped, plot.name)
                    return@forEach
                }
                plotIds[plot.id] = existingPlots.firstOrNull { it.gardenPlanId == planId && it.name == plot.name }?.id
                    ?: database.gardenPlotDao().insertPlot(plot.copy(id = 0, gardenPlanId = planId)).toInt()
            }

            // 3. Plantes (reconnues par nom et variété)
            backupData.seeds.forEach { seed ->
                seedIds[seed.id] = existingSeeds.firstOrNull { it.name == seed.name && it.variety == seed.variety }?.id
                    ?: database.seedDao().insertSeed(seed.copy(id = 0)).toInt()
            }
            backupData.perennials.forEach { perennial ->
                perennialIds[perennial.id] = existingPerennials.firstOrNull { it.name == perennial.name && it.variety == perennial.variety }?.id
                    ?: database.perennialDao().insertPerennial(perennial.copy(id = 0)).toInt()
            }

            // 4. Activités (reconnues par type, date, description et quantités)
            val existingActivityIds = existingActivities.associateBy({ activityKey(it) }, { it.id })
            backupData.activities.forEach { activity ->
                activityIds[activity.id] = existingActivityIds[activityKey(activity)]
                    ?: database.gardenActivityDao().insertActivity(
                        activity.copy(
                            id = 0,
                            gardenPlotId = activity.gardenPlotId?.let { plotIds[it.toInt()]?.toLong() },
                            // L'événement d'agenda appartient à l'appareil d'origine
                            calendarEventId = null
                        )
                    )
            }

            // 5. Notes (reconnues par titre, date et contenu), liens vers les plantes et la parcelle refaits
            val existingNoteKeys = existingNotes.map { noteKey(it) }.toSet()
            backupData.notes.filter { noteKey(it) !in existingNoteKeys }.forEach { note ->
                database.noteDao().insertNote(
                    note.copy(
                        id = 0,
                        seedIds = note.seedIds.mapNotNull { seedIds[it] }.distinct(),
                        perennialIds = note.perennialIds.mapNotNull { perennialIds[it] }.distinct(),
                        gardenPlotId = note.gardenPlotId?.let { plotIds[it] }
                    )
                )
            }

            // 5 bis. Maladies et ravageurs, mêmes liens que les notes
            val existingProblemKeys = existingProblems.map { problemKey(it) }.toSet()
            backupData.plantProblems.filter { problemKey(it) !in existingProblemKeys }.forEach { problem ->
                database.plantProblemDao().insertProblem(
                    problem.copy(
                        id = 0,
                        seedIds = problem.seedIds.mapNotNull { seedIds[it] }.distinct(),
                        perennialIds = problem.perennialIds.mapNotNull { perennialIds[it] }.distinct(),
                        gardenPlotId = problem.gardenPlotId?.let { plotIds[it] }
                    )
                )
            }

            // 6. Liens activités-plantes, seulement si les deux côtés sont connus
            backupData.activitySeedAssociations.forEach { link ->
                val activityId = activityIds[link.activityId] ?: return@forEach
                val seedId = seedIds[link.seedId] ?: return@forEach
                if (seedLinks.add(activityId to seedId)) {
                    associationDao.insertActivitySeedAssociation(ActivitySeedAssociation(activityId = activityId, seedId = seedId))
                }
            }
            backupData.activityPerennialAssociations.forEach { link ->
                val activityId = activityIds[link.activityId] ?: return@forEach
                val perennialId = perennialIds[link.perennialId] ?: return@forEach
                if (perennialLinks.add(activityId to perennialId)) {
                    associationDao.insertActivityPerennialAssociation(ActivityPerennialAssociation(activityId = activityId, perennialId = perennialId))
                }
            }

            // 7. Emplacements sur le plan (reconnus par parcelle, nom et position)
            val existingPlacementKeys = existingPlacements.map { placementKey(it) }.toMutableSet()
            backupData.plantPlacements.forEach { placement ->
                val plotId = plotIds[placement.gardenPlotId]
                if (plotId == null) {
                    warnings += context.getString(R.string.import_warning_placement_skipped, placement.name)
                    return@forEach
                }
                val local = placement.copy(
                    id = 0,
                    gardenPlotId = plotId,
                    seedId = placement.seedId?.let { seedIds[it] },
                    perennialId = placement.perennialId?.let { perennialIds[it] },
                    activityId = placement.activityId?.let { activityIds[it] }
                )
                if (existingPlacementKeys.add(placementKey(local))) {
                    database.plantPlacementDao().insertPlacement(local)
                }
            }
        }
        return warnings
    }
}
