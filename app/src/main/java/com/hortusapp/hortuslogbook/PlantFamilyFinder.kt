package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.PlantFamily

/**
 * Reconnaît la famille botanique d'une plante d'après son nom, dans les langues de l'application.
 */
object PlantFamilyFinder {

    private class Match(val family: PlantFamily, val range: IntRange, val text: String)

    // Une expression par famille. Un mot précédé d'un trait d'union est la fin d'un nom composé
    // (« céleri-rave » n'est pas une rave) : il ne compte pas.
    private val patterns: Map<PlantFamily, Regex> by lazy {
        PlantFamily.entries.filter { it != PlantFamily.OTHER }.associateWith { family ->
            val names = family.plantNames
                .flatMap { getPlantNameVariations(it.lowercase()) + it.lowercase() }
                .distinct()
                .sortedByDescending { it.length }
                .joinToString("|") { name ->
                    name.split(" ").joinToString("\\s+") { Regex.escape(it) + "s?" }
                }
            Regex("(?<![\\p{L}\\p{N}])(?<!\\p{L}-)(?:$names)(?![\\p{L}\\p{N}])")
        }
    }

    /** Noms trouvés, sans ceux inclus dans un nom plus long (« corn » dans « corn salad »). */
    private fun matches(text: String): List<Match> {
        val normalized = text.lowercase()
        val all = patterns.flatMap { (family, regex) ->
            regex.findAll(normalized).map { Match(family, it.range, it.value) }
        }.sortedWith(compareBy<Match> { it.range.first }.thenByDescending { it.range.last })
        val kept = mutableListOf<Match>()
        all.forEach { if (kept.isEmpty() || it.range.first > kept.last().range.last) kept += it }
        return kept
    }

    /** Famille d'une plante de la liste : le premier nom reconnu (« céleri rave » → céleri). */
    fun ofPlant(name: String): PlantFamily = matches(name).firstOrNull()?.family ?: PlantFamily.OTHER

    /** Familles citées dans une description libre ; vide si aucune n'est reconnue. */
    fun inText(text: String): Set<PlantFamily> {
        val found = matches(text)
        // « mais » est le maïs en italien et en allemand, mais surtout un mot courant en français
        return (found.filter { it.text != "mais" }.ifEmpty { found }).map { it.family }.toSet()
    }

