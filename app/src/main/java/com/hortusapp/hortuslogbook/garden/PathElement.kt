package com.hortusapp.hortuslogbook.garden

/**
 * Classe spécifique pour les chemins dans le jardin
 */
class PathElement(
    id: Int = 0,
    gardenPlotId: Int,
    name: String,
    xPosition: Float,
    yPosition: Float,
    widthCm: Int,
    heightCm: Int,
    rotationDegrees: Float = 0f,
    val pathTexture: String,  // Texture spécifique aux chemins
    val color: Int? = null    // Couleur du chemin
) : GardenElement(id, gardenPlotId, name, xPosition, yPosition, widthCm, heightCm, rotationDegrees)