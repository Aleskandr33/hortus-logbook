package com.hortusapp.hortuslogbook

import android.content.Context
import java.util.Locale

/**
 * Service responsible for providing companion planting recommendations.
 * Based on known beneficial and harmful plant associations.
 */
class CompanionPlantingService(private val context: Context) {

    /**
     * Contains information about plant companionship
     */
    data class PlantCompanionship(
        val name: String,
        val companions: List<String>,
        val antagonists: List<String>,
        val reason: String? = null
    )

    // Maps plant names to resource IDs for translation
    private val plantTranslations = mapOf(
        // English names (base values - keys for lookup)
        "tomato" to R.string.plant_tomato,
        "carrot" to R.string.plant_carrot,
        "cucumber" to R.string.plant_cucumber,
        "bean" to R.string.plant_bean,
        "lettuce" to R.string.plant_lettuce,
        "potato" to R.string.plant_potato,
        "corn" to R.string.plant_corn,
        "pea" to R.string.plant_pea,
        "cabbage" to R.string.plant_cabbage,
        "onion" to R.string.plant_onion,
        "basil" to R.string.plant_basil,
        "marigold" to R.string.plant_marigold,
        "strawberry" to R.string.plant_strawberry,
        "zucchini" to R.string.plant_zucchini,
        "garlic" to R.string.plant_garlic,
        "pepper" to R.string.plant_pepper,
        "radish" to R.string.plant_radish,
        "turnip" to R.string.plant_turnip,
        "spinach" to R.string.plant_spinach,
        "celery" to R.string.plant_celery,
        "chive" to R.string.plant_chive,
        "sage" to R.string.plant_sage,
        "rosemary" to R.string.plant_rosemary,
        "leek" to R.string.plant_leek,
        "fennel" to R.string.plant_fennel,
        "sunflower" to R.string.plant_sunflower,
        "nasturtium" to R.string.plant_nasturtium,
        "pumpkin" to R.string.plant_pumpkin,
        "squash" to R.string.plant_squash,
        "oregano" to R.string.plant_oregano,
        "asparagus" to R.string.plant_asparagus,
        "rue" to R.string.plant_rue,
        "thyme" to R.string.plant_thyme,
        "fruit trees" to R.string.plant_fruit_trees,
        "rose" to R.string.plant_rose,
        "brassica" to R.string.plant_brassica,
        "aromatic herbs" to R.string.plant_aromatic_herbs,
        "most vegetables" to R.string.plant_most_vegetables,
        
        // Newly added plants need proper string resources in all language files
        "eggplant" to R.string.plant_eggplant,
        "broccoli" to R.string.plant_broccoli,
        "cauliflower" to R.string.plant_cauliflower,
        "beet" to R.string.plant_beet, 
        "melon" to R.string.plant_melon,
        "mint" to R.string.plant_mint,
        "dill" to R.string.plant_dill,
        "marjoram" to R.string.plant_marjoram, 
        "tarragon" to R.string.plant_tarragon,
        "parsley" to R.string.plant_parsley,
        "borage" to R.string.plant_borage,
        "chamomile" to R.string.plant_chamomile,
        "summer savory" to R.string.plant_summer_savory,
        "watermelon" to R.string.plant_watermelon,
        "cantaloupe" to R.string.plant_cantaloupe,
        "brussels sprouts" to R.string.plant_brussels_sprouts,
        "kohlrabi" to R.string.plant_kohlrabi,
        "apple trees" to R.string.plant_apple_trees,
        "grapes" to R.string.plant_grapes,
        "raspberry" to R.string.plant_raspberry,
        "comfrey" to R.string.plant_comfrey,
        "aster" to R.string.plant_aster,
        "sweet alyssum" to R.string.plant_sweet_alyssum,
        "geranium" to R.string.plant_geranium,
        "petunia" to R.string.plant_petunia,
        "hyssop" to R.string.plant_hyssop,
        "kale" to R.string.plant_kale,
        "caraway" to R.string.plant_caraway,
        "field mustard" to R.string.plant_field_mustard,
        "bush bean" to R.string.plant_bush_bean,
        "pole bean" to R.string.plant_pole_bean,
        "berry bushes" to R.string.plant_berry_bushes
    )

