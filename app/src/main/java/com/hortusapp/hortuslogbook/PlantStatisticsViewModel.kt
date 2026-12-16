package com.hortusapp.hortuslogbook

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlantStatisticsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
    private val activityPlantRepository: ActivityPlantAssociationRepository,
    private val database: GardenDatabase
) : ViewModel() {

    private val args = PlantStatisticsArgs(
        plantId = savedStateHandle.get<Int>("plant_id") ?: 0,
        plantName = savedStateHandle.get<String>("plant_name") ?: "",
        plantVariety = savedStateHandle.get<String>("plant_variety"),
        plantPhotoPath = savedStateHandle.get<String>("plant_photo_path"),
        isPerennial = savedStateHandle.get<Boolean>("is_perennial") ?: false,
        plantTypeKey = savedStateHandle.get<String>("plant_type_key"),
        productCategoryKey = savedStateHandle.get<String>("product_category_key")
    )

    private val _statistics = MutableStateFlow<PlantStatistics?>(null)
    val statistics: StateFlow<PlantStatistics?> = _statistics

    init {
        loadStatistics()
    }

    private fun loadStatistics() {
        viewModelScope.launch {
            // Récupérer les activités associées à la plante
            val activities = if (args.isPerennial) {
                activityPlantRepository.getActivitiesForPerennial(args.plantId).first()
            } else {
                activityPlantRepository.getActivitiesForSeed(args.plantId).first()
            }

            if (activities.isEmpty()) {
                _statistics.value = PlantStatistics(
                    plantId = args.plantId,
                    plantName = args.plantName,
                    plantVariety = args.plantVariety
                )
                return@launch
            }

            // Calculer les statistiques
            val stats = PlantStatisticsCalculator.calculateStatistics(
                context = appContext,
                plantId = args.plantId,
                plantName = args.plantName,
                plantVariety = args.plantVariety,
                isPerennial = args.isPerennial,
                plantType = args.plantType,
                productCategory = args.productCategory,
                activities = activities,
                database = database
            ).copy(germinationByYear = Germination.summaryByYear(activities))

            _statistics.value = stats
        }
    }
}