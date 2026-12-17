package com.hortusapp.hortuslogbook

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import javax.inject.Inject


@AndroidEntryPoint
class SelectiveBackupDialog : DialogFragment() {
    @Inject lateinit var gardenDatabase: GardenDatabase
    
    private lateinit var categoriesContainer: LinearLayout
    private lateinit var btnSelectAll: Button
    private lateinit var btnDeselectAll: Button
    private lateinit var btnExport: Button
    private lateinit var btnCancel: Button
    private lateinit var tvDependenciesWarning: TextView
    private lateinit var tvNoDataWarning: TextView
    
    private val selectedCategories = mutableSetOf<BackupDataCategory>()
    private val categoryViews = mutableMapOf<BackupDataCategory, View>()
    private val categoryCheckboxes = mutableMapOf<BackupDataCategory, CheckBox>()
    private val categoryCounts = mutableMapOf<BackupDataCategory, Int>()
    
    private var onExportListener: ((Set<BackupDataCategory>) -> Unit)? = null
    
    companion object {
        fun newInstance(onExport: (Set<BackupDataCategory>) -> Unit): SelectiveBackupDialog {
            return SelectiveBackupDialog().apply {
                onExportListener = onExport
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.dialog_selective_backup, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        initViews(view)
        setupClickListeners()
        loadCategoryCounts()
        setupCategories()
        
        // Par défaut, tout est sélectionné
        selectedCategories.addAll(BackupDataCategory.entries)
        updateCategoriesDisplay()
    }

    private fun initViews(view: View) {
        categoriesContainer = view.findViewById(R.id.categoriesContainer)
        btnSelectAll = view.findViewById(R.id.btnSelectAll)
        btnDeselectAll = view.findViewById(R.id.btnDeselectAll)
        btnExport = view.findViewById(R.id.btnExport)
        btnCancel = view.findViewById(R.id.btnCancel)
        tvDependenciesWarning = view.findViewById(R.id.tvDependenciesWarning)
        tvNoDataWarning = view.findViewById(R.id.tvNoDataWarning)
    }

    private fun setupClickListeners() {
        btnSelectAll.setOnClickListener {
            selectedCategories.addAll(BackupDataCategory.entries)
            updateCategoriesDisplay()
            updateWarnings()
        }
        
        btnDeselectAll.setOnClickListener {
            selectedCategories.clear()
            updateCategoriesDisplay()
            updateWarnings()
        }
        
        btnExport.setOnClickListener {
            val finalSelection = resolveDependencies(selectedCategories)
            onExportListener?.invoke(finalSelection)
            dismiss()
        }
        
        btnCancel.setOnClickListener {
            dismiss()
        }
    }

    private fun loadCategoryCounts() {
        lifecycleScope.launch {
            val database = gardenDatabase
            
            try {
                categoryCounts[BackupDataCategory.ACTIVITIES] = 
                    database.gardenActivityDao().getAllActivities().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                
                categoryCounts[BackupDataCategory.SEEDS] = 
                    database.seedDao().getAllSeeds().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                
                categoryCounts[BackupDataCategory.PERENNIALS] = 
                    database.perennialDao().getAllPerennials().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                
                categoryCounts[BackupDataCategory.NOTES] = 
                    database.noteDao().getAllNotes().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                
                categoryCounts[BackupDataCategory.GARDEN_PLANS] = 
                    database.gardenPlanDao().getAllGardenPlans().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                
                categoryCounts[BackupDataCategory.GARDEN_PLOTS] = 
                    database.gardenPlotDao().getAllPlots().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                
                categoryCounts[BackupDataCategory.PLANT_PLACEMENTS] = 
                    database.plantPlacementDao().getAllPlacements().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                
                // Pour les associations, combiner les deux types
                val seedAssociations = database.activityPlantAssociationDao()
                    .getAllActivitySeedAssociations().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                val perennialAssociations = database.activityPlantAssociationDao()
                    .getAllActivityPerennialAssociations().let { flow ->
                        runCatching { flow.first().size }.getOrElse { 0 }
                    }
                categoryCounts[BackupDataCategory.ASSOCIATIONS] = seedAssociations + perennialAssociations

                categoryCounts[BackupDataCategory.PLANT_PROBLEMS] =
                    runCatching { database.plantProblemDao().getAllProblems().first().size }.getOrElse { 0 }
                
                // Mettre à jour l'affichage sur le thread principal
                updateCategoriesDisplay()
                
            } catch (e: Exception) {
                // En cas d'erreur, utiliser des valeurs par défaut
                BackupDataCategory.entries.forEach { category ->
                    if (category !in categoryCounts) {
                        categoryCounts[category] = 0
                    }
                }
                updateCategoriesDisplay()
            }
        }
    }

    private fun setupCategories() {
        BackupDataCategory.entries.forEach { category ->
            val categoryView = createCategoryView(category)
            categoryViews[category] = categoryView
            categoriesContainer.addView(categoryView)
        }
    }

    private fun createCategoryView(category: BackupDataCategory): View {
        val inflater = layoutInflater
        val view = inflater.inflate(R.layout.item_backup_category, categoriesContainer, false)
        
        val checkbox = view.findViewById<CheckBox>(R.id.checkboxCategory)
        val categoryName = view.findViewById<TextView>(R.id.tvCategoryName)
        val itemCount = view.findViewById<TextView>(R.id.tvItemCount)
        
        categoryCheckboxes[category] = checkbox
        
        categoryName.text = category.getDisplayName(requireContext())
        updateItemCount(category, itemCount)
        
        view.setOnClickListener {
            toggleCategory(category)
        }
        
        return view
    }

    private fun updateItemCount(category: BackupDataCategory, textView: TextView) {
        val count = categoryCounts[category] ?: 0
        textView.text = getString(R.string.backup_count_format, "", count)
    }

    private fun toggleCategory(category: BackupDataCategory) {
        if (category in selectedCategories) {
            selectedCategories.remove(category)
        } else {
            selectedCategories.add(category)
        }
        updateCategoriesDisplay()
        updateWarnings()
    }

    private fun updateCategoriesDisplay() {
        categoryCheckboxes.forEach { (category, checkbox) ->
            checkbox.isChecked = category in selectedCategories
        }
        
        // Mettre à jour les compteurs si ils sont disponibles
        categoryViews.forEach { (category, view) ->
            val itemCount = view.findViewById<TextView>(R.id.tvItemCount)
            updateItemCount(category, itemCount)
        }
    }

    private fun updateWarnings() {
        val finalSelection = resolveDependencies(selectedCategories)
        val hasDependencyChanges = finalSelection != selectedCategories
        
        tvDependenciesWarning.visibility = if (hasDependencyChanges) View.VISIBLE else View.GONE
        
        val hasEmptyCategories = selectedCategories.any { (categoryCounts[it] ?: 0) == 0 }
        tvNoDataWarning.visibility = if (hasEmptyCategories) View.VISIBLE else View.GONE
    }

    private fun resolveDependencies(categories: Set<BackupDataCategory>): Set<BackupDataCategory> {
        val result = categories.toMutableSet()
        
        categories.forEach { category ->
            val dependencies = BackupDataCategory.getDependencies(category)
            result.addAll(dependencies)
        }
        
        return result
    }
    
}