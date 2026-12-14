package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.github.mikephil.charting.formatter.ValueFormatter
import com.hortusapp.hortuslogbook.databinding.FragmentBudgetTabBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Fragment pour l'onglet "Budget" — Dépenses (9.5) et Économies (9.6)
 */
@AndroidEntryPoint
class BudgetTabFragment : Fragment() {

    private var _binding: FragmentBudgetTabBinding? = null
    private val binding get() = _binding!!

    // ViewModel partagé avec le fragment parent
    private val statisticsViewModel: GeneralStatisticsViewModel by activityViewModels()

    // Devise courante (mise à jour via Flow)
    private var currentCurrencySymbol: String = "€"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBudgetTabBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        observeStatistics()
    }

    private fun observeStatistics() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Observer la devise
                launch {
                    statisticsViewModel.currency.collect { symbol ->
                        currentCurrencySymbol = symbol
                        // Rafraîchir l'UI si on a déjà des stats
                        statisticsViewModel.statistics.value?.let { stats ->
                            updateUI(stats.gardenOverview)
                        }
                    }
                }
                // Observer les statistiques
                launch {
                    statisticsViewModel.statistics.collect { statistics ->
                        if (statistics != null) {
                            updateUI(statistics.gardenOverview)
                        } else {
                            showEmptyState()
                        }
                    }
                }
            }
        }
    }

    private fun updateUI(overview: GardenOverviewStats) {
        if (!overview.hasEconomiesData()) {
            showEmptyState()
            return
        }

        val selectedYear = statisticsViewModel.uiState.value.selectedYear

        showContent()
        updateSummary(overview)
        updateComparisonBadges(overview, selectedYear)
        updatePurchaseCategoryBreakdown(overview)
        updateProducedValueByPlant(overview)
        updateProducedValueByCategory(overview)
        updateYearlyExpensesChart(overview, selectedYear)
        updateYearlySavingsChart(overview, selectedYear)
    }

    /**
     * Carte 1 — Résumé financier (dépenses, nb achats, valeur produite, économies)
     */
    private fun updateSummary(overview: GardenOverviewStats) {
        // Total dépenses
        binding.totalPurchaseCostValue.text = overview.formatTotalPurchaseCost(requireContext(), currentCurrencySymbol)

        // Nombre d'achats
        binding.purchaseCountValue.text = overview.formatPurchaseCount(requireContext())

        // Valeur produite
        binding.producedValueValue.text = overview.formatProducedValue(requireContext(), currentCurrencySymbol)

        // Économies estimées avec coloration selon positif/négatif
        binding.estimatedSavingsValue.text = overview.formatEstimatedSavings(requireContext(), currentCurrencySymbol)
        val savings = overview.estimatedSavings
        if (savings != null) {
            val color = if (savings >= 0f) {
                ContextCompat.getColor(requireContext(), R.color.seed_color)
            } else {
                ContextCompat.getColor(requireContext(), R.color.harvest_color)
            }
            binding.estimatedSavingsValue.setTextColor(color)
        } else {
            binding.estimatedSavingsValue.setTextColor(
                ContextCompat.getColor(requireContext(), android.R.color.darker_gray)
            )
        }

        // Hint si valeur produite non disponible (aucun prix défini)
        binding.noPriceHintText.isVisible = overview.producedValue == null
    }

    /**
     * Badges N vs N−1 sous les dépenses totales et les économies estimées.
     * Masqués si aucune année spécifique n'est sélectionnée ou si N−1 n'a pas de données.
     * Pour les dépenses : rouge = augmentation (mauvais), vert = baisse (bon) — couleurs inversées.
     */
    private fun updateComparisonBadges(overview: GardenOverviewStats, selectedYear: Int?) {
        val positiveColor = ContextCompat.getColor(requireContext(), R.color.seed_color)
        val negativeColor = ContextCompat.getColor(requireContext(), R.color.harvest_color)

        if (selectedYear == null) {
            binding.totalPurchaseCostBadge.isVisible = false
            binding.estimatedSavingsBadge.isVisible = false
            return
        }

        val previousYear = selectedYear - 1

        // Badge dépenses (couleurs inversées : +% = mauvais = rouge)
        val currentCost = overview.yearlyPurchaseCost[selectedYear]
        val prevCost = overview.yearlyPurchaseCost[previousYear]
        val costBadge = if (currentCost != null) formatYearComparison(currentCost, prevCost) else null
        if (costBadge != null) {
            binding.totalPurchaseCostBadge.text =
                getString(R.string.year_comparison_badge, costBadge, previousYear)
            binding.totalPurchaseCostBadge.setTextColor(
                if (costBadge.startsWith("+")) negativeColor else positiveColor
            )
            binding.totalPurchaseCostBadge.isVisible = true
        } else {
            binding.totalPurchaseCostBadge.isVisible = false
        }

        // Badge économies
        val currentSavings = overview.yearlySavings[selectedYear]
        val prevSavings = overview.yearlySavings[previousYear]
        val savingsBadge = if (currentSavings != null) formatYearComparison(currentSavings, prevSavings) else null
        if (savingsBadge != null) {
            binding.estimatedSavingsBadge.text =
                getString(R.string.year_comparison_badge, savingsBadge, previousYear)
            binding.estimatedSavingsBadge.setTextColor(
                if (savingsBadge.startsWith("+")) positiveColor else negativeColor
            )
            binding.estimatedSavingsBadge.isVisible = true
        } else {
            binding.estimatedSavingsBadge.isVisible = false
        }
    }

    /**
     * Carte 2 — Répartition des dépenses par catégorie d'achat
     */
    private fun updatePurchaseCategoryBreakdown(overview: GardenOverviewStats) {
        if (!overview.hasPurchaseData()) {
            binding.purchaseCategoryCard.isVisible = false
            return
        }

        binding.purchaseCategoryCard.isVisible = true
        binding.purchaseCategoryContainer.removeAllViews()

        val breakdown = overview.getLocalizedPurchaseBreakdown(requireContext())
        breakdown.forEach { (categoryName, cost, percentage) ->
            val rowView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_category_distribution, binding.purchaseCategoryContainer, false)

            val nameView = rowView.findViewById<android.widget.TextView>(R.id.categoryName)
            val countView = rowView.findViewById<android.widget.TextView>(R.id.categoryCount)
            val percentageView = rowView.findViewById<android.widget.TextView>(R.id.categoryPercentage)
            val progressBar = rowView.findViewById<com.google.android.material.progressindicator.LinearProgressIndicator>(R.id.categoryProgressBar)

            nameView.text = categoryName
            countView.text = getString(R.string.purchase_cost_format, cost, currentCurrencySymbol)
            countView.isVisible = true
            percentageView.text = getString(R.string.percentage_format, percentage)
            progressBar.progress = percentage.toInt().coerceIn(0, 100)

            binding.purchaseCategoryContainer.addView(rowView)
        }
    }

    /**
     * Carte 3 — Top plantes par valeur produite (si prix définis)
     */
    private fun updateProducedValueByPlant(overview: GardenOverviewStats) {
        if (overview.producedValueByPlant.isEmpty()) {
            binding.producedValueByPlantCard.isVisible = false
            return
        }

        binding.producedValueByPlantCard.isVisible = true
        binding.producedValueByPlantContainer.removeAllViews()

        // Afficher au maximum 5 plantes
        overview.producedValueByPlant.take(5).forEach { ranking ->
            val rowView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_category_distribution, binding.producedValueByPlantContainer, false)

            val nameView = rowView.findViewById<android.widget.TextView>(R.id.categoryName)
            val countView = rowView.findViewById<android.widget.TextView>(R.id.categoryCount)
            val percentageView = rowView.findViewById<android.widget.TextView>(R.id.categoryPercentage)
            val progressBar = rowView.findViewById<com.google.android.material.progressindicator.LinearProgressIndicator>(R.id.categoryProgressBar)

            nameView.text = ranking.displayName
            countView.text = getString(
                R.string.harvest_value_format,
                ranking.producedValue,
                currentCurrencySymbol,
                ranking.harvestedKg
            )
            countView.isVisible = true

            // Calculer le pourcentage par rapport au top de la liste
            val maxValue = overview.producedValueByPlant.first().producedValue
            val percentage = if (maxValue > 0f) (ranking.producedValue / maxValue) * 100f else 0f
            percentageView.text = getString(R.string.percentage_format, percentage)
            progressBar.progress = percentage.toInt().coerceIn(0, 100)

            binding.producedValueByPlantContainer.addView(rowView)
        }
    }

    /**
     * Carte 3b — Valeur produite par catégorie de plante
     */
    private fun updateProducedValueByCategory(overview: GardenOverviewStats) {
        if (overview.producedValueByCategory.isEmpty()) {
            binding.harvestByCategoryCard.isVisible = false
            return
        }

        binding.harvestByCategoryCard.isVisible = true
        binding.harvestByCategoryContainer.removeAllViews()

        val breakdown = overview.getLocalizedProducedValueByCategory(requireContext())
        breakdown.forEach { (categoryName, value, percentage) ->
            val rowView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_category_distribution, binding.harvestByCategoryContainer, false)

            val nameView = rowView.findViewById<android.widget.TextView>(R.id.categoryName)
            val countView = rowView.findViewById<android.widget.TextView>(R.id.categoryCount)
            val percentageView = rowView.findViewById<android.widget.TextView>(R.id.categoryPercentage)
            val progressBar = rowView.findViewById<com.google.android.material.progressindicator.LinearProgressIndicator>(R.id.categoryProgressBar)

            nameView.text = categoryName
            countView.text = getString(R.string.purchase_cost_format, value, currentCurrencySymbol)
            countView.isVisible = true
            percentageView.text = getString(R.string.percentage_format, percentage)
            progressBar.progress = percentage.toInt().coerceIn(0, 100)

            binding.harvestByCategoryContainer.addView(rowView)
        }
    }

    /**
     * Carte 4 — Graphique en barres : dépenses par année
     * Masqué quand une année spécifique est sélectionnée (badges N vs N-1 jouent ce rôle).
     */
    private fun updateYearlyExpensesChart(overview: GardenOverviewStats, selectedYear: Int?) {
        val yearlyData = overview.yearlyPurchaseCost
        if (yearlyData.size < 2 || selectedYear != null) {
            binding.yearlyExpensesCard.isVisible = false
            return
        }

        binding.yearlyExpensesCard.isVisible = true

        val sortedEntries = yearlyData.entries.sortedBy { it.key }
        val barEntries = sortedEntries.mapIndexed { index, entry ->
            BarEntry(index.toFloat(), entry.value)
        }

        val symbol = currentCurrencySymbol
        val dataSet = BarDataSet(barEntries, getString(R.string.yearly_expenses_chart_title)).apply {
            color = ContextCompat.getColor(requireContext(), R.color.harvest_color)
            valueTextSize = 10f
            valueTextColor = getTextColorForTheme()
            valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String =
                    String.format(Locale.getDefault(), "%.0f %s", value, symbol)
            }
        }

        binding.yearlyExpensesChart.apply {
            data = BarData(dataSet)
            description.isEnabled = false
            legend.isEnabled = false
            setTouchEnabled(false)

            xAxis.apply {
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        val index = value.toInt()
                        return if (index in sortedEntries.indices) {
                            sortedEntries[index].key.toString()
                        } else ""
                    }
                }
                granularity = 1f
                setDrawGridLines(false)
                textColor = getTextColorForTheme()
            }

            axisLeft.apply {
                axisMinimum = 0f
                setDrawGridLines(true)
                textColor = getTextColorForTheme()
            }
            axisRight.isEnabled = false

            animateY(600)
            invalidate()
        }
    }

    /**
     * Carte 5 — Graphique en barres : économies par année (valeur produite − dépenses)
     * Visible si ≥ 2 années avec les deux valeurs disponibles ET aucune année spécifique sélectionnée.
     */
    private fun updateYearlySavingsChart(overview: GardenOverviewStats, selectedYear: Int?) {
        val yearlyData = overview.yearlySavings
        if (yearlyData.size < 2 || selectedYear != null) {
            binding.yearlySavingsCard.isVisible = false
            return
        }

        binding.yearlySavingsCard.isVisible = true

        val sortedEntries = yearlyData.entries.sortedBy { it.key }
        val barEntries = sortedEntries.mapIndexed { index, entry ->
            BarEntry(index.toFloat(), entry.value)
        }

        val positiveColor = ContextCompat.getColor(requireContext(), R.color.seed_color)
        val negativeColor = ContextCompat.getColor(requireContext(), R.color.harvest_color)
        val symbol = currentCurrencySymbol

        val dataSet = BarDataSet(barEntries, getString(R.string.yearly_savings_chart_title)).apply {
            colors = sortedEntries.map { if (it.value >= 0f) positiveColor else negativeColor }
            valueTextSize = 10f
            valueTextColor = getTextColorForTheme()
            valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String =
                    String.format(Locale.getDefault(), "%.0f %s", value, symbol)
            }
        }

        binding.yearlySavingsChart.apply {
            data = BarData(dataSet)
            description.isEnabled = false
            legend.isEnabled = false
            setTouchEnabled(false)

            xAxis.apply {
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        val index = value.toInt()
                        return if (index in sortedEntries.indices) {
                            sortedEntries[index].key.toString()
                        } else ""
                    }
                }
                granularity = 1f
                setDrawGridLines(false)
                textColor = getTextColorForTheme()
            }

            axisLeft.apply {
                setDrawGridLines(true)
                textColor = getTextColorForTheme()
                // Pas de axisMinimum = 0f pour permettre les valeurs négatives
            }
            axisRight.isEnabled = false

            animateY(600)
            invalidate()
        }
    }

    private fun getTextColorForTheme(): Int {
        val typedValue = android.util.TypedValue()
        requireContext().theme.resolveAttribute(android.R.attr.textColorPrimary, typedValue, true)
        return ContextCompat.getColor(requireContext(), typedValue.resourceId)
    }

    private fun showContent() {
        binding.contentScrollView.isVisible = true
        binding.emptyStateContainer.isVisible = false
    }

    private fun showEmptyState() {
        binding.contentScrollView.isVisible = false
        binding.emptyStateContainer.isVisible = true
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): BudgetTabFragment {
            return BudgetTabFragment()
        }
    }
}
