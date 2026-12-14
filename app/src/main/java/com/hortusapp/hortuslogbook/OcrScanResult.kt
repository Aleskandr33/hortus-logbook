package com.hortusapp.hortuslogbook

/**
 * Résultats de la reconnaissance OCR sur un sachet de graines.
 * Les périodes sont stockées sous forme de paires de noms de mois (début, fin)
 * car la conversion en LocalDate se fait ensuite dans le formulaire.
 */
sealed class OcrScanResult {
    data class Success(
        val rawText: String,
        val plantName: String?,
        val variety: String?,
        val botanicalName: String?,
        val sowingPeriods: List<Pair<String, String>>,
        val plantingPeriods: List<Pair<String, String>>,
        val harvestPeriods: List<Pair<String, String>>
    ) : OcrScanResult() {
        fun hasAnyData(): Boolean =
            !plantName.isNullOrBlank() || !variety.isNullOrBlank() ||
            sowingPeriods.isNotEmpty() || plantingPeriods.isNotEmpty() || harvestPeriods.isNotEmpty()
    }

    data class NoTextFound(val message: String) : OcrScanResult()
    data class Error(val exception: Exception) : OcrScanResult()
}
