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

    // Database of companion planting relationships
    // This could be externalized to a JSON file or database in a future version
    private val companionshipDatabase = listOf(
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

    // Maps from local language names to standardized names for lookups
    // Will need to be expanded based on the app's languages
    private val nameNormalizations = mapOf(
        // French
        "tomate" to "tomato",
        "carotte" to "carrot",
        "concombre" to "cucumber",
        "haricot" to "bean",
        "laitue" to "lettuce",
        "pomme de terre" to "potato",
        "patate" to "potato",
        "maïs" to "corn",
        "pois" to "pea",
        "chou" to "cabbage",
        "oignon" to "onion",
        "basilic" to "basil",
        "œillet d'inde" to "marigold",
        "oeillet d'inde" to "marigold",
        "tagète" to "marigold",
        "fraise" to "strawberry",
        "courgette" to "zucchini",
        "ail" to "garlic",
        "poivron" to "pepper",
        "aubergine" to "eggplant",
        "épinard" to "spinach",
        "epinard" to "spinach",
        "radis" to "radish",
        "brocoli" to "broccoli",
        "chou-fleur" to "cauliflower",
        "courge" to "squash",
        "betterave" to "beet",
        "céleri" to "celery",
        "asperge" to "asparagus",
        "melon" to "melon",
        "poireau" to "leek",
        "ciboulette" to "chive",
        "thym" to "thyme",
        "romarin" to "rosemary",
        "sauge" to "sage",
        "menthe" to "mint",
        "aneth" to "dill",
        "marjolaine" to "marjoram",
        "estragon" to "tarragon",
        "persil" to "parsley",
        "bourrache" to "borage",
        "capucine" to "nasturtium",
        "camomille" to "chamomile",
        "sarriette" to "summer savory",
        "citrouille" to "pumpkin",
        "pastèque" to "watermelon",
        "cantaloup" to "cantaloupe",
        "chou de bruxelles" to "brussels sprouts",
        "chou-rave" to "kohlrabi",
        "pommier" to "apple trees",
        "rosier" to "rose",
        "vigne" to "grapes",
        "framboisier" to "raspberry",
        "consoude" to "comfrey",
        "aster" to "aster",
        "alysse odorant" to "sweet alyssum",
        "géranium" to "geranium",
        "pétunia" to "petunia",
        "hysope" to "hyssop",
        "chou frisé" to "kale",
        "carvi" to "caraway",
        "moutarde des champs" to "field mustard",
        "haricot nain" to "bush bean",
        "haricot à rames" to "pole bean",
        "arbustes à baies" to "berry bushes",
        
        // German
        "tomaten" to "tomato",
        "tomate" to "tomato",
        "karotten" to "carrot",
        "karotte" to "carrot",
        "möhre" to "carrot",
        "gurken" to "cucumber",
        "gurke" to "cucumber",
        "bohnen" to "bean",
        "bohne" to "bean",
        "kopfsalat" to "lettuce",
        "salat" to "lettuce",
        "kartoffeln" to "potato",
        "kartoffel" to "potato",
        "mais" to "corn",
        "erbsen" to "pea",
        "erbse" to "pea",
        "kohl" to "cabbage",
        "wirsing" to "cabbage",
        "zwiebeln" to "onion",
        "zwiebel" to "onion",
        "basilikum" to "basil",
        "studentenblume" to "marigold",
        "ringelblume" to "marigold",
        "erdbeeren" to "strawberry",
        "erdbeere" to "strawberry",
        "zucchini" to "zucchini",
        "knoblauch" to "garlic",
        "paprika" to "pepper",
        "aubergine" to "eggplant",
        "spinat" to "spinach",
        "radieschen" to "radish",
        "brokkoli" to "broccoli",
        "blumenkohl" to "cauliflower",
        "kürbis" to "squash",
        "rote bete" to "beet",
        "rübe" to "turnip",
        "sellerie" to "celery",
        "spargel" to "asparagus",
        "melone" to "melon",
        "lauch" to "leek",
        "porree" to "leek",
        "schnittlauch" to "chive",
        "thymian" to "thyme",
        "rosmarin" to "rosemary",
        "salbei" to "sage",
        "minze" to "mint",
        "dill" to "dill",
        "majoran" to "marjoram",
        "estragon" to "tarragon",
        "petersilie" to "parsley",
        "borretsch" to "borage",
        "kapuzinerkresse" to "nasturtium",
        "kamille" to "chamomile",
        "bohnenkraut" to "summer savory",
        "kürbis" to "pumpkin",
        "wassermelone" to "watermelon",
        "cantaloupe" to "cantaloupe",
        "rosenkohl" to "brussels sprouts",
        "kohlrabi" to "kohlrabi",
        "apfelbaum" to "apple trees",
        "apfelbäume" to "apple trees",
        "rose" to "rose",
        "weintraube" to "grapes",
        "weintrauben" to "grapes",
        "himbeere" to "raspberry",
        "beinwell" to "comfrey",
        "aster" to "aster",
        "duftsteinrich" to "sweet alyssum",
        "geranium" to "geranium",
        "petunie" to "petunia",
        "ysop" to "hyssop",
        "grünkohl" to "kale",
        "kümmel" to "caraway",
        "ackersenf" to "field mustard",
        "buschbohne" to "bush bean",
        "stangenbohne" to "pole bean",
        "beerensträucher" to "berry bushes",
        
        // Italian
        "pomodoro" to "tomato",
        "carota" to "carrot",
        "cetriolo" to "cucumber",
        "fagiolo" to "bean",
        "lattuga" to "lettuce",
        "patata" to "potato",
        "mais" to "corn",
        "pisello" to "pea",
        "cavolo" to "cabbage",
        "cipolla" to "onion",
        "basilico" to "basil",
        "calendula" to "marigold",
        "fragola" to "strawberry",
        "zucchina" to "zucchini",
        "aglio" to "garlic",
        "peperone" to "pepper",
        "melanzana" to "eggplant",
        "spinacio" to "spinach",
        "ravanello" to "radish",
        "broccolo" to "broccoli",
        "cavolfiore" to "cauliflower",
        "zucca" to "squash",
        "barbabietola" to "beet",
        "sedano" to "celery",
        "asparago" to "asparagus",
        "melone" to "melon",
        "porro" to "leek",
        "erba cipollina" to "chive",
        "timo" to "thyme",
        "rosmarino" to "rosemary",
        "salvia" to "sage",
        "menta" to "mint",
        "aneto" to "dill",
        "maggiorana" to "marjoram",
        "dragoncello" to "tarragon",
        "prezzemolo" to "parsley",
        "borragine" to "borage",
        "nasturzio" to "nasturtium",
        "camomilla" to "chamomile",
        "santoreggia" to "summer savory",
        "zucca" to "pumpkin",
        "anguria" to "watermelon",
        "melone cantalupo" to "cantaloupe",
        "cavoletti di bruxelles" to "brussels sprouts",
        "cavolo rapa" to "kohlrabi",
        "melo" to "apple trees",
        "rosa" to "rose",
        "vite" to "grapes",
        "uva" to "grapes",
        "lampone" to "raspberry",
        "consolida" to "comfrey",
        "astro" to "aster",
        "alisso" to "sweet alyssum",
        "geranio" to "geranium",
        "petunia" to "petunia",
        "issopo" to "hyssop",
        "cavolo riccio" to "kale",
        "cumino" to "caraway",
        "senape selvatica" to "field mustard",
        "fagiolo nano" to "bush bean",
        "fagiolo rampicante" to "pole bean",
        "cespugli di bacche" to "berry bushes",
        
        // Spanish
        "tomate" to "tomato",
        "zanahoria" to "carrot",
        "pepino" to "cucumber",
        "frijol" to "bean",
        "habichuela" to "bean",
        "lechuga" to "lettuce",
        "papa" to "potato",
        "patata" to "potato",
        "maíz" to "corn",
        "guisante" to "pea",
        "col" to "cabbage",
        "repollo" to "cabbage",
        "cebolla" to "onion",
        "albahaca" to "basil",
        "caléndula" to "marigold",
        "fresa" to "strawberry",
        "calabacín" to "zucchini",
        "ajo" to "garlic",
        "pimiento" to "pepper",
        "berenjena" to "eggplant",
        "espinaca" to "spinach",
        "rábano" to "radish",
        "brócoli" to "broccoli",
        "coliflor" to "cauliflower",
        "calabaza" to "squash",
        "remolacha" to "beet",
        "nabo" to "turnip",
        "apio" to "celery",
        "espárrago" to "asparagus",
        "melón" to "melon",
        "puerro" to "leek",
        "cebollino" to "chive",
        "tomillo" to "thyme",
        "romero" to "rosemary",
        "salvia" to "sage",
        "menta" to "mint",
        "eneldo" to "dill",
        "mejorana" to "marjoram",
        "estragón" to "tarragon",
        "perejil" to "parsley",
        "borraja" to "borage",
        "capuchina" to "nasturtium",
        "manzanilla" to "chamomile",
        "ajedrea de verano" to "summer savory",
        "sandía" to "watermelon",
        "melón cantalupo" to "cantaloupe",
        "coles de bruselas" to "brussels sprouts",
        "colinabo" to "kohlrabi",
        "manzano" to "apple trees",
        "manzanos" to "apple trees",
        "rosa" to "rose",
        "uva" to "grapes",
        "uvas" to "grapes",
        "frambuesa" to "raspberry",
        "consuelda" to "comfrey",
        "áster" to "aster",
        "aliso dulce" to "sweet alyssum",
        "geranio" to "geranium",
        "petunia" to "petunia",
        "hisopo" to "hyssop",
        "col rizada" to "kale",
        "alcaravea" to "caraway",
        "mostaza de campo" to "field mustard",
        "frijol de mata" to "bush bean",
        "frijol de enrame" to "pole bean",
        "arbustos de bayas" to "berry bushes",
        
        // Portuguese
        "tomate" to "tomato",
        "cenoura" to "carrot",
        "pepino" to "cucumber",
        "feijão" to "bean",
        "alface" to "lettuce",
        "batata" to "potato",
        "milho" to "corn",
        "ervilha" to "pea",
        "couve" to "cabbage",
        "repolho" to "cabbage",
        "cebola" to "onion",
        "manjericão" to "basil",
        "calêndula" to "marigold",
        "morango" to "strawberry",
        "abobrinha" to "zucchini",
        "alho" to "garlic",
        "pimentão" to "pepper",
        "berinjela" to "eggplant",
        "espinafre" to "spinach",
        "rabanete" to "radish",
        "brócolis" to "broccoli",
        "couve-flor" to "cauliflower",
        "abóbora" to "squash",
        "beterraba" to "beet",
        "nabo" to "turnip",
        "aipo" to "celery",
        "aspargo" to "asparagus",
        "melão" to "melon",
        "alho-poró" to "leek",
        "cebolinha" to "chive",
        "tomilho" to "thyme",
        "alecrim" to "rosemary",
        "sálvia" to "sage",
        "hortelã" to "mint",
        "endro" to "dill",
        "manjerona" to "marjoram",
        "estragão" to "tarragon",
        "salsa" to "parsley",
        "borragem" to "borage",
        "capuchinha" to "nasturtium",
        "camomila" to "chamomile",
        "segurelha de verão" to "summer savory",
        "melancia" to "watermelon",
        "melão cantaloupe" to "cantaloupe",
        "couve de bruxelas" to "brussels sprouts",
        "couve-rábano" to "kohlrabi",
        "macieira" to "apple trees",
        "macieiras" to "apple trees",
        "rosa" to "rose",
        "uva" to "grapes",
        "uvas" to "grapes",
        "framboesa" to "raspberry",
        "confrei" to "comfrey",
        "áster" to "aster",
        "alisso doce" to "sweet alyssum",
        "gerânio" to "geranium",
        "petúnia" to "petunia",
        "hissopo" to "hyssop",
        "couve" to "kale",
        "alcaravia" to "caraway",
        "mostarda do campo" to "field mustard",
        "feijão de vagem" to "bush bean",
        "feijão de vara" to "pole bean",
        "arbustos de frutas vermelhas" to "berry bushes"
    )

    /**
     * Normalize and translate a plant name from any language to English for lookup
     */
    fun normalizePlantName(name: String): String {
        val lowercaseName = name.lowercase(Locale.ROOT)
        
        // First attempt direct lookup in normalization map
        nameNormalizations[lowercaseName]?.let { return it }
        
        // Then try to find a partial match (i.e., if name contains a known plant name)
        for ((key, value) in nameNormalizations) {
            if (lowercaseName.contains(key)) {
                return value
            }
        }
        
        // Return original name if no normalization is found
        return lowercaseName
    }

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