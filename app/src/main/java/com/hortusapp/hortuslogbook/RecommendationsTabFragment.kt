package com.hortusapp.hortuslogbook

import dagger.hilt.android.AndroidEntryPoint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hortusapp.hortuslogbook.databinding.FragmentRecommendationsTabBinding
import kotlinx.coroutines.launch

/**
 * Fragment pour l'onglet "Conseils" des statistiques générales
 */
@AndroidEntryPoint
class RecommendationsTabFragment : Fragment() {

    private var _binding: FragmentRecommendationsTabBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var companionPlantingService: CompanionPlantingService

    // ViewModel partagé avec le fragment parent
    private val statisticsViewModel: GeneralStatisticsViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRecommendationsTabBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        companionPlantingService = CompanionPlantingService(requireContext())
        observeStatistics()
    }

    private fun observeStatistics() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                statisticsViewModel.statistics.collect { statistics ->
                    updateRecommendationsDisplay(statistics?.recommendations)
                }
            }
        }
    }

    private fun updateRecommendationsDisplay(recommendations: GardenRecommendations?) {
        if (recommendations == null) {
            showEmptyState()
            return
        }

        hideEmptyState()
        updateAssociationRecommendations(recommendations.associationTips)
        updateSpaceOptimizationTips(recommendations.spaceOptimization)
        updateSeasonalRecommendations(recommendations.seasonalTips)
        updateImprovementSuggestions(recommendations.improvementSuggestions)
    }


    private fun updateSpaceOptimizationTips(tips: List<SpaceOptimizationTip>) {
        if (tips.isEmpty()) {
            binding.spaceOptimizationCard.isVisible = false
            return
        }

        binding.spaceOptimizationCard.isVisible = true
        binding.spaceOptimizationContainer.removeAllViews()

        tips.forEach { tip ->
            val itemView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_improvement_suggestion, binding.spaceOptimizationContainer, false)

            itemView.findViewById<TextView>(R.id.description).text = tip.recommendation
            
            val expectedImpactView = itemView.findViewById<TextView>(R.id.expectedImpact)
            val effortView = itemView.findViewById<TextView>(R.id.effortRequired)
            
            if (tip.potentialGain != null) {
                expectedImpactView.text = getString(R.string.percentage_format, tip.potentialGain)
            } else {
                expectedImpactView.text = getString(R.string.no_data_general)
            }
            
            effortView.text = getEffortText("MEDIUM") // Default for space optimization

            binding.spaceOptimizationContainer.addView(itemView)
        }
    }

    private fun updateSeasonalRecommendations(recommendations: List<SeasonalRecommendation>) {
        if (recommendations.isEmpty()) {
            binding.seasonalTipsCard.isVisible = false
            return
        }

        binding.seasonalTipsCard.isVisible = true
        binding.seasonalTipsContainer.removeAllViews()

        recommendations.forEach { recommendation ->
            val itemView = LayoutInflater.from(requireContext())
                .inflate(android.R.layout.simple_list_item_2, binding.seasonalTipsContainer, false)

            val monthName = resources.getStringArray(R.array.month_names)[recommendation.month - 1]
            val title = if (recommendation.plantName != null) {
                "$monthName - ${recommendation.plantName}"
            } else {
                monthName
            }

            itemView.findViewById<TextView>(android.R.id.text1).text = title
            itemView.findViewById<TextView>(android.R.id.text2).text = recommendation.description

            binding.seasonalTipsContainer.addView(itemView)
        }
    }

    private fun updateAssociationRecommendations(recommendations: List<AssociationRecommendation>) {
        binding.associationTipsCard.isVisible = true
        binding.associationTipsContainer.removeAllViews()
        
        // Enrichir les recommandations existantes avec CompanionPlantingService
        if (recommendations.isNotEmpty()) {
            recommendations.forEach { recommendation ->
                addAssociationRecommendationView(recommendation)
            }
        }
        
        // Ajouter des conseils supplémentaires du CompanionPlantingService
        addCompanionPlantingAdvice()
    }
    
    private fun addAssociationRecommendationView(recommendation: AssociationRecommendation) {
        val itemView = LayoutInflater.from(requireContext())
            .inflate(R.layout.item_association_recommendation, binding.associationTipsContainer, false)

        itemView.findViewById<TextView>(R.id.primaryPlant).text = recommendation.primaryPlant
        itemView.findViewById<TextView>(R.id.companionPlants).text = recommendation.companionPlants.joinToString(", ")
        itemView.findViewById<TextView>(R.id.benefits).text = recommendation.benefits.joinToString(", ")
        
        val improvementView = itemView.findViewById<TextView>(R.id.expectedImprovement)
        if (recommendation.expectedImprovement != null) {
            improvementView.text = getString(R.string.percentage_format, recommendation.expectedImprovement)
        } else {
            improvementView.text = getString(R.string.no_data_general)
        }

        binding.associationTipsContainer.addView(itemView)
    }
    
    private fun addCompanionPlantingAdvice() {
        // Récupérer les plantes du jardin depuis les statistiques
        val statistics = statisticsViewModel.statistics.value ?: return
        val plantNames = mutableListOf<String>()
        
        // Collecter les noms de plantes depuis les différentes sources
        statistics.rankings.topProductivePlants.forEach { ranking ->
            plantNames.add(ranking.plantName)
        }
        
        if (plantNames.isEmpty()) return
        
        // Obtenir les bonnes associations existantes
        val goodCompanionships = companionPlantingService.findGoodCompanionshipsByPlant(plantNames)
        goodCompanionships.forEach { (plant, companions) ->
            addCompanionshipAdviceView(
                title = getString(R.string.good_companions_for, plant),
                description = getString(R.string.companion_benefits_desc, companions.joinToString(", ")),
                benefits = listOf(getString(R.string.improved_yield), getString(R.string.pest_control)),
                isGoodAdvice = true
            )
        }
        
        // Obtenir les mauvaises associations à éviter
        val badCompanionships = companionPlantingService.findBadCompanionshipsByPlant(plantNames)
        badCompanionships.forEach { (plant, antagonists) ->
            addCompanionshipAdviceView(
                title = getString(R.string.avoid_combinations_for, plant),
                description = getString(R.string.antagonist_warning_desc, antagonists.joinToString(", ")),
                benefits = listOf(getString(R.string.avoid_growth_issues)),
                isGoodAdvice = false
            )
        }
        
        // Suggérer de nouvelles plantes compagnes
        val suggestions = companionPlantingService.suggestCompanionPlants(plantNames)
        suggestions.entries.take(3).forEach { (plant, suggestedCompanions) ->
            addCompanionshipAdviceView(
                title = getString(R.string.suggested_companions_for, plant),
                description = getString(R.string.consider_adding_companions, suggestedCompanions.take(3).joinToString(", ")),
                benefits = listOf(getString(R.string.improved_yield), getString(R.string.space_optimization)),
                isGoodAdvice = true
            )
        }
    }
    
    private fun addCompanionshipAdviceView(
        title: String,
        description: String,
        benefits: List<String>,
        isGoodAdvice: Boolean
    ) {
        val itemView = LayoutInflater.from(requireContext())
            .inflate(R.layout.item_association_recommendation, binding.associationTipsContainer, false)

        itemView.findViewById<TextView>(R.id.primaryPlant).text = title
        itemView.findViewById<TextView>(R.id.companionPlants).text = description
        itemView.findViewById<TextView>(R.id.benefits).text = benefits.joinToString(", ")
        
        val improvementView = itemView.findViewById<TextView>(R.id.expectedImprovement)
        if (isGoodAdvice) {
            improvementView.text = getString(R.string.positive_impact)
        } else {
            improvementView.text = getString(R.string.prevent_issues)
        }

        binding.associationTipsContainer.addView(itemView)
    }

    private fun updateImprovementSuggestions(suggestions: List<ImprovementSuggestion>) {
        if (suggestions.isEmpty()) {
            binding.improvementSuggestionsCard.isVisible = false
            return
        }

        binding.improvementSuggestionsCard.isVisible = true
        binding.improvementSuggestionsContainer.removeAllViews()

        suggestions.forEach { suggestion ->
            val itemView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_improvement_suggestion, binding.improvementSuggestionsContainer, false)

            itemView.findViewById<TextView>(R.id.description).text = suggestion.description
            
            val expectedImpactView = itemView.findViewById<TextView>(R.id.expectedImpact)
            val effortView = itemView.findViewById<TextView>(R.id.effortRequired)
            
            if (suggestion.expectedImpact != null) {
                expectedImpactView.text = getString(R.string.percentage_format, suggestion.expectedImpact)
            } else {
                expectedImpactView.text = getString(R.string.no_data_general)
            }
            
            effortView.text = getEffortText(suggestion.effort)

            binding.improvementSuggestionsContainer.addView(itemView)
        }
    }

    private fun getDifficultyText(difficulty: String): String {
        return when (difficulty) {
            "EASY" -> getString(R.string.difficulty_easy)
            "MEDIUM" -> getString(R.string.difficulty_medium)
            "HARD" -> getString(R.string.difficulty_hard)
            else -> getString(R.string.difficulty_medium)
        }
    }

    private fun getPriorityText(priority: String): String {
        return when (priority) {
            "HIGH" -> getString(R.string.priority_high)
            "MEDIUM" -> getString(R.string.priority_medium)
            "LOW" -> getString(R.string.priority_low)
            else -> getString(R.string.priority_medium)
        }
    }

    private fun getEffortText(effort: String): String {
        return when (effort) {
            "LOW" -> getString(R.string.effort_low)
            "MEDIUM" -> getString(R.string.effort_medium)
            "HIGH" -> getString(R.string.effort_high)
            else -> getString(R.string.effort_medium)
        }
    }

    private fun getAreaText(area: String): String {
        return when (area) {
            "PRODUCTIVITY" -> getString(R.string.area_productivity)
            "EFFICIENCY" -> getString(R.string.area_efficiency)
            "DIVERSITY" -> getString(R.string.area_diversity)
            "BUDGET" -> getString(R.string.area_budget)
            else -> area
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): RecommendationsTabFragment = RecommendationsTabFragment()
    }
}