package com.hortusapp.hortuslogbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hortusapp.hortuslogbook.constants.PlantType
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
class PerennialViewModel @Inject constructor(
    private val repository: PerennialRepository,
    private val perennialDao: PerennialDao
) : ViewModel() {

    private val _selectedTypes = MutableStateFlow<Set<PlantType>>(emptySet())
    val selectedTypes: StateFlow<Set<PlantType>> = _selectedTypes.asStateFlow()

    private val _filteredPerennials = MutableStateFlow<List<Perennial>>(emptyList())
    val filteredPerennials: StateFlow<List<Perennial>> = _filteredPerennials.asStateFlow()

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch(Dispatchers.Default) {
            repository.getAllPerennials()
                .collect { perennials ->
                    _filteredPerennials.value = perennials
                }
        }
    }

    fun updateTypeFilters(types: Set<PlantType>) {
        _selectedTypes.value = types
        updateFilters()
    }

    private fun updateFilters() {
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                repository.getAllPerennials(),
                _selectedTypes
            ) { perennials, types ->
                if (types.isEmpty()) perennials
                else perennials.filter { perennial ->
                    types.contains(PlantType.fromStorageKey(perennial.typeKey))
                }
            }.collect { perennials ->
                _filteredPerennials.value = perennials
            }
        }
    }

    suspend fun insertPerennial(perennial: Perennial): Long =
        repository.insertPerennial(perennial)

    suspend fun updatePerennial(perennial: Perennial, oldPhotoPath: String?) =
        repository.updatePerennial(perennial, oldPhotoPath)

    suspend fun deletePerennial(perennial: Perennial) =
        repository.deletePerennial(perennial)

    /** Nombre d'emplacements de cette vivace sur les plans du jardin. */
    suspend fun countGardenPlanPlacements(perennial: Perennial): Int =
        perennialDao.countPlacementsForPerennial(perennial.id)

    suspend fun getAllPerennialsForExport(): List<Perennial> =
        repository.getAllPerennials().first()

    fun getPerennialById(perennialId: Int): Flow<Perennial?> =
        perennialDao.getPerennialById(perennialId)

}