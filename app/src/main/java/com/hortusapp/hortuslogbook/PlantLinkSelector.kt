package com.hortusapp.hortuslogbook

import android.content.Context
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.hortusapp.hortuslogbook.databinding.DialogSelectNotePlantsBinding
import com.hortusapp.hortuslogbook.di.DialogEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Rattachement d'un élément (note, problème…) à des plantes et à une parcelle :
 * bouton « Plantes » (onglets Annuelles et Vivaces), bouton « Parcelle » et résumé.
 */
class PlantLinkSelector(
    private val context: Context,
    lifecycleOwner: LifecycleOwner,
    private val plantsButton: Button,
    private val plotButton: Button,
    private val summaryText: TextView,
    initialSeedIds: List<Int>,
    initialPerennialIds: List<Int>,
    initialPlotId: Int?
) {
    private val selectedSeedIds = initialSeedIds.toMutableSet()
    private val selectedPerennialIds = initialPerennialIds.toMutableSet()
    private var selectedPlotId: Int? = initialPlotId
    private var seeds: List<Seed> = emptyList()
    private var perennials: List<Perennial> = emptyList()
    private var plots: List<GardenPlot> = emptyList()

    val seedIds: List<Int> get() = selectedSeedIds.sorted()
    val perennialIds: List<Int> get() = selectedPerennialIds.sorted()
    val plotId: Int? get() = selectedPlotId

    init {
        val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, DialogEntryPoint::class.java)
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
            updateSummary()
        }
        plantsButton.setOnClickListener { selectPlants() }
        plotButton.setOnClickListener { selectPlot() }
        updateSummary()
    }

    private fun plantLabel(name: String, variety: String?) =
        variety?.takeIf { it.isNotBlank() }?.let { "$name ($it)" } ?: name

    private class PlantTab(val titleRes: Int, val items: List<Pair<Int, String>>, val checked: MutableSet<Int>)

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
                updateSummary()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun selectPlot() {
        if (plots.isEmpty()) return
        val labels = listOf(context.getString(R.string.note_link_none)) + plots.map { it.name }
        val current = plots.indexOfFirst { it.id == selectedPlotId } + 1
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.note_link_plot)
            .setSingleChoiceItems(labels.toTypedArray(), current) { dialogInterface, which ->
                selectedPlotId = if (which == 0) null else plots[which - 1].id
                updateSummary()
                dialogInterface.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun updateSummary() {
        val names = seeds.filter { it.id in selectedSeedIds }.map { plantLabel(it.name, it.variety) } +
            perennials.filter { it.id in selectedPerennialIds }.map { plantLabel(it.name, it.variety) }
        val plotName = plots.firstOrNull { it.id == selectedPlotId }?.name
        val summary = listOfNotNull(names.takeIf { it.isNotEmpty() }?.joinToString(", "), plotName).joinToString(" · ")
        summaryText.text = summary
        summaryText.isVisible = summary.isNotEmpty()
        plantsButton.isEnabled = seeds.isNotEmpty() || perennials.isNotEmpty()
        plotButton.isEnabled = plots.isNotEmpty()
    }
}
