package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.hortusapp.hortuslogbook.databinding.FragmentPlantHistoryBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class PlantHistoryFragment : Fragment() {
    private var _binding: FragmentPlantHistoryBinding? = null
    private val binding get() = _binding!!

    private lateinit var activityAdapter: PlantHistoryAdapter
    @Inject lateinit var activityPlantAssociationRepository: ActivityPlantAssociationRepository

    private var seedId: Int? = null
    private var perennialId: Int? = null
    private var plantName: String? = null

    companion object {
        private const val ARG_SEED_ID = "seed_id"
        private const val ARG_PERENNIAL_ID = "perennial_id"
        private const val ARG_PLANT_NAME = "plant_name"

        fun newInstanceForSeed(seedId: Int, seedName: String): PlantHistoryFragment {
            val fragment = PlantHistoryFragment()
            val args = Bundle()
            args.putInt(ARG_SEED_ID, seedId)
            args.putString(ARG_PLANT_NAME, seedName)
            fragment.arguments = args
            return fragment
        }

        fun newInstanceForPerennial(perennialId: Int, perennialName: String): PlantHistoryFragment {
            val fragment = PlantHistoryFragment()
            val args = Bundle()
            args.putInt(ARG_PERENNIAL_ID, perennialId)
            args.putString(ARG_PLANT_NAME, perennialName)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            seedId = if (it.containsKey(ARG_SEED_ID)) it.getInt(ARG_SEED_ID) else null
            perennialId = if (it.containsKey(ARG_PERENNIAL_ID)) it.getInt(ARG_PERENNIAL_ID) else null
            plantName = it.getString(ARG_PLANT_NAME)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlantHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        (activity as? AppCompatActivity)?.supportActionBar?.apply {
            title = getString(R.string.plant_history_title, plantName)
            setDisplayHomeAsUpEnabled(true)
        }

        setupRecyclerView()

        binding.emptyStateLayout.visibility = View.GONE
        binding.activitiesRecyclerView.visibility = View.GONE
        binding.progressBar.visibility = View.VISIBLE

        loadActivities()
    }

    private fun setupRecyclerView() {
        activityAdapter = PlantHistoryAdapter()

        binding.activitiesRecyclerView.apply {
            adapter = activityAdapter
            layoutManager = LinearLayoutManager(requireContext())
            addItemDecoration(DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL))
        }
    }


    private fun loadActivities() {
        viewLifecycleOwner.lifecycleScope.launch {
            when {
                seedId != null -> {
                    Log.d("PlantHistoryFragment", "Loading activities for seed ID: $seedId")
                    activityPlantAssociationRepository.getActivitiesForSeed(seedId!!).collect { activities ->
                        Log.d("PlantHistoryFragment", "Received ${activities.size} activities for seed")
                        showActivities(activities)
                    }
                }
                perennialId != null -> {
                    Log.d("PlantHistoryFragment", "Loading activities for perennial ID: $perennialId")
                    activityPlantAssociationRepository.getActivitiesForPerennial(perennialId!!).collect { activities ->
                        Log.d("PlantHistoryFragment", "Received ${activities.size} activities for perennial")
                        showActivities(activities)
                    }
                }
                else -> {
                    showActivities(emptyList())
                }
            }
        }
    }

    private fun showActivities(activities: List<GardenActivity>) {
        binding.progressBar.visibility = View.GONE

        if (activities.isEmpty()) {
            binding.emptyStateLayout.visibility = View.VISIBLE
            binding.activitiesRecyclerView.visibility = View.GONE
        } else {
            binding.emptyStateLayout.visibility = View.GONE
            binding.activitiesRecyclerView.visibility = View.VISIBLE

            // Tri des activités par date (du plus récent au plus ancien)
            val sortedActivities = activities.sortedByDescending { it.date }
            activityAdapter.submitList(sortedActivities)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}