package com.hortusapp.hortuslogbook

import org.junit.Assert.*
import org.junit.Test

class PlotCompanionsTest {

    private fun analyze(vararg inPlace: String, owned: Set<String> = emptySet()) =
        PlotCompanions.analyze(inPlace.toSet(), owned)

    @Test
    fun `une incompatibilite notee d'un seul cote suffit`() {
        // Seule la fiche de la tomate mentionne le fenouil
        assertEquals(listOf(PlotCompanions.Pair("fennel", "tomato")), analyze("fennel", "tomato").bad)
        assertEquals(listOf(PlotCompanions.Pair("tomato", "potato")), analyze("tomato", "potato").bad)
    }

    @Test
    fun `chaque paire une seule fois`() {
        val a = analyze("tomato", "basil", "carrot")
        assertTrue(a.bad.isEmpty())
        assertEquals(listOf(PlotCompanions.Pair("tomato", "basil"), PlotCompanions.Pair("tomato", "carrot")), a.good)
    }

    @Test
    fun `une plante seule n'a pas de voisine`() {
        val a = analyze("tomato")
        assertTrue(a.bad.isEmpty() && a.good.isEmpty())
        assertTrue("basil" in a.suggestions)
    }

    @Test
    fun `plantes proches et groupes`() {
        assertEquals("Haricot nain comme haricot", 1, analyze("bush bean", "onion").bad.size)
        assertEquals("Chou kale comme brassicacée", 1, analyze("strawberry", "kale").bad.size)
        assertEquals("Haricot à rames et betterave", 1, analyze("pole bean", "beet").bad.size)
        assertEquals(1, analyze("bush bean", "beet").good.size)
        assertTrue(analyze("bush bean", "bean").let { it.bad.isEmpty() && it.good.isEmpty() })
    }

    @Test
    fun `suggestions sans conflit, plantes du jardinier d'abord`() {
        val a = analyze("tomato", "bean", owned = setOf("celery", "garlic", "potato", "tomato"))
        assertEquals("celery", a.suggestions.first())
        assertFalse("L'ail gêne le haricot", "garlic" in a.suggestions)
        assertFalse("potato" in a.suggestions)
        assertFalse("tomato" in a.suggestions)
        assertTrue(a.suggestions.none { it in setOf("most vegetables", "aromatic herbs", "brassica") })
    }

    @Test
    fun `plantes connues`() {
        assertTrue(PlotCompanions.isKnown("tomato"))
        assertTrue(PlotCompanions.isKnown("fennel"))
        assertFalse(PlotCompanions.isKnown("panais"))
    }
}
