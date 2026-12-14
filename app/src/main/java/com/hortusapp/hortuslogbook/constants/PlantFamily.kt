package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

/**
 * Familles botaniques pour la rotation des cultures
 */
enum class PlantFamily(val plantNames: List<String>) {
    SOLANACEAE(listOf(
        "Tomate", "Tomato", "Pomodoro", "Tomate",
        "Aubergine", "Eggplant", "Melanzana", "Aubergine",
        "Poivron", "Pepper", "Peperone", "Paprika",
        "Piment", "Chili", "Peperoncino", "Chili",
        "Pomme de terre", "Potato", "Patata", "Kartoffel",
        "Patate douce", "Sweet potato", "Patata dolce", "Süßkartoffel",
        "Physalis", "Physalis", "Alchechengi", "Blasenkirsche",
        "Tabac", "Tobacco", "Tabacco", "Tabak"
    )),
    
    BRASSICACEAE(listOf(
        "Chou", "Cabbage", "Cavolo", "Kohl",
        "Brocoli", "Broccoli", "Broccoli", "Brokkoli",
        "Chou-fleur", "Cauliflower", "Cavolfiore", "Blumenkohl",
        "Chou de Bruxelles", "Brussels sprouts", "Cavolini di Bruxelles", "Rosenkohl",
        "Chou chinois", "Chinese cabbage", "Cavolo cinese", "Chinakohl",
        "Pak-choï", "Pak choi", "Pak choi", "Pak Choi",
        "Radis", "Radish", "Ravanello", "Radieschen",
        "Navet", "Turnip", "Rapa", "Rübe",
        "Rave", "Turnip cabbage", "Rapa", "Kohlrübe",
        "Chou-rave", "Kohlrabi", "Cavolo rapa", "Kohlrabi",
        "Roquette", "Arugula", "Rucola", "Rucola",
        "Moutarde", "Mustard", "Senape", "Senf",
        "Cresson", "Watercress", "Crescione", "Brunnenkresse",
        "Roquette sauvage", "Wild rocket", "Rucola selvatica", "Wilde Rauke"
    )),
    
    APIACEAE(listOf(
        "Carotte", "Carrot", "Carota", "Karotte",
        "Panais", "Parsnip", "Pastinaca", "Pastinake",
        "Persil", "Parsley", "Prezzemolo", "Petersilie",
        "Céleri", "Celery", "Sedano", "Sellerie",
        "Aneth", "Dill", "Aneto", "Dill",
        "Coriandre", "Cilantro", "Coriandolo", "Koriander",
        "Fenouil", "Fennel", "Finocchio", "Fenchel",
        "Cumin", "Cumin", "Cumino", "Kreuzkümmel",
        "Carvi", "Caraway", "Carvi", "Kümmel"
    )),
    
    FABACEAE(listOf(
        "Haricot", "Bean", "Fagiolo", "Bohne",
        "Petit pois", "Pea", "Pisello", "Erbse",
        "Pois mangetout", "Snow pea", "Pisello mangiatutto", "Zuckererbse",
        "Fève", "Broad bean", "Fava", "Saubohne",
        "Lentille", "Lentil", "Lenticchia", "Linse",
        "Pois chiche", "Chickpea", "Cece", "Kichererbse",
        "Lupin", "Lupin", "Lupino", "Lupine",
        "Trèfle", "Clover", "Trifoglio", "Klee",
        "Vesce", "Vetch", "Veccia", "Wicke",
        "Soja", "Soybean", "Soia", "Sojabohne",
        "Arachide", "Peanut", "Arachide", "Erdnuss"
    )),
    
    CUCURBITACEAE(listOf(
        "Courgette", "Zucchini", "Zucchina", "Zucchini",
        "Concombre", "Cucumber", "Cetriolo", "Gurke",
        "Melon", "Melon", "Melone", "Melone",
        "Pastèque", "Watermelon", "Anguria", "Wassermelone",
        "Courge", "Squash", "Zucca", "Kürbis",
        "Potimarron", "Red kuri squash", "Zucca hokkaido", "Hokkaido-Kürbis",
        "Citrouille", "Pumpkin", "Zucca", "Kürbis",
        "Luffa", "Luffa", "Luffa", "Luffa",
        "Chayotte", "Chayote", "Chayote", "Chayote"
    )),
    
    ALLIUM(listOf(
        "Oignon", "Onion", "Cipolla", "Zwiebel",
        "Ail", "Garlic", "Aglio", "Knoblauch",
        "Poireau", "Leek", "Porro", "Lauch",
        "Échalote", "Shallot", "Scalogno", "Schalotte",
        "Ciboulette", "Chives", "Erba cipollina", "Schnittlauch",
        "Ciboule", "Spring onion", "Cipollotto", "Frühlingszwiebel"
    )),
    
    ASTERACEAE(listOf(
        "Laitue", "Lettuce", "Lattuga", "Salat",
        "Mâche", "Corn salad", "Valerianella", "Feldsalat",
        "Doucette", "Lamb's lettuce", "Valerianella", "Nüssli",
        "Chicorée", "Chicory", "Cicoria", "Chicorée",
        "Artichaut", "Artichoke", "Carciofo", "Artischocke",
        "Topinambour", "Jerusalem artichoke", "Topinambur", "Topinambur",
        "Tournesol", "Sunflower", "Girasole", "Sonnenblume",
        "Endive", "Endive", "Indivia", "Endivie"
    )),
    
    POACEAE(listOf(
        "Maïs", "Corn", "Mais", "Mais"
    )),
    
