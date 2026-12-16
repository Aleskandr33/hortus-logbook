package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.SeedStockLevel
import java.text.Normalizer

/**
 * Faculté germinative des graines et graines à renouveler (phase 10.1).
 *
 * Les durées sont des valeurs indicatives (nombre d'années pendant lesquelles
 * des graines bien conservées gardent un bon taux de germination). L'espèce est
 * reconnue d'après le nom de la graine, dans les 6 langues de l'application.
 */
object SeedViability {

    private data class Species(val years: Int, val names: List<String>)

    // Noms sans accents, en minuscules ; pluriels simples (s, es, x, n, en) acceptés automatiquement
    private val species = listOf(
        Species(4, listOf("tomate", "tomato", "tomatoes", "pomodoro", "pomodori")),
        Species(3, listOf("poivron", "piment", "pepper", "chili", "paprika", "pimiento", "pimenton", "peperone", "peperoni", "peperoncino", "pimento", "pimentao", "malagueta")),
        Species(4, listOf("aubergine", "eggplant", "melanzana", "melanzane", "berenjena", "beringela")),
        Species(4, listOf("courgette", "zucchini", "zucchina", "zucchine", "calabacin", "abobrinha", "curgete")),
        Species(5, listOf("courge", "potiron", "citrouille", "potimarron", "butternut", "squash", "pumpkin", "kurbis", "zucca", "calabaza", "abobora")),
        Species(5, listOf("concombre", "cornichon", "cucumber", "gherkin", "gurke", "cetriolo", "cetrioli", "pepino")),
        Species(5, listOf("melon", "melone", "meloni", "melao")),
        Species(5, listOf("pasteque", "watermelon", "wassermelone", "anguria", "sandia", "melancia")),
        Species(3, listOf("haricot", "bean", "bohne", "fagiolo", "fagioli", "fagiolino", "judia", "alubia", "feijao")),
        Species(3, listOf("pois", "petit pois", "pea", "erbse", "pisello", "piselli", "guisante", "ervilha")),
        Species(3, listOf("pois chiche", "chickpea", "kichererbse", "cece", "ceci", "garbanzo", "grao de bico")),
        Species(4, listOf("feve", "broad bean", "fava bean", "dicke bohne", "fava", "fave", "haba")),
        Species(3, listOf("carotte", "carrot", "karotte", "mohre", "mohren", "carota", "carote", "zanahoria", "cenoura")),
        Species(1, listOf("panais", "parsnip", "pastinake", "pastinaca", "chirivia", "pastinaga", "cherovia")),
        Species(4, listOf("betterave", "beetroot", "beet", "rote bete", "rote rube", "barbabietola", "remolacha", "beterraba")),
        Species(4, listOf("radis", "radish", "radieschen", "rettich", "ravanello", "ravanelli", "rabano", "rabanete")),
        Species(4, listOf("navet", "turnip", "steckrube", "rapa", "nabo")),
        Species(5, listOf("celeri", "celery", "celeriac", "sellerie", "sedano", "apio", "aipo")),
        Species(2, listOf("persil", "parsley", "petersilie", "prezzemolo", "perejil", "salsa")),
        Species(4, listOf("fenouil", "fennel", "fenchel", "finocchio", "finocchi", "hinojo", "funcho")),
        Species(4, listOf("laitue", "salade", "lettuce", "salat", "kopfsalat", "lattuga", "insalata", "lechuga", "alface")),
        Species(5, listOf("mache", "lamb's lettuce", "corn salad", "feldsalat", "valerianella", "canonigo", "alface de cordeiro")),
        Species(3, listOf("epinard", "spinach", "spinat", "spinacio", "spinaci", "espinaca", "espinafre")),
        Species(4, listOf("roquette", "rocket", "arugula", "rucola", "rucula", "ruca")),
        Species(4, listOf("blette", "bette", "chard", "mangold", "bietola", "acelga")),
        Species(4, listOf("chou", "chou-fleur", "brocoli", "cabbage", "cauliflower", "broccoli", "kale", "kohl", "kohlrabi", "brokkoli", "blumenkohl", "cavolo", "cavolfiore", "col", "coliflor", "brocolo", "couve", "couve-flor", "brocolos")),
        Species(2, listOf("poireau", "leek", "lauch", "porro", "porri", "puerro", "alho-porro", "alho frances")),
        Species(1, listOf("oignon", "onion", "zwiebel", "cipolla", "cipolle", "cebolla", "cebola")),
        Species(2, listOf("ciboulette", "chive", "schnittlauch", "erba cipollina", "cebollino", "cebolinho")),
        Species(2, listOf("mais", "corn", "sweetcorn", "sweet corn", "zuckermais", "granoturco", "maiz", "milho")),
        Species(5, listOf("basilic", "basil", "basilikum", "basilico", "albahaca", "manjericao")),
        Species(3, listOf("coriandre", "coriander", "cilantro", "koriander", "coriandolo", "coentro")),
        Species(3, listOf("aneth", "dill", "aneto", "eneldo", "endro")),
        Species(3, listOf("tournesol", "sunflower", "sonnenblume", "girasole", "girasol"))
    )

    // Une seule table, normalisée une fois : (nom normalisé, années), du plus long au plus court
    private val keywords: List<Pair<Regex, Int>> = species
        .flatMap { s -> s.names.map { normalize(it) to s.years } }
        .sortedByDescending { it.first.length }
        .map { (name, years) -> Regex("(^|[^a-z])${Regex.escape(name)}(s|es|x|n|en|i|e)?($|[^a-z])") to years }

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace('ß', 's')

    /** Durée de germination indicative (années) d'après le nom, ou null si l'espèce est inconnue. */
    fun lifetimeYears(seedName: String): Int? {
        val name = normalize(seedName)
        return keywords.firstOrNull { (regex, _) -> regex.containsMatchIn(name) }?.second
    }

    // Du plus urgent au moins urgent (ordre utilisé pour trier la liste)
    enum class RenewalReason { EMPTY, TOO_OLD, LOW }

    /** Raison de renouveler la graine (la plus forte), ou null si rien à faire. */
    fun renewalReason(seed: Seed, currentYear: Int): RenewalReason? {
        val stock = SeedStockLevel.fromStorageKeyOrNull(seed.stockLevelKey)
        return when {
            stock == SeedStockLevel.EMPTY -> RenewalReason.EMPTY
            isTooOld(seed, currentYear) -> RenewalReason.TOO_OLD
            stock == SeedStockLevel.LOW -> RenewalReason.LOW
            else -> null
        }
    }

    /** Graines plus vieilles que leur durée de germination indicative. */
    fun isTooOld(seed: Seed, currentYear: Int): Boolean {
        val year = seed.seedYear ?: return false
        val lifetime = lifetimeYears(seed.name) ?: return false
        return currentYear - year > lifetime
    }
}
