package com.hortusapp.hortuslogbook

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Analyse le texte brut extrait par OCR d'un sachet de graines.
 * Supporte 6 langues : FR, EN, ES, IT, PT, DE.
 */
@Singleton
class SeedPacketParser @Inject constructor() {

    // Mots-clés par type de période, multilingues
    private val sowingKeywords = listOf(
        "semis", "semer", "à semer", "sowing", "sow", "to sow",
        "siembra", "sembrar", "semina", "seminare", "sementeira", "semear",
        "aussaat", "säen", "saat"
    )
    private val plantingKeywords = listOf(
        "plantation", "planter", "mise en place", "planting", "plant out", "transplant",
        "trasplante", "trasplantar", "trapianto", "trapiantare", "transplante", "transplantare",
        "pflanzung", "pflanzen", "auspflanzen"
    )
    private val harvestKeywords = listOf(
        "récolte", "récolter", "cueillette", "harvest", "harvesting", "pick",
        "cosecha", "cosechar", "raccolta", "raccogliere", "colheita", "colher",
        "ernte", "ernten"
    )

    // Noms de mois par langue — ordre : Jan..Déc
    private val monthsByLocale: Map<String, List<String>> = mapOf(
        "fr" to listOf("janvier","février","mars","avril","mai","juin","juillet","août","septembre","octobre","novembre","décembre",
                       "jan","fév","mar","avr","jui","jui","aoû","sep","oct","nov","déc"),
        "en" to listOf("january","february","march","april","may","june","july","august","september","october","november","december",
                       "jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec"),
        "es" to listOf("enero","febrero","marzo","abril","mayo","junio","julio","agosto","septiembre","octubre","noviembre","diciembre",
                       "ene","feb","mar","abr","may","jun","jul","ago","sep","oct","nov","dic"),
        "it" to listOf("gennaio","febbraio","marzo","aprile","maggio","giugno","luglio","agosto","settembre","ottobre","novembre","dicembre",
                       "gen","feb","mar","apr","mag","giu","lug","ago","set","ott","nov","dic"),
        "pt" to listOf("janeiro","fevereiro","março","abril","maio","junho","julho","agosto","setembro","outubro","novembro","dezembro",
                       "jan","fev","mar","abr","mai","jun","jul","ago","set","out","nov","dez"),
        "de" to listOf("januar","februar","märz","april","mai","juni","juli","august","september","oktober","november","dezember",
                       "jan","feb","mär","apr","mai","jun","jul","aug","sep","okt","nov","dez")
    )

    // Tous les noms de mois, pour la regex de détection
    private val allMonthNames: String by lazy {
        monthsByLocale.values.flatten().distinct().joinToString("|") { Regex.escape(it) }
    }

    // Regex pour capturer un ou deux mois (ex: "mars", "mars - juin", "mars à juin")
    private val monthRangePattern: Regex by lazy {
        Regex(
            "($allMonthNames)(?:\\s*[-–à/]\\s*($allMonthNames))?",
            RegexOption.IGNORE_CASE
        )
    }

    // Regex pour nom botanique (binomiale latine)
    private val botanicalNamePattern = Regex("[A-Z][a-z]{2,}\\s+[a-z]{3,}")

    // Regex pour variété entre parenthèses ou après var./cv.
    private val varietyPatterns = listOf(
        Regex("\\(([^)]{2,40})\\)"),
        Regex("(?:var\\.|cv\\.|variété|variety|variedad|varietà|variedade|Sorte)\\s*[.:]?\\s*([\\w\\s'-]{2,40})", RegexOption.IGNORE_CASE)
    )

    fun parse(rawText: String): OcrScanResult {
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (lines.isEmpty()) {
            return OcrScanResult.NoTextFound("Aucun texte exploitable")
        }

        val plantName = extractPlantName(lines)
        val variety = extractVariety(rawText)
        val botanicalName = extractBotanicalName(rawText)
        val sowingPeriods = extractPeriods(rawText, sowingKeywords)
        val plantingPeriods = extractPeriods(rawText, plantingKeywords)
        val harvestPeriods = extractPeriods(rawText, harvestKeywords)

        return OcrScanResult.Success(
            rawText = rawText,
            plantName = plantName,
            variety = variety,
            botanicalName = botanicalName,
            sowingPeriods = sowingPeriods,
            plantingPeriods = plantingPeriods,
            harvestPeriods = harvestPeriods
        )
    }

    /**
     * Extrait le nom de la plante : la ligne la plus longue parmi les 5 premières,
     * en excluant les lignes qui ressemblent à du contenu technique (prix, codes, etc.).
     */
    private fun extractPlantName(lines: List<String>): String? {
        val candidates = lines.take(5).filter { line ->
            line.length >= 3 &&
            !line.matches(Regex(".*\\d{3,}.*")) &&       // Pas de codes-barres
            !line.matches(Regex(".*[€$£].*")) &&           // Pas de prix
            !line.matches(Regex("[A-Z0-9\\s]{10,}"))       // Pas de codes tout-caps
        }
        return candidates.maxByOrNull { it.length }?.takeIf { it.isNotBlank() }
    }

    /**
     * Extrait la variété depuis le texte brut.
     */
    private fun extractVariety(text: String): String? {
        for (pattern in varietyPatterns) {
            val match = pattern.find(text)
            if (match != null) {
                val candidate = match.groupValues[1].trim()
                if (candidate.isNotBlank() && candidate.length >= 2) {
                    return candidate
                }
            }
        }
        return null
    }

    /**
     * Extrait le nom botanique (binomial latin).
     */
    private fun extractBotanicalName(text: String): String? {
        return botanicalNamePattern.find(text)?.value?.trim()
    }

    /**
     * Extrait les périodes associées à une liste de mots-clés.
     * Retourne une liste de paires (mois début, mois fin).
     */
    private fun extractPeriods(text: String, keywords: List<String>): List<Pair<String, String>> {
        val periods = mutableListOf<Pair<String, String>>()
        val lowerText = text.lowercase()

        for (keyword in keywords) {
            val keywordIndex = lowerText.indexOf(keyword.lowercase())
            if (keywordIndex < 0) continue

            // Chercher des mois dans les 80 caractères suivant le mot-clé
            val window = text.substring(keywordIndex, minOf(keywordIndex + 120, text.length))
            val match = monthRangePattern.find(window) ?: continue

            val startMonth = normalizeMonth(match.groupValues[1])
            val endMonth = if (match.groupValues[2].isNotBlank()) {
                normalizeMonth(match.groupValues[2])
            } else {
                startMonth
            }

            if (startMonth != null && endMonth != null) {
                val pair = Pair(startMonth, endMonth)
                if (!periods.contains(pair)) {
                    periods.add(pair)
                }
            }
        }
        return periods
    }

    /**
     * Normalise un nom de mois en français (langue cible de l'interface).
     * Retourne null si le mois n'est pas reconnu.
     */
    private fun normalizeMonth(monthStr: String): String? {
        val lower = monthStr.lowercase().trim()
        val frenchMonths = listOf(
            "Janvier", "Février", "Mars", "Avril", "Mai", "Juin",
            "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"
        )

        // Chercher dans chaque locale et retourner le mois français correspondant
        for ((_, months) in monthsByLocale) {
            for ((index, name) in months.withIndex()) {
                if (name.lowercase() == lower) {
                    return frenchMonths[index % 12]
                }
            }
        }
        return null
    }
}
