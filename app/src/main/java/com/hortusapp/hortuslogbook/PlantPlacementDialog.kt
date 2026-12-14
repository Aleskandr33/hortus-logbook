package com.hortusapp.hortuslogbook

import android.content.Context
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hortusapp.hortuslogbook.constants.PlacementShape
import com.hortusapp.hortuslogbook.constants.PathTexture
import com.hortusapp.hortuslogbook.databinding.DialogPlantPlacementNewBinding
import com.hortusapp.hortuslogbook.di.DialogEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PlantPlacementDialog(
    private val context: Context,
    private val plotId: Int?,
    private val xPosition: Float = 0f,
    private val yPosition: Float = 0f,
    private val onDismissListener: (() -> Unit)? = null
) {
    private val dialog = BottomSheetDialog(context)
    private val binding = DialogPlantPlacementNewBinding.inflate(LayoutInflater.from(context))

    // Uniquement les plantes vivaces
    private val selectedPerennials = mutableListOf<Perennial>()

    // Forme et texture sélectionnées
    private var selectedShape = PlacementShape.CIRCLE
    private var selectedTexture = PathTexture.WOOD_CHIPS

    // Accès aux dépendances via Hilt EntryPoint
    private val entryPoint by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, DialogEntryPoint::class.java)
    }

    private val perennialRepository by lazy { entryPoint.perennialRepository() }
    private val plantPlacementDao by lazy { entryPoint.plantPlacementDao() }
    private val gardenPlotDao by lazy { entryPoint.gardenPlotDao() }

    init {
        dialog.setContentView(binding.root)
    }

    fun show() {
        setupShapeDropdown()
        setupTextureDropdown()
        setupPlantSelectionButtons()
        setupButtons()

        // Valeurs par défaut pour les dimensions
        binding.editWidth.setText(context.getString(R.string.default_plot_width))
        binding.editHeight.setText(context.getString(R.string.default_plot_height))

        dialog.show()
    }
    
    private fun setupShapeDropdown() {
        // Préparer les options de forme (sans l'option PATH pour les vivaces)
        val shapes = PlacementShape.entries
            .filter { it != PlacementShape.PATH } // Exclure PATH des options disponibles
            .map { it.toLocalizedString(context) }

        // Configurer l'adaptateur
        val adapter = ArrayAdapter(context, R.layout.list_item, shapes)
        binding.shapeDropdown.apply {
            setAdapter(adapter)
            setText(selectedShape.toLocalizedString(context), false) // Valeur par défaut

            setOnItemClickListener { _, _, position, _ ->
                val selectedShapeString = shapes[position]
                selectedShape = PlacementShape.fromLocalizedString(selectedShapeString, context)
            }
        }
    }
    
    private fun setupTextureDropdown() {
        // Préparer les options de texture
        val textures = PathTexture.entries
            .map { it.toLocalizedString(context) }

        // Configurer l'adaptateur
        val adapter = ArrayAdapter(context, R.layout.list_item, textures)
        binding.textureDropdown.apply {
            setAdapter(adapter)
            setText(selectedTexture.toLocalizedString(context), false) // Valeur par défaut

            setOnItemClickListener { _, _, position, _ ->
                val selectedTextureString = textures[position]
                selectedTexture = PathTexture.fromLocalizedString(selectedTextureString, context)
            }
        }
        
        // Initialiser la visibilité
        updatePathOptionsVisibility()
    }
    
    private fun updatePathOptionsVisibility() {
        // La section des options de chemin est toujours masquée car PATH n'est plus une option
        binding.pathOptionsLayout.isVisible = false
    }

    private fun setupPlantSelectionButtons() {
        // Configurer le bouton pour sélectionner des graines (annuelles)
        // Rendre visible uniquement si on est en train d'ajouter à une parcelle spécifique (annuelles)
        binding.selectSeedsButton.visibility = if (plotId != null) android.view.View.VISIBLE else android.view.View.GONE
        
        // Configurer le gestionnaire de clic pour le bouton des semences (annuelles)
        binding.selectSeedsButton.setOnClickListener {
            selectSeeds()
        }
        
        // Bouton pour sélectionner des vivaces
        binding.selectPerennialsButton.setOnClickListener {
            selectPerennials()
        }

        // Initialisation de l'affichage des plantes sélectionnées
        updateSelectedPlantsVisibility()
    }
    
    private fun selectSeeds() {
        // S'assurer qu'on a un ID de parcelle (nécessaire pour les plantes annuelles)
        if (plotId == null) {
            showMessage(context.getString(R.string.error_select_plot))
            return
        }
        
        // Utiliser le lifecycleScope pour les opérations asynchrones
        (context as? LifecycleOwner)?.lifecycleScope?.launch {
            try {
                // Récupérer la liste de toutes les graines
                val seedRepository = entryPoint.seedRepository()
                val seeds = withContext(Dispatchers.IO) {
                    seedRepository.getAllSeeds().first()
                }

                if (seeds.isEmpty()) {
                    showEmptySeedsDialog()
                    return@launch
                }

                // Créer une vue personnalisée avec le bouton d'ajout en en-tête
                val customTitleView = LayoutInflater.from(context).inflate(R.layout.dialog_title_with_add_button, binding.root, false)
                val titleTextView = customTitleView.findViewById<android.widget.TextView>(R.id.dialogTitle)
                val addButton = customTitleView.findViewById<android.widget.ImageButton>(R.id.addButton)

                titleTextView.text = context.getString(R.string.select_seeds)

                // Préparer la liste des noms
                val seedNames = seeds.map { seed ->
                    seed.variety?.let { "${seed.name} (${seed.variety})" } ?: seed.name
                }
                val selectedSeeds = mutableListOf<Seed>()

                // Créer le dialogue
                val alertDialog = MaterialAlertDialogBuilder(context)
                    .setCustomTitle(customTitleView)
                    .setMultiChoiceItems(seedNames.toTypedArray(), null) { _, which, isChecked ->
                        // Mettre à jour la sélection
                        if (isChecked) {
                            selectedSeeds.add(seeds[which])
                        } else {
                            selectedSeeds.removeAll { it.id == seeds[which].id }
                        }
                    }
                    .setPositiveButton(context.getString(R.string.ok_button)) { _, _ ->
                        // Traiter les semences sélectionnées
                        insertAnnualPlants(selectedSeeds)
                    }
                    .setNegativeButton(context.getString(R.string.cancel_button), null)
                    .create()

                // Configurer le bouton d'ajout
                addButton.setOnClickListener {
                    // Fermer le dialogue de sélection
                    alertDialog.dismiss()

                    // Ouvrer le fragment SeedList (qui contient les mécanismes pour ajouter une graine)
                    val mainActivity = context as? MainActivity
                    if (mainActivity != null) {
                        // Ouvrir le fragment SeedList
                        mainActivity.supportFragmentManager.beginTransaction()
                            .replace(R.id.fragmentContainer, SeedListFragment())
                            .addToBackStack(null)
                            .commit()
                        // Afficher un message guidance
                        showMessage(context.getString(R.string.add_new_seed_instruction))
                    }
                }

                // Afficher le dialogue
                alertDialog.show()
            } catch (e: Exception) {
                showMessage(context.getString(R.string.error_loading_seeds))
            }
        }
    }
    
    private fun showEmptySeedsDialog() {
        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.no_seeds_available))
            .setMessage(context.getString(R.string.would_you_like_to_add_seed))
            .setPositiveButton(context.getString(R.string.yes)) { _, _ ->
                // Ouvrir le fragment SeedList
                val mainActivity = context as? MainActivity
                if (mainActivity != null) {
                    mainActivity.supportFragmentManager.beginTransaction()
                        .replace(R.id.fragmentContainer, SeedListFragment())
                        .addToBackStack(null)
                        .commit()
                    showMessage(context.getString(R.string.add_new_seed_instruction))
                }
            }
            .setNegativeButton(context.getString(R.string.no), null)
            .show()
    }
    
    private fun insertAnnualPlants(selectedSeeds: List<Seed>) {
        if (selectedSeeds.isEmpty() || plotId == null) return
        
        // Lancer la sauvegarde
        (context as? LifecycleOwner)?.lifecycleScope?.launch {
            try {
                val effectivePlotId = plotId
                
                // Générer de petits décalages pour éviter les superpositions exactes
                var offsetX = 0f
                var offsetY = 0f
                val stepSize = 20f // Décalage entre les plantes
                
                // Récupérer la date actuelle pour la création
                val plantingDate = System.currentTimeMillis()
                
                // Insérer chaque semence sélectionnée avec un décalage
                for (seed in selectedSeeds) {
                    // Position pour la plante annuelle
                    val basePositionX = xPosition + offsetX
                    val basePositionY = yPosition + offsetY
                    
                    // Créer le placement pour une annuelle
                    val placement = PlantPlacement(
                        id = 0,
                        gardenPlotId = effectivePlotId,
                        perennialId = null,
                        seedId = seed.id,
                        name = seed.variety?.let { "${seed.name} (${seed.variety})" } ?: seed.name,
                        xPosition = basePositionX,
                        yPosition = basePositionY,
                        widthCm = binding.editWidth.text.toString().toIntOrNull() ?: 50,
                        heightCm = binding.editHeight.text.toString().toIntOrNull() ?: 50,
                        rotationDegrees = 0f,
                        plantingDate = plantingDate
                    )
                    
                    val placementId = plantPlacementDao.insertPlacement(placement)
                    android.util.Log.d("PlantPlacementDialog", "Placement annuel inséré, ID: $placementId pour ${placement.name}")
                    
                    // Mettre à jour le décalage pour la prochaine plante
                    offsetX += stepSize
                    if (offsetX > 60f) {
                        offsetX = 0f
                        offsetY += stepSize
                    }
                }
                
                // 4. Fermer le dialogue et rafraîchir la vue
                withContext(Dispatchers.Main) {
                    dialog.dismiss()
                    onDismissListener?.invoke()
                
                    // Afficher un message de confirmation
                    val plantCount = selectedSeeds.size
                    val message = if (plantCount > 1) {
                        context.getString(R.string.plants_added_success, plantCount)
                    } else {
                        context.getString(R.string.plant_added_success)
                    }
                    showMessage(message)
                }
            } catch (e: Exception) {
                android.util.Log.e("PlantPlacementDialog", "Erreur lors de l'insertion des annuelles: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    showMessage("Erreur: ${e.message}")
                }
            }
        }
    }

    private fun updateSelectedPlantsVisibility() {
        // Cacher la section des semences (annuelles)
        binding.selectedSeedsTextView.visibility = android.view.View.GONE
        
        // Mettre à jour l'affichage des vivaces sélectionnées
        binding.selectedPerennialsTextView.apply {
            isVisible = selectedPerennials.isNotEmpty()
            text = if (selectedPerennials.isNotEmpty()) {
                context.getString(
                    R.string.selected_perennials_format,
                    selectedPerennials.joinToString(", ") { perennial ->
                        perennial.variety?.let { "${perennial.name} (${perennial.variety})" } ?: perennial.name
                    }
                )
            } else ""
        }
    }

    private fun selectPerennials() {
        // Utiliser le lifecycleScope pour les opérations asynchrones
        (context as? LifecycleOwner)?.lifecycleScope?.launch {
            try {
                // Récupérer la liste de toutes les plantes vivaces
                val perennials = withContext(Dispatchers.IO) {
                    perennialRepository.getAllPerennials().first()
                }

                if (perennials.isEmpty()) {
                    showEmptyPerennialsDialog()
                    return@launch
                }

                // Créer une vue personnalisée avec le bouton d'ajout en en-tête
                val customTitleView = LayoutInflater.from(context).inflate(R.layout.dialog_title_with_add_button, binding.root, false)
                val titleTextView = customTitleView.findViewById<android.widget.TextView>(R.id.dialogTitle)
                val addButton = customTitleView.findViewById<android.widget.ImageButton>(R.id.addButton)

                titleTextView.text = context.getString(R.string.select_perennials)

                // Préparer la liste des noms et les états de sélection
                val perennialNames = perennials.map { perennial ->
                    perennial.variety?.let { "${perennial.name} (${perennial.variety})" } ?: perennial.name
                }
                val checkedItems = perennials.map { perennial -> selectedPerennials.any { it.id == perennial.id } }.toBooleanArray()

                // Créer le dialogue sans l'afficher encore
                val alertDialog = MaterialAlertDialogBuilder(context)
                    .setCustomTitle(customTitleView)
                    .setMultiChoiceItems(perennialNames.toTypedArray(), checkedItems) { _, which, isChecked ->
                        // Mettre à jour la sélection
                        if (isChecked) {
                            if (!selectedPerennials.any { it.id == perennials[which].id }) {
                                selectedPerennials.add(perennials[which])
                            }
                        } else {
                            selectedPerennials.removeAll { it.id == perennials[which].id }
                        }
                    }
                    .setPositiveButton(context.getString(R.string.ok_button)) { _, _ ->
                        updateSelectedPlantsVisibility()
                    }
                    .setNegativeButton(context.getString(R.string.cancel_button), null)
                    .create()

                // Configurer le bouton d'ajout
                addButton.setOnClickListener {
                    // Fermer le dialogue de sélection
                    alertDialog.dismiss()

                    // Ouvrir le fragment PerennialList
                    val mainActivity = context as? MainActivity
                    if (mainActivity != null) {
                        mainActivity.showPerennialList()
                        showMessage(context.getString(R.string.add_new_perennial_instruction))
                    }
                }

                // Afficher le dialogue
                alertDialog.show()
            } catch (e: Exception) {
                showMessage(context.getString(R.string.error_loading_perennials))
            }
        }
    }

    private fun showEmptyPerennialsDialog() {
        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.no_perennials_available))
            .setMessage(context.getString(R.string.would_you_like_to_add_perennial))
            .setPositiveButton(context.getString(R.string.yes)) { _, _ ->
                // Ouvrer le fragment PerennialList
                val mainActivity = context as? MainActivity
                if (mainActivity != null) {
                    mainActivity.showPerennialList()
                    showMessage(context.getString(R.string.add_new_perennial_instruction))
                }
            }
            .setNegativeButton(context.getString(R.string.no), null)
            .show()
    }

    private fun setupButtons() {
        binding.cancelButton.setOnClickListener {
            dialog.dismiss()
            onDismissListener?.invoke()
        }

        binding.saveButton.setOnClickListener {
            if (validateForm()) {
                // Récupérer les valeurs des dimensions
                val width = binding.editWidth.text.toString().toIntOrNull() ?: 50
                val height = binding.editHeight.text.toString().toIntOrNull() ?: 50
                
                // Lancer la sauvegarde
                (context as? LifecycleOwner)?.lifecycleScope?.launch {
                    savePlantPlacements(width, height)
                }
            }
        }
    }

    private fun validateForm(): Boolean {
        var isValid = true
        
        // Vérifier qu'au moins une plante vivace est sélectionnée
        if (selectedPerennials.isEmpty()) {
            showMessage(context.getString(R.string.error_select_plant))
            isValid = false
        }
        
        // Vérifier que les dimensions sont valides
        val widthText = binding.editWidth.text?.toString()
        if (widthText.isNullOrEmpty()) {
            binding.inputLayoutWidth.error = context.getString(R.string.error_enter_width)
            isValid = false
        } else {
            try {
                widthText.toInt()
                binding.inputLayoutWidth.error = null
            } catch (e: NumberFormatException) {
                binding.inputLayoutWidth.error = context.getString(R.string.error_invalid_width)
                isValid = false
            }
        }
        
        val heightText = binding.editHeight.text?.toString()
        if (heightText.isNullOrEmpty()) {
            binding.inputLayoutHeight.error = context.getString(R.string.error_enter_height)
            isValid = false
        } else {
            try {
                heightText.toInt()
                binding.inputLayoutHeight.error = null
            } catch (e: NumberFormatException) {
                binding.inputLayoutHeight.error = context.getString(R.string.error_invalid_height)
                isValid = false
            }
        }
        
        return isValid
    }

    private suspend fun savePlantPlacements(width: Int, height: Int) {
        try {
            // Vérifier s'il s'agit d'un chemin ou d'une plante
            val isPath = selectedShape == PlacementShape.PATH
            
            // S'agit-il de plantes vivaces, annuelles, ou d'un chemin?
            val isPerennial = !isPath && plotId == null
            android.util.Log.d("PlantPlacementDialog", "Type: ${when {
                isPath -> "Chemin"
                isPerennial -> "Vivace"
                else -> "Annuelle"
            }}")
            
            // 1. Obtenir l'ID du plan actuel
            val database = entryPoint.gardenDatabase()
            val gardenPlanDao = database.gardenPlanDao()
            val allPlans = gardenPlanDao.getAllGardenPlans().first()
            
            if (allPlans.isEmpty()) {
                throw IllegalStateException("Aucun plan disponible dans la base de données")
            }
            
            val planId = allPlans.firstOrNull { it.isDefault }?.id ?: allPlans.first().id
            android.util.Log.d("PlantPlacementDialog", "Plan ID: $planId")
            
            // 2. Déterminer quelle parcelle utiliser
            val effectivePlotId: Int
            
            if (isPerennial || isPath) {
                // Pour les vivaces et les chemins, utiliser la première parcelle disponible si nécessaire
                val plots = gardenPlotDao.getPlotsForPlan(planId).first()
                
                if (plots.isEmpty()) {
                    throw IllegalStateException("Aucune parcelle disponible dans le plan courant")
                }
                
                // Utiliser simplement la première parcelle disponible
                effectivePlotId = plots.first().id
            } else {
                // Pour les annuelles, utiliser la parcelle sélectionnée
                effectivePlotId = plotId ?: throw IllegalStateException("ID de parcelle manquant pour les annuelles")
            }
            
            android.util.Log.d("PlantPlacementDialog", "Parcelle utilisée: $effectivePlotId")
            
            if (isPath) {
                // Créer un placement de type PATH
                val pathName = selectedTexture.toLocalizedString(context)
                
                val pathPlacement = PlantPlacement(
                    id = 0,
                    gardenPlotId = effectivePlotId,
                    perennialId = null,
                    seedId = null,
                    name = pathName,
                    xPosition = xPosition,
                    yPosition = yPosition,
                    widthCm = width,
                    heightCm = height,
                    rotationDegrees = 0f,
                    plantingDate = System.currentTimeMillis(),
                    shapeType = selectedShape.storageKey,
                    pathTexture = selectedTexture.storageKey
                )
                
                val placementId = plantPlacementDao.insertPlacement(pathPlacement)
                android.util.Log.d("PlantPlacementDialog", "Chemin inséré, ID: $placementId pour $pathName")
                
                // Afficher le message de confirmation pour le chemin
                withContext(Dispatchers.Main) {
                    dialog.dismiss()
                    onDismissListener?.invoke()
                    showMessage(context.getString(R.string.path_added_success))
                }
            } else {
                // 3. Insérer un placement pour chaque plante sélectionnée
                // Générer de petits décalages pour éviter les superpositions exactes
                var offsetX = 0f
                var offsetY = 0f
                val stepSize = 20f // Décalage entre les plantes
                
                // Insérer chaque plante vivace sélectionnée avec un décalage
                for (plant in selectedPerennials) {
                    // Position pour les plantes vivaces
                    val basePositionX = xPosition + offsetX
                    val basePositionY = yPosition + offsetY
                    
                    // Créer le placement pour une vivace
                    val placement = PlantPlacement(
                        id = 0,
                        gardenPlotId = effectivePlotId,
                        perennialId = plant.id,
                        seedId = null,
                        name = plant.variety?.let { "${plant.name} (${plant.variety})" } ?: plant.name,
                        xPosition = basePositionX,
                        yPosition = basePositionY,
                        widthCm = width,
                        heightCm = height,
                        rotationDegrees = 0f,
                        plantingDate = System.currentTimeMillis(),
                        shapeType = selectedShape.storageKey
                    )
                    
                    val placementId = plantPlacementDao.insertPlacement(placement)
                    android.util.Log.d("PlantPlacementDialog", "Placement inséré, ID: $placementId pour ${placement.name}")
                    
                    // Mettre à jour le décalage pour la prochaine plante
                    offsetX += stepSize
                    if (offsetX > 60f) {
                        offsetX = 0f
                        offsetY += stepSize
                    }
                }
                
                // 4. Fermer le dialogue et rafraîchir la vue
                withContext(Dispatchers.Main) {
                    dialog.dismiss()
                    onDismissListener?.invoke()
                
                    // Afficher un message de confirmation
                    val plantCount = selectedPerennials.size
                    val message = if (plantCount > 1) {
                        context.getString(R.string.plants_added_success, plantCount)
                    } else {
                        context.getString(R.string.plant_added_success)
                    }
                    showMessage(message)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("PlantPlacementDialog", "Erreur lors de l'insertion: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showMessage("Erreur: ${e.message}")
            }
        }
    }

    private fun showMessage(message: String) {
        MaterialAlertDialogBuilder(context)
            .setMessage(message)
            .setPositiveButton(context.getString(R.string.ok_button), null)
            .show()
    }
}