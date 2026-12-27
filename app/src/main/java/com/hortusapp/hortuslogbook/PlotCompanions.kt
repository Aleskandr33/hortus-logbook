package com.hortusapp.hortuslogbook

/**
 * Associations entre les plantes en place dans une même parcelle. Les plantes sont données par leur
 * nom de référence (voir [CompanionPlantNames]).
 */
object PlotCompanions {

    data class Pair(val first: String, val second: String)

    data class Analysis(val bad: List<Pair>, val good: List<Pair>, val suggestions: List<String>)

    private enum class Relation { GOOD, BAD }

    /** Plantes sans fiche complète, qui se comportent comme une autre. */
    private val similarTo = mapOf(
        "bush bean" to "bean", "pole bean" to "bean", "pumpkin" to "squash", "cantaloupe" to "melon",
        "kale" to "cabbage", "kohlrabi" to "cabbage", "brussels sprouts" to "cabbage"
    )

    private val cabbages = setOf("cabbage", "broccoli", "cauliflower", "kale", "kohlrabi", "brussels sprouts")

    /** Groupes des fiches : jamais proposés comme une plante à ajouter. */
    private val groups = setOf("aromatic herbs", "most vegetables", "brassica")

    private val records = CompanionPlantingService.companionshipDatabase.associateBy { it.name }

    private fun namesOf(plant: String): Set<String> = setOfNotNull(
        plant, similarTo[plant], "brassica".takeIf { plant in cabbages }
    )

    /** Une incompatibilité notée d'un seul côté suffit, et l'emporte sur une bonne entente. */
    private fun relation(a: String, b: String): Relation? {
        val namesA = namesOf(a)
        val namesB = namesOf(b)
        if (a == b || a in namesB || b in namesA) return null
        fun linked(list: (CompanionPlantingService.PlantCompanionship) -> List<String>) =
            namesA.any { name -> records[name]?.let(list).orEmpty().any { it in namesB } } ||
                namesB.any { name -> records[name]?.let(list).orEmpty().any { it in namesA } }
        return when {
            linked { it.antagonists } -> Relation.BAD
            linked { it.companions } -> Relation.GOOD
            else -> null
        }
    }

    /**
     * [inPlace] : plantes de la parcelle ; [owned] : plantes que le jardinier possède, proposées
     * en premier. Une suggestion ne gêne aucune plante de la parcelle.
     */
    fun analyze(inPlace: Set<String>, owned: Set<String>): Analysis {
        val plants = inPlace.toList()
        val pairs = plants.flatMapIndexed { i, a -> plants.drop(i + 1).map { Pair(a, it) } }
            .groupBy { relation(it.first, it.second) }

        val candidates = (records.keys + records.values.flatMap { it.companions } + owned) - groups - inPlace
        val suggestions = candidates
            .map { candidate -> candidate to plants.map { relation(candidate, it) } }
            .filter { (_, relations) -> Relation.BAD !in relations && Relation.GOOD in relations }
            .sortedWith(
                compareBy({ (candidate, _) -> candidate !in owned }, { (_, relations) -> -relations.count { it == Relation.GOOD } })
            )
            .map { it.first }
        return Analysis(pairs[Relation.BAD].orEmpty(), pairs[Relation.GOOD].orEmpty(), suggestions)
    }

    /** La plante a-t-elle au moins une association connue ? */
    fun isKnown(plant: String): Boolean = namesOf(plant).any { name ->
        name in records || records.values.any { name in it.companions || name in it.antagonists }
    }
}
