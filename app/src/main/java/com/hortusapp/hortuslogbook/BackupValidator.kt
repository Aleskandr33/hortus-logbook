package com.hortusapp.hortuslogbook

import android.util.Log
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

class BackupValidator(private val json: Json) {

    /**
     * Calcule un checksum SHA-256 par morceaux : chaque collection est sérialisée
     * et hashée séparément via MessageDigest.update(), sans tout garder en mémoire.
     */
    fun computeChecksum(backup: BackupManager.BackupData): String {
        val digest = MessageDigest.getInstance("SHA-256")
        // Hash les métadonnées
        digest.update("version:${backup.version}".toByteArray(Charsets.UTF_8))
        digest.update("timestamp:${backup.timestamp}".toByteArray(Charsets.UTF_8))
        // Hash chaque collection séparément
        // Normaliser les chemins photo à null pour un checksum indépendant du device
        digest.update(json.encodeToString(backup.activities).toByteArray(Charsets.UTF_8))
        digest.update(json.encodeToString(backup.seeds.map { it.copy(photoPath = null) }).toByteArray(Charsets.UTF_8))
        digest.update(json.encodeToString(backup.perennials.map { it.copy(photoPath = null) }).toByteArray(Charsets.UTF_8))
        digest.update(json.encodeToString(backup.notes.map { it.copy(photoPath = null) }).toByteArray(Charsets.UTF_8))
        digest.update(json.encodeToString(backup.activitySeedAssociations).toByteArray(Charsets.UTF_8))
        digest.update(json.encodeToString(backup.activityPerennialAssociations).toByteArray(Charsets.UTF_8))
        digest.update(json.encodeToString(backup.gardenPlans).toByteArray(Charsets.UTF_8))
        digest.update(json.encodeToString(backup.gardenPlots).toByteArray(Charsets.UTF_8))
        digest.update(json.encodeToString(backup.plantPlacements).toByteArray(Charsets.UTF_8))
        // Ajouté en 1.6.0 : seulement s'il y en a, pour que les sauvegardes antérieures restent valides
        if (backup.plantProblems.isNotEmpty()) {
            digest.update(json.encodeToString(backup.plantProblems).toByteArray(Charsets.UTF_8))
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Calcule le checksum avec l'ancien algorithme (sérialisation complète).
     * Utilisé pour vérifier les sauvegardes créées avec les versions précédentes.
     */
    fun computeChecksumLegacy(backup: BackupManager.BackupData): String {
        val dataWithoutChecksum = backup.copy(checksum = null)
        val jsonString = json.encodeToString(dataWithoutChecksum)
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(jsonString.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Vérifie l'intégrité d'une sauvegarde via son checksum.
     * Essaie d'abord le nouveau format, puis le format legacy pour rétrocompatibilité.
     * Retourne true si le checksum est absent (rétrocompatibilité avec les très anciennes sauvegardes).
     */
    fun verifyChecksum(backup: BackupManager.BackupData): Boolean {
        val storedChecksum = backup.checksum ?: return true
        // Essayer le nouveau format
        if (computeChecksum(backup) == storedChecksum) return true
        // Essayer le format legacy
        if (computeChecksumLegacy(backup) == storedChecksum) return true
        return false
    }

    /**
     * Valide la structure minimale d'une sauvegarde avant restauration.
     */
    fun validateBackupStructure(backup: BackupManager.BackupData): Boolean {
        if (backup.version <= 0) {
            Log.e("BackupManager", "Version de sauvegarde invalide: ${backup.version}")
            return false
        }
        if (backup.timestamp <= 0) {
            Log.e("BackupManager", "Timestamp de sauvegarde invalide: ${backup.timestamp}")
            return false
        }
        // Vérifier que les parcelles référencent des plans existants dans la sauvegarde
        val planIds = backup.gardenPlans.map { it.id }.toSet()
        val orphanPlots = backup.gardenPlots.filter { it.gardenPlanId !in planIds }
        if (orphanPlots.isNotEmpty()) {
            Log.w("BackupManager", "${orphanPlots.size} parcelle(s) référencent des plans absents de la sauvegarde")
        }
        // Vérifier que les placements référencent des parcelles existantes dans la sauvegarde
        val plotIds = backup.gardenPlots.map { it.id }.toSet()
        val orphanPlacements = backup.plantPlacements.filter { it.gardenPlotId !in plotIds }
        if (orphanPlacements.isNotEmpty()) {
            Log.w("BackupManager", "${orphanPlacements.size} placement(s) référencent des parcelles absentes de la sauvegarde")
        }
        return true
    }
}
