package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.PlantFamily.*
import com.hortusapp.hortuslogbook.constants.PlantFamily
import com.hortusapp.hortuslogbook.PlotRotation.Status
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PlotRotationTest {

    private val today = LocalDate.of(2026, 6, 15)

    private fun crop(date: String, vararg families: PlantFamily) =
        PlotRotation.Crop(LocalDate.parse(date), families.toSet())

    private fun analyze(vararg crops: PlotRotation.Crop, on: LocalDate = today) =
        PlotRotation.analyze(crops.toList(), on)

    @Test
    fun `parcelle jamais cultivee`() {
        val a = analyze()
        assertEquals(Status.NEVER_CULTIVATED, a.status)
        assertNull(a.lastYear)
        assertFalse(a.hasProblem)
        assertEquals(FABACEAE, a.suggestedFamilies.first())
    }

    @Test
    fun `deux plantations la meme annee ne sont pas une monoculture`() {
        val a = analyze(crop("2026-04-10", SOLANACEAE), crop("2026-05-10", SOLANACEAE))
        assertEquals(Status.OCCUPIED, a.status)
        assertFalse(a.hasProblem)
    }

    @Test
    fun `retour apres quatre ans accepte, apres deux ans signale`() {
        assertTrue(analyze(crop("2022-05-10", SOLANACEAE), crop("2026-05-10", SOLANACEAE)).tooSoon.isEmpty())
        assertEquals(
            listOf(PlotRotation.TooSoon(SOLANACEAE, 2024, 2026)),
            analyze(crop("2024-05-10", SOLANACEAE), crop("2026-05-10", SOLANACEAE)).tooSoon
        )
    }

    @Test
    fun `les annees de repos comptent dans le delai`() {
        val lastYear = analyze(crop("2025-05-10", SOLANACEAE))
        assertFalse(lastYear.isResting)
        assertEquals(listOf(PlotRotation.Waiting(SOLANACEAE, 2029)), lastYear.waiting)
        assertFalse(SOLANACEAE in lastYear.suggestedFamilies)
        assertFalse("Déconseillée juste après", CUCURBITACEAE in lastYear.suggestedFamilies)

        val rested = analyze(crop("2022-05-10", SOLANACEAE))
        assertEquals(Status.FREE, rested.status)
        assertTrue(rested.isResting)
        assertTrue(rested.waiting.isEmpty())
        assertTrue(SOLANACEAE in rested.suggestedFamilies)
    }

    @Test
    fun `les cultures prevues ne comptent pas`() {
        val a = analyze(crop("2025-05-10", FABACEAE), crop("2026-07-01", BRASSICACEAE), crop("2027-05-10", ALLIUM))
        assertEquals(Status.FREE, a.status)
        assertEquals(2025, a.lastYear)
        assertEquals(listOf(FABACEAE), a.lastFamilies)
    }

    @Test
    fun `une plantation d'automne occupe l'annee suivante`() {
        val garlic = crop("2025-11-05", ALLIUM)
        assertEquals(Status.OCCUPIED, analyze(garlic, on = LocalDate.of(2025, 12, 1)).status)
        assertEquals(Status.OCCUPIED, analyze(garlic).status)
        assertEquals(2026, analyze(garlic).lastYear)
        // Tomates de l'été : la parcelle est libre en décembre
        assertEquals(Status.FREE, analyze(crop("2026-05-10", SOLANACEAE), on = LocalDate.of(2026, 12, 27)).status)
    }

    @Test
    fun `succession defavorable seulement d'une annee sur l'autre`() {
        assertEquals(
            listOf(PlotRotation.BadSuccession(SOLANACEAE, CUCURBITACEAE)),
            analyze(crop("2025-05-10", SOLANACEAE), crop("2026-05-10", CUCURBITACEAE)).badSuccessions
        )
        assertFalse(analyze(crop("2024-05-10", SOLANACEAE), crop("2026-05-10", CUCURBITACEAE)).hasProblem)
    }

    @Test
    fun `toutes les familles de l'annee comptent`() {
        val a = analyze(crop("2026-05-10", FABACEAE, SOLANACEAE), crop("2026-06-01", OTHER))
        assertEquals(listOf(SOLANACEAE, FABACEAE), a.lastFamilies)
        assertEquals(setOf(SOLANACEAE, FABACEAE), a.waiting.map { it.family }.toSet())
    }

    @Test
    fun `plante inconnue`() {
        val a = analyze(crop("2025-05-10"), crop("2026-05-10"))
        assertEquals(listOf(OTHER), a.lastFamilies)
        assertFalse(a.hasProblem)
        assertTrue(a.waiting.isEmpty())
    }

    @Test
    fun `point dans une parcelle tournee`() {
        val plot = GardenPlot(gardenPlanId = 1, name = "A", shapeKey = "RECTANGLE",
            xPosition = 200f, yPosition = 100f, widthCm = 200, heightCm = 40)
        assertTrue(PlotRotation.isInside(plot, 290f, 100f))
        assertFalse(PlotRotation.isInside(plot, 200f, 190f))
        val turned = plot.copy(rotationDegrees = 90f)
        assertFalse(PlotRotation.isInside(turned, 290f, 100f))
        assertTrue(PlotRotation.isInside(turned, 200f, 190f))
    }

    @Test
    fun `famille d'une plante`() {
        mapOf(
            "Tomate Cœur de bœuf" to SOLANACEAE, "Pommes de terre" to SOLANACEAE, "Céleri-rave" to APIACEAE,
            "Céleri rave" to APIACEAE, "Chou-rave" to BRASSICACEAE, "Corn salad" to ASTERACEAE,
            "Épinards" to CHENOPODIACEAE, "Ail" to ALLIUM, "Betterave" to CHENOPODIACEAE,
            "Zanahoria" to APIACEAE, "Cebola" to ALLIUM, "Mais" to POACEAE, "Bourrache" to OTHER
        ).forEach { (name, family) -> assertEquals(name, family, PlantFamilyFinder.ofPlant(name)) }
    }

    @Test
    fun `familles citees dans une description`() {
        assertEquals(setOf(SOLANACEAE, FABACEAE), PlantFamilyFinder.inText("Rang du fond\n\nTomate (Marmande), Haricots"))
        assertEquals(setOf(APIACEAE), PlantFamilyFinder.inText("Peu de graines mais belles carottes"))
        assertTrue(PlantFamilyFinder.inText("Paillage du rang").isEmpty())
    }
}
