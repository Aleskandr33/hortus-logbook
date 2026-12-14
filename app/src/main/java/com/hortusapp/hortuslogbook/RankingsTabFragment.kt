package com.hortusapp.hortuslogbook

import dagger.hilt.android.AndroidEntryPoint
import android.os.Bundle
import android.view.LayoutInflater
import java.util.Locale
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.hortusapp.hortuslogbook.databinding.FragmentRankingsTabBinding
import kotlinx.coroutines.launch

/**
 * Fragment pour l'onglet "Classements"
 */
@AndroidEntryPoint
class RankingsTabFragment : Fragment() {

    private var _binding: FragmentRankingsTabBinding? = null
    private val binding get() = _binding!!

    private val statisticsViewModel: GeneralStatisticsViewModel by activityViewModels()

    private lateinit var productivityAdapter: PlantRankingAdapter
    private lateinit var yieldAdapter: PlantRankingAdapter
    private lateinit var frequencyAdapter: PlantRankingAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRankingsTabBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerViews()
        observeStatistics()
    }

    private fun setupRecyclerViews() {
        productivityAdapter = PlantRankingAdapter()
        yieldAdapter = PlantRankingAdapter()
        frequencyAdapter = PlantRankingAdapter()

        binding.topProductivePlantsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = productivityAdapter
            isNestedScrollingEnabled = false
            // Forcer le RecyclerView à recalculer sa hauteur
            setHasFixedSize(false)
        }

        binding.bestYieldPerAreaRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = yieldAdapter
        }

        binding.mostCultivatedPlantsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = frequencyAdapter
        }
    }

    private fun observeStatistics() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                statisticsViewModel.statistics.collect { statistics ->
                    if (statistics != null) {
                        updateRankings(statistics.rankings)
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

    private fun updateRankings(rankings: GardenRankings) {
        // Adapter les données pour l'affichage avec positions correctes
        val productivityItems = rankings.topProductivePlants.mapIndexed { index, ranking -> 
            PlantRankingItem.ProductivityItem(ranking, index + 1) 
        }
        
        
        // Utiliser LinearLayout pour éviter les problèmes de RecyclerView
        updateProductivityLinearLayout(productivityItems)
        
        yieldAdapter.submitList(rankings.bestYieldPerArea.mapIndexed { index, ranking -> 
            PlantRankingItem.YieldItem(ranking, index + 1) 
        })
        
        frequencyAdapter.submitList(rankings.mostCultivatedPlants.mapIndexed { index, ranking -> 
            PlantRankingItem.FrequencyItem(ranking, index + 1) 
        })

        // Masquer les sections vides
        binding.topProductivePlantsCard.isVisible = rankings.topProductivePlants.isNotEmpty()
        binding.bestYieldPerAreaCard.isVisible = rankings.bestYieldPerArea.isNotEmpty()
        binding.mostCultivatedPlantsCard.isVisible = rankings.mostCultivatedPlants.isNotEmpty()
    }
    
    private fun updateProductivityLinearLayout(items: List<PlantRankingItem.ProductivityItem>) {
        binding.topProductivePlantsContainer.removeAllViews()
        
        items.forEach { item ->
            val itemView = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_plant_ranking, binding.topProductivePlantsContainer, false)
            
            val rankingPosition = itemView.findViewById<android.widget.TextView>(R.id.rankingPosition)
            val plantName = itemView.findViewById<android.widget.TextView>(R.id.plantName)
            val primaryMetric = itemView.findViewById<android.widget.TextView>(R.id.primaryMetric)
            val secondaryMetric = itemView.findViewById<android.widget.TextView>(R.id.secondaryMetric)
            
            rankingPosition.text = String.format(Locale.getDefault(), "%d", item.position)
            plantName.text = item.ranking.displayName
            primaryMetric.text = item.ranking.formatProduction(requireContext())
            secondaryMetric.text = ""
            
            binding.topProductivePlantsContainer.addView(itemView)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): RankingsTabFragment {
            return RankingsTabFragment()
        }
    }
}