package com.hortusapp.hortuslogbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

/** Bilan de saison (phase 10.8). */
@HiltViewModel
class SeasonReviewViewModel @Inject constructor(
    private val database: GardenDatabase,
    private val settingsManager: SettingsManager
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val years: List<Int> = emptyList(),
        val selectedYear: Int? = null,
        val review: SeasonReview? = null,
        val currency: String = ""
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var activities: List<GardenActivity> = emptyList()
    private var seeds: List<Seed> = emptyList()
    private var perennials: List<Perennial> = emptyList()
    private var seedAssociations: List<ActivitySeedAssociation> = emptyList()
    private var perennialAssociations: List<ActivityPerennialAssociation> = emptyList()

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                activities = database.gardenActivityDao().getAllActivities().first()
                seeds = database.seedDao().getAllSeeds().first()
                perennials = database.perennialDao().getAllPerennials().first()
                val associationDao = database.activityPlantAssociationDao()
                seedAssociations = associationDao.getAllActivitySeedAssociations().first()
                perennialAssociations = associationDao.getAllActivityPerennialAssociations().first()
            }
            val years = SeasonReviewCalculator.yearsWithActivity(activities)
            _state.value = UiState(
                loading = false,
                years = years,
                currency = settingsManager.currency.first()
            )
            defaultYear(years)?.let { selectYear(it) }
        }
    }

    /**
     * Année proposée à l'ouverture : l'année en cours, ou la précédente en janvier
     * et février (la saison vient de se terminer).
     */
    private fun defaultYear(years: List<Int>): Int? {
        val today = LocalDate.now()
        val preferred = if (today.monthValue <= 2) today.year - 1 else today.year
        return when {
            preferred in years -> preferred
            today.year in years -> today.year
            else -> years.firstOrNull()
        }
    }

    fun selectYear(year: Int) {
        viewModelScope.launch {
            val review = withContext(Dispatchers.Default) {
                SeasonReviewCalculator.compute(year, activities, seeds, perennials, seedAssociations, perennialAssociations)
            }
            _state.value = _state.value.copy(selectedYear = year, review = review)
        }
    }
}
