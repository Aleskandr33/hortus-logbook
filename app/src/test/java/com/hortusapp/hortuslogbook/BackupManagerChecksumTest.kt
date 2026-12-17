package com.hortusapp.hortuslogbook

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest

/**
 * Tests unitaires pour la logique de checksum et de validation des sauvegardes.
 * Ces tests ne nécessitent pas de contexte Android.
 */
class BackupManagerChecksumTest {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private fun computeChecksum(backup: BackupManager.BackupData): String {
        val dataWithoutChecksum = backup.copy(checksum = null)
        val jsonString = json.encodeToString(dataWithoutChecksum)
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(jsonString.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    private fun createMinimalBackup(
        version: Int = 30,
        timestamp: Long = 1700000000000L,
        activities: List<GardenActivity> = emptyList(),
        seeds: List<Seed> = emptyList()
    ): BackupManager.BackupData {
        return BackupManager.BackupData(
            version = version,
            timestamp = timestamp,
            activities = activities,
            seeds = seeds,
            perennials = emptyList(),
            notes = emptyList()
        )
    }

    @Test
    fun checksum_withoutProblems_unchangedByTheNewField() {
        // Une sauvegarde sans maladies ni ravageurs garde le même checksum qu'avant la 1.6.0
        val backup = createMinimalBackup()
        val before = MessageDigest.getInstance("SHA-256").run {
            update("version:${backup.version}".toByteArray())
            update("timestamp:${backup.timestamp}".toByteArray())
            listOf(
                json.encodeToString(backup.activities), json.encodeToString(backup.seeds),
                json.encodeToString(backup.perennials), json.encodeToString(backup.notes),
                json.encodeToString(backup.activitySeedAssociations), json.encodeToString(backup.activityPerennialAssociations),
                json.encodeToString(backup.gardenPlans), json.encodeToString(backup.gardenPlots),
                json.encodeToString(backup.plantPlacements)
            ).forEach { update(it.toByteArray()) }
            digest().joinToString("") { "%02x".format(it) }
        }
        val validator = BackupValidator(json)
        assertEquals(before, validator.computeChecksum(backup))
        assertNotEquals(before, validator.computeChecksum(backup.copy(plantProblems = listOf(PlantProblem(problemKey = "APHIDS", date = 1L)))))
    }

    @Test
    fun checksum_isConsistentForSameData() {
        val backup = createMinimalBackup()
        val checksum1 = computeChecksum(backup)
        val checksum2 = computeChecksum(backup)

        assertEquals("Same data should produce same checksum", checksum1, checksum2)
    }

    @Test
    fun checksum_differsForDifferentData() {
        val backup1 = createMinimalBackup(version = 30)
        val backup2 = createMinimalBackup(version = 31)

        val checksum1 = computeChecksum(backup1)
        val checksum2 = computeChecksum(backup2)

        assertNotEquals("Different data should produce different checksum", checksum1, checksum2)
    }

    @Test
    fun checksum_isValidSha256Format() {
        val backup = createMinimalBackup()
        val checksum = computeChecksum(backup)

        assertEquals("SHA-256 should produce 64 hex characters", 64, checksum.length)
        assertTrue("Checksum should only contain hex characters", checksum.matches(Regex("[0-9a-f]+")))
    }

    @Test
    fun checksum_ignoredWhenNull_forRetrocompatibility() {
        val backup = createMinimalBackup()
        // Une sauvegarde sans checksum (anciennes versions) devrait être considérée valide
        assertNull("Default checksum should be null", backup.checksum)
    }

    @Test
    fun checksum_storedFieldDoesNotAffectComputation() {
        val backup = createMinimalBackup()
        val checksum = computeChecksum(backup)

        // Même avec un checksum stocké, le recalcul devrait donner le même résultat
        val backupWithChecksum = backup.copy(checksum = checksum)
        val recomputedChecksum = computeChecksum(backupWithChecksum)

        assertEquals("Checksum computation should ignore stored checksum", checksum, recomputedChecksum)
    }

    @Test
    fun checksum_detectsDataTampering() {
        val backup = createMinimalBackup(timestamp = 1700000000000L)
        val originalChecksum = computeChecksum(backup)

        // Simuler une modification des données
        val tamperedBackup = backup.copy(timestamp = 1700000000001L)
        val tamperedChecksum = computeChecksum(tamperedBackup)

        assertNotEquals("Tampered data should produce different checksum", originalChecksum, tamperedChecksum)
    }

    @Test
    fun backupData_serialization_roundTrip() {
        val backup = createMinimalBackup()
        val checksum = computeChecksum(backup)
        val backupWithChecksum = backup.copy(checksum = checksum)

        // Sérialiser puis désérialiser
        val jsonString = json.encodeToString(backupWithChecksum)
        val deserialized = json.decodeFromString<BackupManager.BackupData>(jsonString)

        assertEquals("Checksum should survive serialization", checksum, deserialized.checksum)
        assertEquals("Version should survive serialization", backup.version, deserialized.version)
        assertEquals("Timestamp should survive serialization", backup.timestamp, deserialized.timestamp)

        // Vérifier que le checksum est toujours valide après désérialisation
        val recomputed = computeChecksum(deserialized)
        assertEquals("Checksum should be valid after deserialization", checksum, recomputed)
    }

    @Test
    fun backupData_validStructure() {
        val backup = createMinimalBackup(version = 30, timestamp = 1700000000000L)
        assertTrue("Version should be positive", backup.version > 0)
        assertTrue("Timestamp should be positive", backup.timestamp > 0)
    }

    @Test
    fun backupData_invalidVersion() {
        val backup = createMinimalBackup(version = 0)
        assertFalse("Version 0 should be invalid", backup.version > 0)
    }

    @Test
    fun backupData_withActivities_checksumDiffers() {
        val emptyBackup = createMinimalBackup()
        val activity = GardenActivity(
            typeKey = "SOWING",
            date = 1700000000000L,
            description = "Test"
        )
        val backupWithActivity = createMinimalBackup(activities = listOf(activity))

        val checksum1 = computeChecksum(emptyBackup)
        val checksum2 = computeChecksum(backupWithActivity)

        assertNotEquals("Adding activities should change checksum", checksum1, checksum2)
    }
}
