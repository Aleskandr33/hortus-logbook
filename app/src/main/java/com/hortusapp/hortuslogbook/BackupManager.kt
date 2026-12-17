package com.hortusapp.hortuslogbook

import android.content.Context
import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json


class BackupManager(
    private val context: Context,
    private val database: GardenDatabase,
    private val json: Json,
    private val validator: BackupValidator,
    private val exporter: BackupExporter,
    private val importer: BackupImporter
) {

    @Serializable
    data class BackupData(
        val version: Int,
        val timestamp: Long = System.currentTimeMillis(),
        val activities: List<GardenActivity>,
        val seeds: List<Seed>,
        val perennials: List<Perennial>,
        val notes: List<Note>,
        val activitySeedAssociations: List<ActivitySeedAssociation> = emptyList(),
        val activityPerennialAssociations: List<ActivityPerennialAssociation> = emptyList(),
        val gardenPlans: List<GardenPlan> = emptyList(),
        val gardenPlots: List<GardenPlot> = emptyList(),
        val plantPlacements: List<PlantPlacement> = emptyList(),
        // Journal des maladies et ravageurs (phase 10.5) ; absent des anciennes sauvegardes
        val plantProblems: List<PlantProblem> = emptyList(),
        val checksum: String? = null
    )

    suspend fun createSelectiveBackup(selectedCategories: Set<BackupDataCategory>): BackupData {
        return exporter.createSelectiveBackup(selectedCategories)
    }

    suspend fun exportSelectiveToFile(uri: Uri, selectedCategories: Set<BackupDataCategory>): Boolean {
        val rawBackup = exporter.createSelectiveBackup(selectedCategories)
        return exporter.exportToUri(uri, rawBackup)
    }

    suspend fun exportToFile(uri: Uri): Boolean {
        val rawBackup = exporter.createFullBackup()
        return exporter.exportToUri(uri, rawBackup)
    }

    suspend fun importFromFile(uri: Uri): ImportResult {
        return importer.importFromFile(uri)
    }

    suspend fun mergeFromFile(uri: Uri): ImportResult {
        return importer.mergeFromFile(uri)
    }

    // Export with photos (ZIP)
    suspend fun exportWithPhotosToFile(uri: Uri): Boolean {
        val rawBackup = exporter.createFullBackupWithPhotos()
        return exporter.exportWithPhotosToUri(uri, rawBackup)
    }

    suspend fun exportSelectiveWithPhotosToFile(uri: Uri, selectedCategories: Set<BackupDataCategory>): Boolean {
        val rawBackup = exporter.createSelectiveBackupWithPhotos(selectedCategories)
        return exporter.exportWithPhotosToUri(uri, rawBackup)
    }

}
