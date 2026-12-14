package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.widget.TextView

class LegendTabFragment : Fragment() {
    
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyMessage: TextView
    private lateinit var adapter: GardenLegendAdapter
    private var plantType: PlantType = PlantType.ANNUAL
    private var pendingItems: List<GardenLegendAdapter.LegendItem>? = null
    
    enum class PlantType {
        ANNUAL, PERENNIAL
    }
    
    companion object {
        private const val ARG_PLANT_TYPE = "plant_type"
        
        fun newInstance(plantType: PlantType): LegendTabFragment {
            val fragment = LegendTabFragment()
            val args = Bundle()
            args.putSerializable(ARG_PLANT_TYPE, plantType)
            fragment.arguments = args
            return fragment
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            plantType = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                it.getSerializable(ARG_PLANT_TYPE, PlantType::class.java)!!
            } else {
                @Suppress("DEPRECATION")
                it.getSerializable(ARG_PLANT_TYPE) as PlantType
            }
        }
    }
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_legend_tab, container, false)
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        recyclerView = view.findViewById(R.id.legend_recycler_view)
        emptyMessage = view.findViewById(R.id.legend_empty_message)
        
        setupRecyclerView()
        setupEmptyMessage()
        
        // Si des items étaient en attente, les appliquer maintenant
        pendingItems?.let { items ->
            adapter.updateItems(items)
            updateVisibility()
            pendingItems = null
        }
    }
    
    private fun setupRecyclerView() {
        adapter = GardenLegendAdapter()
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter
        recyclerView.addItemDecoration(DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL))
    }
    
    private fun setupEmptyMessage() {
        emptyMessage.text = when (plantType) {
            PlantType.ANNUAL -> getString(R.string.no_annual_plants)
            PlantType.PERENNIAL -> getString(R.string.no_perennial_plants)
        }
    }
    
    fun updateLegendItems(items: List<GardenLegendAdapter.LegendItem>) {
        if (::adapter.isInitialized) {
            adapter.updateItems(items)
            updateVisibility()
        } else {
            // Si l'adapter n'est pas encore initialisé, stocker les items pour plus tard
            pendingItems = items
        }
    }
    
    private fun updateVisibility() {
        val isEmpty = adapter.isEmpty()
        recyclerView.isVisible = !isEmpty
        emptyMessage.isVisible = isEmpty
    }
    
    fun isEmpty(): Boolean {
        return if (::adapter.isInitialized) {
            adapter.isEmpty()
        } else {
            pendingItems?.isEmpty() ?: true
        }
    }
}