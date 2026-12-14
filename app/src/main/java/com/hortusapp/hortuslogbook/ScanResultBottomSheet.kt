package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.hortusapp.hortuslogbook.databinding.BottomSheetScanResultBinding

/**
 * BottomSheet générique d'affichage et validation des résultats de scan.
 * Supporte deux modes :
 * - OCR : affiche les données extraites d'un sachet de graines (éditables)
 * - PlantNet : affiche les suggestions d'identification (liste cliquable)
 */
class ScanResultBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetScanResultBinding? = null
    private val binding get() = _binding!!

    // Callbacks injectés depuis l'extérieur
    private var onOcrConfirmed: ((name: String, variety: String) -> Unit)? = null
    private var onPlantSelected: ((PlantSuggestion) -> Unit)? = null

    // Données en mémoire
    private var ocrResult: OcrScanResult.Success? = null
    private var plantnetResult: PlantIdentificationResult.Success? = null
    private var mode: Mode = Mode.OCR
    private var errorMessage: String? = null

    enum class Mode { OCR, PLANTNET, ERROR }

    companion object {
        /**
         * Crée le BottomSheet en mode OCR, avec les données pré-remplies.
         * [onConfirmed] est appelé avec (nom, variété) édités par l'utilisateur.
         * Les périodes sont passées via [result] et gérées par le formulaire appelant.
         */
        fun forOcr(
            result: OcrScanResult.Success,
            onConfirmed: (name: String, variety: String) -> Unit
        ): ScanResultBottomSheet = ScanResultBottomSheet().apply {
            ocrResult = result
            onOcrConfirmed = onConfirmed
            mode = Mode.OCR
        }

        /**
         * Crée le BottomSheet en mode PlantNet, avec la liste des suggestions.
         * [onSelected] est appelé avec la [PlantSuggestion] choisie.
         */
        fun forPlantNet(
            result: PlantIdentificationResult.Success,
            onSelected: (PlantSuggestion) -> Unit
        ): ScanResultBottomSheet = ScanResultBottomSheet().apply {
            plantnetResult = result
            onPlantSelected = onSelected
            mode = Mode.PLANTNET
        }

        /**
         * BottomSheet d'erreur (aucun texte détecté, erreur réseau, etc.)
         */
        fun forError(message: String): ScanResultBottomSheet = ScanResultBottomSheet().apply {
            errorMessage = message
            mode = Mode.ERROR
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetScanResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.cancelScanButton.setOnClickListener { dismiss() }

        when (mode) {
            Mode.OCR -> ocrResult?.let { showOcrResult(it) } ?: run {
                showError(getString(R.string.ocr_no_text))
            }
            Mode.PLANTNET -> plantnetResult?.let { showPlantNetResult(it) } ?: run {
                showError(getString(R.string.plantnet_no_connection))
            }
            Mode.ERROR -> showError(errorMessage ?: getString(R.string.ocr_no_text))
        }
    }

    fun showLoading() {
        binding.loadingContainer.isVisible = true
        binding.ocrResultContainer.isVisible = false
        binding.plantnetResultContainer.isVisible = false
        binding.errorMessage.isVisible = false
        binding.confirmScanButton.isVisible = false
        binding.scanResultTitle.text = getString(R.string.ocr_analyzing)
    }

    fun showError(message: String) {
        binding.loadingContainer.isVisible = false
        binding.ocrResultContainer.isVisible = false
        binding.plantnetResultContainer.isVisible = false
        binding.errorMessage.isVisible = true
        binding.errorMessage.text = message
        binding.confirmScanButton.isVisible = false
    }

    fun showOcrResult(result: OcrScanResult.Success) {
        ocrResult = result
        binding.loadingContainer.isVisible = false
        binding.plantnetResultContainer.isVisible = false
        binding.errorMessage.isVisible = false
        binding.ocrResultContainer.isVisible = true
        binding.scanResultTitle.text = getString(R.string.ocr_result_title)

        // Pré-remplir les champs éditables
        binding.ocrNameInput.setText(result.plantName ?: "")
        binding.ocrVarietyInput.setText(result.variety ?: "")

        // Afficher les périodes de semis
        if (result.sowingPeriods.isNotEmpty()) {
            binding.ocrSowingContainer.isVisible = true
            result.sowingPeriods.forEach { (start, end) ->
                addPeriodChip(binding.ocrSowingChipGroup, start, end)
            }
        }

        // Afficher les périodes de plantation
        if (result.plantingPeriods.isNotEmpty()) {
            binding.ocrPlantingContainer.isVisible = true
            result.plantingPeriods.forEach { (start, end) ->
                addPeriodChip(binding.ocrPlantingChipGroup, start, end)
            }
        }

        // Afficher les périodes de récolte
        if (result.harvestPeriods.isNotEmpty()) {
            binding.ocrHarvestContainer.isVisible = true
            result.harvestPeriods.forEach { (start, end) ->
                addPeriodChip(binding.ocrHarvestChipGroup, start, end)
            }
        }

        binding.confirmScanButton.isVisible = true
        binding.confirmScanButton.setOnClickListener {
            val name = binding.ocrNameInput.text?.toString() ?: ""
            val variety = binding.ocrVarietyInput.text?.toString() ?: ""
            onOcrConfirmed?.invoke(name, variety)
            dismiss()
        }
    }

    fun showPlantNetResult(result: PlantIdentificationResult.Success) {
        plantnetResult = result
        binding.loadingContainer.isVisible = false
        binding.ocrResultContainer.isVisible = false
        binding.errorMessage.isVisible = false
        binding.plantnetResultContainer.isVisible = true
        binding.confirmScanButton.isVisible = false
        binding.scanResultTitle.text = getString(R.string.plantnet_result_title)

        val adapter = PlantSuggestionAdapter(result.suggestions) { suggestion ->
            onPlantSelected?.invoke(suggestion)
            dismiss()
        }
        binding.suggestionsRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.suggestionsRecyclerView.adapter = adapter
    }

    private fun addPeriodChip(chipGroup: com.google.android.material.chip.ChipGroup, start: String, end: String) {
        val chip = Chip(requireContext()).apply {
            text = if (start == end) start else "$start - $end"
            isClickable = false
            isCheckable = false
        }
        chipGroup.addView(chip)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    /**
     * Affiche le BottomSheet en utilisant le FragmentManager fourni.
     * Utilise commitAllowingStateLoss pour éviter les crashes lors du retour
     * de la caméra où l'état du Fragment peut déjà être sauvegardé.
     */
    fun show(fragmentManager: FragmentManager) {
        if (fragmentManager.isStateSaved || fragmentManager.isDestroyed) return
        fragmentManager.beginTransaction()
            .add(this, "ScanResultBottomSheet")
            .commitAllowingStateLoss()
    }
}

/**
 * Adapter pour la liste des suggestions PlantNet.
 */
private class PlantSuggestionAdapter(
    private val suggestions: List<PlantSuggestion>,
    private val onSelect: (PlantSuggestion) -> Unit
) : RecyclerView.Adapter<PlantSuggestionAdapter.ViewHolder>() {

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val scientificName: TextView = itemView.findViewById(R.id.scientificName)
        val commonName: TextView = itemView.findViewById(R.id.commonName)
        val familyName: TextView = itemView.findViewById(R.id.familyName)
        val confidence: TextView = itemView.findViewById(R.id.confidenceScore)
        val image: ImageView = itemView.findViewById(R.id.suggestionImage)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_plant_suggestion, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val suggestion = suggestions[position]
        holder.scientificName.text = suggestion.scientificName
        holder.confidence.text = "${suggestion.confidencePercent}%"

        if (!suggestion.commonName.isNullOrBlank()) {
            holder.commonName.isVisible = true
            holder.commonName.text = suggestion.commonName
        }

        if (!suggestion.family.isNullOrBlank()) {
            holder.familyName.isVisible = true
            holder.familyName.text = suggestion.family
        }

        suggestion.imageUrl?.let { url ->
            Glide.with(holder.image)
                .load(url)
                .placeholder(R.drawable.ic_photo_placeholder)
                .centerCrop()
                .into(holder.image)
        }

        holder.itemView.setOnClickListener { onSelect(suggestion) }
    }

    override fun getItemCount() = suggestions.size
}
