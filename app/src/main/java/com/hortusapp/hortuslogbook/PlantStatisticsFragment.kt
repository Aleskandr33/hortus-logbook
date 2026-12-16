package com.hortusapp.hortuslogbook

import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import dagger.hilt.android.AndroidEntryPoint
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.hortusapp.hortuslogbook.databinding.FragmentPlantStatisticsBinding
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.hortusapp.hortuslogbook.constants.PlantType
import com.hortusapp.hortuslogbook.constants.ProductCategory
import java.util.Calendar
import kotlin.math.abs

@AndroidEntryPoint
class PlantStatisticsFragment : Fragment() {
    private var _binding: FragmentPlantStatisticsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PlantStatisticsViewModel by viewModels()

    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    private val args: PlantStatisticsArgs by lazy {
        requireArguments().let { bundle ->
            PlantStatisticsArgs(
                plantId = bundle.getInt(ARG_PLANT_ID),
                plantName = bundle.getString(ARG_PLANT_NAME, ""),
                plantVariety = bundle.getString(ARG_PLANT_VARIETY),
                plantPhotoPath = bundle.getString(ARG_PLANT_PHOTO_PATH),
                isPerennial = bundle.getBoolean(ARG_IS_PERENNIAL, false),
                plantTypeKey = bundle.getString(ARG_PLANT_TYPE_KEY),
                productCategoryKey = bundle.getString(ARG_PRODUCT_CATEGORY_KEY)
            )
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlantStatisticsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupPlantInfo()
        observeStatistics()
    }

    private fun setupPlantInfo() {
        // Afficher le nom de la plante
        binding.plantNameTextView.text = args.plantVariety?.let {
            "${args.plantName} (${args.plantVariety})"
        } ?: args.plantName

        // Afficher la photo si disponible
        args.plantPhotoPath?.let { photoPath ->
            val photoFile = File(photoPath)
            if (photoFile.exists()) {
                binding.plantImageView.isVisible = true
                Glide.with(this)
                    .load(photoFile)
                    .centerCrop()
                    .into(binding.plantImageView)
            }
        }
    }


    private fun observeStatistics() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.statistics.collect { stats ->
                    if (stats != null) {
                        updateStatisticsUI(stats)
                        binding.emptyStatsTextView.isVisible = false
                    } else {
                        binding.emptyStatsTextView.isVisible = true
                    }
                }
            }
        }
    }

    /**
     * Vérifie si une plante doit être exclue du calcul des temps de croissance standard
     */
    private fun shouldExcludeFromGrowthTimeCalculation(plantType: PlantType?, isPerennial: Boolean): Boolean {
        // Si ce n'est pas une vivace, on l'inclut toujours dans le calcul
        if (!isPerennial) return false

        // Vérifier le type de la plante vivace
        return when(plantType) {
            PlantType.TREE,
            PlantType.SHRUB,
            PlantType.BUSH,
            PlantType.CLIMBING -> true
            else -> false
        }
    }

    private fun updateStatisticsUI(stats: PlantStatistics) {
        // Compteurs d'activités
        binding.sowingCountTextView.text = String.format(Locale.getDefault(), "%d", stats.sowingCount)
        binding.plantingCountTextView.text = String.format(Locale.getDefault(), "%d", stats.plantingCount)
        binding.floweringCountTextView.text = String.format(Locale.getDefault(), "%d", stats.floweringCount)
        binding.harvestCountTextView.text = String.format(Locale.getDefault(), "%d", stats.harvestCount)
        binding.wateringCountTextView.text = String.format(Locale.getDefault(), "%d", stats.wateringCount)
        binding.repottingCountTextView.text = String.format(Locale.getDefault(), "%d", stats.repottingCount)
        binding.totalPlantsPlantedTextView.text = String.format(Locale.getDefault(), "%d", stats.totalPlantsPlanted)

        // Statistiques de récolte
        binding.totalHarvestedTextView.text = getString(
            R.string.weight_format_with_unit, stats.totalHarvestedQuantity
        )
        binding.averageHarvestTextView.text = getString(
            R.string.weight_format_with_unit, stats.averageHarvestQuantity
        )
        binding.maxHarvestTextView.text = getString(
            R.string.weight_format_with_unit, stats.maxHarvestQuantity
        )
        binding.lastHarvestDateTextView.text = stats.lastHarvestDate?.let {
            dateFormat.format(Date(it))
        } ?: "-"

        // Fenêtre de récolte
        binding.harvestWindowTextView.text = stats.formatHarvestWindow(requireContext())

        // Rendement par pied
        binding.yieldPerPlantTextView.text = stats.formatYieldPerPlant(requireContext())
        binding.yieldPerPlantCard.isVisible = stats.totalPlantsPlanted > 0 && stats.harvestCount > 0

        // Analyse comparative
        binding.yieldPercentileTextView.text = stats.formatYieldPercentile(requireContext())

        if (stats.averageYieldForSpecies != null) {
            binding.averageYieldForSpeciesTextView.text = getString(
                R.string.weight_format_with_unit, stats.averageYieldForSpecies
            )
        } else {
            binding.averageYieldForSpeciesTextView.text = getString(R.string.no_data_available)
        }

        // Afficher ou masquer la carte d'analyse comparative
        binding.comparativeAnalysisCard.isVisible = stats.yieldPercentile != null || stats.averageYieldForSpecies != null

        // Durées
        binding.daysSowingToHarvestTextView.text = stats.formatDays(requireContext(),stats.daysSowingToHarvest)
        binding.daysPlantingToHarvestTextView.text = stats.formatDays(requireContext(),stats.daysPlantingToHarvest)
        binding.daysFloweringToHarvestTextView.text = stats.formatDays(requireContext(),stats.daysFloweringToHarvest)

        // Saisonnalité
        if (stats.seasonalPeakMonth != null) {
            val monthNames = resources.getStringArray(R.array.month_names)
            binding.seasonalPeakMonthTextView.text = getString(
                R.string.peak_production_month_format,
                monthNames[stats.seasonalPeakMonth - 1]
            )
        } else {
            binding.seasonalPeakMonthTextView.text = getString(R.string.no_data_available)
        }

        // Créer le graphique de répartition mensuelle
        if (stats.monthlyHarvests.isNotEmpty()) {
            createMonthlyHarvestChart(stats.monthlyHarvests)
        }
        binding.seasonalityCard.isVisible = stats.harvestCount > 0

        // Comparaison annuelle
        if (stats.yearlyGrowthRate != null) {
            val growthSymbol = if (stats.yearlyGrowthRate >= 0) "+" else ""
            binding.yearlyGrowthRateTextView.text = getString(
                R.string.growth_rate_format,
                growthSymbol + String.format(Locale.getDefault(), "%.1f", stats.yearlyGrowthRate) + "%"
            )
        } else {
            binding.yearlyGrowthRateTextView.text = getString(R.string.not_enough_years_data)
        }

        // Créer le graphique de comparaison annuelle
        if (stats.yearlyHarvests.size > 1) {
            createYearlyHarvestChart(stats.yearlyHarvests)
        }
        binding.annualComparisonCard.isVisible = stats.yearlyHarvests.isNotEmpty()

        // Comparaison des floraisons
        if (stats.yearlyFloweringComparison != null && stats.floweringDateDifference != null) {
            binding.floweringComparisonTextView.text = stats.yearlyFloweringComparison

            if (abs(stats.floweringDateDifference) > 1) {
                val differenceText = getString(
                    R.string.flowering_difference_format,
                    abs(stats.floweringDateDifference),
                    getString(if (stats.floweringDateDifference < 0) R.string.earlier else R.string.later)
                )
                binding.floweringComparisonTextView.text = getString(
                    R.string.flowering_comparison_with_difference,
                    stats.yearlyFloweringComparison,
                    differenceText
                )
            }

            if (stats.yearlyFirstFloweringDates.size > 1) {
                createYearlyFloweringChart(stats.yearlyFirstFloweringDates)
            }

            binding.floweringComparisonCard.isVisible = true
        } else {
            binding.floweringComparisonCard.isVisible = false
        }

        // Niveau d'entretien
        binding.maintenanceLevelTextView.text = stats.formatMaintenanceLevel(requireContext())
        binding.maintenanceScoreTextView.text = getString(R.string.maintenance_score_format, stats.maintenanceScore)

        // Créer le graphique des activités mensuelles
        if (stats.monthlyActivitiesCount.isNotEmpty()) {
            createMonthlyActivitiesChart(stats.monthlyActivitiesCount)
        }
        binding.maintenanceLevelCard.isVisible = stats.maintenanceLevel != MaintenanceLevel.UNKNOWN

        // Germination des semis, par année
        binding.germinationCard.isVisible = stats.germinationByYear.isNotEmpty()
        binding.germinationTextView.text = stats.germinationByYear
            .joinToString("\n") { GerminationText.yearLine(requireContext(), it) }

        // Prévisions
        if (stats.estimatedNextSowingDate != null) {
            binding.nextSowingDateTextView.text = dateFormat.format(Date(stats.estimatedNextSowingDate))
        } else {
            binding.nextSowingDateTextView.text = getString(R.string.not_enough_data)
        }

        if (stats.estimatedNextHarvestDate != null) {
            binding.nextHarvestDateTextView.text = dateFormat.format(Date(stats.estimatedNextHarvestDate))
        } else {
            binding.nextHarvestDateTextView.text = getString(R.string.not_enough_data)
        }

        if (stats.estimatedYield != null) {
            binding.estimatedYieldTextView.text = getString(
                R.string.weight_format_with_unit, stats.estimatedYield
            )
        } else {
            binding.estimatedYieldTextView.text = getString(R.string.not_enough_data)
        }

        binding.forecastCard.isVisible = stats.sowingCount > 1 || stats.harvestCount > 1


        // Vérifier si c'est une plante à longue maturation
        val isLongMaturationPerennial = shouldExcludeFromGrowthTimeCalculation(args.plantType, args.isPerennial)

        // Durées de croissance
        if (isLongMaturationPerennial) {
            // Message spécifique pour les plantes à longue maturation
            binding.daysSowingToHarvestTextView.text = getString(R.string.long_maturation_plant_message)
            binding.daysPlantingToHarvestTextView.text = getString(R.string.long_maturation_plant_message)
            binding.daysFloweringToHarvestTextView.text = getString(R.string.long_maturation_plant_message)
        } else {
            // Affichage normal pour les autres plantes
            binding.daysSowingToHarvestTextView.text = stats.formatDays(requireContext(),stats.daysSowingToHarvest)
            binding.daysPlantingToHarvestTextView.text = stats.formatDays(requireContext(),stats.daysPlantingToHarvest)
            binding.daysFloweringToHarvestTextView.text = stats.formatDays(requireContext(),stats.daysFloweringToHarvest)
        }

        // Nouvelles analyses spatiales
        // Analyse de proximité
        if (stats.proximityAnalysis != null) {
            binding.proximityAnalysisTextView.text = stats.formatProximityAnalysis(requireContext())
            binding.proximityAnalysisCard.isVisible = true
        } else {
            binding.proximityAnalysisCard.isVisible = false
        }

        // Analyse de densité
        if (stats.densityAnalysis != null) {
            binding.densityAnalysisTextView.text = stats.formatDensityAnalysis(requireContext())
            binding.densityAnalysisCard.isVisible = true
        } else {
            binding.densityAnalysisCard.isVisible = false
        }

        // Masquer les cartes non pertinentes
        binding.harvestStatsCard.isVisible = stats.harvestCount > 0
        binding.growthTimesCard.isVisible = !isLongMaturationPerennial && (
                stats.daysSowingToHarvest != null ||
                        stats.daysPlantingToHarvest != null ||
                        stats.daysFloweringToHarvest != null
                )
    }

    /**
     * Crée un graphique en barres de récoltes mensuelles
     */
    private fun createMonthlyHarvestChart(monthlyHarvests: Map<Int, Float>) {
        binding.monthlyHarvestChartContainer.removeAllViews()

        // Créer la vue du graphique
        val barChart = BarChart(requireContext())
        binding.monthlyHarvestChartContainer.addView(barChart)

        // Définir les couleurs adaptatives pour le texte
        val textColor = ContextCompat.getColor(
            requireContext(),
            if (isDarkTheme()) R.color.on_surface_dark else R.color.on_surface
        )

        // Préparer les données
        val entries = ArrayList<BarEntry>()
        val labels = ArrayList<String>()
        val monthNames = resources.getStringArray(R.array.month_names)

        // Trier les mois
        val sortedMonths = monthlyHarvests.keys.sorted()

        // Ajouter chaque mois au graphique
        sortedMonths.forEachIndexed { index, month ->
            entries.add(BarEntry(index.toFloat(), monthlyHarvests[month] ?: 0f))
            labels.add(monthNames[month - 1])
        }

        // Créer le dataset
        val dataSet = BarDataSet(entries, getString(R.string.harvest_quantity_title))
        dataSet.color = ContextCompat.getColor(requireContext(), R.color.primary)
        dataSet.valueTextColor = textColor


        // Configurer l'axe X (mois)
        val xAxis = barChart.xAxis
        xAxis.valueFormatter = IndexAxisValueFormatter(labels)
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.granularity = 1f
        xAxis.setDrawGridLines(false)
        xAxis.textColor = textColor

        // Configurer le graphique
        barChart.data = BarData(dataSet)
        barChart.description.isEnabled = false
        barChart.legend.isEnabled = true
        barChart.setFitBars(true)
        barChart.animateY(500)

        barChart.description.textColor = textColor
        barChart.legend.textColor = textColor
        barChart.axisLeft.textColor = textColor
        barChart.axisRight.textColor = textColor

        // Rafraîchir le graphique
        barChart.invalidate()
    }

    /**
     * Crée un graphique en barres de récoltes annuelles
     */
    private fun createYearlyHarvestChart(yearlyHarvests: Map<Int, Float>) {
        binding.yearlyHarvestChartContainer.removeAllViews()

        // Créer la vue du graphique
        val barChart = BarChart(requireContext())
        binding.yearlyHarvestChartContainer.addView(barChart)

        // Définir les couleurs adaptatives pour le texte
        val textColor = ContextCompat.getColor(
            requireContext(),
            if (isDarkTheme()) R.color.on_surface_dark else R.color.on_surface
        )

        // Préparer les données
        val entries = ArrayList<BarEntry>()
        val labels = ArrayList<String>()

        // Trier les années
        val sortedYears = yearlyHarvests.keys.sorted()

        // Ajouter chaque année au graphique
        sortedYears.forEachIndexed { index, year ->
            entries.add(BarEntry(index.toFloat(), yearlyHarvests[year] ?: 0f))
            labels.add(year.toString())
        }

        // Créer le dataset
        val dataSet = BarDataSet(entries, getString(R.string.harvest_quantity_title))
        dataSet.color = ContextCompat.getColor(requireContext(), R.color.secondary)
        dataSet.valueTextColor = textColor


        // Configurer l'axe X (années)
        val xAxis = barChart.xAxis
        xAxis.valueFormatter = IndexAxisValueFormatter(labels)
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.granularity = 1f
        xAxis.setDrawGridLines(false)
        xAxis.textColor = textColor

        // Configurer le graphique
        barChart.data = BarData(dataSet)
        barChart.description.isEnabled = false
        barChart.legend.isEnabled = true
        barChart.setFitBars(true)
        barChart.animateY(500)

        barChart.description.textColor = textColor
        barChart.legend.textColor = textColor
        barChart.axisLeft.textColor = textColor
        barChart.axisRight.textColor = textColor

        // Rafraîchir le graphique
        barChart.invalidate()
    }

    /**
     * Crée un graphique comparant les dates de floraison par année
     */
    private fun createYearlyFloweringChart(yearlyFloweringDates: Map<Int, Long>) {
        binding.yearlyFloweringChartContainer.removeAllViews()

        // Créer la vue du graphique
        val barChart = BarChart(requireContext())
        binding.yearlyFloweringChartContainer.addView(barChart)

        // Définir les couleurs adaptatives pour le texte
        val textColor = ContextCompat.getColor(
            requireContext(),
            if (isDarkTheme()) R.color.on_surface_dark else R.color.on_surface
        )

        // Préparer les données
        val entries = ArrayList<BarEntry>()
        val labels = ArrayList<String>()

        // Trier les années
        val sortedYears = yearlyFloweringDates.keys.sorted()

        // Convertir les dates en jours de l'année pour une meilleure visualisation
        sortedYears.forEachIndexed { index, year ->
            val floweringDate = yearlyFloweringDates[year] ?: return@forEachIndexed
            val calendar = Calendar.getInstance().apply { timeInMillis = floweringDate }
            val dayOfYear = calendar.get(Calendar.DAY_OF_YEAR).toFloat()

            entries.add(BarEntry(index.toFloat(), dayOfYear))
            labels.add(year.toString())
        }

        // Créer le dataset
        val dataSet = BarDataSet(entries, getString(R.string.flowering_day_of_year))
        dataSet.color = ContextCompat.getColor(requireContext(), R.color.tertiary) // Utiliser une couleur différente
        dataSet.valueTextColor = textColor

        // Formater les étiquettes des valeurs pour afficher la date au lieu du jour de l'année
        dataSet.valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                val calendar = Calendar.getInstance()
                calendar.set(Calendar.DAY_OF_YEAR, value.toInt())
                return SimpleDateFormat("dd MMM", Locale.getDefault()).format(calendar.time)
            }
        }

        // Configurer l'axe X (années)
        val xAxis = barChart.xAxis
        xAxis.valueFormatter = IndexAxisValueFormatter(labels)
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.granularity = 1f
        xAxis.setDrawGridLines(false)
        xAxis.textColor = textColor

        // Configurer l'axe Y (jours de l'année)
        val yAxis = barChart.axisLeft
        yAxis.valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                val calendar = Calendar.getInstance()
                calendar.set(Calendar.DAY_OF_YEAR, value.toInt())
                return SimpleDateFormat("dd MMM", Locale.getDefault()).format(calendar.time)
            }
        }
        yAxis.textColor = textColor

        // Configurer le graphique
        barChart.data = BarData(dataSet)
        barChart.description.isEnabled = false
        barChart.legend.isEnabled = true
        barChart.setFitBars(true)
        barChart.animateY(500)

        barChart.description.textColor = textColor
        barChart.legend.textColor = textColor
        barChart.axisLeft.textColor = textColor
        barChart.axisRight.textColor = textColor

        // Rafraîchir le graphique
        barChart.invalidate()
    }

    /**
     * Crée un graphique en barres d'activités mensuelles
     */
    private fun createMonthlyActivitiesChart(monthlyActivities: Map<Int, Int>) {
        binding.monthlyActivitiesChartContainer.removeAllViews()

        // Créer la vue du graphique
        val barChart = BarChart(requireContext())
        binding.monthlyActivitiesChartContainer.addView(barChart)

        // Définir les couleurs adaptatives pour le texte
        val textColor = ContextCompat.getColor(
            requireContext(),
            if (isDarkTheme()) R.color.on_surface_dark else R.color.on_surface
        )

        // Préparer les données
        val entries = ArrayList<BarEntry>()
        val labels = ArrayList<String>()
        val monthNames = resources.getStringArray(R.array.month_names)

        // Trier les mois
        val sortedMonths = monthlyActivities.keys.sorted()

        // Ajouter chaque mois au graphique
        sortedMonths.forEachIndexed { index, month ->
            entries.add(BarEntry(index.toFloat(), monthlyActivities[month]?.toFloat() ?: 0f))
            labels.add(monthNames[month - 1])
        }

        // Créer le dataset
        val dataSet = BarDataSet(entries, getString(R.string.activity_count))
        dataSet.color = ContextCompat.getColor(requireContext(), R.color.primary_variant)
        dataSet.valueTextColor = textColor


        // Configurer l'axe X (mois)
        val xAxis = barChart.xAxis
        xAxis.valueFormatter = IndexAxisValueFormatter(labels)
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.granularity = 1f
        xAxis.setDrawGridLines(false)
        xAxis.textColor = textColor

        // Configurer le graphique
        barChart.data = BarData(dataSet)
        barChart.description.isEnabled = false
        barChart.legend.isEnabled = true
        barChart.setFitBars(true)
        barChart.animateY(500)

        barChart.description.textColor = textColor
        barChart.legend.textColor = textColor
        barChart.axisLeft.textColor = textColor
        barChart.axisRight.textColor = textColor

        // Rafraîchir le graphique
        barChart.invalidate()
    }

    private fun isDarkTheme(): Boolean {
        return (resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_PLANT_ID = "plant_id"
        private const val ARG_PLANT_NAME = "plant_name"
        private const val ARG_PLANT_VARIETY = "plant_variety"
        private const val ARG_PLANT_PHOTO_PATH = "plant_photo_path"
        private const val ARG_IS_PERENNIAL = "is_perennial"
        private const val ARG_PLANT_TYPE_KEY = "plant_type_key"
        private const val ARG_PRODUCT_CATEGORY_KEY = "product_category_key" // Nouveau

        fun newInstanceForSeed(seed: Seed): PlantStatisticsFragment {
            return PlantStatisticsFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_PLANT_ID, seed.id)
                    putString(ARG_PLANT_NAME, seed.name)
                    putString(ARG_PLANT_VARIETY, seed.variety)
                    putString(ARG_PLANT_PHOTO_PATH, seed.photoPath)
                    putBoolean(ARG_IS_PERENNIAL, false)
                    putString(ARG_PRODUCT_CATEGORY_KEY, seed.categoryKey) // Catégorie pour les semences
                }
            }
        }

        fun newInstanceForPerennial(perennial: Perennial): PlantStatisticsFragment {
            return PlantStatisticsFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_PLANT_ID, perennial.id)
                    putString(ARG_PLANT_NAME, perennial.name)
                    putString(ARG_PLANT_VARIETY, perennial.variety)
                    putString(ARG_PLANT_PHOTO_PATH, perennial.photoPath)
                    putBoolean(ARG_IS_PERENNIAL, true)
                    putString(ARG_PLANT_TYPE_KEY, perennial.typeKey) // Type pour les vivaces
                }
            }
        }
    }
}

/**
 * Classe qui encapsule les arguments du fragment
 */
data class PlantStatisticsArgs(
    val plantId: Int,
    val plantName: String,
    val plantVariety: String? = null,
    val plantPhotoPath: String? = null,
    val isPerennial: Boolean = false,
    val plantTypeKey: String? = null,     // Pour PlantType
    val productCategoryKey: String? = null // Pour ProductCategory
) {
    // Propriétés calculées
    val plantType: PlantType?
        get() = if (isPerennial) plantTypeKey?.let { PlantType.fromStorageKey(it) } else null

    val productCategory: ProductCategory?
        get() = if (!isPerennial) productCategoryKey?.let { ProductCategory.fromStorageKey(it) } else null
}