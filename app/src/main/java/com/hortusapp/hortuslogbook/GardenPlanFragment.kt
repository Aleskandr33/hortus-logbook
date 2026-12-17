package com.hortusapp.hortuslogbook

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListUpdateCallback
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.content.ContextCompat
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.PathTexture
import com.hortusapp.hortuslogbook.constants.PlacementShape
import com.hortusapp.hortuslogbook.constants.PlotShape
import com.hortusapp.hortuslogbook.databinding.FragmentGardenPlanBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class GardenPlanFragment : Fragment() {
    private var _binding: FragmentGardenPlanBinding? = null
    private val binding get() = _binding!!

    private val viewModel: GardenPlanViewModel by viewModels()
    private val gardenViewModel: GardenViewModel by activityViewModels()
    private lateinit var planAdapter: GardenPlanAdapter
    @Inject lateinit var gardenDatabase: GardenDatabase
    @Inject lateinit var gardenRepository: GardenRepository
    @Inject lateinit var settingsManager: SettingsManager
    
    // Adaptateur pour la légende avec onglets
    private var legendPagerAdapter: LegendPagerAdapter? = null
    
    // Références aux dialogues pour pouvoir les fermer
    private var plotDetailsDialog: androidx.appcompat.app.AlertDialog? = null
    private var legendDialog: androidx.appcompat.app.AlertDialog? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGardenPlanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        planAdapter = GardenPlanAdapter()
        setupSpinner()
        setupButtons()
        setupGardenPlanView()
        setupLegendDialog()
        observeViewModel()

        // Show help dialog if it's the first time
        showHelpDialogIfNeeded()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        
        // Libérer les références aux dialogues
        plotDetailsDialog?.dismiss()
        plotDetailsDialog = null
        
        legendDialog?.dismiss()
        legendDialog = null
    }
    
    /**
     * Initialise le dialogue de légende avec onglets
     */
    private fun setupLegendDialog() {
        // Configurer le bouton pour afficher la légende
        binding.fabShowLegend.setOnClickListener {
            showLegendDialog()
        }
    }
    
    /**
     * Affiche la légende dans une boîte de dialogue avec onglets
     */
    private fun showLegendDialog() {
        // Créer la vue de la légende
        val dialogView = layoutInflater.inflate(R.layout.dialog_garden_legend, null)
        
        // Configurer le ViewPager2 et TabLayout
        val viewPager = dialogView.findViewById<ViewPager2>(R.id.legend_view_pager)
        val tabLayout = dialogView.findViewById<TabLayout>(R.id.legend_tab_layout)
        val emptyMessage = dialogView.findViewById<TextView>(R.id.legend_all_empty)
        
        // Créer l'adaptateur pour les onglets
        legendPagerAdapter = LegendPagerAdapter(requireActivity())
        viewPager.adapter = legendPagerAdapter
        
        // Connecter TabLayout et ViewPager2
        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            tab.text = when (position) {
                0 -> getString(R.string.garden_legend_annual)
                1 -> getString(R.string.garden_legend_perennial)
                else -> ""
            }
        }.attach()
        
        // Forcer une hauteur suffisante pour le ViewPager2
        // ViewPager2 n'honore pas minHeight/maxHeight en XML, il faut le faire programmatiquement
        val displayMetrics = resources.displayMetrics
        val screenHeight = displayMetrics.heightPixels
        val viewPagerHeight = (screenHeight * 0.5).toInt() // 50% de la hauteur de l'écran
        viewPager.layoutParams = viewPager.layoutParams.apply {
            height = viewPagerHeight
        }

        // Créer et afficher la boîte de dialogue
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .setPositiveButton(R.string.close, null)

        legendDialog = builder.create()
        legendDialog?.show()

        // Si les données sont déjà chargées, mettre à jour la légende
        updateLegendData()
    }
    
    /**
     * Met à jour la visibilité des éléments de la légende
     */
    private fun updateLegendVisibility(dialogView: View) {
        val allEmpty = dialogView.findViewById<TextView>(R.id.legend_all_empty)
        
        // Vérifier si les onglets ont des données
        val hasAnnuals = legendPagerAdapter?.getAnnualFragment()?.isEmpty() == false
        val hasPerennials = legendPagerAdapter?.getPerennialFragment()?.isEmpty() == false
        
        allEmpty.isVisible = !hasAnnuals && !hasPerennials
    }
    
    /**
     * Met à jour les données de la légende
     */
    private fun updateLegendData() {
        val placements = viewModel.allPlacements.value
        val allPlacements = placements.values.flatten()
        
        // Récupérer tous les placements vivaces
        val perennialPlacements = allPlacements.filter { it.perennialId != null }
        
        // Regrouper les plantes vivaces par nom
        val perennialCounts = perennialPlacements
            .groupBy { it.name }
            .mapValues { (_, plants) -> plants.size }
        
        // Créer une entrée pour chaque type de plante vivace
        val perennialItems = perennialCounts.map { (name, count) ->
            GardenLegendAdapter.LegendItem(
                id = name.hashCode(),
                name = name,
                color = ContextCompat.getColor(requireContext(), R.color.perennial_plant_color),
                count = count
            )
        }.sortedBy { it.name }
        
        
        // Mettre à jour l'onglet vivaces immédiatement
        legendPagerAdapter?.getPerennialFragment()?.updateLegendItems(perennialItems)
        
        // Pour les plantes annuelles, nous devons interroger la base de données
        // pour récupérer les activités de plantation associées à chaque parcelle
        val plotIds = viewModel.plotsForSelectedPlan.value.map { it.id.toLong() }
        
        if (plotIds.isNotEmpty()) {
            lifecycleScope.launch {
                try {
                    // Créer une liste pour stocker toutes les activités
                    val allActivities = mutableListOf<GardenActivity>()

                    // Pour chaque parcelle, récupérer les activités de plantation
                    for (plotId in plotIds) {
                        val activities = gardenRepository.getPlantingActivitiesForPlot(plotId).first()
                        allActivities.addAll(activities)
                    }
                    
                    
                    // Structure pour regrouper les plantes par nom complet (nom + variété)
                    val plantCounts = mutableMapOf<String, Int>()
                    
                    // Pour chaque activité de plantation
                    allActivities.forEach { activity ->
                        // Extraire la partie description et la partie liste de plantes
                        val descriptionParts = activity.description.split("\n\n")
                        val plantCount = activity.plantsCount ?: 1
                        
                        if (descriptionParts.size > 1) {
                            // Format: "Description générale\n\nListe de plantes séparées par des virgules"
                            val plantsListPart = descriptionParts[1].trim()
                            
                            // Séparer les différentes plantes (séparées par des virgules)
                            val individualPlants = plantsListPart.split(",").map { it.trim() }
                            
                            if (individualPlants.size > 1) {
                                // Il y a plusieurs plantes distinctes, distribuer le nombre équitablement
                                val plantsPerType = if (plantCount >= individualPlants.size) {
                                    plantCount / individualPlants.size
                                } else {
                                    1 // Au moins 1 par type
                                }
                                
                                // Ajouter chaque plante individuellement
                                individualPlants.forEach { plantName ->
                                    val currentCount = plantCounts.getOrDefault(plantName, 0)
                                    plantCounts[plantName] = currentCount + plantsPerType
                                }
                            } else if (individualPlants.size == 1) {
                                // Une seule plante mentionnée dans la liste
                                val plantName = individualPlants[0]
                                val currentCount = plantCounts.getOrDefault(plantName, 0)
                                plantCounts[plantName] = currentCount + plantCount
                            }
                        } else {
                            // Pas de double saut de ligne, prendre la description entière comme nom de plante
                            val plantName = activity.description.trim()
                            val currentCount = plantCounts.getOrDefault(plantName, 0)
                            plantCounts[plantName] = currentCount + plantCount
                        }
                        
                    }
                    
                    // Créer les éléments de légende à partir des compteurs
                    val annualItems = plantCounts.map { (name, count) ->
                        GardenLegendAdapter.LegendItem(
                            id = name.hashCode(), // Utiliser le hashcode du nom comme ID
                            name = name,
                            color = ContextCompat.getColor(requireContext(), R.color.annual_plant_color),
                            count = count
                        )
                    }
                    
                    // Trier par nom
                    val sortedAnnualItems = annualItems.sortedBy { it.name }
                    
                    
                    // Mettre à jour l'adaptateur sur le thread principal
                    requireActivity().runOnUiThread {
                        // Mettre à jour l'onglet annuelles
                        legendPagerAdapter?.getAnnualFragment()?.updateLegendItems(sortedAnnualItems)
                        
                        // Mettre à jour la visibilité si le dialogue est visible
                        legendDialog?.let { dialog ->
                            val dialogView = dialog.window?.decorView
                            dialogView?.let { updateLegendVisibility(it) }
                        }
                        
                    }
                    
                } catch (e: Exception) {
                    android.util.Log.e("GardenPlanFragment", "Erreur lors de la récupération des activités: ${e.message}", e)
                    
                    // En cas d'erreur, mettre à jour l'UI pour montrer qu'il n'y a pas de plantes annuelles
                    requireActivity().runOnUiThread {
                        legendPagerAdapter?.getAnnualFragment()?.updateLegendItems(emptyList())
                        
                        // Mettre à jour la visibilité si le dialogue est visible
                        legendDialog?.let { dialog ->
                            val dialogView = dialog.window?.decorView
                            dialogView?.let { updateLegendVisibility(it) }
                        }
                    }
                }
            }
        } else {
            // Pas de parcelles, donc pas de plantes annuelles
            legendPagerAdapter?.getAnnualFragment()?.updateLegendItems(emptyList())
            
            // Mettre à jour la visibilité si le dialogue est visible
            legendDialog?.let { dialog ->
                val dialogView = dialog.window?.decorView
                dialogView?.let { updateLegendVisibility(it) }
            }
        }
    }

    private fun setupSpinner() {
        binding.spinnerPlans.adapter = planAdapter
        binding.spinnerPlans.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val plan = planAdapter.getItem(position) ?: return
                viewModel.selectPlan(plan.id)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
                // Do nothing
            }
        }
    }

    private fun setupButtons() {
        binding.chipToggleEdit.setOnClickListener {
            viewModel.toggleEditorMode()
        }

        binding.chipAddPlot.setOnClickListener {
            showAddPlotDialog()
        }
        
        binding.chipAddPath.setOnClickListener {
            showAddPathDialog()
        }

        binding.chipAddPerennial.setOnClickListener {
            // Pour les plantes vivaces, pas besoin de parcelle sélectionnée
            showAddPlantDialog()
        }

        // Masquer et désactiver complètement le bouton d'ajout de plantes annuelles
        binding.chipAddPlant.visibility = View.GONE
        
        binding.chipManagePlans.setOnClickListener {
            showManagePlansDialog()
        }

        binding.chipHelp.setOnClickListener {
            showHelpDialog()
        }

        // Aucun fabAdd dans notre layout actuel
        // Les actions d'ajout sont gérées par les différents boutons (chipAddPlot, chipAddPath, etc.)

        // Bouton d'édition de parcelle
        binding.fabEditPlot.setOnClickListener {
            val selectedPlotId = viewModel.selectedPlotId.value ?: return@setOnClickListener
            val plot = viewModel.plotsForSelectedPlan.value.find { it.id == selectedPlotId } ?: return@setOnClickListener
            showEditPlotDialog(plot)
        }
    }

    private fun setupGardenPlanView() {
        binding.gardenPlanView.apply {
            onPlotClickListener = { plot ->
                viewModel.selectPlot(plot.id)
                // Montrer le dialogue des détails seulement en mode visualisation
                if (viewModel.editorMode.value != EditorMode.EDIT) {
                    showPlotDetailsDialog(plot)
                }
            }
            
            onPlotDoubleClickListener = { plot ->
                // En mode édition, le double-clic ouvre le dialogue de modification
                if (viewModel.editorMode.value == EditorMode.EDIT) {
                    android.util.Log.d("GardenPlanFragment", "Double-clic sur parcelle détecté, ouverture de l'éditeur")
                    showEditPlotDialog(plot)
                }
            }
            
            onPlacementDoubleClickListener = { placement ->
                // En mode édition, le double-clic ouvre le dialogue de modification
                if (viewModel.editorMode.value == EditorMode.EDIT) {
                    android.util.Log.d("GardenPlanFragment", "Double-clic sur placement détecté, ouverture de l'éditeur")
                    if (placement.shapeType == PlacementShape.PATH.storageKey) {
                        // Pour les chemins, on ouvre le dialogue d'édition
                        showPathDetailsDialog(placement)
                    } else if (placement.perennialId != null) {
                        // Pour les vivaces, ouvrir le dialogue de modification des dimensions
                        showEditPerennialPlacementDialog(placement)
                    } else {
                        // Pour les autres plantes (annuelles)
                        showPlantDetailsDialog(placement)
                    }
                }
            }

            // L'événement onPlotLongClickListener est maintenant utilisé pour le drag & drop dans la GardenPlanView

            onEmptyAreaClickListener = {
                viewModel.selectPlot(null)
            }

            onPlacementClickListener = { placement ->
                viewModel.setSelectedPlacementId(placement.id)
                // Montrer le dialogue des détails seulement en mode visualisation
                if (viewModel.editorMode.value != EditorMode.EDIT) {
                    showPlantDetailsDialog(placement)
                }
            }

            onPlotDropListener = { plot, x, y ->
                lifecycleScope.launch {
                    viewModel.movePlot(plot.id, x, y)
                }
            }

            onPlacementDropListener = { placement, x, y ->
                lifecycleScope.launch {
                    android.util.Log.d("GardenPlanFragment", "Placement déposé: id=${placement.id}, type=${if (placement.perennialId != null) "vivace" else if (placement.shapeType == PlacementShape.PATH.storageKey) "chemin" else "annuelle"}, nouvelle position=($x, $y)")
                    
                    // Utiliser la fonction moveElement pour les chemins et les vivaces pour éviter le rafraîchissement complet
                    if (placement.shapeType == PlacementShape.PATH.storageKey || placement.perennialId != null) {
                        android.util.Log.d("GardenPlanFragment", "Utilisation de moveElement pour déplacer ${if (placement.perennialId != null) "la vivace" else "le chemin"}")
                        viewModel.moveElement(placement.id, x, y, refreshView = false)
                    } else {
                        // Pour les autres types de placements, utiliser updatePlantPlacement
                        android.util.Log.d("GardenPlanFragment", "Utilisation de updatePlantPlacement pour le placement")
                        viewModel.updatePlantPlacement(placement.copy(
                            xPosition = x,
                            yPosition = y
                        ), refreshView = false)
                    }
                    
                    // Ne PAS appeler refreshPlacements() qui cause un dézoom
                    // À la place, juste mettre à jour le placement modifié
                    binding.gardenPlanView.invalidate()
                }
            }
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.allPlans.collectLatest { plans ->
                        planAdapter.setPlans(plans)

                        val selectedPlanId = viewModel.selectedPlanId.value
                        val selectedIndex = plans.indexOfFirst { it.id == selectedPlanId }
                        if (selectedIndex >= 0) {
                            binding.spinnerPlans.setSelection(selectedIndex)
                        }
                    }
                }

                launch {
                    viewModel.selectedPlan.collectLatest { plan ->
                        binding.gardenPlanView.setGardenPlan(plan)
                    }
                }

                launch {
                    viewModel.plotsForSelectedPlan.collectLatest { plots ->
                        binding.gardenPlanView.setPlots(plots)
                    }
                }

                launch {
                    viewModel.selectedPlotId.collectLatest { plotId ->
                        binding.gardenPlanView.setSelectedPlotId(plotId)
                        val isEditorMode = viewModel.editorMode.value == EditorMode.EDIT
                        val isPlotSelected = plotId != null

                        // Mettre à jour la visibilité des boutons liés à la parcelle sélectionnée
                        // Ne plus afficher le bouton d'ajout de plantes annuelles
                        binding.chipAddPlant.isVisible = false
                        binding.fabEditPlot.isVisible = isPlotSelected && isEditorMode
                    }
                }

                launch {
                    viewModel.allPlacements.collectLatest { allPlacements ->
                        val placementsCount = allPlacements.values.sumOf { it.size }
                        val perennialCount = allPlacements.values.flatten().count { it.perennialId != null }
                        val annualCount = allPlacements.values.flatten().count { it.seedId != null }
                        android.util.Log.d("GardenPlanFragment", "Nombre total de placements: $placementsCount " +
                                "(${allPlacements.size} parcelles, $perennialCount vivaces, $annualCount annuelles)")

                        // Débogage des placements
                        allPlacements.forEach { (_, placements) ->
                            placements.forEach { placement ->
                                android.util.Log.d("GardenPlanFragment", "Placement: id=${placement.id}, " +
                                        "nom=${placement.name}, " +
                                        "plotId=${placement.gardenPlotId}, " +
                                        "seedId=${placement.seedId}, " +
                                        "perennialId=${placement.perennialId}, " +
                                        "position=(${placement.xPosition}, ${placement.yPosition}), " +
                                        "dimensions=${placement.widthCm}x${placement.heightCm}")
                            }
                        }

                        binding.gardenPlanView.setPlacements(allPlacements)
                        
                        // Mettre à jour les données de la légende si elle est affichée
                        if (legendDialog != null && legendDialog?.isShowing == true) {
                            updateLegendData()
                        }
                    }
                }

                launch {
                    viewModel.editorMode.collectLatest { mode ->
                        binding.gardenPlanView.setEditorMode(mode)

                        binding.chipToggleEdit.text = if (mode == EditorMode.EDIT) {
                            getString(R.string.view_mode)
                        } else {
                            getString(R.string.edit_mode)
                        }

                        val selectedPlotId = viewModel.selectedPlotId.value
                        val isEditorMode = mode == EditorMode.EDIT
                        val isPlotSelected = selectedPlotId != null

                        // Mettre à jour la visibilité de tous les contrôles d'édition
                        binding.chipAddPlot.isVisible = isEditorMode
                        binding.chipAddPath.isVisible = isEditorMode // Bouton d'ajout de chemins visible en mode édition
                        binding.chipAddPerennial.isVisible = isEditorMode // Toujours visible en mode édition
                        binding.fabEditPlot.isVisible = isPlotSelected && isEditorMode
                    }
                }
            }
        }
    }

    private fun showAddPlotDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_garden_plot, null)
        val nameInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_name)
        val shapeDropdown = dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.dropdown_shape)
        val widthInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_width)
        val heightInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_height)
        val rotationInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_rotation)
        val notesInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_notes)
        val colorPreview = dialogView.findViewById<View>(R.id.color_preview)
        val selectColorButton =
            dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.button_select_color)

        // Configure shape options
        val shapes = PlotShape.entries.map { it.toLocalizedString(requireContext()) }
        val shapeAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, shapes.toTypedArray())
        shapeDropdown.setAdapter(shapeAdapter)
        shapeDropdown.setText(shapes[0], false)

        // Default values
        widthInput.setText(getString(R.string.default_plot_width))
        heightInput.setText(getString(R.string.default_plot_height))
        rotationInput.setText(getString(R.string.default_plot_rotation))

        var selectedColor = requireContext().getColor(R.color.plot_default_color)
        colorPreview?.setBackgroundColor(selectedColor)

        selectColorButton.setOnClickListener {
            // Open a simple color selector
            val colorOptions = intArrayOf(
                // Verts
                Color.parseColor("#A5D6A7"), // Light green
                Color.parseColor("#81C784"), // Green
                Color.parseColor("#4CAF50"), // Dark green
                
                // Jaunes
                Color.parseColor("#FFF59D"), // Light yellow
                Color.parseColor("#FFD54F"), // Yellow
                Color.parseColor("#FFB300"), // Amber
                
                // Oranges
                Color.parseColor("#FFAB91"), // Light orange
                Color.parseColor("#FF8A65"), // Orange
                Color.parseColor("#FF5722"), // Dark orange
                
                // Bleus
                Color.parseColor("#90CAF9"), // Light blue
                Color.parseColor("#42A5F5"), // Blue
                Color.parseColor("#1E88E5"), // Dark blue
                
                // Violets
                Color.parseColor("#CE93D8"), // Light purple
                Color.parseColor("#AB47BC"), // Purple
                
                // Dégradé de bruns-beige
                Color.parseColor("#D7CCC8"), // Beige très clair
                Color.parseColor("#BCAAA4"), // Beige clair
                Color.parseColor("#A1887F"), // Beige moyen
                Color.parseColor("#8D6E63"), // Brun clair
                Color.parseColor("#795548"), // Brun moyen
                Color.parseColor("#5D4037"), // Brun foncé
                
                // Dégradé de gris
                Color.parseColor("#F5F5F5"), // Gris très clair
                Color.parseColor("#E0E0E0"), // Gris clair
                Color.parseColor("#9E9E9E"), // Gris moyen
                Color.parseColor("#616161"), // Gris foncé
                Color.parseColor("#424242")  // Gris très foncé
            )

            val adapter = object : ArrayAdapter<Int>(
                requireContext(),
                R.layout.color_picker_item,
                colorOptions.toList().toTypedArray()
            ) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val view = convertView ?: layoutInflater.inflate(R.layout.color_picker_item, parent, false)
                    val colorItem = view.findViewById<View>(R.id.color_preview)
                    colorItem.setBackgroundColor(colorOptions[position])
                    return view
                }
            }

            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.select_color)
                .setAdapter(adapter) { _, which ->
                    selectedColor = colorOptions[which]
                    colorPreview?.setBackgroundColor(selectedColor)
                }
                .show()
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.add_plot)
            .setView(dialogView)
            .setPositiveButton(R.string.save) { _, _ ->
                val name = nameInput.text.toString().takeIf { it.isNotEmpty() } ?: getString(R.string.default_plot_name)
                val width = widthInput.text.toString().toIntOrNull() ?: getString(R.string.default_plot_width).toInt()
                val height = heightInput.text.toString().toIntOrNull() ?: getString(R.string.default_plot_height).toInt()
                val rotation = rotationInput.text.toString().toFloatOrNull() ?: getString(R.string.default_plot_rotation).toFloat()
                val notes = notesInput.text.toString().takeIf { it.isNotEmpty() }

                val selectedShapeIndex = shapes.indexOf(shapeDropdown.text.toString())
                val shape = if (selectedShapeIndex >= 0) PlotShape.entries[selectedShapeIndex] else PlotShape.RECTANGLE

                lifecycleScope.launch {
                    // Position par défaut au centre du plan
                    val xPosition = 0f
                    val yPosition = 0f

                    viewModel.createPlot(
                        name = name,
                        shape = shape,
                        xPosition = xPosition,
                        yPosition = yPosition,
                        widthCm = width,
                        heightCm = height,
                        rotationDegrees = rotation,
                        notes = notes,
                        color = selectedColor
                    )
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showEditPlotDialog(plot: GardenPlot) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_garden_plot, null)
        val nameInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_name)
        val shapeDropdown =
            dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.dropdown_shape)
        val widthInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_width)
        val heightInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_height)
        val rotationInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_rotation)
        val notesInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_notes)
        val colorPreview = dialogView.findViewById<View>(R.id.color_preview)
        val selectColorButton =
            dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.button_select_color)

        // Configure shape options
        val shapes = PlotShape.entries.map { it.toLocalizedString(requireContext()) }
        val shapeAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            shapes.toTypedArray())
        shapeDropdown.setAdapter(shapeAdapter)

        // Prefill fields with existing values
        nameInput.setText(plot.name)
        val shapeIndex = PlotShape.entries.indexOf(plot.shape)
        if (shapeIndex >= 0) {
            shapeDropdown.setText(shapes[shapeIndex], false)
        }
        widthInput.setText(String.format(Locale.getDefault(), "%d", plot.widthCm))
        heightInput.setText(String.format(Locale.getDefault(), "%d", plot.heightCm))
        rotationInput.setText(String.format(Locale.getDefault(), "%.1f", plot.rotationDegrees))
        notesInput.setText(plot.notes ?: "")

        var selectedColor = plot.color ?: requireContext().getColor(R.color.plot_default_color)
        colorPreview?.setBackgroundColor(selectedColor)

        selectColorButton.setOnClickListener {
            // Color selection similar to showAddPlotDialog
            val colorOptions = intArrayOf(
                // Verts
                Color.parseColor("#A5D6A7"), // Light green
                Color.parseColor("#81C784"), // Green
                Color.parseColor("#4CAF50"), // Dark green
                
                // Jaunes
                Color.parseColor("#FFF59D"), // Light yellow
                Color.parseColor("#FFD54F"), // Yellow
                Color.parseColor("#FFB300"), // Amber
                
                // Oranges
                Color.parseColor("#FFAB91"), // Light orange
                Color.parseColor("#FF8A65"), // Orange
                Color.parseColor("#FF5722"), // Dark orange
                
                // Bleus
                Color.parseColor("#90CAF9"), // Light blue
                Color.parseColor("#42A5F5"), // Blue
                Color.parseColor("#1E88E5"), // Dark blue
                
                // Violets
                Color.parseColor("#CE93D8"), // Light purple
                Color.parseColor("#AB47BC"), // Purple
                
                // Dégradé de bruns-beige
                Color.parseColor("#D7CCC8"), // Beige très clair
                Color.parseColor("#BCAAA4"), // Beige clair
                Color.parseColor("#A1887F"), // Beige moyen
                Color.parseColor("#8D6E63"), // Brun clair
                Color.parseColor("#795548"), // Brun moyen
                Color.parseColor("#5D4037"), // Brun foncé
                
                // Dégradé de gris
                Color.parseColor("#F5F5F5"), // Gris très clair
                Color.parseColor("#E0E0E0"), // Gris clair
                Color.parseColor("#9E9E9E"), // Gris moyen
                Color.parseColor("#616161"), // Gris foncé
                Color.parseColor("#424242")  // Gris très foncé
            )

            val adapter = object : ArrayAdapter<Int>(
                requireContext(),
                R.layout.color_picker_item,
                colorOptions.toList().toTypedArray()
            ) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup):
                        View {
                    val view = convertView ?: layoutInflater.inflate(R.layout.color_picker_item, parent, false)
                    val colorItem = view.findViewById<View>(R.id.color_preview)
                    colorItem.setBackgroundColor(colorOptions[position])
                    return view
                }
            }

            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.select_color)
                .setAdapter(adapter) { _, which ->
                    selectedColor = colorOptions[which]
                    colorPreview?.setBackgroundColor(selectedColor)
                }
                .show()
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.edit_plot)
            .setView(dialogView)
            .setPositiveButton(R.string.save) { _, _ ->
                val name = nameInput.text.toString().takeIf { it.isNotEmpty() } ?: plot.name
                val width = widthInput.text.toString().toIntOrNull() ?: plot.widthCm
                val height = heightInput.text.toString().toIntOrNull() ?: plot.heightCm
                val rotation = rotationInput.text.toString().toFloatOrNull() ?:
                plot.rotationDegrees
                val notes = notesInput.text.toString().takeIf { it.isNotEmpty() }

                val selectedShapeIndex = shapes.indexOf(shapeDropdown.text.toString())
                val shape = if (selectedShapeIndex >= 0) PlotShape.entries[selectedShapeIndex].storageKey else
                    plot.shapeKey

                lifecycleScope.launch {
                    viewModel.updatePlot(
                        plot.copy(
                            name = name,
                            shapeKey = shape,
                            widthCm = width,
                            heightCm = height,
                            rotationDegrees = rotation,
                            notes = notes,
                            color = selectedColor
                        )
                    )
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.delete) { _, _ ->
                showDeletePlotConfirmationDialog(plot)
            }
            .show()
    }

    private fun showDeletePlotConfirmationDialog(plot: GardenPlot) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_plot)
            .setMessage(getString(R.string.delete_plot_confirmation, plot.name))
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    viewModel.deletePlot(plot.id)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Structure pour conserver la correspondance entre les lignes du dialogue et les activités
    private data class ActivityLineMapping(val lineIndex: Int, val activity: GardenActivity)
    private val activityMappings = mutableListOf<ActivityLineMapping>()
    
    private fun openPhotoTimeline(fragment: PhotoTimelineFragment) {
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun showPlotDetailsDialog(plot: GardenPlot) {
        // Récupérer les activités de plantation pour cette parcelle
        lifecycleScope.launch {
            try {
                val plantingActivities = gardenRepository.getPlantingActivitiesForPlot(plot.id.toLong()).first()
                
                // Afficher le dialogue avec les détails et les activités
                showPlotDetailsWithActivities(plot, plantingActivities)
            } catch (e: Exception) {
                // En cas d'erreur, afficher le dialogue sans activités
                android.util.Log.e("GardenPlanFragment", "Erreur lors de la récupération des activités: ${e.message}", e)
                showPlotDetailsWithActivities(plot, emptyList())
            }
        }
    }
    
    private fun showPlotDetailsWithActivities(plot: GardenPlot, activities: List<GardenActivity>) {
        // Créer la vue personnalisée pour le dialogue
        val dialogView = layoutInflater.inflate(R.layout.dialog_plot_details, null)
        
        // Configurer le nom de la parcelle
        val plotNameView = dialogView.findViewById<TextView>(R.id.plot_name)
        plotNameView.text = plot.name
        
        // Configurer la liste des cultures annuelles
        val recyclerView = dialogView.findViewById<RecyclerView>(R.id.recycler_annuals)
        val noAnnualsText = dialogView.findViewById<TextView>(R.id.no_annuals_text)
        
        if (activities.isEmpty()) {
            recyclerView.visibility = View.GONE
            noAnnualsText.visibility = View.VISIBLE
        } else {
            recyclerView.visibility = View.VISIBLE
            noAnnualsText.visibility = View.GONE
            
            // Configurer le RecyclerView
            recyclerView.layoutManager = LinearLayoutManager(requireContext())
            
            // Créer l'adaptateur avec les activités
            val adapter = AnnualCropAdapter(activities) { activity ->
                // Action quand on clique sur "Marquer comme terminé"
                showMarkCropCompletedDialog(activity.id, activity.description)
            }
            
            recyclerView.adapter = adapter
        }
        
        // Configurer les notes si présentes
        val notesLabel = dialogView.findViewById<TextView>(R.id.notes_label)
        val plotNotes = dialogView.findViewById<TextView>(R.id.plot_notes)
        
        if (plot.notes?.isNotEmpty() == true) {
            notesLabel.visibility = View.VISIBLE
            plotNotes.visibility = View.VISIBLE
            plotNotes.text = plot.notes
        } else {
            notesLabel.visibility = View.GONE
            plotNotes.visibility = View.GONE
        }
        
        // Créer et stocker une référence au dialogue
        val editMode = viewModel.editorMode.value == EditorMode.EDIT
        
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.plot_details)
            .setView(dialogView)
        
        if (editMode) {
            builder.setPositiveButton(R.string.edit) { _, _ ->
                showEditPlotDialog(plot)
            }
            .setNegativeButton(R.string.close, null)
        } else {
            builder.setPositiveButton(R.string.close, null)
        }
        // Frise photo de la parcelle (notes rattachées à cette parcelle)
        builder.setNeutralButton(R.string.photo_timeline_title) { _, _ ->
            openPhotoTimeline(PhotoTimelineFragment.newInstanceForPlot(plot.id, plot.name))
        }
        
        // Créer et montrer simplement le dialogue standard
        val dialog = builder.create()
        
        // Conserver l'instance du dialogue pour pouvoir le fermer plus tard
        plotDetailsDialog = dialog
        
        dialog.show()
    }
    
    /**
     * Gère le clic sur un élément du message dans le dialogue de détails de parcelle.
     * Utilise le mapping des activités pour identifier l'activité cliquée.
     */
    private fun handleMessageClick(view: View, dialog: androidx.appcompat.app.AlertDialog, message: String) {
        // Récupérer la position du clic dans le TextView
        val textView = view as? TextView ?: return
        val layout = textView.layout ?: return
        
        val x = textView.scrollX
        val y = textView.scrollY
        
        // Obtenir la position exacte du clic
        val line = layout.getLineForVertical(y)
        
        // Vérifier si cette ligne correspond à une activité
        val clickedActivity = activityMappings.find { it.lineIndex == line }
        
        if (clickedActivity != null) {
            // On a trouvé une activité correspondante
            val activity = clickedActivity.activity
            val activityId = activity.id
            
            // Extraire le nom de la culture à partir de la description
            val desc = activity.description.split("\n\n").firstOrNull() ?: activity.description
            
            // Montrer le dialogue de confirmation pour marquer comme terminé
            showMarkCropCompletedDialog(activityId, desc.trim())
        }
    }
    
    /**
     * Affiche un dialogue de confirmation pour marquer une culture comme terminée.
     */
    private fun showMarkCropCompletedDialog(activityId: Long, plantName: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.mark_crop_completed_dialog_title)
            .setMessage(getString(R.string.mark_crop_completed_dialog_message, plantName))
            .setPositiveButton(R.string.mark_crop_completed) { _, _ ->
                // Fermer le dialogue des détails de la parcelle
                plotDetailsDialog?.dismiss()
                plotDetailsDialog = null
                
                // Marquer la culture comme terminée
                markCropAsCompleted(activityId)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
    
    /**
     * Marque une activité comme terminée dans la base de données.
     */
    private fun markCropAsCompleted(activityId: Long) {
        lifecycleScope.launch {
            try {
                // Utiliser le GardenViewModel pour marquer l'activité comme terminée
                // (gère aussi la suppression de l'événement calendrier associé)
                gardenViewModel.markActivityAsCompleted(activityId)

                // Afficher un message de confirmation
                Toast.makeText(requireContext(), R.string.crop_completed_successfully, Toast.LENGTH_SHORT).show()

                // Fermer le dialogue des détails de parcelle
                plotDetailsDialog?.dismiss()
                plotDetailsDialog = null

            } catch (e: Exception) {
                android.util.Log.e("GardenPlanFragment", "Erreur lors du marquage de l'activité comme terminée: ${e.message}", e)
                Toast.makeText(requireContext(), "Erreur lors du marquage de l'activité", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showAddPlantDialog() {
        // Cette méthode ne traite plus que les plantes vivaces (perennials)
        
        // Créer et afficher le dialogue avec un callback pour rafraîchir les données
        val refreshCallback = {
            refreshPlacements()
        }
        
        // Utiliser PlantPlacementDialog uniquement pour les plantes vivaces
        // requireActivity() est nécessaire car le dialogue utilise (context as? LifecycleOwner)
        // pour lancer des coroutines. requireContext() peut retourner un ContextThemeWrapper
        // qui n'implémente pas LifecycleOwner, ce qui fait échouer silencieusement les coroutines.
        val dialog = PlantPlacementDialog(
            context = requireActivity(),
            plotId = null, // Toujours null pour assurer que seules les vivaces peuvent être ajoutées
            xPosition = 0f,  // Position par défaut, sera ajustée dans le dialogue
            yPosition = 0f,  // Position par défaut, sera ajustée dans le dialogue
            onDismissListener = refreshCallback
        )
        
        dialog.show()
    }
    
    /**
     * Affiche le dialogue d'ajout de chemin
     */
    private fun showAddPathDialog() {
        try {
            android.util.Log.d("GardenPlanFragment", "Opening path dialog")
            
            val selectedPlanId = viewModel.selectedPlanId.value
            if (selectedPlanId == null) {
                Toast.makeText(requireContext(), R.string.select_plan_first, Toast.LENGTH_SHORT).show()
                return
            }
            
            // Vérifier si des parcelles existent pour ce plan
            val plots = viewModel.plotsForSelectedPlan.value
            if (plots.isEmpty()) {
                Toast.makeText(requireContext(), R.string.add_at_least_one_plot, Toast.LENGTH_SHORT).show()
                return
            }
            
            android.util.Log.d("GardenPlanFragment", "Selected plan: $selectedPlanId with ${plots.size} plots")
            
            // Position par défaut au centre du plan
            val xPosition = 0f
            val yPosition = 0f
            
            // Utiliser notre implémentation simplifiée du dialogue
            try {
                // Créer et afficher le dialogue simplifié avec callback pour rafraîchir les données
                val dialog = SimplePathDialog(
                    context = requireActivity(),
                    planId = selectedPlanId,
                    xPosition = xPosition,
                    yPosition = yPosition,
                    onDismissListener = { 
                        android.util.Log.d("GardenPlanFragment", "Path dialog closed - forced refresh")
                        
                        // Un seul appel à refreshPlacements est suffisant
                        // car la méthode a été optimisée pour gérer correctement le rafraîchissement
                        refreshPlacements()
                    }
                )
                
                android.util.Log.d("GardenPlanFragment", "Affichage du SimplePathDialog")
                dialog.show()
            } catch (e: Exception) {
                android.util.Log.e("GardenPlanFragment", "Erreur lors de la création du dialogue: ${e.message}", e)
                Toast.makeText(requireActivity(), "Error opening path dialog: ${e.message}", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            android.util.Log.e("GardenPlanFragment", "Exception non gérée dans showAddPathDialog: ${e.message}", e)
        }
    }
    
    /**
     * Rafraîchit les placements de plantes dans la vue du plan du jardin.
     * Cette méthode est appelée après avoir ajouté ou modifié des placements.
     * Version optimisée pour réduire les appels multiples et les rechargements inutiles.
     */
    private fun refreshPlacements() {
        val planId = viewModel.selectedPlanId.value ?: return
        
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Délai pour laisser le temps aux opérations d'écriture de se terminer
                delay(200) // Réduit de 300ms à 200ms
                
                // Récupération optimisée des données
                val db = gardenDatabase
                val dao = db.plantPlacementDao()
                val allPlacements = dao.getAllPlacementsForPlan(planId).first()
                
                // Créer la map par parcelle
                val placementMap = allPlacements.groupBy { it.gardenPlotId }
                
                // Mettre à jour l'UI sur le thread principal
                withContext(Dispatchers.Main) {
                    binding.gardenPlanView.setPlacements(placementMap)
                    binding.gardenPlanView.invalidate()
                    
                    // Recharger les données de légende si nécessaire
                    if (legendDialog?.isShowing == true) {
                        updateLegendData()
                    }
                }
                
            } catch (e: Exception) {
                android.util.Log.e("GardenPlanFragment", "Erreur lors du rafraîchissement: ${e.message}", e)
            }
        }
    }

    private fun showPlantDetailsDialog(placement: PlantPlacement) {
        // Pour les plantes vivaces, nous avons besoin d'informations supplémentaires
        if (placement.perennialId != null) {
            showPerennialDetailsDialog(placement)
        } else if (placement.shapeType == PlacementShape.PATH.storageKey) {
            // Si c'est un chemin, afficher le dialogue spécifique aux chemins
            showPathDetailsDialog(placement)
        } else {
            // Ancien comportement pour les autres types de plants
            val message = StringBuilder()
                .append(getString(R.string.name_colon, placement.name))
                .append("\n")
    
            if (placement.plantingDate != null) {
                message.append(getString(R.string.planting_date_colon,
                    DateUtils.formatDateMedium(placement.plantingDate)))
                    .append("\n")
            }
    
            val actions = mutableListOf<Pair<Int, () -> Unit>>()
    
            // Add action buttons based on mode and state
            if (viewModel.editorMode.value == EditorMode.EDIT) {
                if (!placement.completed) {
                    actions.add(Pair(R.string.mark_completed) {
                        lifecycleScope.launch {
                            viewModel.markPlantPlacementCompleted(placement.id)
                        }
                    })
                }
    
                actions.add(Pair(R.string.delete) {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.delete)
                        .setMessage(getString(R.string.delete_confirmation_plant, placement.name))
                        .setPositiveButton(R.string.delete) { _, _ ->
                            lifecycleScope.launch {
                                viewModel.deletePlantPlacement(placement.id)
                            }
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                })
            }
    
            // Build the dialog
            val builder = MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.plant_details)
                .setMessage(message)
    
            // Add buttons based on available actions
            when (actions.size) {
                0 -> builder.setPositiveButton(R.string.close, null)
                1 -> {
                    builder.setPositiveButton(actions[0].first) { _, _ -> actions[0].second() }
                        .setNegativeButton(R.string.close, null)
                }
                2 -> {
                    builder.setPositiveButton(actions[0].first) { _, _ -> actions[0].second() }
                        .setNegativeButton(actions[1].first) { _, _ -> actions[1].second() }
                        .setNeutralButton(R.string.close, null)
                }
                else -> {
                    builder.setPositiveButton(actions[0].first) { _, _ -> actions[0].second() }
                        .setNegativeButton(actions[1].first) { _, _ -> actions[1].second() }
                        .setNeutralButton(actions[2].first) { _, _ -> actions[2].second() }
                    // Note: MaterialAlertDialogBuilder supports a maximum of 3 actions
                }
            }
    
            builder.show()
        }
    }

    /**
     * Affiche le dialogue d'édition des dimensions pour une plante vivace
     * Ce dialogue est utilisé quand on double-clique sur une vivace en mode édition
     */
    private fun showEditPerennialPlacementDialog(placement: PlantPlacement) {
        // Créer une vue de dialogue basée sur le layout dialog_add_path
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_path, null)
        
        // Récupérer les références aux vues
        val widthInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_width)
        val lengthInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_length)
        val rotationInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_rotation)
        
        // Remplir avec les valeurs existantes
        widthInput.setText(String.format(Locale.getDefault(), "%d", placement.widthCm))
        lengthInput.setText(String.format(Locale.getDefault(), "%d", placement.heightCm))
        rotationInput.setText(String.format(Locale.getDefault(), "%.1f", placement.rotationDegrees))
        
        // Supprimer les boutons Cancel et Save du layout (ils seront remplacés par ceux du AlertDialog)
        val saveButton = dialogView.findViewById<android.widget.Button>(R.id.btn_save)
        val cancelButton = dialogView.findViewById<android.widget.Button>(R.id.btn_cancel)
        saveButton.visibility = View.GONE
        cancelButton.visibility = View.GONE
        
        // Créer le dialogue
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.edit_perennial_placement, placement.name))
            .setView(dialogView)
            .setPositiveButton(R.string.save) { _, _ ->
                // Récupérer les valeurs modifiées
                val width = widthInput.text.toString().toIntOrNull() ?: placement.widthCm
                val height = lengthInput.text.toString().toIntOrNull() ?: placement.heightCm
                val rotation = rotationInput.text.toString().toFloatOrNull() ?: placement.rotationDegrees
                
                // Mettre à jour le placement
                val updatedPlacement = placement.copy(
                    widthCm = width,
                    heightCm = height,
                    rotationDegrees = rotation
                )
                
                // Appliquer les modifications
                lifecycleScope.launch {
                    viewModel.updatePlantPlacement(updatedPlacement)
                    refreshPlacements()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
    
    private fun showPerennialDetailsDialog(placement: PlantPlacement) {
        val perennialId = placement.perennialId ?: return
        
        // Utilisez un View personnalisé pour le dialogue afin d'avoir plus de flexibilité
        val dialogView = layoutInflater.inflate(R.layout.dialog_plant_details, null)
        val titleTextView = dialogView.findViewById<TextView>(R.id.plantDetailsTitle)
        val plantDateTextView = dialogView.findViewById<TextView>(R.id.plantingDateText)
        val historyButton = dialogView.findViewById<ImageButton>(R.id.buttonHistory)
        val statsButton = dialogView.findViewById<ImageButton>(R.id.buttonStats)
        val editButton = dialogView.findViewById<ImageButton>(R.id.buttonEdit)
        val deleteButton = dialogView.findViewById<ImageButton>(R.id.buttonDelete)
        
        // Configurer le titre avec le nom de la plante
        titleTextView.text = placement.name
        
        // Initialiser la vue du dialogue
        plantDateTextView.visibility = View.GONE
        
        // Créer et afficher le dialogue
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .setPositiveButton(R.string.close, null)
            .create()

        // Le retrait du plan ne dépend pas de la fiche de la vivace : il doit rester
        // possible même si la plante a été supprimée du catalogue entre-temps.
        deleteButton.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.delete_perennial)
                .setMessage(getString(R.string.delete_confirmation_perennial_placement, placement.name))
                .setPositiveButton(R.string.delete) { _, _ ->
                    lifecycleScope.launch {
                        // Supprimer uniquement le placement, pas la plante vivace elle-même
                        viewModel.deletePlantPlacement(placement.id)
                        refreshPlacements()
                        dialog.dismiss()
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        // Obtenir la référence à la plante vivace complète de manière asynchrone
        lifecycleScope.launch {
            try {
                val perennialDao = gardenDatabase.perennialDao()
                val db = gardenDatabase
                val perennial = perennialDao.getPerennialById(perennialId).first()
                
                if (perennial != null) {
                    // Récupérer les activités pour cette plante vivace
                    val activityDao = db.activityPlantAssociationDao()
                    val activityRepo = ActivityPlantAssociationRepository(activityDao)
                    val activities = activityRepo.getActivitiesForPerennial(perennialId).first()
                    
                    // Chercher la date de plantation (première activité de type PLANTING)
                    val plantingActivity = activities.find { it.typeKey == ActivityType.PLANTING.storageKey }
                    
                    // Afficher la date de plantation si trouvée
                    if (plantingActivity != null) {
                        plantDateTextView.text = getString(R.string.planting_date_colon, 
                            DateUtils.formatDateMedium(plantingActivity.date))
                        plantDateTextView.visibility = View.VISIBLE
                    }
                    
                    // Configurer le bouton d'historique
                    historyButton.setOnClickListener {
                        showPlantHistory(perennial.id, perennial.name)
                    }
                    
                    // Configurer le bouton de statistiques
                    statsButton.setOnClickListener {
                        val fragment = PlantStatisticsFragment.newInstanceForPerennial(perennial)
                        requireActivity().supportFragmentManager.beginTransaction()
                            .replace(R.id.fragmentContainer, fragment)
                            .addToBackStack(null)
                            .commit()
                    }
                    
                    // Configurer le bouton d'édition
                    editButton.setOnClickListener {
                        val perennialDialog = PerennialFormDialog(
                            context = requireContext(),
                            lifecycleOwner = viewLifecycleOwner,
                            existingPerennial = perennial,
                            settingsManager = settingsManager,
                            onPerennialCreated = { updatedPerennialPair ->
                                lifecycleScope.launch {
                                    try {
                                        // Extraire la plante vivace mise à jour de la paire
                                        val updatedPerennial = updatedPerennialPair.first
                                        // La chaîne représente le chemin de photo original
                                        val originalPhotoPath = updatedPerennialPair.second
                                        
                                        // Mettre à jour la plante vivace dans la base de données
                                        val dao = gardenDatabase.perennialDao()
                                        dao.updatePerennial(updatedPerennial)
                                        
                                        // Mettre à jour le nom du placement si nécessaire
                                        if (updatedPerennial.name != perennial.name || 
                                            updatedPerennial.variety != perennial.variety) {
                                            
                                            // Construire le nouveau nom
                                            val newName = if (updatedPerennial.variety != null) {
                                                "${updatedPerennial.name} (${updatedPerennial.variety})"
                                            } else {
                                                updatedPerennial.name
                                            }
                                            
                                            // Mettre à jour le placement
                                            val updatedPlacement = placement.copy(name = newName)
                                            viewModel.updatePlantPlacement(updatedPlacement)
                                        }
                                        
                                        // Rafraîchir les placements
                                        refreshPlacements()
                                    } catch (e: Exception) {
                                        android.util.Log.e("GardenPlanFragment", "Erreur lors de la mise à jour: ${e.message}", e)
                                    }
                                }
                            }
                        )
                        perennialDialog.show()
                    }
                } else {
                    // Plante supprimée du catalogue : seuls les boutons qui ont besoin
                    // de sa fiche sont désactivés, le retrait du plan reste possible
                    historyButton.isEnabled = false
                    statsButton.isEnabled = false
                    editButton.isEnabled = false
                }
            } catch (e: Exception) {
                android.util.Log.e("GardenPlanFragment", "Erreur lors de la récupération de la plante: ${e.message}", e)
                historyButton.isEnabled = false
                statsButton.isEnabled = false
                editButton.isEnabled = false
            }
        }
        
        dialog.show()
    }
    
    /**
     * Affiche l'historique d'une plante vivace dans le fragment PlantHistoryFragment
     */
    private fun showPlantHistory(perennialId: Int, perennialName: String) {
        val fragment = PlantHistoryFragment.newInstanceForPerennial(perennialId, perennialName)
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }
    
    

    private fun showManagePlansDialog() {
        val dialogView =
            LayoutInflater.from(requireContext()).inflate(R.layout.dialog_manage_plans, null)
        val recyclerView =
            dialogView.findViewById<RecyclerView>(R.id.recycler_plans)
        val addButton =
            dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.button_add_plan)

        recyclerView.layoutManager =
            LinearLayoutManager(requireContext())
        val adapter = PlanAdapter()
        recyclerView.adapter = adapter

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .setTitle(R.string.manage_plans)
            .setNegativeButton(R.string.close, null)
            .create()

        // Observe plans
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.allPlans.collect { plans ->
                adapter.setPlans(plans)
            }
        }

        // Configure add button
        addButton.setOnClickListener {
            showAddPlanDialog()
        }

        dialog.show()
    }

    private fun showAddPlanDialog() {
        val dialogView =
            LayoutInflater.from(requireContext()).inflate(R.layout.dialog_garden_plan, null)
        val nameInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_name)
        val widthInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_width)
        val heightInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_height)
        val gridSizeInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_grid_size)
        val isDefaultSwitch =
            dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switch_default)

        // Default values
        nameInput.setText(getString(R.string.default_garden_name))
        widthInput.setText(getString(R.string.default_plan_width))
        heightInput.setText(getString(R.string.default_plan_height))
        gridSizeInput.setText(getString(R.string.default_grid_size))

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.add_new_plan)
            .setView(dialogView)
            .setPositiveButton(R.string.save) { _, _ ->
                val name = nameInput.text.toString().takeIf { it.isNotEmpty() } ?:
                getString(R.string.default_garden_name)
                val width = widthInput.text.toString().toIntOrNull() ?: getString(R.string.default_plan_width).toInt()
                val height = heightInput.text.toString().toIntOrNull() ?: getString(R.string.default_plan_height).toInt()
                val gridSize = gridSizeInput.text.toString().toIntOrNull() ?: getString(R.string.default_grid_size).toInt()
                val isDefault = isDefaultSwitch.isChecked

                lifecycleScope.launch {
                    val planId = viewModel.createNewPlan(name, width, height, gridSize)
                    if (isDefault) {
                        viewModel.setDefaultPlan(planId)
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Adaptateur pour la liste déroulante des plans
    private inner class GardenPlanAdapter :
        ArrayAdapter<GardenPlan>(requireContext(), R.layout.item_garden_plan, mutableListOf())
    {
        private val items = mutableListOf<GardenPlan>()

        fun setPlans(plans: List<GardenPlan>) {
            // Calculate the difference between old and new lists
            val diffCallback = object : DiffUtil.Callback() {
                override fun getOldListSize(): Int = items.size
                override fun getNewListSize(): Int = plans.size

                override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    return items[oldItemPosition].id == plans[newItemPosition].id
                }

                override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                    return items[oldItemPosition] == plans[newItemPosition]
                }
            }

            val diffResult = DiffUtil.calculateDiff(diffCallback)

            // Update data
            items.clear()
            items.addAll(plans)
            clear()
            addAll(plans)

            // Notify adapter with calculated diff
            diffResult.dispatchUpdatesTo(object : ListUpdateCallback {
                override fun onInserted(position: Int, count: Int) {
                    notifyDataSetChanged() // ArrayAdapter doesn't support granular updates well
                }

                override fun onRemoved(position: Int, count: Int) {
                    notifyDataSetChanged() // ArrayAdapter doesn't support granular updates well
                }

                override fun onMoved(fromPosition: Int, toPosition: Int) {
                    notifyDataSetChanged() // ArrayAdapter doesn't support granular updates well
                }

                override fun onChanged(position: Int, count: Int, payload: Any?) {
                    notifyDataSetChanged() // ArrayAdapter doesn't support granular updates well
                }
            })
        }

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            return createItemView(position, convertView ?:
            LayoutInflater.from(context).inflate(R.layout.item_garden_plan, parent, false))
        }

        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup):
                View {
            return createItemView(position, convertView ?:
            LayoutInflater.from(context).inflate(R.layout.item_garden_plan, parent, false))
        }

        private fun createItemView(position: Int, view: View): View {
            val plan = getItem(position) ?: return view

            val nameTextView = view.findViewById<TextView>(R.id.text_plan_name)
            val dimensionsTextView = view.findViewById<TextView>(R.id.text_plan_dimensions)

            nameTextView.text = if (plan.isDefault) "${plan.name} ★" else plan.name
            dimensionsTextView.text = getString(R.string.dimensions_format, plan.widthCm,
                plan.heightCm)

            return view
        }
    }

    // Adaptateur pour la liste des plans dans le gestionnaire
    private inner class PlanAdapter :
        androidx.recyclerview.widget.ListAdapter<GardenPlan, PlanAdapter.PlanViewHolder>(PlanDiffCallback()) {

        fun setPlans(plans: List<GardenPlan>) {
            submitList(plans)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlanViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_manage_plan, parent, false)
            return PlanViewHolder(view)
        }

        override fun onBindViewHolder(holder: PlanViewHolder, position: Int) {
            holder.bind(getItem(position))
        }

        inner class PlanViewHolder(itemView: View) :
            RecyclerView.ViewHolder(itemView) {
            private val nameTextView: TextView = itemView.findViewById(R.id.text_plan_name)
            private val dimensionsTextView: TextView =
                itemView.findViewById(R.id.text_plan_dimensions)
            private val defaultChip: com.google.android.material.chip.Chip =
                itemView.findViewById(R.id.chip_default)
            private val editButton: com.google.android.material.button.MaterialButton =
                itemView.findViewById(R.id.button_edit)
            private val duplicateButton: com.google.android.material.button.MaterialButton =
                itemView.findViewById(R.id.button_duplicate)
            private val deleteButton: com.google.android.material.button.MaterialButton =
                itemView.findViewById(R.id.button_delete)
            private val setDefaultButton: com.google.android.material.button.MaterialButton =
                itemView.findViewById(R.id.button_set_default)

            fun bind(plan: GardenPlan) {
                nameTextView.text = plan.name
                dimensionsTextView.text = getString(R.string.dimensions_format, plan.widthCm,
                    plan.heightCm)

                defaultChip.isVisible = plan.isDefault
                setDefaultButton.isVisible = !plan.isDefault

                editButton.setOnClickListener {
                    showEditPlanDialog(plan)
                }

                duplicateButton.setOnClickListener {
                    showDuplicatePlanDialog(plan)
                }

                deleteButton.setOnClickListener {
                    showDeletePlanDialog(plan)
                }

                setDefaultButton.setOnClickListener {
                    lifecycleScope.launch {
                        viewModel.setDefaultPlan(plan.id)
                    }
                }
            }
        }
    }

    private fun showEditPlanDialog(plan: GardenPlan) {
        val dialogView =
            LayoutInflater.from(requireContext()).inflate(R.layout.dialog_garden_plan, null)
        val nameInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_name)
        val widthInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_width)
        val heightInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_height)
        val gridSizeInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_grid_size)
        val isDefaultSwitch =
            dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switch_default)

        // Prefill with existing values
        nameInput.setText(plan.name)
        widthInput.setText(String.format(Locale.getDefault(), "%d", plan.widthCm))
        heightInput.setText(String.format(Locale.getDefault(), "%d", plan.heightCm))
        gridSizeInput.setText(String.format(Locale.getDefault(), "%d", plan.gridSizeCm))
        isDefaultSwitch.isChecked = plan.isDefault
        isDefaultSwitch.isEnabled = !plan.isDefault // Disable if it's already the default plan

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.edit_plan)
            .setView(dialogView)
            .setPositiveButton(R.string.save) { _, _ ->
                val name = nameInput.text.toString().takeIf { it.isNotEmpty() } ?: plan.name
                val width = widthInput.text.toString().toIntOrNull() ?: plan.widthCm
                val height = heightInput.text.toString().toIntOrNull() ?: plan.heightCm
                val gridSize = gridSizeInput.text.toString().toIntOrNull() ?: plan.gridSizeCm

                lifecycleScope.launch {
                    viewModel.updatePlan(
                        plan.copy(
                            name = name,
                            widthCm = width,
                            heightCm = height,
                            gridSizeCm = gridSize
                        )
                    )

                    if (isDefaultSwitch.isChecked && !plan.isDefault) {
                        viewModel.setDefaultPlan(plan.id)
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDuplicatePlanDialog(plan: GardenPlan) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(
            R.layout.dialog_duplicate_plan, null
        )
        val nameInput =
            dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_name)

        // Suggest a name based on the existing plan
        nameInput.setText(getString(R.string.copy_of_format, plan.name))

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.duplicate_plan)
            .setView(dialogView)
            .setPositiveButton(R.string.duplicate) { _, _ ->
                val newName = nameInput.text.toString().takeIf { it.isNotEmpty() }
                    ?: getString(R.string.copy_of_format, plan.name)

                lifecycleScope.launch {
                    val newPlanId = viewModel.duplicatePlan(plan.id, newName)
                    viewModel.selectPlan(newPlanId)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeletePlanDialog(plan: GardenPlan) {
        // Prevent deletion if there's only one plan
        if (viewModel.allPlans.value.size <= 1) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.cannot_delete_plan)
                .setMessage(R.string.last_plan_message)
                .setPositiveButton(R.string.ok, null)
                .show()
            return
        }

        // Deletion confirmation
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_plan)
            .setMessage(getString(R.string.delete_plan_confirmation, plan.name))
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    viewModel.deletePlan(plan.id)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * Shows the help dialog for garden plan usage if it hasn't been shown before
     * or if the user hasn't checked "don't show again"
     */
    private fun showHelpDialogIfNeeded() {
        val settingsManager = settingsManager

        // Check if user has already viewed the help dialog
        lifecycleScope.launch {
            val showHelpDialog = settingsManager.shouldShowGardenPlanHelp.first()

            if (showHelpDialog) {
                showHelpDialog()
            }
        }
    }

    /**
     * Shows the garden plan help dialog
     */
    /**
     * Affiche un dialogue permettant de modifier les propriétés d'un chemin
     */
    private fun showPathDetailsDialog(placement: PlantPlacement) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_path, null)
        
        // Récupérer les références aux vues
        val widthInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_width)
        val lengthInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_length)
        val rotationInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.edit_rotation)
        
        // Remplir avec les valeurs existantes
        widthInput.setText(String.format(Locale.getDefault(), "%d", placement.widthCm))
        lengthInput.setText(String.format(Locale.getDefault(), "%d", placement.heightCm))
        rotationInput.setText(String.format(Locale.getDefault(), "%.1f", placement.rotationDegrees))
        
        // Utiliser la couleur existante ou la couleur par défaut
        val selectedColor = placement.color ?: requireContext().getColor(R.color.plot_default_color)
        
        // Supprimer les boutons Cancel et Save du layout (ils seront remplacés par ceux du AlertDialog)
        val saveButton = dialogView.findViewById<android.widget.Button>(R.id.btn_save)
        val cancelButton = dialogView.findViewById<android.widget.Button>(R.id.btn_cancel)
        saveButton.visibility = View.GONE
        cancelButton.visibility = View.GONE
        
        // Créer le dialogue
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.edit_path)
            .setView(dialogView)
            .setPositiveButton(R.string.save) { _, _ ->
                // Récupérer les valeurs modifiées
                val name = placement.name
                val width = widthInput.text.toString().toIntOrNull() ?: placement.widthCm
                val length = lengthInput.text.toString().toIntOrNull() ?: placement.heightCm
                val rotation = rotationInput.text.toString().toFloatOrNull() ?: placement.rotationDegrees
                
                // Utiliser la texture par défaut et la couleur existante
                val newTextureType = PathTexture.CONCRETE.storageKey
                
                // Mettre à jour le chemin
                lifecycleScope.launch {
                    android.util.Log.d("GardenPlanFragment", "Mise à jour du chemin: id=${placement.id}, nom=$name, nouvelle texture=$newTextureType")
                    
                    val updatedPlacement = placement.copy(
                        name = name,
                        widthCm = width,
                        heightCm = length,
                        rotationDegrees = rotation,
                        pathTexture = newTextureType,
                        color = selectedColor
                    )
                    
                    // Mettre à jour le placement
                    viewModel.updatePlantPlacement(updatedPlacement)
                    
                    // Rafraîchir l'affichage sans réinitialiser le zoom
                    binding.gardenPlanView.invalidate()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.delete) { _, _ ->
                // Confirmation de suppression
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.delete_path)
                    .setMessage(getString(R.string.delete_confirmation_path, placement.name))
                    .setPositiveButton(R.string.delete) { _, _ ->
                        lifecycleScope.launch {
                            viewModel.deletePlantPlacement(placement.id)
                            // Rafraîchir les placements sans réinitialiser le zoom
                            binding.gardenPlanView.invalidate()
                        }
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
            .show()
    }
    
    private fun showHelpDialog() {
        val settingsManager = settingsManager
        val dialogView = layoutInflater.inflate(R.layout.dialog_garden_plan_help, null)
        val dontShowAgainCheckbox = dialogView.findViewById<CheckBox>(R.id.checkbox_dont_show_again)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .setPositiveButton(R.string.ok) { _, _ ->
                if (dontShowAgainCheckbox.isChecked) {
                    // Save user preference to not show again
                    lifecycleScope.launch {
                        settingsManager.setShouldShowGardenPlanHelp(false)
                    }
                }
            }
            .create()

        dialog.show()
    }

    // DiffUtil callback for GardenPlan items
    private class PlanDiffCallback : DiffUtil.ItemCallback<GardenPlan>() {
        override fun areItemsTheSame(oldItem: GardenPlan, newItem: GardenPlan): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: GardenPlan, newItem: GardenPlan): Boolean {
            return oldItem == newItem
        }
    }
}