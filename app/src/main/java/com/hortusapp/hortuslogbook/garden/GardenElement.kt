package com.hortusapp.hortuslogbook.garden

/**
 * Classe de base abstraite pour tous les éléments du jardin
 */
abstract class GardenElement(
    val id: Int = 0,
    val gardenPlotId: Int,  // Référence commune à la parcelle
    val name: String,
    val xPosition: Float,
    val yPosition: Float,
    val widthCm: Int,
    val heightCm: Int,
    val rotationDegrees: Float = 0f
)