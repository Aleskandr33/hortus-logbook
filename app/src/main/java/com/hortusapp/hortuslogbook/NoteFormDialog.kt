package com.hortusapp.hortuslogbook

import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.core.view.isVisible
import android.widget.ArrayAdapter
import com.google.android.material.tabs.TabLayout
import com.hortusapp.hortuslogbook.databinding.DialogAddNoteBinding
import com.hortusapp.hortuslogbook.databinding.DialogSelectNotePlantsBinding
import com.hortusapp.hortuslogbook.di.DialogEntryPoint
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NoteFormDialog(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val photoHandler: PhotoPermissionHandler,
    private val existingNote: Note? = null,
    private val onNoteCreated: (Pair<Note, String?>) -> Unit
) : PhotoPermissionHandler.DialogInterface {
    private lateinit var dialog: BottomSheetDialog
    private lateinit var binding: DialogAddNoteBinding
    private var currentPhotoPath: String? = null
    private var originalPhotoPath: String? = null
    private lateinit var photoManager: PhotoManager

    // Frise photo : plantes et parcelle concernées
    private val selectedSeedIds = existingNote?.seedIds.orEmpty().toMutableSet()
    private val selectedPerennialIds = existingNote?.perennialIds.orEmpty().toMutableSet()
    private var selectedPlotId: Int? = existingNote?.gardenPlotId
    private var seeds: List<Seed> = emptyList()
    private var perennials: List<Perennial> = emptyList()
    private var plots: List<GardenPlot> = emptyList()

    private val entryPoint by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, DialogEntryPoint::class.java)
    }

    fun show() {
        dialog = BottomSheetDialog(context)
        binding = DialogAddNoteBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)

        setupPhotoManager()
        setupPhotoButton()
        setupExistingData()
        setupButtons()
        setupLinks()

        dialog.show()
    }

    private fun setupPhotoManager() {
        photoManager = PhotoManager(
            context = context,
            parentBinding = binding,
            lifecycleScope = lifecycleOwner.lifecycleScope,
            onPhotoTaken = { path ->
                currentPhotoPath = path
            },
            onPhotoDeleted = {
                currentPhotoPath = null
            }
        )
    }

    private fun setupPhotoButton() {
        binding.addPhotoButton.setOnClickListener {
            photoHandler.currentDialog = this
            photoHandler.showPhotoSourceOptions("NOTE")
        }
    }

    private fun setupExistingData() {
        existingNote?.let { note ->
            binding.apply {
                titleInput.setText(note.title)
                contentInput.setText(note.content)
            }

            note.photoPath?.let { path ->
                originalPhotoPath = path
                currentPhotoPath = path
                photoManager.loadExistingPhoto(path)
            }
        }
    }

    private fun setupButtons() {
        binding.cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        binding.saveButton.setOnClickListener {
            if (validateForm()) {
                createNote()
                dialog.dismiss()
            }
        }
    }

    /** Plantes et parcelle concernées par la note (pour la frise photo). */
    private fun setupLinks() {
        lifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                seeds = entryPoint.seedRepository().getAllSeeds().first().sortedBy { it.name.lowercase() }
                perennials = entryPoint.perennialRepository().getAllPerennials().first().sortedBy { it.name.lowercase() }
                plots = entryPoint.gardenPlotDao().getAllPlots().first().sortedBy { it.name.lowercase() }
            }
            // Oublier les plantes ou la parcelle supprimées entre-temps
            selectedSeedIds.retainAll(seeds.map { it.id }.toSet())
            selectedPerennialIds.retainAll(perennials.map { it.id }.toSet())
            if (plots.none { it.id == selectedPlotId }) selectedPlotId = null
            updateLinksSummary()
        }
        binding.selectPlantsButton.setOnClickListener { selectPlants() }
        binding.selectPlotButton.setOnClickListener { selectPlot() }
    }

    private fun plantLabel(name: String, variety: String?) =
        variety?.takeIf { it.isNotBlank() }?.let { "$name ($it)" } ?: name

    /** Plantes concernées : un onglet Annuelles et un onglet Vivaces (les onglets vides sont masqués). */
    private fun selectPlants() {
        if (seeds.isEmpty() && perennials.isEmpty()) return
        // Sélection de travail, appliquée seulement sur OK
        val checkedSeeds = selectedSeedIds.toMutableSet()
        val checkedPerennials = selectedPerennialIds.toMutableSet()

        val view = DialogSelectNotePlantsBinding.inflate(LayoutInflater.from(context))
        val tabs = buildList {
            if (seeds.isNotEmpty()) add(PlantTab(R.string.select_seeds, seeds.map { it.id to plantLabel(it.name, it.variety) }, checkedSeeds))
            if (perennials.isNotEmpty()) add(PlantTab(R.string.select_perennials, perennials.map { it.id to plantLabel(it.name, it.variety) }, checkedPerennials))
        }

        fun tabTitle(tab: PlantTab): String {
            val title = context.getString(tab.titleRes)
            return if (tab.checked.isEmpty()) title else "$title (${tab.checked.size})"
        }

        fun showTab(index: Int) {
            val tab = tabs[index]
            view.plantListView.adapter = ArrayAdapter(
                context, android.R.layout.simple_list_item_multiple_choice, tab.items.map { it.second }
            )
            tab.items.forEachIndexed { i, (id, _) -> view.plantListView.setItemChecked(i, id in tab.checked) }
            view.plantListView.setOnItemClickListener { _, _, position, _ ->
                val id = tab.items[position].first
                if (view.plantListView.isItemChecked(position)) tab.checked += id else tab.checked -= id
                view.plantTypeTabs.getTabAt(index)?.text = tabTitle(tab)
            }
        }

        tabs.forEach { tab -> view.plantTypeTabs.addTab(view.plantTypeTabs.newTab().setText(tabTitle(tab))) }
        view.plantTypeTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = showTab(tab.position)
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        showTab(0)

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.note_link_plants)
            .setView(view.root)
            .setPositiveButton(R.string.ok_button) { _, _ ->
                selectedSeedIds.clear()
                selectedSeedIds += checkedSeeds
                selectedPerennialIds.clear()
                selectedPerennialIds += checkedPerennials
                updateLinksSummary()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private class PlantTab(val titleRes: Int, val items: List<Pair<Int, String>>, val checked: MutableSet<Int>)

    private fun selectPlot() {
        if (plots.isEmpty()) return
        val labels = listOf(context.getString(R.string.note_link_none)) + plots.map { it.name }
        val current = plots.indexOfFirst { it.id == selectedPlotId } + 1
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.note_link_plot)
            .setSingleChoiceItems(labels.toTypedArray(), current) { dialogInterface, which ->
                selectedPlotId = if (which == 0) null else plots[which - 1].id
                updateLinksSummary()
                dialogInterface.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun updateLinksSummary() {
        val names = seeds.filter { it.id in selectedSeedIds }.map { plantLabel(it.name, it.variety) } +
            perennials.filter { it.id in selectedPerennialIds }.map { plantLabel(it.name, it.variety) }
        val plotName = plots.firstOrNull { it.id == selectedPlotId }?.name
        val summary = listOfNotNull(names.takeIf { it.isNotEmpty() }?.joinToString(", "), plotName).joinToString(" · ")
        binding.linksSummaryText.text = summary
        binding.linksSummaryText.isVisible = summary.isNotEmpty()
        binding.selectPlantsButton.isEnabled = seeds.isNotEmpty() || perennials.isNotEmpty()
        binding.selectPlotButton.isEnabled = plots.isNotEmpty()
    }

    private fun validateForm(): Boolean {
        var isValid = true

        if (binding.titleInput.text.isNullOrEmpty()) {
            binding.titleInputLayout.error = context.getString(R.string.error_enter_title)
            isValid = false
        } else {
            binding.titleInputLayout.error = null
        }

        if (binding.contentInput.text.isNullOrEmpty()) {
            binding.contentInputLayout.error = context.getString(R.string.error_enter_content)
            isValid = false
        } else {
            binding.contentInputLayout.error = null
        }

        return isValid
    }

    private fun createNote() {
        // Partir de la note modifiée pour garder sa date (sinon elle prendrait la date du jour)
        val note = (existingNote ?: Note(title = "", content = "")).copy(
            title = binding.titleInput.text.toString(),
            content = binding.contentInput.text.toString(),
            photoPath = currentPhotoPath,
            seedIds = selectedSeedIds.sorted(),
            perennialIds = selectedPerennialIds.sorted(),
            gardenPlotId = selectedPlotId
        )
        onNoteCreated(Pair(note, originalPhotoPath))

    }

    override fun handlePictureResult(success: Boolean) {
        photoManager.updatePhotoAfterCapture(success)
    }

    override fun handleGalleryResult(uri: Uri) {
        photoManager.handleGalleryImage(uri)
    }

    fun getPhotoManager(): PhotoManager = photoManager
}