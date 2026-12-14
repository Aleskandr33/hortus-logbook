package com.hortusapp.hortuslogbook

import android.os.Bundle
import android.view.View
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.hortusapp.hortuslogbook.databinding.FragmentSearchBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class SearchFragment : Fragment(R.layout.fragment_search) {

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SearchViewModel by viewModels()
    private lateinit var searchAdapter: SearchAdapter

    companion object {
        const val ARG_HIGHLIGHT_ID = "highlight_item_id"
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentSearchBinding.bind(view)

        setupSearchView()
        setupRecyclerView()
        observeResults()
    }

    private fun setupSearchView() {
        binding.searchView.isIconified = false
        binding.searchView.requestFocus()
        binding.searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                viewModel.setQuery(newText.orEmpty())
                return true
            }
        })
    }

    private fun setupRecyclerView() {
        searchAdapter = SearchAdapter(
            onResultClick = { item -> navigateToResult(item) },
            onSeeAllClick = { type -> navigateToList(type) }
        )
        binding.searchRecyclerView.apply {
            adapter = searchAdapter
            layoutManager = LinearLayoutManager(requireContext())
        }
    }

    private fun observeResults() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.searchResults.collect { sections ->
                    searchAdapter.submitResults(sections)
                    val queryNotEmpty = binding.searchView.query.isNotBlank()
                    binding.emptyStateText.isVisible = queryNotEmpty && sections.isEmpty()
                    binding.searchRecyclerView.isVisible = sections.isNotEmpty()
                }
            }
        }
    }

    private fun navigateToResult(item: SearchResultItem) {
        val args = Bundle().apply {
            putInt(ARG_HIGHLIGHT_ID, item.id)
        }
        val fragment: Fragment = when (item.type) {
            SearchResultType.SEED -> SeedListFragment().apply { arguments = args }
            SearchResultType.PERENNIAL -> PerennialListFragment().apply { arguments = args }
            SearchResultType.ACTIVITY -> LogFragment().apply { arguments = args }
            SearchResultType.TODO_ACTIVITY -> TodoFragment().apply { arguments = args }
            SearchResultType.NOTE -> NoteListFragment().apply { arguments = args }
        }
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun navigateToList(type: SearchResultType) {
        val fragment: Fragment = when (type) {
            SearchResultType.SEED -> SeedListFragment()
            SearchResultType.PERENNIAL -> PerennialListFragment()
            SearchResultType.ACTIVITY -> LogFragment()
            SearchResultType.TODO_ACTIVITY -> TodoFragment()
            SearchResultType.NOTE -> NoteListFragment()
        }
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
