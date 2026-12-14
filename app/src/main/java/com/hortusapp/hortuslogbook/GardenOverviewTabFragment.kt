package com.hortusapp.hortuslogbook

import dagger.hilt.android.AndroidEntryPoint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import java.util.Locale
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hortusapp.hortuslogbook.databinding.FragmentGardenOverviewTabBinding
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import kotlinx.coroutines.launch

/**
 * Fragment pour l'onglet "Vue d'ensemble du jardin"
 */
@AndroidEntryPoint
class GardenOverviewTabFragment : Fragment() {

    private var _binding: FragmentGardenOverviewTabBinding? = null
    private val binding get() = _binding!!

    // ViewModel partagé avec le fragment parent
    private val statisticsViewModel: GeneralStatisticsViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGardenOverviewTabBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        observeStatistics()
    }

    private fun observeStatistics() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                statisticsViewModel.statistics.collect { statistics ->
                    val selectedYear = statisticsViewModel.uiState.value.selectedYear
                    if (statistics != null) {
                        updateUI(statistics.gardenOverview, statistics.trends, selectedYear)
                        binding.contentScrollView.isVisible = true
                        binding.emptyStateText.isVisible = false
                    } else {
                        binding.contentScrollView.isVisible = false
                        binding.emptyStateText.isVisible = true
                    }
                }
            }
        }
    }

    private fun updateUI(overview: GardenOverviewStats, trends: GardenTrends, selectedYear: Int?) {
        // Métriques principales
        binding.totalAreaValue.text = overview.formatTotalArea(requireContext())
        binding.totalPlantsValue.text = String.format(Locale.getDefault(), "%d", overview.totalPlants)
        binding.biodiversityValue.text = overview.formatBiodiversity(requireContext())
        binding.annualProductionValue.text = overview.formatProduction(requireContext())
        binding.yieldPerM2Value.text = overview.formatYieldPerM2(requireContext())
        binding.peakMonthValue.text = overview.formatPeakMonth(requireContext())

        // Surfaces détaillées
        binding.plotsAreaValue.text = overview.formatPlotsArea(requireContext())
        binding.perennialsAreaValue.text = overview.formatPerennialsArea(requireContext())

        // Rendements par type de plante
        binding.seedsProductionValue.text = overview.formatSeedsProduction(requireContext())
        binding.perennialsProductionValue.text = overview.formatPerennialsProduction(requireContext())
        binding.seedsYieldValue.text = overview.formatSeedsYield(requireContext())
        binding.perennialsYieldValue.text = overview.formatPerennialsYield(requireContext())

        // Badges N vs N-1
        updateComparisonBadges(trends, selectedYear)

        // Distribution séparée par annuelles et vivaces
        updateSeparatedPlantDistribution(overview.annualPlantsDistribution, overview.perennialPlantsDistribution)

        // Distribution des récoltes par catégorie (remplace la distribution par type)
        updateHarvestCategoryDistribution(overview.harvestCategoryDistribution)
    }

    /**
     * Affiche les badges de comparaison N vs N−1 sous la production et la biodiversité.
     * Masqués si aucune année spécifique n'est sélectionnée ou si N−1 n'a pas de données.
     */
    private fun updateComparisonBadges(trends: GardenTrends, selectedYear: Int?) {
        val positiveColor = ContextCompat.getColor(requireContext(), R.color.seed_color)
        val negativeColor = ContextCompat.getColor(requireContext(), R.color.harvest_color)

        if (selectedYear == null) {
            binding.annualProductionBadge.isVisible = false
            binding.biodiversityBadge.isVisible = false
            return
        }

        val previousYear = selectedYear - 1

        // Badge production
        val currentProd = trends.yearlyProduction[selectedYear]
        val prevProd = trends.yearlyProduction[previousYear]
        val prodBadge = if (currentProd != null) formatYearComparison(currentProd, prevProd) else null
        if (prodBadge != null) {
            binding.annualProductionBadge.text =
                getString(R.string.year_comparison_badge, prodBadge, previousYear)
            binding.annualProductionBadge.setTextColor(
                if (prodBadge.startsWith("+")) positiveColor else negativeColor
            )
            binding.annualProductionBadge.isVisible = true
        } else {
            binding.annualProductionBadge.isVisible = false
        }

        // Badge biodiversité
        val currentBio = trends.diversityEvolution[selectedYear]?.toFloat()
        val prevBio = trends.diversityEvolution[previousYear]?.toFloat()
        val bioBadge = if (currentBio != null) formatYearComparison(currentBio, prevBio) else null
        if (bioBadge != null) {
            binding.biodiversityBadge.text =
                getString(R.string.year_comparison_badge, bioBadge, previousYear)
            binding.biodiversityBadge.setTextColor(
                if (bioBadge.startsWith("+")) positiveColor else negativeColor
            )
            binding.biodiversityBadge.isVisible = true
        } else {
            binding.biodiversityBadge.isVisible = false
        }
    }

    private fun updateSeparatedPlantDistribution(annualDistribution: Map<String, Int>, perennialDistribution: Map<String, Int>) {
        binding.categoryDistributionContainer.removeAllViews()
        
        val totalAnnuals = annualDistribution.values.sum()
        val totalPerennials = perennialDistribution.values.sum()
        
        if (totalAnnuals == 0 && totalPerennials == 0) {
            binding.categoryDistributionCard.isVisible = false
            return
        }
        
        binding.categoryDistributionCard.isVisible = true
        
        // Section Plantes Annuelles
        if (totalAnnuals > 0) {
            addSectionHeader(getString(R.string.annual_plants_section))
            
            annualDistribution.entries.sortedByDescending { it.value }.forEach { (categoryKey, count) ->
                val categoryView = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_category_distribution, binding.categoryDistributionContainer, false)
                
                val categoryName = categoryView.findViewById<android.widget.TextView>(R.id.categoryName)
                val categoryCount = categoryView.findViewById<android.widget.TextView>(R.id.categoryCount)
                val categoryPercentage = categoryView.findViewById<android.widget.TextView>(R.id.categoryPercentage)
                val categoryProgressBar = categoryView.findViewById<com.google.android.material.progressindicator.LinearProgressIndicator>(R.id.categoryProgressBar)
                
                // Obtenir le nom localisé de la catégorie
                val localizedName = try {
                    val category = com.hortusapp.hortuslogbook.constants.ProductCategory.fromStorageKey(categoryKey)
                    category.toLocalizedString(requireContext())
                } catch (e: Exception) {
                    categoryKey
                }
                
                categoryName.text = localizedName
                categoryCount.text = String.format(Locale.getDefault(), "%d", count)
                
                val percentage = (count.toFloat() / totalAnnuals * 100).toInt()
                categoryPercentage.text = getString(R.string.percentage_format, percentage.toFloat())
                categoryProgressBar.progress = percentage
                
                binding.categoryDistributionContainer.addView(categoryView)
            }
        }
        
        // Section Plantes Vivaces
        if (totalPerennials > 0) {
            addSectionHeader(getString(R.string.perennial_plants_section))
            
            perennialDistribution.entries.sortedByDescending { it.value }.forEach { (typeKey, count) ->
                val typeView = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_category_distribution, binding.categoryDistributionContainer, false)
                
                val typeName = typeView.findViewById<android.widget.TextView>(R.id.categoryName)
                val typeCount = typeView.findViewById<android.widget.TextView>(R.id.categoryCount)
                val typePercentage = typeView.findViewById<android.widget.TextView>(R.id.categoryPercentage)
                val typeProgressBar = typeView.findViewById<com.google.android.material.progressindicator.LinearProgressIndicator>(R.id.categoryProgressBar)
                
                // Obtenir le nom localisé du type
                val localizedName = try {
                    val plantType = com.hortusapp.hortuslogbook.constants.PlantType.fromStorageKey(typeKey)
                    plantType.toLocalizedString(requireContext())
                } catch (e: Exception) {
                    typeKey
                }
                
                typeName.text = localizedName
                typeCount.text = String.format(Locale.getDefault(), "%d", count)
                
                val percentage = (count.toFloat() / totalPerennials * 100).toInt()
                typePercentage.text = getString(R.string.percentage_format, percentage.toFloat())
                typeProgressBar.progress = percentage
                
                binding.categoryDistributionContainer.addView(typeView)
            }
        }
    }
    
    private fun addSectionHeader(title: String) {
        val headerView = LayoutInflater.from(requireContext())
            .inflate(android.R.layout.simple_list_item_1, binding.categoryDistributionContainer, false)
        val textView = headerView.findViewById<android.widget.TextView>(android.R.id.text1)
        textView.text = title
        textView.setTextColor(requireContext().getColor(R.color.on_surface))
        textView.setTypeface(null, android.graphics.Typeface.BOLD)
        textView.setPadding(16, 24, 16, 8)
        
        binding.categoryDistributionContainer.addView(headerView)
    }

    private fun updateHarvestCategoryDistribution(distribution: Map<String, Float>) {
        if (distribution.isEmpty()) {
            binding.plantTypeDistributionCard.isVisible = false
            return
        }
        
        binding.plantTypeDistributionCard.isVisible = true
        
        // Si suffisamment de données, afficher le diagramme circulaire
        if (distribution.size >= 2 && distribution.values.sum() > 0) {
            setupPieChart(distribution)
            binding.harvestPieChart.isVisible = true
            binding.harvestLegendContainer.isVisible = true
            binding.plantTypeDistributionContainer.isVisible = false
        } else {
            // Sinon afficher en liste
            setupListView(distribution)
            binding.harvestPieChart.isVisible = false
            binding.harvestLegendContainer.isVisible = false
            binding.plantTypeDistributionContainer.isVisible = true
        }
    }
    
    private fun setupPieChart(distribution: Map<String, Float>) {
        // Préparer les données
        val entries = mutableListOf<PieEntry>()
        val colors = mutableListOf<Int>()
        
        distribution.entries.sortedByDescending { it.value }.forEach { (categoryKey, percentage) ->
            val localizedName = try {
                val harvestCategory = com.hortusapp.hortuslogbook.constants.HarvestCategory.fromStorageKey(categoryKey)
                harvestCategory.toLocalizedString(requireContext())
            } catch (e: Exception) {
                categoryKey
            }
            
            entries.add(PieEntry(percentage, localizedName))
            colors.add(getColorForCategory(categoryKey))
        }
        
        // Configurer le dataset
        val dataSet = PieDataSet(entries, "").apply {
            setColors(colors)
            valueTextSize = 12f
            valueTextColor = android.graphics.Color.WHITE
            valueFormatter = PercentFormatter()
        }
        
        // Configurer le diagramme
        binding.harvestPieChart.apply {
            data = PieData(dataSet)
            description.isEnabled = false
            legend.isEnabled = false
            setUsePercentValues(true)
            setDrawEntryLabels(false)
            holeRadius = 40f
            transparentCircleRadius = 45f
            setHoleColor(android.graphics.Color.TRANSPARENT)
            animateY(800)
            invalidate()
        }
        
        // Créer la légende personnalisée
        setupLegend(distribution)
    }
    
    private fun setupLegend(distribution: Map<String, Float>) {
        binding.harvestLegendContainer.removeAllViews()
        
        distribution.entries.sortedByDescending { it.value }.forEach { (categoryKey, percentage) ->
            val legendView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_harvest_legend, binding.harvestLegendContainer, false)
            
            val colorIndicator = legendView.findViewById<View>(R.id.colorIndicator)
            val categoryName = legendView.findViewById<android.widget.TextView>(R.id.categoryName)
            val categoryPercentage = legendView.findViewById<android.widget.TextView>(R.id.categoryPercentage)
            
            val localizedName = try {
                val harvestCategory = com.hortusapp.hortuslogbook.constants.HarvestCategory.fromStorageKey(categoryKey)
                harvestCategory.toLocalizedString(requireContext())
            } catch (e: Exception) {
                categoryKey
            }
            
            colorIndicator.backgroundTintList = android.content.res.ColorStateList.valueOf(getColorForCategory(categoryKey))
            categoryName.text = localizedName
            categoryPercentage.text = getString(R.string.percentage_format, percentage)
            
            binding.harvestLegendContainer.addView(legendView)
        }
    }
    
    private fun setupListView(distribution: Map<String, Float>) {
        binding.plantTypeDistributionContainer.removeAllViews()
        
        distribution.entries.sortedByDescending { it.value }.forEach { (categoryKey, percentage) ->
            val categoryView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_category_distribution, binding.plantTypeDistributionContainer, false)
            
            val categoryName = categoryView.findViewById<android.widget.TextView>(R.id.categoryName)
            val categoryCount = categoryView.findViewById<android.widget.TextView>(R.id.categoryCount)
            val categoryPercentage = categoryView.findViewById<android.widget.TextView>(R.id.categoryPercentage)
            val categoryProgressBar = categoryView.findViewById<com.google.android.material.progressindicator.LinearProgressIndicator>(R.id.categoryProgressBar)
            
            val localizedName = try {
                val harvestCategory = com.hortusapp.hortuslogbook.constants.HarvestCategory.fromStorageKey(categoryKey)
                harvestCategory.toLocalizedString(requireContext())
            } catch (e: Exception) {
                categoryKey
            }
            
            categoryName.text = localizedName
            categoryCount.isVisible = false
            categoryPercentage.text = getString(R.string.percentage_format, percentage)
            categoryProgressBar.progress = percentage.toInt().coerceIn(0, 100)
            
            binding.plantTypeDistributionContainer.addView(categoryView)
        }
    }
    
    private fun getColorForCategory(categoryKey: String): Int {
        return when (categoryKey) {
            "VEGETABLE" -> 0xFF4CAF50.toInt() // Vert pour légumes
            "FRUIT" -> 0xFFFF9800.toInt()    // Orange pour fruits
            "HERB" -> 0xFF8BC34A.toInt()      // Vert clair pour aromatiques
            "OTHER" -> 0xFF9C27B0.toInt()     // Violet pour autres
            else -> 0xFF757575.toInt()        // Gris par défaut
        }
    }

    private fun updatePlantTypeDistribution(distribution: Map<String, Int>) {
        binding.plantTypeDistributionContainer.removeAllViews()
        
        val total = distribution.values.sum()
        if (total == 0) {
            binding.plantTypeDistributionCard.isVisible = false
            return
        }
        
        binding.plantTypeDistributionCard.isVisible = true
        
        distribution.entries.sortedByDescending { it.value }.forEach { (typeKey, count) ->
            val typeView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_category_distribution, binding.plantTypeDistributionContainer, false)
            
            val typeName = typeView.findViewById<android.widget.TextView>(R.id.categoryName)
            val typeCount = typeView.findViewById<android.widget.TextView>(R.id.categoryCount)
            val typePercentage = typeView.findViewById<android.widget.TextView>(R.id.categoryPercentage)
            val typeProgressBar = typeView.findViewById<com.google.android.material.progressindicator.LinearProgressIndicator>(R.id.categoryProgressBar)
            
            // Obtenir le nom localisé du type
            val localizedName = try {
                val plantType = com.hortusapp.hortuslogbook.constants.PlantType.fromStorageKey(typeKey)
                plantType.toLocalizedString(requireContext())
            } catch (e: Exception) {
                typeKey
            }
            
            typeName.text = localizedName
            typeCount.text = String.format(Locale.getDefault(), "%d", count)
            
            val percentage = (count.toFloat() / total * 100).toInt()
            typePercentage.text = getString(R.string.percentage_format, percentage.toFloat())
            typeProgressBar.progress = percentage
            
            binding.plantTypeDistributionContainer.addView(typeView)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): GardenOverviewTabFragment {
            return GardenOverviewTabFragment()
        }
    }
}