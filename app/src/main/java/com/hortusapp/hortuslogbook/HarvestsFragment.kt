package com.hortusapp.hortuslogbook

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import dagger.hilt.android.AndroidEntryPoint
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.databinding.FragmentHarvestsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@AndroidEntryPoint
class HarvestsFragment : Fragment(R.layout.fragment_harvests) {
    private var _binding: FragmentHarvestsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: GardenViewModel by activityViewModels()

    private val harvestsAdapter = HarvestsAdapter()

    // Toutes les récoltes fusionnées (toutes catégories)
    private var allHarvests: List<HarvestSummary> = emptyList()
    private var selectedCategory: HarvestCategory? = null // null = Tous

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHarvestsBinding.bind(view)

        setupRecyclerView()
        setupPieChart()
        setupCategoryFilter()
        setupYearSelector()
        setupPdfExport()
        // Les récoltes de l'année sélectionnée sont chargées par l'observateur de selectedYear
        observeData()
    }

    private fun setupRecyclerView() {
        binding.harvestsRecyclerView.apply {
            adapter = harvestsAdapter
            layoutManager = LinearLayoutManager(context)
        }
    }

    private fun setupPieChart() {
        binding.harvestPieChart.apply {
            setUsePercentValues(true)
            description.isEnabled = false
            isDrawHoleEnabled = true
            setHoleColor(Color.TRANSPARENT)
            holeRadius = 45f
            transparentCircleRadius = 50f
            setDrawEntryLabels(true)
            setEntryLabelTextSize(11f)
            setEntryLabelColor(Color.DKGRAY)
            legend.isEnabled = false
            setNoDataText("")
        }
    }

    private fun setupCategoryFilter() {
        // Une puce par catégorie de récolte, après « Tous »
        HarvestCategory.entries.forEach { category ->
            val chip = layoutInflater.inflate(
                R.layout.item_harvest_filter_chip, binding.categoryChipGroup, false
            ) as com.google.android.material.chip.Chip
            chip.id = android.view.View.generateViewId()
            chip.text = getString(category.pluralLabelRes)
            chip.tag = category
            binding.categoryChipGroup.addView(chip)
        }

        binding.categoryChipGroup.setOnCheckedStateChangeListener { group, checkedIds ->
            selectedCategory = checkedIds.firstOrNull()
                ?.let { group.findViewById<android.view.View>(it)?.tag as? HarvestCategory } // null = « Tous »
            updateFilteredList()
        }
    }

    private fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.harvestsByCategory.collect { harvests ->
                        // Fusionner toutes les catégories en une seule liste triée
                        allHarvests = harvests.values.flatten().sortedByDescending { it.total }
                        updateFilteredList()
                        updateDashboard(harvests)
                    }
                }
                launch {
                    viewModel.selectedYear.collect { year ->
                        binding.yearTextView.text = String.format(Locale.getDefault(), "%d", year)
                        viewModel.loadHarvestsForYear(year)
                    }
                }
            }
        }
    }

    private fun updateFilteredList() {
        val filtered = if (selectedCategory == null) {
            allHarvests
        } else {
            allHarvests.filter { it.category == selectedCategory }
        }

        harvestsAdapter.submitList(filtered)
        binding.harvestsRecyclerView.isVisible = filtered.isNotEmpty()
        binding.emptyState.isVisible = filtered.isEmpty()
    }

    private fun updateDashboard(harvests: Map<HarvestCategory, List<HarvestSummary>>) {
        val allItems = harvests.values.flatten()

        if (allItems.isEmpty()) {
            binding.dashboardCard.isVisible = false
            binding.emptyState.isVisible = true
            return
        }

        binding.dashboardCard.isVisible = true

        // Métriques
        val totalWeight = allItems.sumOf { it.total.toDouble() }.toFloat()
        val totalCount = allItems.sumOf { it.harvestCount }
        val topPlant = allItems.maxByOrNull { it.total }

        binding.metricTotalWeight.text = getString(R.string.weight_format_with_unit, totalWeight)
        binding.metricHarvestCount.text = totalCount.toString()
        binding.metricTopPlant.text = topPlant?.name ?: "-"

        // PieChart
        updatePieChart(harvests)
    }

    private fun updatePieChart(harvests: Map<HarvestCategory, List<HarvestSummary>>) {
        val entries = mutableListOf<PieEntry>()
        val colors = mutableListOf<Int>()
        val ctx = requireContext()

        for (category in HarvestCategory.entries) {
            val total = harvests[category]?.sumOf { it.total.toDouble() }?.toFloat() ?: 0f
            if (total > 0f) {
                entries.add(PieEntry(total, category.toLocalizedString(ctx)))
                colors.add(ContextCompat.getColor(ctx, category.colorRes))
            }
        }

        if (entries.isEmpty()) {
            binding.harvestPieChart.isVisible = false
            return
        }

        binding.harvestPieChart.isVisible = true
        val dataSet = PieDataSet(entries, "").apply {
            this.colors = colors
            sliceSpace = 2f
            valueTextSize = 12f
            valueTextColor = Color.WHITE
            valueFormatter = PercentFormatter(binding.harvestPieChart)
        }

        binding.harvestPieChart.data = PieData(dataSet)
        binding.harvestPieChart.invalidate()
    }

    private fun setupYearSelector() {
        binding.yearTextView.text = String.format(
            Locale.getDefault(), "%d", viewModel.selectedYear.value
        )

        binding.previousYearButton.setOnClickListener {
            viewModel.setSelectedYear(viewModel.selectedYear.value - 1)
        }

        binding.nextYearButton.setOnClickListener {
            viewModel.setSelectedYear(viewModel.selectedYear.value + 1)
        }
    }

    private fun setupPdfExport() {
        binding.exportPdfButton.setOnClickListener {
            exportPdf()
        }
    }

    private fun exportPdf() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val file = createPdfFile()
                PdfGenerator(requireContext()).generateHarvestingCalendar(
                    harvests = viewModel.getAllHarvestsForExport(),
                    filePath = file.absolutePath,
                    year = viewModel.selectedYear.value
                )
                openPdf(file)
            } catch (e: Exception) {
                showErrorDialog(e.message ?: getString(R.string.unknown_error))
            }
        }
    }

    private fun createPdfFile(): File {
        val fileName = getString(
            R.string.harvests_filename,
            viewModel.selectedYear.value,
            System.currentTimeMillis()
        )
        return File(requireContext().getExternalFilesDir(null), fileName).apply {
            parentFile?.mkdirs()
        }
    }

    private fun openPdf(file: File) {
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.provider",
            file
        )
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            startActivity(this)
        }
    }

    private fun showErrorDialog(message: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.error_title)
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
