package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.SeedViability.RenewalReason
import com.hortusapp.hortuslogbook.constants.SeedStockLevel
import org.junit.Assert.*
import org.junit.Test

/**
 * Durée de germination et graines à renouveler (phase 10.1).
 */
class SeedViabilityTest {

    private fun seed(name: String, year: Int? = null, stock: SeedStockLevel? = null) =
        Seed(name = name, categoryKey = "VEGETABLE", periods = emptyList(), seedYear = year, stockLevelKey = stock?.storageKey)

    @Test
    fun lifetime_recognizesSpeciesInNameWithAccentsPluralsAndCase() {
        assertEquals(4, SeedViability.lifetimeYears("Tomate Cœur de bœuf"))
        assertEquals(4, SeedViability.lifetimeYears("TOMATES cerises"))
        assertEquals(1, SeedViability.lifetimeYears("Panais"))
        assertEquals(2, SeedViability.lifetimeYears("Poireaux d'hiver"))
        assertEquals(3, SeedViability.lifetimeYears("Épinard géant"))
        assertEquals(5, SeedViability.lifetimeYears("Mâche"))
    }

    @Test
    fun lifetime_recognizesSpeciesInOtherLanguages() {
        assertEquals(4, SeedViability.lifetimeYears("Tomato Moneymaker"))
        assertEquals(3, SeedViability.lifetimeYears("Möhren Nantaise"))
        assertEquals(4, SeedViability.lifetimeYears("Pomodoro San Marzano"))
        assertEquals(3, SeedViability.lifetimeYears("Zanahoria"))
        assertEquals(1, SeedViability.lifetimeYears("Cebola"))
    }

    @Test
    fun lifetime_prefersTheMostSpecificName() {
        assertEquals("courgette, pas courge", 4, SeedViability.lifetimeYears("Courgette verte"))
        assertEquals(5, SeedViability.lifetimeYears("Courge musquée"))
        assertEquals("pois chiche, pas pois", 3, SeedViability.lifetimeYears("Pois chiche"))
        assertEquals("fève (broad bean), pas haricot", 4, SeedViability.lifetimeYears("Broad bean"))
        assertEquals("pastèque, pas melon", 5, SeedViability.lifetimeYears("Watermelon"))
    }

    @Test
    fun lifetime_doesNotMatchInsideOtherWords() {
        assertEquals("« poireau » n'est pas « pois »", 2, SeedViability.lifetimeYears("Poireau"))
        assertNull(SeedViability.lifetimeYears("Poirier"))
        assertNull(SeedViability.lifetimeYears("Phacélie"))
        assertNull(SeedViability.lifetimeYears("Variété inconnue"))
    }

    @Test
    fun tooOld_onlyWhenAgeExceedsLifetime() {
        // Panais : 1 an
        assertFalse(SeedViability.isTooOld(seed("Panais", 2025), 2026))
        assertTrue(SeedViability.isTooOld(seed("Panais", 2024), 2026))
        // Sans année ou espèce inconnue : jamais « trop vieilles »
        assertFalse(SeedViability.isTooOld(seed("Panais"), 2026))
        assertFalse(SeedViability.isTooOld(seed("Phacélie", 2000), 2026))
    }

    @Test
    fun renewalReason_priorities() {
        assertEquals(RenewalReason.EMPTY, SeedViability.renewalReason(seed("Panais", 2020, SeedStockLevel.EMPTY), 2026))
        assertEquals(RenewalReason.TOO_OLD, SeedViability.renewalReason(seed("Panais", 2020, SeedStockLevel.LOW), 2026))
        assertEquals(RenewalReason.LOW, SeedViability.renewalReason(seed("Tomate", 2025, SeedStockLevel.LOW), 2026))
        assertNull(SeedViability.renewalReason(seed("Tomate", 2025, SeedStockLevel.FULL), 2026))
        assertNull(SeedViability.renewalReason(seed("Tomate"), 2026))
    }

    @Test
    fun seedsToRenew_sortedByUrgencyThenName() {
        val seeds = listOf(
            seed("Tomate", 2025, SeedStockLevel.LOW),
            seed("Radis", 2025, SeedStockLevel.EMPTY),
            seed("Panais", 2020),
            seed("Carotte", 2025, SeedStockLevel.FULL),
            seed("Basilic", 2025, SeedStockLevel.EMPTY)
        )
        val result = SeedRenewal.seedsToRenew(seeds, 2026).map { it.first.name }
        assertEquals(listOf("Basilic", "Radis", "Panais", "Tomate"), result)
    }
}
