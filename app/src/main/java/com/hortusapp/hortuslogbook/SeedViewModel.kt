package com.hortusapp.hortuslogbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hortusapp.hortuslogbook.constants.ProductCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SeedViewModel @Inject constructor(
    private val repository: SeedRepository,
    private val seedDao: SeedDao
) : ViewModel() {

    private val _selectedCategories = MutableStateFlow<Set<ProductCategory>>(emptySet())
    val selectedCategories: StateFlow<Set<ProductCategory>> = _selectedCategories.asStateFlow()

    private val _filteredSeeds = MutableStateFlow<List<Seed>>(emptyList())
    val filteredSeeds: StateFlow<List<Seed>> = _filteredSeeds.asStateFlow()

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch(Dispatchers.Default) {
            repository.getAllSeeds()
                .collect { seeds ->
                    _filteredSeeds.value = seeds
                }
        }
    }

    fun updateCategoryFilters(categories: Set<ProductCategory>) {
        _selectedCategories.value = categories
        updateFilters()
    }

    private fun updateFilters() {
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                repository.getAllSeeds(),
                _selectedCategories
            ) { seeds, categories ->
                if (categories.isEmpty()) seeds
                else seeds.filter { seed ->
                    categories.contains(ProductCategory.fromStorageKey(seed.categoryKey))
                }
            }.collect { seeds ->
                _filteredSeeds.value = seeds
            }
        }
    }

    suspend fun insertSeed(seed: Seed): Long =
        repository.insertSeed(seed)

    suspend fun updateSeed(seed: Seed, oldPhotoPath: String?) =
        repository.updateSeed(seed, oldPhotoPath)

    suspend fun deleteSeed(seed: Seed) =
        repository.deleteSeed(seed)

    suspend fun getAllSeedsForExport(): List<Seed> =
        repository.getAllSeeds().first()

    fun getSeedById(seedId: Int): Flow<Seed?> =
        seedDao.getSeedById(seedId)

}