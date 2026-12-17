package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.SeedStockLevel
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Grainothèque : graines à échanger (phase 10.7).
 */
class SeedExchangeTest {

    private fun seed(name: String, variety: String? = null, forExchange: Boolean = true, stock: SeedStockLevel? = null) =
        Seed(name = name, variety = variety, categoryKey = "VEGETABLE", periods = emptyList(),
            forExchange = forExchange, stockLevelKey = stock?.storageKey)

    @Test
    fun seedsToExchange_onlyAvailableAndNotUsedUp_sortedByNameThenVariety() {
        val seeds = listOf(
            seed("tomate", "Noire de Crimée"),
            seed("Haricot", stock = SeedStockLevel.LOW),
            seed("Tomate", "Cœur de bœuf"),
            seed("Radis", forExchange = false),
            seed("Basilic", stock = SeedStockLevel.EMPTY)
        )
        assertEquals(
            listOf("Haricot", "Tomate (Cœur de bœuf)", "tomate (Noire de Crimée)"),
            SeedExchange.seedsToExchange(seeds).map { s -> s.variety?.let { "${s.name} ($it)" } ?: s.name }
        )
    }
}
