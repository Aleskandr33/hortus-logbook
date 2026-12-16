package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.constants.PlantType
import com.hortusapp.hortuslogbook.constants.ProductCategory
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/**
 * Catégorie de récolte portée par la plante (phase 10.11).
 */
class HarvestCategoryTest {

    // Même configuration que l'application (AppModule.provideJson)
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    @Test
    fun suggestions_forAnnualCategories() {
        assertEquals(HarvestCategory.VEGETABLE, HarvestCategory.suggestedForSeedCategory(ProductCategory.VEGETABLE.storageKey))
        assertEquals(HarvestCategory.HERB, HarvestCategory.suggestedForSeedCategory(ProductCategory.HERB.storageKey))
        assertEquals(HarvestCategory.FLOWER, HarvestCategory.suggestedForSeedCategory(ProductCategory.FLOWER.storageKey))
        assertNull(HarvestCategory.suggestedForSeedCategory(ProductCategory.GREEN_MANURE.storageKey))
    }

    @Test
    fun suggestions_forPerennialTypes() {
        assertEquals(HarvestCategory.MUSHROOM, HarvestCategory.suggestedForPlantType(PlantType.MUSHROOM.storageKey))
        assertNull(HarvestCategory.suggestedForPlantType(PlantType.TREE.storageKey))
    }

    @Test
    fun storageKeys_areStableForExistingHarvests() {
        // Les récoltes déjà enregistrées utilisent ces clés : elles ne doivent pas changer
        listOf("VEGETABLE", "FRUIT", "HERB", "OTHER").forEach { key ->
            assertEquals(key, HarvestCategory.fromStorageKey(key).storageKey)
        }
        assertNull(HarvestCategory.fromStorageKeyOrNull(null))
        assertNull(HarvestCategory.fromStorageKeyOrNull("UNKNOWN"))
    }

    @Test
    fun backup_unsetHarvestCategoryIsNotWritten_soOldChecksumsStayValid() {
        // Le checksum des sauvegardes sérialise graines et vivaces : un champ null
        // ne doit pas apparaître, sinon les sauvegardes 1.5.5 seraient jugées corrompues
        val seed = Seed(id = 1, name = "Tomate", categoryKey = "VEGETABLE", periods = emptyList())
        val perennial = Perennial(id = 1, name = "Pommier", typeKey = "TREE")
        assertFalse(json.encodeToString(seed).contains("harvestCategoryKey"))
        assertFalse(json.encodeToString(perennial).contains("harvestCategoryKey"))
    }

    @Test
    fun backup_oldSeedWithoutField_decodesWithNullCategory() {
        val oldSeed = """{"id":1,"name":"Tomate","categoryKey":"VEGETABLE","periods":[]}"""
        assertNull(json.decodeFromString<Seed>(oldSeed).harvestCategoryKey)
    }

    @Test
    fun backup_harvestCategoryRoundTrip() {
        val seed = Seed(id = 1, name = "Melon", categoryKey = "VEGETABLE", periods = emptyList(), harvestCategoryKey = "FRUIT")
        assertEquals("FRUIT", json.decodeFromString<Seed>(json.encodeToString(seed)).harvestCategoryKey)
    }
}
