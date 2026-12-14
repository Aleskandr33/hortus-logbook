package com.hortusapp.hortuslogbook

/**
 * Une suggestion de plante retournée par l'API PlantNet.
 */
data class PlantSuggestion(
    val scientificName: String,
    val commonName: String?,
    val family: String?,
    val score: Double,
    val imageUrl: String?
) {
    val confidencePercent: Int get() = (score * 100).toInt()
}

/**
 * Résultats de l'identification de plante via l'API PlantNet.
 */
sealed class PlantIdentificationResult {
    data class Success(val suggestions: List<PlantSuggestion>) : PlantIdentificationResult()
    object NoConnection : PlantIdentificationResult()
    data class Error(val message: String) : PlantIdentificationResult()
}
