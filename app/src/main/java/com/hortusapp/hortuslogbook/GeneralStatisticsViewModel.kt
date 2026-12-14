package com.hortusapp.hortuslogbook

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject


/**
 * ViewModel pour les statistiques générales du jardin
 */
@HiltViewModel
class GeneralStatisticsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val database: GardenDatabase,
    private val settingsManager: SettingsManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(GeneralStatisticsUiState())
    val uiState: StateFlow<GeneralStatisticsUiState> = _uiState.asStateFlow()

    private val _statistics = MutableStateFlow<GeneralStatistics?>(null)
    val statistics: StateFlow<GeneralStatistics?> = _statistics.asStateFlow()

    // Devise courante exposée comme StateFlow (default "€")
    val currency: StateFlow<String> = settingsManager.currency
        .stateIn(viewModelScope, SharingStarted.Eagerly, "€")

    init {
        loadStatistics()
    }

    fun selectYear(year: Int?) {
        _uiState.value = _uiState.value.copy(selectedYear = year)
        loadStatistics()
    }

    fun selectAggregationMode(mode: AggregationMode) {
        _uiState.value = _uiState.value.copy(aggregationMode = mode)
        loadStatistics()
    }

    private fun loadStatistics() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)

            try {
                val stats = GeneralStatisticsCalculator.calculateGeneralStatistics(
                    context = appContext,
                    database = database,
                    selectedYear = _uiState.value.selectedYear,
                    aggregationMode = _uiState.value.aggregationMode
                )

                _statistics.value = stats
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    hasData = true,
                    error = null
                )

            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    hasData = false,
                    error = e.message ?: "Unknown error occurred"
                )
            }
        }
    }

    fun refreshStatistics() {
        loadStatistics()
    }

    fun selectTab(tabIndex: Int) {
        _uiState.value = _uiState.value.copy(selectedTab = tabIndex)
    }
}

/**
 * État de l'interface utilisateur pour les statistiques générales
 */
data class GeneralStatisticsUiState(
    val isLoading: Boolean = false,
    val hasData: Boolean = false,
    val error: String? = null,
    val selectedTab: Int = 0,
    val selectedYear: Int? = null,
    val aggregationMode: AggregationMode = AggregationMode.SUM
)