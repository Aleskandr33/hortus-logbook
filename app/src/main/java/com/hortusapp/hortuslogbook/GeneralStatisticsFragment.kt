package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import dagger.hilt.android.AndroidEntryPoint
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.hortusapp.hortuslogbook.databinding.FragmentGeneralStatisticsBinding
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Fragment principal pour les statistiques générales avec onglets
 */
@AndroidEntryPoint
class GeneralStatisticsFragment : Fragment() {

    private var _binding: FragmentGeneralStatisticsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: GeneralStatisticsViewModel by activityViewModels()

    private lateinit var viewPagerAdapter: GeneralStatisticsPagerAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGeneralStatisticsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewPager()
        setupTabLayout()
        setupYearSelector()
        setupAggregationSelector()
        observeUiState()
        observeStatistics()
        setupRefreshButton()
    }

    private fun setupViewPager() {
        viewPagerAdapter = GeneralStatisticsPagerAdapter(this)
        binding.viewPager.adapter = viewPagerAdapter

        // Garder tous les fragments en mémoire pour qu'ils reçoivent les mises à jour
        binding.viewPager.offscreenPageLimit = 4 // 4 onglets au total
    }

    private fun setupTabLayout() {
        val tabTitles = arrayOf(
            R.string.garden_overview_tab,
            R.string.rankings_tab,
            R.string.trends_tab,
            R.string.budget_tab
        )

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = getString(tabTitles[position])
        }.attach()

        // Observer les changements d'onglets
        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                tab?.position?.let { position ->
                    viewModel.selectTab(position)
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { uiState ->
                    updateLoadingState(uiState.isLoading)
                    updateErrorState(uiState.error)
                    updateDataVisibility(uiState.hasData)
                    updateAverageModeLabel(uiState)

                    // Synchroniser l'onglet sélectionné
                    if (binding.viewPager.currentItem != uiState.selectedTab) {
                        binding.viewPager.setCurrentItem(uiState.selectedTab, true)
                    }
                }
            }
        }
    }

    private fun updateAverageModeLabel(uiState: GeneralStatisticsUiState) {
        val showLabel = uiState.aggregationMode == AggregationMode.AVERAGE && uiState.selectedYear == null
        if (showLabel) {
            val activeYearCount = viewModel.statistics.value?.gardenOverview?.activeYearCount ?: 0
            binding.averageModeLabel.text = if (activeYearCount > 0) {
                getString(R.string.average_mode_label_with_count, activeYearCount)
            } else {
                getString(R.string.average_mode_label)
            }
            binding.averageModeLabel.isVisible = true
        } else {
            binding.averageModeLabel.isVisible = false
        }
    }

    private fun observeStatistics() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.statistics.collect { _ ->
                    // Mettre à jour le label de mode Moyenne avec le compte d'années réel
                    updateAverageModeLabel(viewModel.uiState.value)
                }
            }
        }
    }

    private fun setupYearSelector() {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        
        // Supprimer tous les chips existants et recréer proprement
        binding.yearChipGroup.removeAllViews()
        
        // Configuration du ChipGroup pour sélection unique
        binding.yearChipGroup.isSingleSelection = true
        
        // Ajouter le chip "Toutes les années" en premier
        val allYearsChip = Chip(requireContext())
        allYearsChip.id = R.id.chipAllYears
        allYearsChip.text = getString(R.string.all_years)
        allYearsChip.isCheckable = true
        allYearsChip.setChipBackgroundColorResource(android.R.color.transparent)
        allYearsChip.tag = null // Tag null pour toutes les années
        allYearsChip.isChecked = true // Sélectionné par défaut
        binding.yearChipGroup.addView(allYearsChip)
        
        // Ajouter les chips pour les années récentes (les 5 dernières années + année actuelle)
        val startYear = maxOf(2020, currentYear - 4)
        for (year in startYear..currentYear) {
            val chip = Chip(requireContext())
            chip.id = year // Utiliser l'année comme ID unique
            chip.text = String.format(java.util.Locale.getDefault(), "%d", year)
            chip.isCheckable = true
            chip.setChipBackgroundColorResource(android.R.color.transparent)
            
            // Stocker l'année dans le tag pour la récupération
            chip.tag = year
            
            // Ajouter le chip au groupe
            binding.yearChipGroup.addView(chip)
        }
        
        // Gérer la sélection
        binding.yearChipGroup.setOnCheckedStateChangeListener { group, checkedIds ->
            // Avec la nouvelle API, on reçoit une liste d'IDs cochés
            val checkedId = checkedIds.firstOrNull()
            val isAllYears = checkedId == null || checkedId == R.id.chipAllYears

            // Montrer le sélecteur de mode d'agrégation uniquement en vue "Toutes les années"
            binding.aggregationChipGroup.isVisible = isAllYears

            if (checkedId != null) {
                val selectedChip = group.findViewById<Chip>(checkedId)
                val selectedYear = if (checkedId == R.id.chipAllYears) {
                    null // Toutes les années
                } else {
                    selectedChip?.tag as? Int
                }
                viewModel.selectYear(selectedYear)
            } else {
                // Aucun chip sélectionné, par défaut "toutes les années"
                viewModel.selectYear(null)
            }
        }
    }

    private fun setupAggregationSelector() {
        binding.aggregationChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            val mode = if (checkedId == R.id.chipAggregationAverage) AggregationMode.AVERAGE else AggregationMode.SUM
            viewModel.selectAggregationMode(mode)
        }
    }

    private fun setupRefreshButton() {
        binding.refreshButton.setOnClickListener {
            viewModel.refreshStatistics()
        }
        // Bilan de saison (phase 10.8)
        binding.seasonReviewButton.setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, SeasonReviewFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }
    }

    private fun updateLoadingState(isLoading: Boolean) {
        binding.progressBar.isVisible = isLoading
        binding.refreshButton.isEnabled = !isLoading
        
        if (isLoading) {
            binding.loadingText.isVisible = true
            binding.loadingText.text = getString(R.string.loading_statistics)
        } else {
            binding.loadingText.isVisible = false
        }
    }

    private fun updateErrorState(error: String?) {
        if (error != null) {
            Snackbar.make(binding.root, error, Snackbar.LENGTH_LONG)
                .setAction(R.string.retry) {
                    viewModel.refreshStatistics()
                }
                .show()
        }
    }

    private fun updateDataVisibility(hasData: Boolean) {
        binding.contentContainer.isVisible = hasData
        binding.emptyStateContainer.isVisible = !hasData && !binding.progressBar.isVisible
        
        if (!hasData && !binding.progressBar.isVisible) {
            binding.emptyStateText.text = getString(R.string.no_data_general)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): GeneralStatisticsFragment {
            return GeneralStatisticsFragment()
        }
    }
}

/**
 * Adaptateur pour le ViewPager2 avec les différents onglets de statistiques
 */
class GeneralStatisticsPagerAdapter(fragment: Fragment) : FragmentStateAdapter(fragment) {

    override fun getItemCount(): Int = 4

    override fun createFragment(position: Int): Fragment {
        return when (position) {
            0 -> GardenOverviewTabFragment.newInstance()
            1 -> RankingsTabFragment.newInstance()
            2 -> TrendsTabFragment.newInstance()
            3 -> BudgetTabFragment.newInstance()
            else -> throw IllegalArgumentException("Invalid tab position: $position")
        }
    }
}