    AMARANTHACEAE(listOf(
        "Amaranthe", "Amaranth", "Amaranto", "Amarant",
        "Quinoa", "Quinoa", "Quinoa", "Quinoa"
    )),
    
    LAMIACEAE(listOf(
        "Sarriette", "Savory", "Santoreggia", "Bohnenkraut",
        "Basilic", "Basil", "Basilico", "Basilikum",
        "Menthe", "Mint", "Menta", "Minze",
        "Thym", "Thyme", "Timo", "Thymian",
        "Origan", "Oregano", "Origano", "Oregano",
        "Romarin", "Rosemary", "Rosmarino", "Rosmarin",
        "Sauge", "Sage", "Salvia", "Salbei",
        "Lavande", "Lavender", "Lavanda", "Lavendel"
    )),
    
    CHENOPODIACEAE(listOf(
        "Épinard", "Spinach", "Spinaci", "Spinat",
        "Betterave", "Beetroot", "Barbabietola", "Rote Bete",
        "Bette", "Swiss chard", "Bietola", "Mangold",
        "Côte de bette", "Chard", "Costa di bietola", "Stielmangold",
        "Arroche", "Orach", "Atriplice", "Gartenmelde",
        "Chénopode bon-Henri", "Good King Henry", "Chenopodio", "Guter Heinrich"
    )),
    
    POLYGONACEAE(listOf(
        "Rhubarbe", "Rhubarb", "Rabarbaro", "Rhabarber",
        "Oseille", "Sorrel", "Acetosa", "Sauerampfer",
        "Sarrasin", "Buckwheat", "Grano saraceno", "Buchweizen"
    )),
    
    ROSACEAE(listOf(
        "Fraisier", "Strawberry", "Fragola", "Erdbeere",
        "Pimprenelle", "Burnet", "Pimpinella", "Pimpinelle"
    )),
    
    OTHER(listOf()); // Pour les plantes non classifiées

    companion object {
        /**
         * Trouve la famille d'une plante par son nom
         */
        fun getPlantFamily(plantName: String): PlantFamily {
            return entries.find { family ->
                family.plantNames.any { name ->
                    name.lowercase() == plantName.lowercase()
                }
            } ?: OTHER
        }
        
        /**
         * Obtient la séquence de rotation recommandée après une famille donnée
         */
        fun getRotationSequence(currentFamily: PlantFamily): List<PlantFamily> {
            return when (currentFamily) {
                FABACEAE -> listOf(BRASSICACEAE, SOLANACEAE, APIACEAE) // Légumineuses enrichissent le sol
                BRASSICACEAE -> listOf(SOLANACEAE, APIACEAE, CUCURBITACEAE) // Éviter les légumineuses directement
                SOLANACEAE -> listOf(FABACEAE, ALLIUM, ASTERACEAE) // Éviter même famille 3-4 ans
                APIACEAE -> listOf(FABACEAE, BRASSICACEAE, ALLIUM)
                CUCURBITACEAE -> listOf(FABACEAE, BRASSICACEAE, SOLANACEAE)
                ALLIUM -> listOf(BRASSICACEAE, SOLANACEAE, APIACEAE) // Alliums sont bons nettoyants
                ASTERACEAE -> listOf(FABACEAE, APIACEAE, CUCURBITACEAE)
                POACEAE -> listOf(FABACEAE, BRASSICACEAE, ALLIUM) // Après graminées: légumineuses pour l'azote
                AMARANTHACEAE -> listOf(FABACEAE, ALLIUM, APIACEAE) // Après amarantes: légumineuses
                LAMIACEAE -> listOf(BRASSICACEAE, SOLANACEAE, FABACEAE) // Après aromatiques: légumes feuilles
                CHENOPODIACEAE -> listOf(FABACEAE, BRASSICACEAE, ALLIUM) // Après chénopodiacées: légumineuses
                POLYGONACEAE -> listOf(FABACEAE, APIACEAE, BRASSICACEAE) // Après polygonacées: légumineuses
                ROSACEAE -> listOf(ALLIUM, FABACEAE, APIACEAE) // Après rosacées: alliums puis légumineuses
                OTHER -> listOf(FABACEAE, BRASSICACEAE, SOLANACEAE) // Par défaut commencer par légumineuses
            }
        }
    }
}

/**
 * Extension pour obtenir le nom localisé de la famille
 */
fun PlantFamily.toLocalizedString(context: Context): String {
    return context.getString(when (this) {
        PlantFamily.SOLANACEAE -> R.string.plant_family_solanaceae
        PlantFamily.BRASSICACEAE -> R.string.plant_family_brassicaceae
        PlantFamily.APIACEAE -> R.string.plant_family_apiaceae
        PlantFamily.FABACEAE -> R.string.plant_family_fabaceae
        PlantFamily.CUCURBITACEAE -> R.string.plant_family_cucurbitaceae
        PlantFamily.ALLIUM -> R.string.plant_family_allium
        PlantFamily.ASTERACEAE -> R.string.plant_family_asteraceae
        PlantFamily.POACEAE -> R.string.plant_family_poaceae
        PlantFamily.AMARANTHACEAE -> R.string.plant_family_amaranthaceae
        PlantFamily.LAMIACEAE -> R.string.plant_family_lamiaceae
        PlantFamily.CHENOPODIACEAE -> R.string.plant_family_chenopodiaceae
        PlantFamily.POLYGONACEAE -> R.string.plant_family_polygonaceae
        PlantFamily.ROSACEAE -> R.string.plant_family_rosaceae
        PlantFamily.OTHER -> R.string.plant_family_other
    })
}