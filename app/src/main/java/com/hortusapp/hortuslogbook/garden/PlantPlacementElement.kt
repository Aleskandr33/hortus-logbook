package com.hortusapp.hortuslogbook.garden

/**
 * Classe pour les placements de plantes (annuelles et vivaces)
 */
class PlantPlacementElement(
    id: Int = 0,
    gardenPlotId: Int,
    name: String,
    xPosition: Float,
    yPosition: Float,
    widthCm: Int,
    heightCm: Int,
    rotationDegrees: Float = 0f,
    val seedId: Int? = null,
    val perennialId: Int? = null,
    val plantingDate: Long? = null,
    val activityId: Long? = null,
    val completed: Boolean = false,
    val completedDate: Long? = null,
    val isCircular: Boolean = true  // Forme par défaut
) : GardenElement(id, gardenPlotId, name, xPosition, yPosition, widthCm, heightCm, rotationDegrees) {
    
    /**
     * Détermine si cet élément est une plante vivace
     */
    val isPerennial: Boolean
        get() = perennialId != null
    
    /**
     * Détermine si cet élément est une plante annuelle
     */
    val isAnnual: Boolean
        get() = seedId != null
}