package com.hortusapp.hortuslogbook

/**
 * Description enregistrée d'une activité : la note du jardinier, puis les noms des plantes
 * dans un dernier paragraphe. Le formulaire ne montre que la note.
 */
object ActivityDescription {

    private const val SEPARATOR = "\n\n"

    fun plantLabel(name: String, variety: String?): String = variety?.let { "$name ($it)" } ?: name

    fun join(note: String, plantLabels: List<String>): String =
        listOf(note.trim(), plantLabels.joinToString(", ")).filter { it.isNotEmpty() }.joinToString(SEPARATOR)

    /**
     * La note seule, sans les noms de [plants] (nom, variété) en fin de description, même
     * écrits plusieurs fois par d'anciennes modifications.
     */
    fun note(description: String, plants: List<Pair<String, String?>>): String {
        // Le plus long d'abord : « Tomate (Marmande) » avant « Tomate »
        val labels = plants.flatMap { (name, variety) -> listOf(plantLabel(name, variety), name) }
            .filter { it.isNotBlank() }.distinct().sortedByDescending { it.length }
        if (labels.isEmpty()) return description
        val names = labels.joinToString("|") { Regex.escape(it) }
        val onlyNames = Regex("(?:$names)(?:, (?:$names))*")
        return description.trim().split(SEPARATOR)
            .dropLastWhile { it.isBlank() || onlyNames.matches(it.trim()) }
            .joinToString(SEPARATOR)
    }
}