    /** Variantes et traductions courantes d'un nom de plante. */
    private fun getPlantNameVariations(plantName: String): List<String> {
        return when (plantName.lowercase()) {
            "tomate" -> listOf("tomate", "tomates", "tomato", "tomatoes", "pomodoro", "pomodori", "tomate") // ES/PT: tomate
            "tomato" -> listOf("tomato", "tomatoes", "tomate", "tomates", "pomodoro", "pomodori")
            "pomodoro" -> listOf("pomodoro", "pomodori", "tomate", "tomates", "tomato", "tomatoes")

            "poivron" -> listOf("poivron", "poivrons", "pepper", "peppers", "peperone", "peperoni", "paprika", "pimiento", "pimientos", "pimentão", "pimentões") // ES: pimiento, PT: pimentão
            "pepper" -> listOf("pepper", "peppers", "poivron", "poivrons", "peperone", "peperoni", "paprika", "pimiento", "pimientos", "pimentão", "pimentões")
            "peperone" -> listOf("peperone", "peperoni", "poivron", "poivrons", "pepper", "peppers", "paprika", "pimiento", "pimientos", "pimentão", "pimentões")
            "paprika" -> listOf("paprika", "poivron", "poivrons", "pepper", "peppers", "peperone", "peperoni", "pimiento", "pimientos", "pimentão", "pimentões")
            "pimiento" -> listOf("pimiento", "pimientos", "poivron", "poivrons", "pepper", "peppers", "peperone", "peperoni", "paprika", "pimentão", "pimentões")
            "pimentão" -> listOf("pimentão", "pimentões", "poivron", "poivrons", "pepper", "peppers", "peperone", "peperoni", "paprika", "pimiento", "pimientos")

            "aubergine" -> listOf("aubergine", "aubergines", "eggplant", "eggplants", "melanzana", "melanzane", "berenjena", "berenjenas", "berinjela", "berinjelas") // ES: berenjena, PT: berinjela
            "eggplant" -> listOf("eggplant", "eggplants", "aubergine", "aubergines", "melanzana", "melanzane", "berenjena", "berenjenas", "berinjela", "berinjelas")
            "melanzana" -> listOf("melanzana", "melanzane", "aubergine", "aubergines", "eggplant", "eggplants", "berenjena", "berenjenas", "berinjela", "berinjelas")
            "berenjena" -> listOf("berenjena", "berenjenas", "aubergine", "aubergines", "eggplant", "eggplants", "melanzana", "melanzane", "berinjela", "berinjelas")
            "berinjela" -> listOf("berinjela", "berinjelas", "aubergine", "aubergines", "eggplant", "eggplants", "melanzana", "melanzane", "berenjena", "berenjenas")

            "pomme de terre" -> listOf("pomme de terre", "pommes de terre", "potato", "potatoes", "patata", "patate", "kartoffel", "kartoffeln", "papa", "papas", "batata", "batatas") // ES: papa/patata, PT: batata
            "potato" -> listOf("potato", "potatoes", "pomme de terre", "pommes de terre", "patata", "patate", "kartoffel", "kartoffeln", "papa", "papas", "batata", "batatas")
            "patata" -> listOf("patata", "patate", "pomme de terre", "pommes de terre", "potato", "potatoes", "kartoffel", "kartoffeln", "papa", "papas", "batata", "batatas")
            "kartoffel" -> listOf("kartoffel", "kartoffeln", "pomme de terre", "pommes de terre", "potato", "potatoes", "patata", "patate", "papa", "papas", "batata", "batatas")
            "papa" -> listOf("papa", "papas", "pomme de terre", "pommes de terre", "potato", "potatoes", "patata", "patate", "kartoffel", "kartoffeln", "batata", "batatas")
            "batata" -> listOf("batata", "batatas", "pomme de terre", "pommes de terre", "potato", "potatoes", "patata", "patate", "kartoffel", "kartoffeln", "papa", "papas")

            "chou" -> listOf("chou", "choux", "cabbage", "cabbages", "cavolo", "cavoli", "kohl", "col", "coles", "repolho", "repolhos") // ES: col, PT: repolho
            "cabbage" -> listOf("cabbage", "cabbages", "chou", "choux", "cavolo", "cavoli", "kohl", "col", "coles", "repolho", "repolhos")
            "cavolo" -> listOf("cavolo", "cavoli", "chou", "choux", "cabbage", "cabbages", "kohl", "col", "coles", "repolho", "repolhos")
            "kohl" -> listOf("kohl", "chou", "choux", "cabbage", "cabbages", "cavolo", "cavoli", "col", "coles", "repolho", "repolhos")
            "col" -> listOf("col", "coles", "chou", "choux", "cabbage", "cabbages", "cavolo", "cavoli", "kohl", "repolho", "repolhos")
            "repolho" -> listOf("repolho", "repolhos", "chou", "choux", "cabbage", "cabbages", "cavolo", "cavoli", "kohl", "col", "coles")

            "radis" -> listOf("radis", "radish", "radishes", "ravanello", "ravanelli", "radieschen", "rábano", "rábanos", "rabanete", "rabanetes") // ES: rábano, PT: rabanete
            "radish" -> listOf("radish", "radishes", "radis", "ravanello", "ravanelli", "radieschen", "rábano", "rábanos", "rabanete", "rabanetes")
            "ravanello" -> listOf("ravanello", "ravanelli", "radis", "radish", "radishes", "radieschen", "rábano", "rábanos", "rabanete", "rabanetes")
            "radieschen" -> listOf("radieschen", "radis", "radish", "radishes", "ravanello", "ravanelli", "rábano", "rábanos", "rabanete", "rabanetes")
            "rábano" -> listOf("rábano", "rábanos", "radis", "radish", "radishes", "ravanello", "ravanelli", "radieschen", "rabanete", "rabanetes")
            "rabanete" -> listOf("rabanete", "rabanetes", "radis", "radish", "radishes", "ravanello", "ravanelli", "radieschen", "rábano", "rábanos")

            "carotte" -> listOf("carotte", "carottes", "carrot", "carrots", "carota", "carote", "karotte", "karotten", "zanahoria", "zanahorias", "cenoura", "cenouras") // ES: zanahoria, PT: cenoura
            "carrot" -> listOf("carrot", "carrots", "carotte", "carottes", "carota", "carote", "karotte", "karotten", "zanahoria", "zanahorias", "cenoura", "cenouras")
            "carota" -> listOf("carota", "carote", "carotte", "carottes", "carrot", "carrots", "karotte", "karotten", "zanahoria", "zanahorias", "cenoura", "cenouras")
            "karotte" -> listOf("karotte", "karotten", "carotte", "carottes", "carrot", "carrots", "carota", "carote", "zanahoria", "zanahorias", "cenoura", "cenouras")
            "zanahoria" -> listOf("zanahoria", "zanahorias", "carotte", "carottes", "carrot", "carrots", "carota", "carote", "karotte", "karotten", "cenoura", "cenouras")
            "cenoura" -> listOf("cenoura", "cenouras", "carotte", "carottes", "carrot", "carrots", "carota", "carote", "karotte", "karotten", "zanahoria", "zanahorias")

            "haricot" -> listOf("haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "bohne", "bohnen", "judía", "judías", "alubia", "alubias", "feijão", "feijões") // ES: judía/alubia, PT: feijão
            "bean" -> listOf("bean", "beans", "haricot", "haricots", "fagiolo", "fagioli", "bohne", "bohnen", "judía", "judías", "alubia", "alubias", "feijão", "feijões")
            "fagiolo" -> listOf("fagiolo", "fagioli", "haricot", "haricots", "bean", "beans", "bohne", "bohnen", "judía", "judías", "alubia", "alubias", "feijão", "feijões")
            "bohne" -> listOf("bohne", "bohnen", "haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "judía", "judías", "alubia", "alubias", "feijão", "feijões")
            "judía" -> listOf("judía", "judías", "haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "bohne", "bohnen", "alubia", "alubias", "feijão", "feijões")
            "alubia" -> listOf("alubia", "alubias", "haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "bohne", "bohnen", "judía", "judías", "feijão", "feijões")
            "feijão" -> listOf("feijão", "feijões", "haricot", "haricots", "bean", "beans", "fagiolo", "fagioli", "bohne", "bohnen", "judía", "judías", "alubia", "alubias")

            "petit pois" -> listOf("petit pois", "petits pois", "pois", "pea", "peas", "pisello", "piselli", "erbse", "erbsen", "guisante", "guisantes", "ervilha", "ervilhas") // ES: guisante, PT: ervilha
            "pea" -> listOf("pea", "peas", "petit pois", "petits pois", "pois", "pisello", "piselli", "erbse", "erbsen", "guisante", "guisantes", "ervilha", "ervilhas")
            "pisello" -> listOf("pisello", "piselli", "petit pois", "petits pois", "pois", "pea", "peas", "erbse", "erbsen", "guisante", "guisantes", "ervilha", "ervilhas")
            "erbse" -> listOf("erbse", "erbsen", "petit pois", "petits pois", "pois", "pea", "peas", "pisello", "piselli", "guisante", "guisantes", "ervilha", "ervilhas")
            "guisante" -> listOf("guisante", "guisantes", "petit pois", "petits pois", "pois", "pea", "peas", "pisello", "piselli", "erbse", "erbsen", "ervilha", "ervilhas")
            "ervilha" -> listOf("ervilha", "ervilhas", "petit pois", "petits pois", "pois", "pea", "peas", "pisello", "piselli", "erbse", "erbsen", "guisante", "guisantes")

            "courgette" -> listOf("courgette", "courgettes", "zucchini", "zucchinis", "zucchina", "zucchine", "calabacín", "calabacines", "abobrinha", "abobrinhas") // ES: calabacín, PT: abobrinha
            "zucchini" -> listOf("zucchini", "zucchinis", "courgette", "courgettes", "zucchina", "zucchine", "calabacín", "calabacines", "abobrinha", "abobrinhas")
            "zucchina" -> listOf("zucchina", "zucchine", "courgette", "courgettes", "zucchini", "zucchinis", "calabacín", "calabacines", "abobrinha", "abobrinhas")
            "calabacín" -> listOf("calabacín", "calabacines", "courgette", "courgettes", "zucchini", "zucchinis", "zucchina", "zucchine", "abobrinha", "abobrinhas")
            "abobrinha" -> listOf("abobrinha", "abobrinhas", "courgette", "courgettes", "zucchini", "zucchinis", "zucchina", "zucchine", "calabacín", "calabacines")

            "concombre" -> listOf("concombre", "concombres", "cucumber", "cucumbers", "cetriolo", "cetrioli", "gurke", "gurken", "pepino", "pepinos") // ES/PT: pepino
            "cucumber" -> listOf("cucumber", "cucumbers", "concombre", "concombres", "cetriolo", "cetrioli", "gurke", "gurken", "pepino", "pepinos")
            "cetriolo" -> listOf("cetriolo", "cetrioli", "concombre", "concombres", "cucumber", "cucumbers", "gurke", "gurken", "pepino", "pepinos")
            "gurke" -> listOf("gurke", "gurken", "concombre", "concombres", "cucumber", "cucumbers", "cetrioli", "cetrioli", "pepino", "pepinos")
            "pepino" -> listOf("pepino", "pepinos", "concombre", "concombres", "cucumber", "cucumbers", "cetriolo", "cetrioli", "gurke", "gurken")

            "pastèque" -> listOf("pastèque", "pastèques", "watermelon", "watermelons", "anguria", "angurie", "wassermelone", "wassermelonen", "sandía", "sandías", "melancia", "melancias") // ES: sandía, PT: melancia
            "watermelon" -> listOf("watermelon", "watermelons", "pastèque", "pastèques", "anguria", "angurie", "wassermelone", "wassermelonen", "sandía", "sandías", "melancia", "melancias")
            "anguria" -> listOf("anguria", "angurie", "pastèque", "pastèques", "watermelon", "watermelons", "wassermelone", "wassermelonen", "sandía", "sandías", "melancia", "melancias")
            "wassermelone" -> listOf("wassermelone", "wassermelonen", "pastèque", "pastèques", "watermelon", "watermelons", "anguria", "angurie", "sandía", "sandías", "melancia", "melancias")
            "sandía" -> listOf("sandía", "sandías", "pastèque", "pastèques", "watermelon", "watermelons", "anguria", "angurie", "wassermelone", "wassermelonen", "melancia", "melancias")
            "melancia" -> listOf("melancia", "melancias", "pastèque", "pastèques", "watermelon", "watermelons", "anguria", "angurie", "wassermelone", "wassermelonen", "sandía", "sandías")

            "laitue" -> listOf("laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "lattuga", "lattughe", "salat", "lechuga", "lechugas", "alface", "alfaces") // ES: lechuga, PT: alface
            "lettuce" -> listOf("lettuce", "lettuces", "laitue", "laitues", "salade", "salades", "lattuga", "lattughe", "salat", "lechuga", "lechugas", "alface", "alfaces")
            "lattuga" -> listOf("lattuga", "lattughe", "laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "salat", "lechuga", "lechugas", "alface", "alfaces")
            "salat" -> listOf("salat", "laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "lattuga", "lattughe", "lechuga", "lechugas", "alface", "alfaces")
            "lechuga" -> listOf("lechuga", "lechugas", "laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "lattuga", "lattughe", "salat", "alface", "alfaces")
            "alface" -> listOf("alface", "alfaces", "laitue", "laitues", "lettuce", "lettuces", "salade", "salades", "lattuga", "lattughe", "salat", "lechuga", "lechugas")

            "épinard" -> listOf("épinard", "épinards", "spinach", "spinaci", "spinat", "espinaca", "espinacas", "espinafre", "espinafres") // ES: espinaca, PT: espinafre
            "spinach" -> listOf("spinach", "épinard", "épinards", "spinaci", "spinat", "espinaca", "espinacas", "espinafre", "espinafres")
            "spinaci" -> listOf("spinaci", "épinard", "épinards", "spinach", "spinat", "espinaca", "espinacas", "espinafre", "espinafres")
            "spinat" -> listOf("spinat", "épinard", "épinards", "spinach", "spinaci", "espinaca", "espinacas", "espinafre", "espinafres")
            "espinaca" -> listOf("espinaca", "espinacas", "épinard", "épinards", "spinach", "spinaci", "spinat", "espinafre", "espinafres")
            "espinafre" -> listOf("espinafre", "espinafres", "épinard", "épinards", "spinach", "spinaci", "spinat", "espinaca", "espinacas")

            "oignon" -> listOf("oignon", "oignons", "onion", "onions", "cipolla", "cipolle", "zwiebel", "zwiebeln", "cebolla", "cebollas", "cebola", "cebolas") // ES: cebolla, PT: cebola
            "onion" -> listOf("onion", "onions", "oignon", "oignons", "cipolla", "cipolle", "zwiebel", "zwiebeln", "cebolla", "cebollas", "cebola", "cebolas")
            "cipolla" -> listOf("cipolla", "cipolle", "oignon", "oignons", "onion", "onions", "zwiebel", "zwiebeln", "cebolla", "cebollas", "cebola", "cebolas")
            "zwiebel" -> listOf("zwiebel", "zwiebeln", "oignon", "oignons", "onion", "onions", "cipolla", "cipolle", "cebolla", "cebollas", "cebola", "cebolas")
            "cebolla" -> listOf("cebolla", "cebollas", "oignon", "oignons", "onion", "onions", "cipolla", "cipolle", "zwiebel", "zwiebeln", "cebola", "cebolas")
            "cebola" -> listOf("cebola", "cebolas", "oignon", "oignons", "onion", "onions", "cipolla", "cipolle", "zwiebel", "zwiebeln", "cebolla", "cebollas")

            "ail" -> listOf("ail", "garlic", "aglio", "knoblauch", "ajo", "alho") // ES: ajo, PT: alho
            "garlic" -> listOf("garlic", "ail", "aglio", "knoblauch", "ajo", "alho")
            "aglio" -> listOf("aglio", "ail", "garlic", "knoblauch", "ajo", "alho")
            "knoblauch" -> listOf("knoblauch", "ail", "garlic", "aglio", "ajo", "alho")
            "ajo" -> listOf("ajo", "ail", "garlic", "aglio", "knoblauch", "alho")
            "alho" -> listOf("alho", "ail", "garlic", "aglio", "knoblauch", "ajo")

            else -> listOf(plantName) // Return the original name if no variations defined
        }
    }
}
