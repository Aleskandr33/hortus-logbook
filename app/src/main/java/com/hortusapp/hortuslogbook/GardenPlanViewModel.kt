package com.hortusapp.hortuslogbook

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hortusapp.hortuslogbook.constants.PlotShape
import com.hortusapp.hortuslogbook.garden.GardenElementsState
import com.hortusapp.hortuslogbook.garden.PathElement
import com.hortusapp.hortuslogbook.garden.PlantPlacementElement
import com.hortusapp.hortuslogbook.garden.toEntity
import com.hortusapp.hortuslogbook.garden.toGardenElementsState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GardenPlanViewModel @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val repository: GardenPlanRepository,
    private val activityPlantsRepository: ActivityPlantAssociationRepository,
    private val gardenActivityRepository: GardenRepository
) : ViewModel() {

    // État pour le plan sélectionné
    private val _selectedPlanId = MutableStateFlow<Int?>(null)
    val selectedPlanId: StateFlow<Int?> = _selectedPlanId.asStateFlow()

    // Liste de tous les plans
    val allPlans = repository.getAllGardenPlans()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    // Plan sélectionné
    val selectedPlan = _selectedPlanId.flatMapLatest { planId ->
        planId?.let { repository.getGardenPlanById(it) } ?: flowOf(null)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Lazily,
        initialValue = null
    )

    // Parcelles du plan sélectionné
    val plotsForSelectedPlan = _selectedPlanId.flatMapLatest { planId ->
        planId?.let { repository.getPlotsForPlan(it) } ?: flowOf(emptyList())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    // Mode de l'éditeur (visualisation ou édition)
    private val _editorMode = MutableStateFlow(EditorMode.VIEW)
    val editorMode: StateFlow<EditorMode> = _editorMode.asStateFlow()

    // Parcelle sélectionnée pour édition
    private val _selectedPlotId = MutableStateFlow<Int?>(null)
    val selectedPlotId: StateFlow<Int?> = _selectedPlotId.asStateFlow()

    // Parcelle sélectionnée - utilisée pour récupérer les informations de la parcelle sélectionnée
    val selectedPlot = combine(
        _selectedPlotId,
        plotsForSelectedPlan
    ) { plotId, plots ->
        plotId?.let { id -> plots.find { it.id == id } }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Lazily,
        initialValue = null
    )

    // ---- NOUVELLE IMPLÉMENTATION POUR LES ÉLÉMENTS DU JARDIN ----

    // États pour les différents types d'éléments du jardin
    private val _gardenElements = MutableStateFlow(GardenElementsState())
    val gardenElements: StateFlow<GardenElementsState> = _gardenElements.asStateFlow()

    // Transformation des anciens placements en éléments du domaine typés
    private val allElementsState = _selectedPlanId.flatMapLatest { planId ->
        planId?.let { 
            repository.getAllPlacementsForPlan(it).map { placements ->
                // Convertir les entités de base de données en liste plate
                val allPlacements = placements.values.flatten()
                // Convertir cette liste en GardenElementsState
                allPlacements.toGardenElementsState()
            }
        } ?: flowOf(GardenElementsState())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = GardenElementsState()
    )

    // ID de l'élément sélectionné
    private val _selectedElementId = MutableStateFlow<Int?>(null)
    val selectedElementId: StateFlow<Int?> = _selectedElementId.asStateFlow()

    // Pour la compatibilité avec le code existant
    val allPlacements = _selectedPlanId.flatMapLatest { planId ->
        planId?.let { repository.getAllPlacementsForPlan(it) } ?: flowOf(emptyMap())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyMap()
    )

    // ID du placement sélectionné
    private val _selectedPlacementId = MutableStateFlow<Int?>(null)
    val selectedPlacementId: StateFlow<Int?> = _selectedPlacementId.asStateFlow()

    init {
        // S'assurer qu'un plan existe et le charger par défaut
        viewModelScope.launch {
            val defaultPlan = repository.getDefaultGardenPlan().firstOrNull()

            if (defaultPlan != null) {
                _selectedPlanId.value = defaultPlan.id
            } else {
                val newPlan = repository.ensureDefaultPlanExists(appContext.getString(R.string.default_garden_name))
                _selectedPlanId.value = newPlan.id
            }
        }
        
        // Observer les changements d'état des éléments
        viewModelScope.launch {
            allElementsState.collect { state ->
                _gardenElements.value = state
            }
        }
    }

    // Méthodes de gestion des plans

    fun selectPlan(planId: Int) {
        _selectedPlanId.value = planId
    }

    fun setDefaultPlan(planId: Int) {
        viewModelScope.launch {
            repository.setDefaultPlan(planId)
        }
    }

    suspend fun createNewPlan(name: String, widthCm: Int, heightCm: Int, gridSizeCm: Int): Int {
        val planId = repository.insertGardenPlan(
            GardenPlan(
                name = name,
                widthCm = widthCm,
                heightCm = heightCm,
                gridSizeCm = gridSizeCm
            )
        ).toInt()

        _selectedPlanId.value = planId
        return planId
    }

    suspend fun updatePlan(plan: GardenPlan) {
        repository.updateGardenPlan(plan)
    }

    suspend fun deletePlan(planId: Int) {
        val plan = repository.getGardenPlanById(planId).firstOrNull() ?: return
        repository.deleteGardenPlan(plan)

        // Si c'était le plan sélectionné, sélectionner un autre plan
        if (_selectedPlanId.value == planId) {
            val defaultPlan = repository.getDefaultGardenPlan().firstOrNull()
            if (defaultPlan != null) {
                _selectedPlanId.value = defaultPlan.id
            } else {
                val firstPlan = repository.getAllGardenPlans().firstOrNull()?.firstOrNull()
                _selectedPlanId.value = firstPlan?.id
            }
        }
    }

    suspend fun duplicatePlan(planId: Int, newName: String): Int {
        return repository.duplicatePlan(planId, newName)
    }

    // Méthodes de gestion des parcelles

    fun selectPlot(plotId: Int?) {
        _selectedPlotId.value = plotId

        // Si on sélectionne une parcelle, désélectionner tout élément
        if (plotId != null) {
            _selectedElementId.value = null
            _selectedPlacementId.value = null
        }
    }

    fun selectElement(id: Int?) {
        _selectedElementId.value = id

        // Si on sélectionne un élément, désélectionner toute parcelle
        if (id != null) {
            _selectedPlotId.value = null
            _selectedPlacementId.value = null
        }
    }

    // Pour compatibilité avec le code existant
    fun setSelectedPlacementId(id: Int?) {
        _selectedPlacementId.value = id
        _selectedElementId.value = id

        // Si on sélectionne un placement, désélectionner toute parcelle
        if (id != null) {
            _selectedPlotId.value = null
        }
    }

    suspend fun createPlot(
        name: String,
        shape: PlotShape,
        xPosition: Float,
        yPosition: Float,
        widthCm: Int,
        heightCm: Int,
        rotationDegrees: Float = 0f,
        notes: String? = null,
        color: Int? = null
    ): Int {
        val planId = _selectedPlanId.value ?: throw IllegalStateException("Aucun plan sélectionné")

        val plot = GardenPlot(
            gardenPlanId = planId,
            name = name,
            shapeKey = shape.storageKey,
            xPosition = xPosition,
            yPosition = yPosition,
            widthCm = widthCm,
            heightCm = heightCm,
            rotationDegrees = rotationDegrees,
            notes = notes,
            color = color
        )

        return repository.insertPlot(plot).toInt()
    }

    suspend fun updatePlot(plot: GardenPlot) {
        repository.updatePlot(plot)
    }

    suspend fun deletePlot(plotId: Int) {
        val plot = repository.getPlotById(plotId).firstOrNull() ?: return
        repository.deletePlot(plot)

        if (_selectedPlotId.value == plotId) {
            _selectedPlotId.value = null
        }
    }

    suspend fun movePlot(plotId: Int, newX: Float, newY: Float) {
        val plot = repository.getPlotById(plotId).firstOrNull() ?: return
        repository.updatePlot(plot.copy(xPosition = newX, yPosition = newY))
    }

    // ---- NOUVELLES MÉTHODES POUR LA GESTION DES ÉLÉMENTS DU JARDIN ----

    /**
     * Crée un placement de plante (annuelle ou vivace)
     */
    private suspend fun createPlantElement(
        plotId: Int,
        seedId: Int? = null,
        perennialId: Int? = null,
        name: String,
        xPosition: Float,
        yPosition: Float,
        widthCm: Int,
        heightCm: Int,
        rotationDegrees: Float = 0f,
        isCircular: Boolean = true
    ): Int {
        val element = PlantPlacementElement(
            id = 0,
            gardenPlotId = plotId,
            name = name,
            xPosition = xPosition,
            yPosition = yPosition,
            widthCm = widthCm,
            heightCm = heightCm,
            rotationDegrees = rotationDegrees,
            seedId = seedId,
            perennialId = perennialId,
            plantingDate = System.currentTimeMillis(),
            isCircular = isCircular
        )

        val entity = element.toEntity()
        val id = repository.insertPlacement(entity).toInt()
        
        // Force un rafraîchissement des éléments
        refreshElements()
        
        return id
    }

    /**
     * Crée un élément de chemin
     */
    suspend fun createPathElement(
        name: String,
        xPosition: Float,
        yPosition: Float,
        widthCm: Int,
        heightCm: Int,
        rotationDegrees: Float = 0f,
        pathTexture: String,
        color: Int? = null
    ): Int {
        // Utiliser la première parcelle du plan comme conteneur par défaut
        val planId = _selectedPlanId.value ?: return -1
        val plots = plotsForSelectedPlan.value
        if (plots.isEmpty()) return -1
        
        val plotId = plots.first().id
        
        val path = PathElement(
            id = 0,
            gardenPlotId = plotId,
            name = name,
            xPosition = xPosition,
            yPosition = yPosition,
            widthCm = widthCm,
            heightCm = heightCm,
            rotationDegrees = rotationDegrees,
            pathTexture = pathTexture,
            color = color
        )
        
        val entity = path.toEntity()
        val id = repository.insertPlacement(entity).toInt()
        
        // Force un rafraîchissement des éléments
        refreshElements()
        
        return id
    }

    /**
     * Supprime un élément du jardin (plant ou chemin)
     */
    private suspend fun deleteElement(elementId: Int) {
        val placement = repository.getPlacementById(elementId).firstOrNull() ?: return
        repository.deletePlacement(placement)
        
        if (_selectedElementId.value == elementId) {
            _selectedElementId.value = null
        }
        
        refreshElements()
    }

    /**
     * Déplace un élément du jardin à une nouvelle position
     * @param refreshView Si false, ne force pas le rafraîchissement complet de la vue (pour éviter le dézoom)
     */
    suspend fun moveElement(elementId: Int, newX: Float, newY: Float, refreshView: Boolean = false) {
        val placement = repository.getPlacementById(elementId).firstOrNull() ?: return
        repository.updatePlacement(placement.copy(xPosition = newX, yPosition = newY))
        
        // Ne rafraîchir que si explicitement demandé
        if (refreshView) {
            refreshElements()
        }
    }

    // Pour compatibilité avec le code existant
    suspend fun createPlantPlacement(
        plotId: Int,
        seedId: Int? = null,
        perennialId: Int? = null,
        name: String,
        xPosition: Float,
        yPosition: Float,
        widthCm: Int,
        heightCm: Int,
        rotationDegrees: Float = 0f
    ): Int {
        return createPlantElement(
            plotId = plotId,
            seedId = seedId,
            perennialId = perennialId,
            name = name,
            xPosition = xPosition,
            yPosition = yPosition,
            widthCm = widthCm,
            heightCm = heightCm,
            rotationDegrees = rotationDegrees,
            isCircular = true
        )
    }

    // Pour compatibilité avec le code existant
    suspend fun updatePlantPlacement(placement: PlantPlacement, refreshView: Boolean = true) {
        repository.updatePlacement(placement)
        if (refreshView) {
            refreshElements()
        }
    }

    // Pour compatibilité avec le code existant
    suspend fun deletePlantPlacement(placementId: Int) {
        deleteElement(placementId)
    }

    // Pour compatibilité avec le code existant
    suspend fun markPlantPlacementCompleted(placementId: Int) {
        repository.markPlacementCompleted(placementId)
        refreshElements()
    }
    
    // Pour compatibilité avec le code existant
    suspend fun getPlacementById(placementId: Int): PlantPlacement? {
        return repository.getPlacementById(placementId).firstOrNull()
    }
    
    // Pour compatibilité avec le code existant
    suspend fun createPath(
        plotId: Int,
        name: String,
        xPosition: Float,
        yPosition: Float,
        widthCm: Int,
        heightCm: Int,
        rotationDegrees: Float = 0f,
        pathTexture: String
    ): Int {
        return createPathElement(
            name = name,
            xPosition = xPosition,
            yPosition = yPosition,
            widthCm = widthCm,
            heightCm = heightCm,
            rotationDegrees = rotationDegrees,
            pathTexture = pathTexture
        )
    }

    // Gestion des modes d'édition

    fun toggleEditorMode() {
        _editorMode.value = when (_editorMode.value) {
            EditorMode.VIEW -> EditorMode.EDIT
            EditorMode.EDIT -> EditorMode.VIEW
        }
    }

    fun setEditorMode(mode: EditorMode) {
        _editorMode.value = mode
    }
    
    /**
     * Force un rafraîchissement des éléments du jardin
     */
    private fun refreshElements() {
        viewModelScope.launch {
            try {
                val currentPlanId = _selectedPlanId.value ?: return@launch
                
                // Réinitialiser l'ID du plan pour forcer un rafraîchissement
                val tempId = _selectedPlanId.value
                _selectedPlanId.value = null
                
                // Petite pause pour laisser le temps aux collecteurs de réagir
                kotlinx.coroutines.delay(50)
                
                // Restaurer l'ID du plan
                _selectedPlanId.value = tempId
            } catch (e: Exception) {
                android.util.Log.e("GardenPlanViewModel", "Erreur lors du rafraîchissement: ${e.message}", e)
            }
        }
    }
    
    /**
     * Force un rafraîchissement complet des données.
     * Cette méthode est utilisée comme mécanisme de secours quand les données
     * ne se rafraîchissent pas correctement, notamment pour les plantes vivaces.
     */
    fun forceRefresh() {
        android.util.Log.d("GardenPlanViewModel", "Démarrage du rafraîchissement forcé")
        
        viewModelScope.launch {
            try {
                // Récupérer l'ID du plan actuel
                val currentPlanId = _selectedPlanId.value ?: return@launch
                
                // 1. Vider temporairement la sélection pour forcer un rafraîchissement
                _selectedPlotId.value = null
                _selectedElementId.value = null
                _selectedPlacementId.value = null
                
                // 2. Pour forcer un rafraîchissement complet, on réinitialise l'ID du plan puis on le rétablit
                _selectedPlanId.value = null
                
                // Petite pause pour laisser le temps aux collecteurs de réagir
                kotlinx.coroutines.delay(100)
                
                // 3. Restaurer l'ID du plan pour déclencher un rafraîchissement de toutes les données
                _selectedPlanId.value = currentPlanId
                
                // 4. Log des statistiques pour le débogage
                val elementState = allElementsState.value
                android.util.Log.d("GardenPlanViewModel", "Rafraîchissement terminé: " +
                        "${elementState.plantPlacements.values.flatten().size} placements, " +
                        "${elementState.pathElements.size} chemins")
            } catch (e: Exception) {
                android.util.Log.e("GardenPlanViewModel", "Erreur lors du rafraîchissement: ${e.message}", e)
            }
        }
    }
}