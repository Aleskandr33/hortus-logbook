package com.hortusapp.hortuslogbook

import org.junit.Assert.assertEquals
import org.junit.Test

class CompanionPlantNamesTest {

    @Test
    fun `noms reconnus`() {
        val expected = mapOf(
            "Tomate Noire de Crimée" to "tomato", "Pommes de terre" to "potato", "Choux" to "cabbage",
            "Chou-fleur" to "cauliflower", "Choux de Bruxelles" to "brussels sprouts", "Céleri-rave" to "celery",
            "Petits pois" to "pea", "Poireaux" to "leek", "Haricots verts" to "bean", "Fraisier" to "strawberry",
            "Fenouil" to "fennel", "Tournesol" to "sunflower", "Navets" to "turnip", "Potimarron" to "squash",
            "Échalote" to "onion", "Fève" to "bean", "Poirier" to "fruit trees", "Radis rose" to "radish",
            "Ail rose de Lautrec" to "garlic", "Rosier" to "rose",
            // Autres langues
            "Cherry tomatoes" to "tomato", "Green beans" to "bean", "Watermelon" to "watermelon",
            "Buschtomate" to "tomato", "Zuckererbsen" to "pea", "Kürbis" to "squash", "Pomodori" to "tomato",
            "Zucca" to "squash", "Zanahorias" to "carrot", "Couve" to "cabbage", "Couve-flor" to "cauliflower",
            "Feijões" to "bean"
        )
        expected.forEach { (name, reference) -> assertEquals(name, reference, CompanionPlantNames.normalize(name)) }
    }

    @Test
    fun `faux amis`() {
        assertEquals("berry bushes", CompanionPlantNames.normalize("Groseillier"))
        assertEquals("sweet potato", CompanionPlantNames.normalize("Patate douce"))
        assertEquals("corn salad", CompanionPlantNames.normalize("Feldsalat"))
        assertEquals("wild garlic", CompanionPlantNames.normalize("Bärlauch"))
        assertEquals("hollyhock", CompanionPlantNames.normalize("Rose trémière"))
        assertEquals("panais", CompanionPlantNames.normalize("Panais"))
    }

    @Test
    fun `un nom de reference reste inchange`() {
        listOf("tomato", "sweet potato", "berry bushes", "corn salad", "pumpkin").forEach {
            assertEquals(it, CompanionPlantNames.normalize(it))
        }
    }
}
