package com.hortusapp.hortuslogbook

import android.content.Context
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hortusapp.hortuslogbook.databinding.DialogAddActivityBinding
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.constants.MultiplicationMethod
import com.hortusapp.hortuslogbook.constants.PurchaseCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.app.DatePickerDialog
import android.content.DialogInterface
import java.text.DateFormat
import java.time.LocalDate
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.core.widget.doAfterTextChanged
import com.hortusapp.hortuslogbook.di.DialogEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

class ActivityFormDialog(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    selectedDate: Long?,
    private val existingActivity: GardenActivity? = null,
    /** Nouvelle activité préremplie (depuis l'assistant). */
    private val prefill: Prefill? = null,
    private val onActivityCreated: (GardenActivity, Boolean) -> Unit
) {
    class Prefill(val type: ActivityType, val seed: Seed? = null, val perennial: Perennial? = null)

    private val dialog = BottomSheetDialog(context)
    private val binding = DialogAddActivityBinding.inflate(LayoutInflater.from(context))

    // Listes des plantes sélectionnées
    private val selectedSeeds = mutableListOf<Seed>()
    private val selectedPerennials = mutableListOf<Perennial>()

    // Date de l'activité, modifiable dans le formulaire
    private var activityDate: Long = selectedDate ?: existingActivity?.date ?: System.currentTimeMillis()

    // Date de levée du semis (suivi de la germination)
    private var emergenceDate: Long? = existingActivity?.emergenceDate

    // Catégorie de récolte choisie à la main : n'est plus remplacée par celle des plantes
    private var harvestCategoryChosenByUser = existingActivity?.categoryKey != null

    // Accès aux dépendances via Hilt EntryPoint
    private val entryPoint by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, DialogEntryPoint::class.java)
    }

    // Références aux repositories pour accéder aux données
    private val seedRepository by lazy { entryPoint.seedRepository() }
    private val perennialRepository by lazy { entryPoint.perennialRepository() }
    private val activityPlantRepository by lazy { entryPoint.activityPlantAssociationRepository() }
    private val gardenPlanRepository by lazy { entryPoint.gardenPlanRepository() }
    private val settingsManager by lazy { entryPoint.settingsManager() }
    private val activityDao by lazy { entryPoint.gardenDatabase().gardenActivityDao() }
    
    // Pour la sélection de parcelle
    private val availablePlots = mutableListOf<GardenPlot>()
    private var selectedPlot: GardenPlot? = null

    init {
        dialog.setContentView(binding.root)
        // Charger les parcelles disponibles
        loadAvailablePlots()
    }

    fun show() {
        setupTypeDropdown()
        setupDateField()
        setupCategoryDropdown()
        setupMultiplicationMethodDropdown()
        setupPurchaseCategoryDropdown()
        setupButtons()
        setupPlantSelectionButtons()
        setupGerminationFields()
        setupRepeatFields()

        // Initialiser la visibilité de la sélection de parcelle et multiplication
        binding.plotSelectionLayout.isVisible = false
        binding.selectedPlotTextView.isVisible = false
        binding.multiplicationMethodLayout.isVisible = false
        binding.purchaseCategoryLayout.isVisible = false
        binding.costLayout.isVisible = false

        // Apply currency from settings
        lifecycleOwner.lifecycleScope.launch {
            val currency = settingsManager.currency.first()
            binding.costInputLayout.hint = context.getString(R.string.purchase_cost_hint_format, currency)
        }

        if (existingActivity == null && prefill != null) {
            prefill.seed?.let { selectedSeeds.add(it) }
            prefill.perennial?.let { selectedPerennials.add(it) }
            updateSelectedPlantsVisibility()
            binding.typeDropdown.setText(prefill.type.toLocalizedString(context), false)
            updateFormVisibility(prefill.type)
        }

        existingActivity?.let { activity ->
            binding.descriptionInput.setText(activity.description)

            activity.quantity?.let { quantity ->
                binding.quantityInput.setText(String.format(Locale.getDefault(), "%.3f", quantity))
            }

            // Afficher le nombre de plantes si disponible
            activity.plantsCount?.let { count ->
                binding.plantsCountInput.setText(String.format(Locale.getDefault(), "%d", count))
            }

            // Germination (semis)
            activity.seedsSown?.let { binding.seedsSownInput.setText(String.format(Locale.getDefault(), "%d", it)) }
            activity.emergedCount?.let { binding.emergedCountInput.setText(String.format(Locale.getDefault(), "%d", it)) }

            val activityType = ActivityType.fromStorageKey(activity.typeKey)
            binding.typeDropdown.setText(activityType.toLocalizedString(context), false)
            updateFormVisibility(activityType)

            activity.categoryKey?.let { categoryKey ->
                val category = HarvestCategory.fromStorageKey(categoryKey)
                binding.categoryDropdown.setText(category.toLocalizedString(context), false)
            }

            activity.multiplicationMethodKey?.let { methodKey ->
                val method = MultiplicationMethod.fromStorageKey(methodKey)
                binding.multiplicationMethodDropdown.setText(method.toLocalizedString(context), false)
            }

            // Pré-remplissage pour PURCHASE
            if (activityType == ActivityType.PURCHASE) {
                activity.purchaseCategoryKey?.let { key ->
                    val cat = PurchaseCategory.fromStorageKey(key)
                    binding.purchaseCategoryDropdown.setText(cat.toLocalizedString(context), false)
                }
                activity.cost?.let { cost ->
                    binding.costInput.setText(String.format(Locale.getDefault(), "%.2f", cost))
                }
            }

            // Charger les plantes associées à l'activité existante
            loadAssociatedPlants(activity)
            
            // Charger la parcelle associée à l'activité si c'est une plantation ou un semis
            if ((activityType == ActivityType.PLANTING || activityType == ActivityType.SOWING) && activity.gardenPlotId != null) {
                lifecycleOwner.lifecycleScope.launch {
                    try {
                        val plot = withContext(Dispatchers.IO) {
                            gardenPlanRepository.getPlotById(activity.gardenPlotId)
                        }
                        plot?.let {
                            selectedPlot = it
                            updateSelectedPlotVisibility()
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("ActivityFormDialog", "Erreur lors du chargement de la parcelle: ${e.message}")
                    }
                }
            }
        }

        dialog.show()
    }

    private fun setupTypeDropdown() {
        val types = ActivityType.entries
            .map { it.toLocalizedString(context) }

        val adapter = ArrayAdapter(context, R.layout.list_item, types)
        binding.typeDropdown.apply {
            setAdapter(adapter)

            setOnItemClickListener { _, _, position, _ ->
                val selectedType = ActivityType.fromLocalizedString(types[position], context)
                updateFormVisibility(selectedType)
            }
        }
    }

    private fun setupDateField() {
        showActivityDate()
        binding.activityDateInput.setOnClickListener {
            val current = DateUtils.millisToLocalDate(activityDate)
            DatePickerDialog(
                context,
                { _, year, month, day ->
                    activityDate = DateUtils.moveToDay(activityDate, LocalDate.of(year, month + 1, day))
                    showActivityDate()
                    updateRepeatSummary()
                },
                current.year, current.monthValue - 1, current.dayOfMonth
            ).show()
        }
    }

    private fun showActivityDate() {
        binding.activityDateInput.setText(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(activityDate)))
    }

    private fun setupCategoryDropdown() {
        val categories = HarvestCategory.entries
            .map { it.toLocalizedString(context) }

        val adapter = ArrayAdapter(context, R.layout.list_item, categories)
        binding.categoryDropdown.setAdapter(adapter)
        binding.categoryDropdown.setOnItemClickListener { _, _, _, _ ->
            harvestCategoryChosenByUser = true
            binding.categoryInputLayout.error = null
        }
    }

    /** Catégorie de récolte des plantes sélectionnées (la première renseignée). */
    private fun plantsHarvestCategory(): HarvestCategory? =
        (selectedSeeds.map { it.harvestCategoryKey } + selectedPerennials.map { it.harvestCategoryKey })
            .firstNotNullOfOrNull { HarvestCategory.fromStorageKeyOrNull(it) }

    /** Remplit la catégorie de la récolte d'après les plantes, sauf choix manuel. */
    private fun autoFillHarvestCategory() {
        if (harvestCategoryChosenByUser || !binding.categoryLayout.isVisible) return
        plantsHarvestCategory()?.let { category ->
            binding.categoryDropdown.setText(category.toLocalizedString(context), false)
            binding.categoryInputLayout.error = null
        }
    }

    /**
     * Après une récolte : propose d'enregistrer sa catégorie sur les plantes associées
     * qui n'en ont pas encore, pour pré-remplir les récoltes suivantes.
     */
    private fun proposeHarvestCategoryForPlants(activity: GardenActivity) {
        val category = HarvestCategory.fromStorageKeyOrNull(activity.categoryKey) ?: return
        val seeds = selectedSeeds.filter { it.harvestCategoryKey == null }
        val perennials = selectedPerennials.filter { it.harvestCategoryKey == null }
        if (seeds.isEmpty() && perennials.isEmpty()) return

        val names = (seeds.map { it.name } + perennials.map { it.name }).distinct().joinToString(", ")
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.harvest_category_apply_title)
            .setMessage(context.getString(R.string.harvest_category_apply_message, names, category.toLocalizedString(context)))
            .setPositiveButton(R.string.yes) { _, _ ->
                lifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        if (seeds.isNotEmpty()) seedRepository.setHarvestCategory(seeds.map { it.id }, category.storageKey)
                        if (perennials.isNotEmpty()) perennialRepository.setHarvestCategory(perennials.map { it.id }, category.storageKey)
                    }
                }
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    private fun setupMultiplicationMethodDropdown() {
        val methods = MultiplicationMethod.entries
            .map { it.toLocalizedString(context) }

        val adapter = ArrayAdapter(context, R.layout.list_item, methods)
        binding.multiplicationMethodDropdown.setAdapter(adapter)
    }

    private fun setupPurchaseCategoryDropdown() {
        val categories = PurchaseCategory.entries
            .map { it.toLocalizedString(context) }

        val adapter = ArrayAdapter(context, R.layout.list_item, categories)
        binding.purchaseCategoryDropdown.setAdapter(adapter)
    }

    private fun updateFormVisibility(type: ActivityType) {
        val isHarvest = type == ActivityType.HARVEST
        val isPlanting = type == ActivityType.PLANTING
        val isMultiplication = type == ActivityType.MULTIPLICATION
        val isPurchase = type == ActivityType.PURCHASE

        // Champs récolte
        binding.categoryLayout.isVisible = isHarvest
        if (isHarvest) autoFillHarvestCategory()
        binding.quantityLayout.isVisible = isHarvest

        // Nombre de plantes (plantation)
        binding.plantsCountLayout.isVisible = isPlanting

        // Suivi de la germination (semis)
        binding.germinationLayout.isVisible = type == ActivityType.SOWING

        // Semis échelonnés : seulement à la création d'un semis
        binding.repeatLayout.isVisible = type == ActivityType.SOWING && existingActivity == null

        // Méthode de multiplication
        binding.multiplicationMethodLayout.isVisible = isMultiplication

        // Sélection de parcelle
        val shouldShowPlotSelection = type == ActivityType.PLANTING || type == ActivityType.SOWING
        binding.plotSelectionLayout.isVisible = shouldShowPlotSelection
        binding.selectedPlotTextView.isVisible = selectedPlot != null

        // Champs achat
        binding.purchaseCategoryLayout.isVisible = isPurchase
        binding.costLayout.isVisible = isPurchase

        // Masquer la sélection de plantes pour un achat
        binding.selectSeedsButton.isVisible = !isPurchase
        binding.selectPerennialsButton.isVisible = !isPurchase
    }

    /** Date de levée : sélecteur de date, avec un bouton pour l'effacer. */
    private fun setupGerminationFields() {
        showEmergenceDate()
        binding.emergenceDateInput.setOnClickListener {
            val calendar = Calendar.getInstance().apply {
                timeInMillis = emergenceDate ?: System.currentTimeMillis()
            }
            val picker = DatePickerDialog(
                context,
                { _, year, month, day ->
                    emergenceDate = Calendar.getInstance().apply {
                        clear()
                        set(year, month, day, 12, 0)
                    }.timeInMillis
                    showEmergenceDate()
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            )
            if (emergenceDate != null) {
                picker.setButton(DialogInterface.BUTTON_NEUTRAL, context.getString(R.string.germination_clear_date)) { _, _ ->
                    emergenceDate = null
                    showEmergenceDate()
                }
            }
            picker.show()
        }
    }

    private fun showEmergenceDate() {
        binding.emergenceDateInput.setText(
            emergenceDate?.let { DateFormat.getDateInstance(DateFormat.SHORT).format(Date(it)) } ?: ""
        )
        binding.emergenceDateInputLayout.error = null
    }

    /** Semis échelonnés : case « Répéter », intervalle en semaines et nombre de semis. */
    private fun setupRepeatFields() {
        binding.repeatCheckBox.setOnCheckedChangeListener { _, checked ->
            binding.repeatFieldsLayout.isVisible = checked
            updateRepeatSummary()
        }
        binding.repeatIntervalInput.doAfterTextChanged { updateRepeatSummary() }
        binding.repeatCountInput.doAfterTextChanged { updateRepeatSummary() }
    }

    private fun isRepeatRequested(): Boolean =
        binding.repeatLayout.isVisible && binding.repeatCheckBox.isChecked

    private fun repeatInterval(): Int? = binding.repeatIntervalInput.text?.toString()?.toIntOrNull()
        ?.takeIf { it in ActivitySeries.INTERVAL_WEEKS_RANGE }

    private fun repeatCount(): Int? = binding.repeatCountInput.text?.toString()?.toIntOrNull()
        ?.takeIf { it in ActivitySeries.COUNT_RANGE }

    /** « 4 semis, le dernier le 26/04/2027 » sous les champs de répétition. */
    private fun updateRepeatSummary() {
        val interval = repeatInterval()
        val count = repeatCount()
        binding.repeatIntervalInputLayout.error = null
        binding.repeatCountInputLayout.error = null
        if (!binding.repeatCheckBox.isChecked || interval == null || count == null) {
            binding.repeatSummaryText.isVisible = false
            return
        }
        val first = GardenActivity(typeKey = ActivityType.SOWING.storageKey, date = activityDate, description = "")
        val last = ActivitySeries.occurrences(first, interval, count, seriesId = "").last()
        binding.repeatSummaryText.text = context.resources.getQuantityString(
            R.plurals.series_summary, count, count,
            DateFormat.getDateInstance(DateFormat.SHORT).format(Date(last.date))
        )
        binding.repeatSummaryText.isVisible = true
    }

    private fun setupPlantSelectionButtons() {
        // Bouton pour sélectionner des graines (annuelles)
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

    private fun updateSelectedPlantsVisibility() {
        autoFillHarvestCategory()

        // Mettre à jour l'affichage des plantes sélectionnées
        binding.selectedSeedsTextView.apply {
            isVisible = selectedSeeds.isNotEmpty()
            text = if (selectedSeeds.isNotEmpty()) {
                context.getString(
                    R.string.selected_seeds_format,
                    selectedSeeds.joinToString(", ") { seed ->
                        seed.variety?.let { "${seed.name} (${seed.variety})" } ?: seed.name
                    }
                )
            } else ""
        }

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

    private fun selectSeeds() {
        // Utiliser le lifecycleScope pour les opérations asynchrones
        lifecycleOwner.lifecycleScope.launch {
            try {
                // Récupérer la liste de toutes les graines
                val seeds = withContext(Dispatchers.IO) {
                    seedRepository.getAllSeeds().first()
                }

                if (seeds.isEmpty()) {
                    showEmptySeedsDialog()
                    return@launch
                }

                // Créer une vue personnalisée avec le bouton d'ajout en en-tête
                val customTitleView = LayoutInflater.from(context).inflate(R.layout.dialog_title_with_add_button, null, false)
                val titleTextView = customTitleView.findViewById<android.widget.TextView>(R.id.dialogTitle)
                val addButton = customTitleView.findViewById<android.widget.ImageButton>(R.id.addButton)

                titleTextView.text = context.getString(R.string.select_seeds)

                // Préparer la liste des noms et les états de sélection
                val seedNames = seeds.map { seed ->
                    seed.variety?.let { "${seed.name} (${seed.variety})" } ?: seed.name
                }
                val checkedItems = seeds.map { seed -> selectedSeeds.any { it.id == seed.id } }.toBooleanArray()

                // Créer le dialogue sans l'afficher encore
                val alertDialog = MaterialAlertDialogBuilder(context)
                    .setCustomTitle(customTitleView)
                    .setMultiChoiceItems(seedNames.toTypedArray(), checkedItems) { _, which, isChecked ->
                        // Mettre à jour la sélection
                        if (isChecked) {
                            if (!selectedSeeds.any { it.id == seeds[which].id }) {
                                selectedSeeds.add(seeds[which])
                            }
                        } else {
                            selectedSeeds.removeAll { it.id == seeds[which].id }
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

                    // Ouvrer le fragment SeedList (qui contient les mécanismes pour ajouter une graine)
                    val mainActivity = context as? MainActivity
                    if (mainActivity != null) {
                        // Ouvrir le fragment SeedList
                        mainActivity.showSeedList()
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
                // Ouvrer le fragment SeedList
                val mainActivity = context as? MainActivity
                if (mainActivity != null) {
                    mainActivity.showSeedList()
                    showMessage(context.getString(R.string.add_new_seed_instruction))
                }
            }
            .setNegativeButton(context.getString(R.string.no), null)
            .show()
    }

    private fun selectPerennials() {
        // Utiliser le lifecycleScope pour les opérations asynchrones
        lifecycleOwner.lifecycleScope.launch {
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
                val customTitleView = LayoutInflater.from(context).inflate(R.layout.dialog_title_with_add_button, null, false)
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

    private fun loadAssociatedPlants(activity: GardenActivity) {
        val activityId = activity.id
        if (activityId == 0L) return

        lifecycleOwner.lifecycleScope.launch {
            try {
                // Charger les graines associées
                withContext(Dispatchers.IO) {
                    val seeds = activityPlantRepository.getSeedsForActivity(activityId).first()
                    selectedSeeds.clear()
                    selectedSeeds.addAll(seeds)
                }

                // Charger les vivaces associées
                withContext(Dispatchers.IO) {
                    val perennials = activityPlantRepository.getPerennialsForActivity(activityId).first()
                    selectedPerennials.clear()
                    selectedPerennials.addAll(perennials)
                }

                // Mettre à jour l'affichage
                updateSelectedPlantsVisibility()

                // Les noms des plantes sont ajoutés à l'enregistrement : ne montrer que la note
                if (binding.descriptionInput.text.toString() == activity.description) {
                    binding.descriptionInput.setText(
                        ActivityDescription.note(
                            activity.description,
                            selectedSeeds.map { it.name to it.variety } + selectedPerennials.map { it.name to it.variety }
                        )
                    )
                }
            } catch (e: Exception) {
                showMessage(context.getString(R.string.error_loading_plants, e.message))
            }
        }
    }

    private fun setupButtons() {
        binding.cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        binding.saveButton.setOnClickListener {
            if (validateForm()) {
                val activity = createActivity()
                dialog.dismiss()
                if (activity?.typeKey == ActivityType.HARVEST.storageKey) {
                    proposeHarvestCategoryForPlants(activity)
                }
            }
        }
        
        // Configuration du bouton de sélection de parcelle
        binding.selectPlotButton.setOnClickListener {
            selectPlot()
        }
    }
    
    private fun loadAvailablePlots() {
        lifecycleOwner.lifecycleScope.launch {
            try {
                // Obtenir d'abord le plan par défaut
                val defaultPlan = withContext(Dispatchers.IO) {
                    val defaultPlanFlow = gardenPlanRepository.getDefaultGardenPlan().first()
                    defaultPlanFlow ?: run {
                        val allPlans = gardenPlanRepository.getAllGardenPlans().first()
                        if (allPlans.isNotEmpty()) allPlans[0] else null
                    }
                }
                
                if (defaultPlan != null) {
                    // Charger les parcelles pour ce plan
                    val plots = withContext(Dispatchers.IO) {
                        gardenPlanRepository.getPlotsForPlan(defaultPlan.id).first()
                    }
                    
                    availablePlots.clear()
                    availablePlots.addAll(plots)
                    
                    android.util.Log.d("ActivityFormDialog", "Parcelles chargées: ${availablePlots.size}")
                }
            } catch (e: Exception) {
                android.util.Log.e("ActivityFormDialog", "Erreur lors du chargement des parcelles: ${e.message}")
                showMessage(context.getString(R.string.error_loading_plots, e.message))
            }
        }
    }
    
    private fun selectPlot() {
        if (availablePlots.isEmpty()) {
            showEmptyPlotsDialog()
            return
        }
        
        // Préparer la liste des noms de parcelles
        val plotNames = availablePlots.map { it.name }.toTypedArray()
        
        // Déterminer l'index de la parcelle actuellement sélectionnée
        val currentSelectionIndex = if (selectedPlot != null) {
            availablePlots.indexOfFirst { it.id == selectedPlot?.id }
        } else -1
        
        // Afficher un dialogue de sélection
        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.select_plot))
            .setSingleChoiceItems(plotNames, currentSelectionIndex) { _, which ->
                selectedPlot = availablePlots[which]
                // Mettre à jour l'affichage de la parcelle sélectionnée
                updateSelectedPlotVisibility()
            }
            .setPositiveButton(context.getString(R.string.ok_button), null)
            .setNegativeButton(context.getString(R.string.cancel_button)) { _, _ ->
                // Annuler la sélection si demandé
                if (currentSelectionIndex == -1) {
                    selectedPlot = null
                    updateSelectedPlotVisibility()
                }
            }
            .show()
    }
    
    private fun updateSelectedPlotVisibility() {
        binding.selectedPlotTextView.apply {
            isVisible = selectedPlot != null
            text = selectedPlot?.let {
                context.getString(R.string.selected_plot_format, it.name)
            } ?: ""
        }
    }
    
    private fun showEmptyPlotsDialog() {
        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.no_plots_available))
            .setMessage(context.getString(R.string.would_you_like_to_add_plot))
            .setPositiveButton(context.getString(R.string.yes)) { _, _ ->
                // Rediriger vers le fragment du plan du jardin pour ajouter une parcelle
                val mainActivity = context as? MainActivity
                if (mainActivity != null) {
                    // Ouvrir le fragment GardenPlan en appelant le fragment via FragmentManager
                    mainActivity.supportFragmentManager.beginTransaction()
                        .replace(R.id.fragmentContainer, GardenPlanFragment())
                        .addToBackStack(null)
                        .commit()
                    // Afficher un message d'instruction
                    showMessage(context.getString(R.string.add_new_plot_instruction))
                }
            }
            .setNegativeButton(context.getString(R.string.no), null)
            .show()
    }

    private fun validateForm(): Boolean {
        var isValid = true

        if (binding.typeDropdown.text.isNullOrEmpty()) {
            binding.typeInputLayout.error = context.getString(R.string.error_select_activity_type)
            isValid = false
        } else {
            binding.typeInputLayout.error = null
        }

        binding.descriptionInput.error = null

        try {
            val activityType = ActivityType.fromLocalizedString(
                binding.typeDropdown.text.toString(),
                context
            )

            if (activityType == ActivityType.HARVEST) {
                if (binding.categoryDropdown.text.isNullOrEmpty()) {
                    binding.categoryInputLayout.error = context.getString(R.string.error_select_category)
                    isValid = false
                } else {
                    binding.categoryInputLayout.error = null
                }

                val quantityText = binding.quantityInput.text?.toString()
                if (quantityText.isNullOrEmpty()) {
                    binding.quantityInput.error = context.getString(R.string.error_enter_quantity)
                    isValid = false
                } else {
                    try {
                        quantityText.replace(',', '.').toFloat()
                        binding.quantityInput.error = null
                    } catch (e: NumberFormatException) {
                        binding.quantityInput.error = context.getString(R.string.error_invalid_quantity)
                        isValid = false
                    }
                }
            }

            // Validation pour les activités de plantation
            if (activityType == ActivityType.PLANTING) {
                // Validation du nombre de plantes
                val plantsCountText = binding.plantsCountInput.text?.toString()
                if (!plantsCountText.isNullOrEmpty()) {
                    try {
                        plantsCountText.toInt()
                        binding.plantsCountInput.error = null
                    } catch (e: NumberFormatException) {
                        binding.plantsCountInput.error = context.getString(R.string.error_invalid_plants_count)
                        isValid = false
                    }
                }
                
                // La sélection d'une parcelle est maintenant optionnelle pour PLANTING
            }
            
            // Semis : parcelle optionnelle ; levée cohérente avec le semis
            if (activityType == ActivityType.SOWING) {
                val sown = binding.seedsSownInput.text?.toString()?.toIntOrNull()
                val emerged = binding.emergedCountInput.text?.toString()?.toIntOrNull()
                if (sown != null && emerged != null && emerged > sown) {
                    binding.emergedCountInputLayout.error = context.getString(R.string.germination_error_too_many)
                    isValid = false
                } else {
                    binding.emergedCountInputLayout.error = null
                }

                val emergence = emergenceDate
                if (emergence != null && Germination.delayDays(
                        GardenActivity(typeKey = activityType.storageKey, date = activityDate, description = "", emergenceDate = emergence)
                    ) == null
                ) {
                    binding.emergenceDateInputLayout.error = context.getString(R.string.germination_error_before_sowing)
                    isValid = false
                } else {
                    binding.emergenceDateInputLayout.error = null
                }
            }

            // Semis échelonnés : intervalle et nombre de semis dans les bornes
            if (activityType == ActivityType.SOWING && isRepeatRequested()) {
                if (repeatInterval() == null) {
                    binding.repeatIntervalInputLayout.error = context.getString(
                        R.string.series_error_range, ActivitySeries.INTERVAL_WEEKS_RANGE.first, ActivitySeries.INTERVAL_WEEKS_RANGE.last
                    )
                    isValid = false
                }
                if (repeatCount() == null) {
                    binding.repeatCountInputLayout.error = context.getString(
                        R.string.series_error_range, ActivitySeries.COUNT_RANGE.first, ActivitySeries.COUNT_RANGE.last
                    )
                    isValid = false
                }
            }

            // Validation pour les activités de multiplication
            if (activityType == ActivityType.MULTIPLICATION) {
                if (binding.multiplicationMethodDropdown.text.isNullOrEmpty()) {
                    binding.multiplicationMethodInputLayout.error = context.getString(R.string.error_select_multiplication_method)
                    isValid = false
                } else {
                    binding.multiplicationMethodInputLayout.error = null
                }
            }
        } catch (e: IllegalArgumentException) {
            binding.typeInputLayout.error = e.message
            isValid = false
        }

        return isValid
    }

    private fun createActivity(): GardenActivity? {
        try {
            val activityType = ActivityType.fromLocalizedString(
                binding.typeDropdown.text.toString(),
                context
            )

            val categoryKey = if (binding.categoryLayout.isVisible) {
                val category = HarvestCategory.fromLocalizedString(
                    binding.categoryDropdown.text.toString(),
                    context
                )
                category.storageKey
            } else null

            val description = ActivityDescription.join(
                note = binding.descriptionInput.text.toString(),
                plantLabels = selectedSeeds.map { ActivityDescription.plantLabel(it.name, it.variety) } +
                    selectedPerennials.map { ActivityDescription.plantLabel(it.name, it.variety) }
            )

            val isSowing = activityType == ActivityType.SOWING

            // Récupérer le nombre de plantes pour les plantations
            val plantsCount = if (activityType == ActivityType.PLANTING) {
                binding.plantsCountInput.text?.toString()?.toIntOrNull()
            } else null

            // Récupérer la méthode de multiplication
            val multiplicationMethodKey = if (activityType == ActivityType.MULTIPLICATION && binding.multiplicationMethodLayout.isVisible) {
                val methodText = binding.multiplicationMethodDropdown.text.toString()
                if (methodText.isNotEmpty()) {
                    try {
                        MultiplicationMethod.fromLocalizedString(methodText, context).storageKey
                    } catch (e: IllegalArgumentException) {
                        null
                    }
                } else null
            } else null

            // Lire le coût et la catégorie d'achat pour PURCHASE
            val cost = if (activityType == ActivityType.PURCHASE) {
                binding.costInput.text.toString().replace(',', '.').toFloatOrNull()
            } else null

            val purchaseCategoryKey = if (activityType == ActivityType.PURCHASE) {
                val catText = binding.purchaseCategoryDropdown.text.toString()
                if (catText.isNotEmpty()) {
                    try {
                        PurchaseCategory.fromLocalizedString(catText, context).storageKey
                    } catch (e: IllegalArgumentException) { null }
                } else null
            } else null

            // Partir de l'activité modifiée pour garder ce que le formulaire n'affiche pas
            // (activité faite, événement d'agenda, série)
            val base = existingActivity ?: GardenActivity(
                typeKey = activityType.storageKey,
                date = activityDate,
                description = ""
            )
            val activity = base.copy(
                typeKey = activityType.storageKey,
                date = activityDate,
                description = description,
                categoryKey = categoryKey,
                quantity = if (binding.quantityLayout.isVisible) {
                    binding.quantityInput.text.toString().toFloatOrNull()
                } else null,
                plantsCount = plantsCount,
                gardenPlotId = if (activityType == ActivityType.PLANTING || activityType == ActivityType.SOWING) selectedPlot?.id?.toLong() else null,
                multiplicationMethodKey = multiplicationMethodKey,
                cost = cost,
                purchaseCategoryKey = purchaseCategoryKey,
                seedsSown = if (isSowing) binding.seedsSownInput.text?.toString()?.toIntOrNull() else null,
                emergenceDate = if (isSowing) emergenceDate else null,
                emergedCount = if (isSowing) binding.emergedCountInput.text?.toString()?.toIntOrNull() else null
            )

            // Création d'une série de semis échelonnés
            if (existingActivity == null && isRepeatRequested()) {
                val occurrences = ActivitySeries.occurrences(activity, repeatInterval()!!, repeatCount()!!)
                val now = System.currentTimeMillis()
                occurrences.forEach { onActivityCreated(it, it.date > now) }
                return occurrences.first()
            }

            val shouldNotify = existingActivity == null && activity.date > System.currentTimeMillis()

            if (existingActivity?.seriesId != null) {
                saveInSeries(existingActivity, activity)
                return activity
            }

            onActivityCreated(activity, shouldNotify)

            if (existingActivity != null) {
                saveAssociatedPlants(existingActivity.id)
                updateReminder(existingActivity, activity)
            }
            return activity
        } catch (e: IllegalArgumentException) {
            binding.typeInputLayout.error = e.message
            return null
        }
    }

    /**
     * Modification d'une activité d'une série : s'il reste des semis à venir dans la série,
     * demander si la modification vaut aussi pour eux.
     */
    private fun saveInSeries(original: GardenActivity, edited: GardenActivity) {
        val seriesId = original.seriesId ?: return
        lifecycleOwner.lifecycleScope.launch {
            val followers = withContext(Dispatchers.IO) {
                ActivitySeries.following(activityDao.getActivitiesInSeries(seriesId), original)
            }
            val saveThisOne = {
                onActivityCreated(edited, false)
                saveAssociatedPlants(original.id)
                updateReminder(original, edited)
            }
            if (followers.isEmpty()) {
                saveThisOne()
                return@launch
            }
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.series_edit_title)
                .setMessage(context.resources.getQuantityString(R.plurals.series_edit_message, followers.size, followers.size))
                .setPositiveButton(R.string.series_scope_following) { _, _ ->
                    saveThisOne()
                    followers.forEach { follower ->
                        onActivityCreated(ActivitySeries.applyEdit(follower, edited), false)
                        saveAssociatedPlants(follower.id)
                    }
                }
                .setNegativeButton(R.string.series_scope_this_one) { _, _ -> saveThisOne() }
                .setCancelable(false)
                .show()
        }
    }

    /** Date modifiée : le rappel suit, ou disparaît si l'activité n'est plus à venir. */
    private fun updateReminder(original: GardenActivity, edited: GardenActivity) {
        if (edited.date == original.date) return
        lifecycleOwner.lifecycleScope.launch {
            val notifications = NotificationHelper(context)
            if (edited.date > System.currentTimeMillis() && !edited.isCompleted) {
                notifications.scheduleActivityNotification(edited, settingsManager.daysBeforeNotification.first())
            } else {
                notifications.cancelActivityNotification(edited.id)
            }
        }
    }

    fun saveAssociatedPlants(activityId: Long): Job? {
        if (activityId == 0L) return null  // Si l'ID d'activité est 0, on ne fait rien

        return lifecycleOwner.lifecycleScope.launch {
            try {
                val seedIds = selectedSeeds.map { it.id }
                activityPlantRepository.updateActivitySeedAssociations(activityId, seedIds)

                val perennialIds = selectedPerennials.map { it.id }
                activityPlantRepository.updateActivityPerennialAssociations(activityId, perennialIds)
            } catch (e: Exception) {
                showMessage(context.getString(R.string.error_saving_associations, e.message))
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