    /**
     * Translates a plant name from English to the current locale
     */
    fun translatePlant(name: String): String {
        val resourceId = plantTranslations[name.lowercase()]
        return if (resourceId != null) {
            context.getString(resourceId)
        } else {
            name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
    }

    companion object {
        // Database of companion planting relationships
        // This could be externalized to a JSON file or database in a future version
        val companionshipDatabase = listOf(
            PlantCompanionship(
                name = "tomato",
                companions = listOf("basil", "marigold", "nasturtium", "carrot", "garlic", "onion", "asparagus", "celery", "chive", "parsley", "spinach"),
                antagonists = listOf("potato", "fennel", "cabbage", "corn", "dill", "kohlrabi"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "carrot",
                companions = listOf("tomato", "chive", "sage", "rosemary", "leek", "onion", "pea", "lettuce", "radish", "bean"),
                antagonists = listOf("dill", "parsley", "fennel"),
                reason = "GROWTH_SUPPORT"
            ),
            PlantCompanionship(
                name = "cucumber",
                companions = listOf("bean", "pea", "corn", "sunflower", "nasturtium", "marigold", "lettuce", "radish", "dill"),
                antagonists = listOf("potato", "aromatic herbs", "sage"),
                reason = "GROWTH_SUPPORT"
            ),
            PlantCompanionship(
                name = "bean",
                companions = listOf("carrot", "cucumber", "cabbage", "corn", "strawberry", "sunflower", "potato", "beet", "celery", "lettuce", "rosemary"),
                antagonists = listOf("onion", "garlic", "fennel", "chive", "leek"),
                reason = "NITROGEN_FIXING"
            ),
            PlantCompanionship(
                name = "lettuce",
                companions = listOf("carrot", "radish", "cucumber", "strawberry", "onion", "beet", "cabbage", "corn", "dill", "marigold"),
                antagonists = listOf("sunflower"),
                reason = "SPACE_OPTIMIZATION"
            ),
            PlantCompanionship(
                name = "potato",
                companions = listOf("bean", "corn", "cabbage", "marigold", "nasturtium", "eggplant", "sweet alyssum"),
                antagonists = listOf("tomato", "cucumber", "sunflower", "pumpkin", "squash", "raspberry", "turnip"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "corn",
                companions = listOf("bean", "cucumber", "pea", "potato", "pumpkin", "squash", "nasturtium", "watermelon", "cantaloupe", "zucchini"),
                antagonists = listOf("tomato"),
                reason = "STRUCTURAL_SUPPORT"
            ),
            PlantCompanionship(
                name = "pea",
                companions = listOf("carrot", "turnip", "radish", "cucumber", "corn", "bean", "mint", "lettuce", "spinach", "celery"),
                antagonists = listOf("onion", "garlic", "leek", "chive", "potato"),
                reason = "NITROGEN_FIXING"
            ),
            PlantCompanionship(
                name = "cabbage",
                companions = listOf("bean", "spinach", "celery", "onion", "aromatic herbs", "dill", "nasturtium", "rosemary", "lettuce", "thyme"),
                antagonists = listOf("tomato", "strawberry", "rue", "garlic"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "onion",
                companions = listOf("carrot", "tomato", "lettuce", "cabbage", "strawberry", "beet", "chamomile", "summer savory", "parsley"),
                antagonists = listOf("bean", "pea", "asparagus", "sage"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "basil",
                companions = listOf("tomato", "pepper", "oregano", "asparagus", "eggplant", "marigold", "petunia"),
                antagonists = listOf("rue", "sage"),
                reason = "FLAVOR_ENHANCEMENT"
            ),
            PlantCompanionship(
                name = "marigold",
                companions = listOf("tomato", "pepper", "cucumber", "potato", "most vegetables", "eggplant", "broccoli", "cabbage", "kale"),
                antagonists = listOf("bean"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "strawberry",
                companions = listOf("bean", "lettuce", "onion", "spinach", "thyme", "borage", "bush bean", "sage", "caraway"),
                antagonists = listOf("cabbage", "brassica", "potato", "fennel"),
                reason = "SOIL_CONDITION"
            ),
            PlantCompanionship(
                name = "zucchini",
                companions = listOf("corn", "bean", "pea", "sunflower", "nasturtium", "mint", "oregano", "marigold"),
                antagonists = listOf("potato", "cucumber"),
                reason = "GROWTH_SUPPORT"
            ),
            PlantCompanionship(
                name = "garlic",
                companions = listOf("tomato", "carrot", "cucumber", "fruit trees", "rose", "pepper", "eggplant", "berry bushes"),
                antagonists = listOf("bean", "pea", "parsley", "cabbage"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "pepper",
                companions = listOf("basil", "tomato", "onion", "carrot", "marjoram", "oregano", "parsley", "geranium"),
                antagonists = listOf("fennel", "kohlrabi", "cabbage"),
                reason = "GROWTH_SUPPORT"
            ),
            PlantCompanionship(
                name = "eggplant",
                companions = listOf("thyme", "marigold", "tarragon", "nasturtium", "bean", "potato", "spinach"),
                antagonists = listOf("fennel"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "spinach",
                companions = listOf("strawberry", "cabbage", "eggplant", "pea", "bean", "radish", "lettuce"),
                antagonists = listOf("potato"),
                reason = "SPACE_OPTIMIZATION"
            ),
            PlantCompanionship(
                name = "radish",
                companions = listOf("bean", "cucumber", "lettuce", "spinach", "carrot", "pea", "nasturtium"),
                antagonists = listOf("hyssop"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "broccoli",
                companions = listOf("dill", "mint", "nasturtium", "onion", "rosemary", "sage", "thyme", "beet", "carrot"),
                antagonists = listOf("lettuce", "strawberry", "tomato"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "cauliflower",
                companions = listOf("bean", "celery", "dill", "onion", "pea", "rosemary", "sage", "thyme", "spinach"),
                antagonists = listOf("strawberry", "tomato", "rue"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "squash",
                companions = listOf("corn", "bean", "nasturtium", "dill", "marigold", "mint", "melon", "pea"),
                antagonists = listOf("potato"),
                reason = "SPACE_OPTIMIZATION"
            ),
            PlantCompanionship(
                name = "beet",
                companions = listOf("broccoli", "cabbage", "lettuce", "onion", "radish", "kohlrabi", "bush bean"),
                antagonists = listOf("pole bean", "field mustard"),
                reason = "SOIL_CONDITION"
            ),
            PlantCompanionship(
                name = "celery",
                companions = listOf("bean", "tomato", "cabbage", "leek", "cauliflower", "nasturtium"),
                antagonists = listOf("corn", "aster"),
                reason = "WATER_SHARING"
            ),
            PlantCompanionship(
                name = "asparagus",
                companions = listOf("tomato", "parsley", "basil", "nasturtium", "marigold", "comfrey"),
                antagonists = listOf("onion", "garlic", "potato"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "melon",
                companions = listOf("corn", "nasturtium", "sunflower", "marigold", "pumpkin"),
                antagonists = listOf("potato"),
                reason = "GROWTH_SUPPORT"
            ),
            PlantCompanionship(
                name = "leek",
                companions = listOf("carrot", "celery", "strawberry", "tomato", "apple trees"),
                antagonists = listOf("bean", "pea"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "chive",
                companions = listOf("carrot", "tomato", "apple trees", "rose", "strawberry", "grapes"),
                antagonists = listOf("bean", "pea"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "thyme",
                companions = listOf("cabbage", "eggplant", "tomato", "potato", "strawberry", "brussels sprouts"),
                antagonists = emptyList(),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "rosemary",
                companions = listOf("cabbage", "bean", "carrot", "sage", "broccoli", "cauliflower"),
                antagonists = listOf("basil"),
                reason = "PEST_CONTROL"
            ),
            PlantCompanionship(
                name = "sage",
                companions = listOf("rosemary", "cabbage", "broccoli", "cauliflower", "carrot", "strawberry"),
                antagonists = listOf("cucumber", "rue"),
                reason = "PEST_CONTROL"
            )
        )
    }

    /** Nom de référence (anglais) d'une plante, quelle que soit sa langue. */
    fun normalizePlantName(name: String): String = CompanionPlantNames.normalize(name)

    /**
     * Find complementary plants for a given plant
     */
    private fun findCompanionPlants(plantName: String): List<String> {
        val normalizedName = normalizePlantName(plantName)
        return companionshipDatabase.find { it.name == normalizedName }?.companions ?: emptyList()
    }


    /**
     * Find good companions grouped by main plant
     */
    fun findGoodCompanionshipsByPlant(plantNames: List<String>): Map<String, List<String>> {
        val companionsByPlant = mutableMapOf<String, MutableSet<String>>()
        
        // First normalize all plant names to avoid duplicates
        val normalizedPlantNames = plantNames.map { normalizePlantName(it) }.distinct()
        
        for (plantName in plantNames) {
            val normalizedName = normalizePlantName(plantName)
            val companionship = companionshipDatabase.find { it.name == normalizedName } ?: continue
            
            // Find which other plants in user's garden are companions
            val userCompanions = mutableSetOf<String>()
            for (normalizedOther in normalizedPlantNames) {
                if (normalizedOther != normalizedName && companionship.companions.contains(normalizedOther)) {
                    userCompanions.add(translatePlant(normalizedOther))
                }
            }
            
            if (userCompanions.isNotEmpty()) {
                val translatedPlant = translatePlant(normalizedName)
                if (companionsByPlant.containsKey(translatedPlant)) {
                    companionsByPlant[translatedPlant]!!.addAll(userCompanions)
                } else {
                    companionsByPlant[translatedPlant] = userCompanions
                }
            }
        }
        
        // Convert sets to lists for consistency
        return companionsByPlant.mapValues { it.value.toList() }
    }


    /**
     * Find bad companions grouped by main plant
     */
    fun findBadCompanionshipsByPlant(plantNames: List<String>): Map<String, List<String>> {
        val antagonistsByPlant = mutableMapOf<String, MutableSet<String>>()
        
        // First normalize all plant names to avoid duplicates
        val normalizedPlantNames = plantNames.map { normalizePlantName(it) }.distinct()
        
        for (plantName in plantNames) {
            val normalizedName = normalizePlantName(plantName)
            val companionship = companionshipDatabase.find { it.name == normalizedName } ?: continue
            
            // Find which other plants in user's garden are antagonists
            val userAntagonists = mutableSetOf<String>()
            for (normalizedOther in normalizedPlantNames) {
                if (normalizedOther != normalizedName && companionship.antagonists.contains(normalizedOther)) {
                    userAntagonists.add(translatePlant(normalizedOther))
                }
            }
            
            if (userAntagonists.isNotEmpty()) {
                val translatedPlant = translatePlant(normalizedName)
                if (antagonistsByPlant.containsKey(translatedPlant)) {
                    antagonistsByPlant[translatedPlant]!!.addAll(userAntagonists)
                } else {
                    antagonistsByPlant[translatedPlant] = userAntagonists
                }
            }
        }
        
        // Convert sets to lists for consistency
        return antagonistsByPlant.mapValues { it.value.toList() }
    }

    /**
     * Suggest good companion plants for a set of existing plants
     */
    fun suggestCompanionPlants(existingPlantNames: List<String>): Map<String, List<String>> {
        val suggestions = mutableMapOf<String, List<String>>()
        
        for (plantName in existingPlantNames) {
            val normalizedName = normalizePlantName(plantName)
            val companions = findCompanionPlants(normalizedName)
            
            // Filter out companions that are already in the user's garden
            val normalizedExistingNames = existingPlantNames.map { normalizePlantName(it) }
            val newCompanions = companions.filter { !normalizedExistingNames.contains(it) }
            
            if (newCompanions.isNotEmpty()) {
                // Translate both the key and the values
                val translatedPlantName = translatePlant(normalizedName)
                val translatedCompanions = newCompanions.map { translatePlant(it) }
                suggestions[translatedPlantName] = translatedCompanions
            }
        }
        
        return suggestions
    }
}