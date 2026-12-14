package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import dagger.hilt.android.AndroidEntryPoint
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.hortusapp.hortuslogbook.databinding.FragmentLogBinding
import com.hortusapp.hortuslogbook.constants.ActivityType
import kotlinx.coroutines.launch

@AndroidEntryPoint
class LogFragment : Fragment(R.layout.fragment_log) {
    private var _binding: FragmentLogBinding? = null
    private val binding get() = _binding!!
    private val viewModel: GardenViewModel by activityViewModels()
    private lateinit var activityAdapter: SimpleActivityAdapter
    private val selectedTypes = mutableSetOf<ActivityType>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentLogBinding.bind(view)

        setupRecyclerView()
        setupFilterButton()
        observeActivities()
    }

    private fun setupFilterButton() {
        binding.filterButton.setOnClickListener {
            ActivityTypeSelector(
                context = requireContext(),
                items = ActivityType.entries,
                initialSelection = selectedTypes,
                onTypesSelected = { types ->
                    selectedTypes.clear()
                    selectedTypes.addAll(types)
                    updateTypeButtonText()
                    viewModel.updateLogFilter(types)
                }
            ).show()
        }
    }

    private fun setupRecyclerView() {
        activityAdapter = SimpleActivityAdapter { activity ->
            // Ouvrir le dialogue de modification de l'activité
            openEditActivityDialog(activity)
        }

        binding.logRecyclerView.apply {
            adapter = activityAdapter
            layoutManager = LinearLayoutManager(context)
        }
    }

    private fun openEditActivityDialog(activity: GardenActivity) {
        // Utiliser le dialogue existant pour modifier l'activité
        // Utiliser une classe locale pour capturer la référence au dialogue
        class DialogHelper {
            lateinit var dialog: ActivityFormDialog
            
            fun create() {
                dialog = ActivityFormDialog(
                    context = requireContext(),
                    lifecycleOwner = viewLifecycleOwner,
                    selectedDate = activity.date,
                    existingActivity = activity,
                    onActivityCreated = { updatedActivity, _ ->
                        // Mettre à jour l'activité dans la base de données
                        viewLifecycleOwner.lifecycleScope.launch {
                            viewModel.editActivity(updatedActivity)
                            dialog.saveAssociatedPlants(updatedActivity.id)
                        }
                    }
                )
                dialog.show()
            }
        }
        
        DialogHelper().create()
    }

    private fun observeActivities() {
        val highlightId = arguments?.getInt(SearchFragment.ARG_HIGHLIGHT_ID, -1) ?: -1
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.filteredLogActivities
                .flowWithLifecycle(viewLifecycleOwner.lifecycle, Lifecycle.State.STARTED)
                .collect { activities ->
                    if (highlightId != -1) {
                        val position = activities.indexOfFirst { it.id.toInt() == highlightId }
                        activityAdapter.submitList(activities) {
                            if (position >= 0) {
                                binding.logRecyclerView.post {
                                    binding.logRecyclerView.scrollToPosition(position)
                                }
                                arguments?.remove(SearchFragment.ARG_HIGHLIGHT_ID)
                            }
                        }
                    } else {
                        activityAdapter.submitList(activities)
                    }
                    updateEmptyState(activities)
                }
        }
    }

    private fun updateTypeButtonText() {
        binding.filterButton.text = when {
            selectedTypes.isEmpty() -> getString(R.string.filter_all_types)
            selectedTypes.size == 1 -> selectedTypes.first().toLocalizedString(requireContext())
            else -> getString(R.string.filter_selected_count, selectedTypes.size)
        }
    }

    private fun updateEmptyState(activities: List<GardenActivity>) {
        binding.emptyStateText.visibility =
            if (activities.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}