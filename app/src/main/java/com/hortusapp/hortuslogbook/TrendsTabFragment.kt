package com.hortusapp.hortuslogbook

import android.graphics.Color
import android.os.Bundle
import java.util.Locale
import android.view.LayoutInflater
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.hortusapp.hortuslogbook.databinding.FragmentTrendsTabBinding
import kotlinx.coroutines.launch
import dagger.hilt.android.AndroidEntryPoint

/**
 * Fragment pour l'onglet "Tendances" des statistiques générales
 */
@AndroidEntryPoint
class TrendsTabFragment : Fragment() {

    private var _binding: FragmentTrendsTabBinding? = null
    private val binding get() = _binding!!

    // ViewModel partagé avec le fragment parent
    private val statisticsViewModel: GeneralStatisticsViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTrendsTabBinding.inflate(inflater, container, false)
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
                    updateTrendsDisplay(statistics?.trends)
                }
            }
        }
    }

    private fun updateTrendsDisplay(trends: GardenTrends?) {
        if (trends == null) {
            showEmptyState()
            return
        }

        hideEmptyState()
        updateGrowthMetrics(trends)
        updateYearlyProduction(trends)
        updateMonthlyActivity(trends)
        updateSeasonalDistribution(trends)
        updateDiversityEvolution(trends)
    }

    private fun updateGrowthMetrics(trends: GardenTrends) {
        // Taux de croissance de production
        binding.productionGrowthValue.text = trends.formatGrowthRate(requireContext())
        
        // Amélioration du rendement
        binding.yieldImprovementValue.text = trends.formatYieldImprovement(requireContext())
    }

    private fun updateYearlyProduction(trends: GardenTrends) {
        if (trends.yearlyProduction.isEmpty()) {
            binding.yearlyProductionCard.isVisible = false
            return
        }

        binding.yearlyProductionCard.isVisible = true

        if (trends.yearlyProduction.size >= 2) {
            // Utiliser le graphique pour les données multi-années
            setupYearlyProductionChart(trends.yearlyProduction)
            binding.yearlyProductionChart.isVisible = true
            binding.yearlyProductionContainer.isVisible = false
        } else {
            // Afficher sous forme de liste pour une seule année
            binding.yearlyProductionChart.isVisible = false
            binding.yearlyProductionContainer.isVisible = true
            setupYearlyProductionList(trends.yearlyProduction)
        }
    }

    private fun setupYearlyProductionChart(yearlyProduction: Map<Int, Float>) {
        val entries = yearlyProduction.entries.sortedBy { it.key }.mapIndexed { index, entry ->
            Entry(index.toFloat(), entry.value)
        }

        val dataSet = LineDataSet(entries, getString(R.string.annual_production)).apply {
            color = ContextCompat.getColor(requireContext(), R.color.seed_color)
            setCircleColor(ContextCompat.getColor(requireContext(), R.color.seed_color))
            lineWidth = 2f
            circleRadius = 4f
            setDrawValues(true)
            valueTextSize = 10f
            valueTextColor = getTextColorForTheme()
            valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    return String.format(Locale.getDefault(), "%.1f kg", value)
                }
            }
        }

        val lineData = LineData(dataSet)
        binding.yearlyProductionChart.data = lineData

        // Configuration du graphique
        binding.yearlyProductionChart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            isDragEnabled = true
            setScaleEnabled(true)
            setPinchZoom(true)
            
            // Configuration des axes
            xAxis.apply {
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        val index = value.toInt()
                        val years = yearlyProduction.keys.sorted()
                        return if (index in years.indices) years[index].toString() else ""
                    }
                }
                granularity = 1f
                setDrawGridLines(false)
                textColor = getTextColorForTheme()
            }
            
            axisLeft.apply {
                setDrawGridLines(true)
                axisMinimum = 0f
                textColor = getTextColorForTheme()
            }
            
            axisRight.isEnabled = false
            legend.isEnabled = false
            
            invalidate()
        }
    }

    private fun setupYearlyProductionList(yearlyProduction: Map<Int, Float>) {
        binding.yearlyProductionContainer.removeAllViews()
        
        yearlyProduction.entries.sortedBy { it.key }.forEach { (year, production) ->
            val itemView = LayoutInflater.from(requireContext())
                .inflate(android.R.layout.simple_list_item_2, binding.yearlyProductionContainer, false)
            
            itemView.findViewById<TextView>(android.R.id.text1).text = String.format(Locale.getDefault(), "%d", year)
            itemView.findViewById<TextView>(android.R.id.text2).text = 
                String.format(Locale.getDefault(), getString(R.string.weight_format_with_unit), production)
            
            binding.yearlyProductionContainer.addView(itemView)
        }
    }

    private fun updateMonthlyActivity(trends: GardenTrends) {
        if (trends.monthlyActivity.isEmpty()) {
            binding.monthlyActivityCard.isVisible = false
            return
        }

        binding.monthlyActivityCard.isVisible = true

        if (trends.monthlyActivity.size >= 3) {
            // Utiliser le graphique en barres
            setupMonthlyActivityChart(trends.monthlyActivity)
            binding.monthlyActivityChart.isVisible = true
            binding.monthlyActivityContainer.isVisible = false
        } else {
            // Afficher sous forme de liste
            binding.monthlyActivityChart.isVisible = false
            binding.monthlyActivityContainer.isVisible = true
            setupMonthlyActivityList(trends.monthlyActivity)
        }
    }

    private fun setupMonthlyActivityChart(monthlyActivity: Map<Int, Int>) {
        val entries = (1..12).map { month ->
            BarEntry(month.toFloat(), (monthlyActivity[month] ?: 0).toFloat())
        }

        val dataSet = BarDataSet(entries, getString(R.string.monthly_activity_trend)).apply {
            color = ContextCompat.getColor(requireContext(), R.color.perennial_color)
            valueTextSize = 10f
            valueTextColor = getTextColorForTheme()
        }

        val barData = BarData(dataSet)
        binding.monthlyActivityChart.data = barData

        binding.monthlyActivityChart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            
            xAxis.apply {
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        val month = value.toInt()
                        return if (month in 1..12) {
                            val monthNames = resources.getStringArray(R.array.month_names_short)
                            monthNames[month - 1]
                        } else ""
                    }
                }
                granularity = 1f
                setDrawGridLines(false)
                textColor = getTextColorForTheme()
            }
            
            axisLeft.apply {
                setDrawGridLines(true)
                axisMinimum = 0f
                textColor = getTextColorForTheme()
            }
            
            axisRight.isEnabled = false
            legend.isEnabled = false
            
            invalidate()
        }
    }

    private fun setupMonthlyActivityList(monthlyActivity: Map<Int, Int>) {
        binding.monthlyActivityContainer.removeAllViews()
        
        val monthNames = resources.getStringArray(R.array.month_names)
        monthlyActivity.entries.sortedBy { it.key }.forEach { (month, count) ->
            val itemView = LayoutInflater.from(requireContext())
                .inflate(android.R.layout.simple_list_item_2, binding.monthlyActivityContainer, false)
            
            itemView.findViewById<TextView>(android.R.id.text1).text = monthNames[month - 1]
            itemView.findViewById<TextView>(android.R.id.text2).text = 
                resources.getQuantityString(R.plurals.activities_count, count, count)
            
            binding.monthlyActivityContainer.addView(itemView)
        }
    }

    private fun updateSeasonalDistribution(trends: GardenTrends) {
        if (trends.seasonalDistribution.isEmpty()) {
            binding.seasonalDistributionCard.isVisible = false
            return
        }

        binding.seasonalDistributionCard.isVisible = true

        if (trends.seasonalDistribution.values.any { it > 0 }) {
            // Utiliser le diagramme circulaire
            setupSeasonalPieChart(trends.seasonalDistribution)
            binding.seasonalPieChart.isVisible = true
            binding.seasonalLegendContainer.isVisible = true
            binding.seasonalDistributionContainer.isVisible = false
        } else {
            // Afficher sous forme de liste
            binding.seasonalPieChart.isVisible = false
            binding.seasonalLegendContainer.isVisible = false
            binding.seasonalDistributionContainer.isVisible = true
            setupSeasonalDistributionList(trends.seasonalDistribution)
        }
    }

    private fun setupSeasonalPieChart(seasonalDistribution: Map<String, Float>) {
        val entries = seasonalDistribution.entries.mapNotNull { (season, percentage) ->
            if (percentage > 0) {
                PieEntry(percentage, getSeasonName(season))
            } else null
        }

        if (entries.isEmpty()) {
            binding.seasonalDistributionCard.isVisible = false
            return
        }

        // Map each season to its specific color
        val seasonColors = mapOf(
            "SPRING" to ContextCompat.getColor(requireContext(), R.color.spring_color),
            "SUMMER" to ContextCompat.getColor(requireContext(), R.color.summer_color),
            "FALL" to ContextCompat.getColor(requireContext(), R.color.fall_color),
            "WINTER" to ContextCompat.getColor(requireContext(), R.color.winter_color)
        )

        // Create colors in the same order as the entries
        val colors = seasonalDistribution.entries.mapNotNull { (season, percentage) ->
            if (percentage > 0) {
                seasonColors[season] ?: ContextCompat.getColor(requireContext(), R.color.spring_color)
            } else null
        }

        val dataSet = PieDataSet(entries, "").apply {
            this.colors = colors
            sliceSpace = 2f
            valueTextSize = 12f
            valueTextColor = Color.WHITE
        }

        val pieData = PieData(dataSet).apply {
            setValueFormatter(PercentFormatter())
        }

        binding.seasonalPieChart.apply {
            data = pieData
            description.isEnabled = false
            isRotationEnabled = true
            setUsePercentValues(true)
            setEntryLabelTextSize(10f)
            setEntryLabelColor(Color.BLACK)
            centerText = ""
            isDrawHoleEnabled = true
            setDrawCenterText(false)
            setHoleColor(Color.TRANSPARENT)
            legend.isEnabled = false
            invalidate()
        }

        // Créer la légende manuelle
        setupSeasonalLegend(seasonalDistribution, seasonColors)
    }

    private fun setupSeasonalLegend(seasonalDistribution: Map<String, Float>, seasonColors: Map<String, Int>) {
        binding.seasonalLegendContainer.removeAllViews()
        
        seasonalDistribution.entries.sortedByDescending { it.value }.forEach { (season, percentage) ->
            if (percentage > 0) {
                val legendItem = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_harvest_legend, binding.seasonalLegendContainer, false)
                
                val colorView = legendItem.findViewById<View>(R.id.colorIndicator)
                val labelView = legendItem.findViewById<TextView>(R.id.categoryName)
                val valueView = legendItem.findViewById<TextView>(R.id.categoryPercentage)
                
                // Use the specific color for this season
                val seasonColor = seasonColors[season] ?: ContextCompat.getColor(requireContext(), R.color.spring_color)
                colorView.setBackgroundColor(seasonColor)
                labelView.text = getSeasonName(season)
                valueView.text = getString(R.string.percentage_format, percentage)
                
                binding.seasonalLegendContainer.addView(legendItem)
            }
        }
    }

    private fun setupSeasonalDistributionList(seasonalDistribution: Map<String, Float>) {
        binding.seasonalDistributionContainer.removeAllViews()
        
        seasonalDistribution.entries.sortedByDescending { it.value }.forEach { (season, percentage) ->
            val itemView = LayoutInflater.from(requireContext())
                .inflate(android.R.layout.simple_list_item_2, binding.seasonalDistributionContainer, false)
            
            itemView.findViewById<TextView>(android.R.id.text1).text = getSeasonName(season)
            itemView.findViewById<TextView>(android.R.id.text2).text = 
                getString(R.string.percentage_format, percentage)
            
            binding.seasonalDistributionContainer.addView(itemView)
        }
    }

    private fun updateDiversityEvolution(trends: GardenTrends) {
        if (trends.diversityEvolution.isEmpty()) {
            binding.diversityEvolutionCard.isVisible = false
            return
        }

        binding.diversityEvolutionCard.isVisible = true

        if (trends.diversityEvolution.size >= 2) {
            // Utiliser le graphique pour les données multi-années
            setupDiversityEvolutionChart(trends.diversityEvolution)
            binding.diversityEvolutionChart.isVisible = true
            binding.diversityEvolutionContainer.isVisible = false
        } else {
            // Afficher sous forme de liste pour une seule année
            binding.diversityEvolutionChart.isVisible = false
            binding.diversityEvolutionContainer.isVisible = true
            setupDiversityEvolutionList(trends.diversityEvolution)
        }
    }

    private fun setupDiversityEvolutionChart(diversityEvolution: Map<Int, Int>) {
        val entries = diversityEvolution.entries.sortedBy { it.key }.mapIndexed { index, entry ->
            Entry(index.toFloat(), entry.value.toFloat())
        }

        val dataSet = LineDataSet(entries, getString(R.string.biodiversity_count)).apply {
            color = ContextCompat.getColor(requireContext(), R.color.harvest_color)
            setCircleColor(ContextCompat.getColor(requireContext(), R.color.harvest_color))
            lineWidth = 2f
            circleRadius = 4f
            setDrawValues(true)
            valueTextSize = 10f
            valueTextColor = getTextColorForTheme()
        }

        val lineData = LineData(dataSet)
        binding.diversityEvolutionChart.data = lineData

        binding.diversityEvolutionChart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            
            xAxis.apply {
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        val index = value.toInt()
                        val years = diversityEvolution.keys.sorted()
                        return if (index in years.indices) years[index].toString() else ""
                    }
                }
                granularity = 1f
                setDrawGridLines(false)
                textColor = getTextColorForTheme()
            }
            
            axisLeft.apply {
                setDrawGridLines(true)
                axisMinimum = 0f
                textColor = getTextColorForTheme()
            }
            
            axisRight.isEnabled = false
            legend.isEnabled = false
            
            invalidate()
        }
    }

    private fun setupDiversityEvolutionList(diversityEvolution: Map<Int, Int>) {
        binding.diversityEvolutionContainer.removeAllViews()
        
        diversityEvolution.entries.sortedBy { it.key }.forEach { (year, speciesCount) ->
            val itemView = LayoutInflater.from(requireContext())
                .inflate(android.R.layout.simple_list_item_2, binding.diversityEvolutionContainer, false)
            
            itemView.findViewById<TextView>(android.R.id.text1).text = String.format(Locale.getDefault(), "%d", year)
            itemView.findViewById<TextView>(android.R.id.text2).text = 
                String.format(Locale.getDefault(), getString(R.string.species_count_format), speciesCount)
            
            binding.diversityEvolutionContainer.addView(itemView)
        }
    }

    private fun getSeasonName(seasonKey: String): String {
        return when (seasonKey) {
            "SPRING" -> getString(R.string.spring)
            "SUMMER" -> getString(R.string.summer)
            "FALL" -> getString(R.string.fall)
            "WINTER" -> getString(R.string.winter)
            else -> seasonKey
        }
    }

    private fun showEmptyState() {
        binding.contentScrollView.isVisible = false
        binding.emptyStateText.isVisible = true
    }

    private fun hideEmptyState() {
        binding.contentScrollView.isVisible = true
        binding.emptyStateText.isVisible = false
    }

    private fun isDarkTheme(): Boolean {
        val nightModeFlags = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES
    }

    private fun getTextColorForTheme(): Int {
        return if (isDarkTheme()) {
            ContextCompat.getColor(requireContext(), R.color.on_surface_dark)
        } else {
            ContextCompat.getColor(requireContext(), R.color.on_surface)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): TrendsTabFragment = TrendsTabFragment()
    }
}