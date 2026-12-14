package com.hortusapp.hortuslogbook.garden

/**
 * Structure pour regrouper tous les éléments du jardin dans un état unique
 * Utilisée pour faciliter la transmission des données entre le ViewModel et la Vue
 */
data class GardenElementsState(
    val plantPlacements: Map<Int, List<PlantPlacementElement>> = emptyMap(),
    val pathElements: List<PathElement> = emptyList()
) {
    /**
     * Retourne le nombre total d'éléments dans l'état
     */
    val totalElementsCount: Int
        get() = plantPlacements.values.sumOf { it.size } + pathElements.size
        
    /**
     * Retourne le nombre total de plantes vivaces
     */
    val perennialCount: Int
        get() = plantPlacements.values.flatten().count { it.isPerennial }
        
    /**
     * Retourne le nombre total de plantes annuelles
     */
    val annualCount: Int
        get() = plantPlacements.values.flatten().count { it.isAnnual }
}