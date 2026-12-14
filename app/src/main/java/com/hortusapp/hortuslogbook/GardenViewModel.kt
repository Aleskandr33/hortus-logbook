package com.hortusapp.hortuslogbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.DateUtils.toLocalDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class GardenViewModel @Inject constructor(
    private val repository: GardenRepository,
    private val seedRepository: SeedRepository,
    private val perennialRepository: PerennialRepository,
    private val calendarSyncService: CalendarSyncService,
    private val settingsManager: SettingsManager,
    private val activityPlantAssociationRepository: ActivityPlantAssociationRepository
) : ViewModel() {
    private val allActivities: Flow<List<GardenActivity>> = repository.getAllActivities()

    private val _selectedDate = MutableStateFlow<Long?>(null)
    val selectedDate: StateFlow<Long?> = _selectedDate.asStateFlow()

    private val _filteredActivities = MutableStateFlow<List<GardenActivity>>(emptyList())
    val filteredActivities: StateFlow<List<GardenActivity>> = _filteredActivities.asStateFlow()

    // --- Modèle enrichi pour les périodes du calendrier ---

    enum class PlantSource { SEED, PERENNIAL }

    data class CalendarPeriodInfo(
        val type: PeriodType,
        val plantName: String,
        val startMonthDay: MonthDay,
        val endMonthDay: MonthDay,
        val plantId: Int = 0,
        val plantSource: PlantSource = PlantSource.SEED
    )

    data class HighlightedPeriod(
        val periodInfo: CalendarPeriodInfo,
        val color: Int
    )

    private val _calendarPeriods = MutableStateFlow<List<CalendarPeriodInfo>>(emptyList())
    val calendarPeriods: StateFlow<List<CalendarPeriodInfo>> = _calendarPeriods.asStateFlow()

    // Période sélectionnée pour mise en surbrillance sur le calendrier
    private val _highlightedPeriod = MutableStateFlow<HighlightedPeriod?>(null)
    val highlightedPeriod: StateFlow<HighlightedPeriod?> = _highlightedPeriod.asStateFlow()

    // Mois visible actuellement dans le calendrier
    private val _visibleMonth = MutableStateFlow(YearMonth.now())
    val visibleMonth: StateFlow<YearMonth> = _visibleMonth.asStateFlow()

    // Type d'activité sélectionné dans le panneau (null = aucun, panneau fermé)
    private val _selectedPanelType = MutableStateFlow<PeriodType?>(null)
    val selectedPanelType: StateFlow<PeriodType?> = _selectedPanelType.asStateFlow()

    // Périodes groupées par type, filtrées au mois visible
    val monthPeriodsByType: StateFlow<Map<PeriodType, List<CalendarPeriodInfo>>> =
        combine(_calendarPeriods, _visibleMonth) { periods, month ->
            periods.filter { period ->
                isMonthInPeriod(month, period.startMonthDay, period.endMonthDay)
            }.groupBy { it.type }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyMap()
        )

    // Activités indexées par date (pour afficher les chips d'activités sur le calendrier)
    val activitiesByDate: StateFlow<Map<LocalDate, List<GardenActivity>>> =
        combine(allActivities, _visibleMonth) { activities, month ->
            val startOfMonth = month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val endOfMonth = month.atEndOfMonth().atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            activities.filter { it.date in startOfMonth..endOfMonth }
                .groupBy { it.date.toLocalDate() }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyMap()
        )

    private val _selectedTypeFilters = MutableStateFlow<Set<ActivityType>>(emptySet())
    private val _todoFilterTypes = MutableStateFlow<Set<ActivityType>>(emptySet())

    private val _harvestsByCategory = MutableStateFlow<Map<HarvestCategory, List<HarvestSummary>>>(emptyMap())
    val harvestsByCategory: StateFlow<Map<HarvestCategory, List<HarvestSummary>>> = _harvestsByCategory.asStateFlow()

    private val _selectedYear = MutableStateFlow(LocalDate.now().year)
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    init {
        setupActivityFilters()
        setupImportantDatesObserver()
    }

    private fun setupActivityFilters() {
        viewModelScope.launch {
            combine(
                selectedDate,
                allActivities,
                _visibleMonth
            ) { date, activities, month ->
                if (date != null) {
                    filterActivitiesByDate(activities, date)
                } else {
                    filterActivitiesByMonth(activities, month)
                }
            }.collect {
                _filteredActivities.value = it
            }
        }
    }

    private fun setupImportantDatesObserver() {
        viewModelScope.launch {
            combine(
                seedRepository.getAllSeeds(),
                perennialRepository.getAllPerennials()
            ) { seeds, perennials ->
                updateImportantDates(seeds, perennials)
            }.collect()
        }
    }

    private fun filterActivitiesByDate(activities: List<GardenActivity>, date: Long): List<GardenActivity> {
        val startOfDay = DateUtils.getStartOfDay(date)
        val endOfDay = DateUtils.getEndOfDay(date)
        return activities.filter { activity ->
            activity.date in startOfDay..endOfDay
        }
    }

    private fun filterActivitiesByMonth(activities: List<GardenActivity>, month: YearMonth): List<GardenActivity> {
        val startOfMonth = month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endOfMonth = month.atEndOfMonth().atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val filtered = activities.filter { activity ->
            activity.date in startOfMonth..endOfMonth
        }
        // Mois futur → tri ascendant (prochaines activités en premier)
        // Mois courant ou passé → tri descendant (activités récentes en premier)
        return if (month.isAfter(YearMonth.now())) {
            filtered.sortedBy { it.date }
        } else {
            filtered.sortedByDescending { it.date }
        }
    }

    private fun updateImportantDates(seeds: List<Seed>, perennials: List<Perennial>) {
        val periods = mutableListOf<CalendarPeriodInfo>()

        // Traitement des graines qui sont synchronisées avec le calendrier
        seeds.filter { it.syncToCalendar }.forEach { seed ->
            seed.periods.forEach { period ->
                periods.add(CalendarPeriodInfo(
                    type = period.type,
                    plantName = seed.name,
                    startMonthDay = MonthDay.from(period.startDate),
                    endMonthDay = MonthDay.from(period.endDate),
                    plantId = seed.id,
                    plantSource = PlantSource.SEED
                ))
            }
        }

        // Traitement des vivaces qui sont synchronisées avec le calendrier
        perennials.filter { it.syncToCalendar }.forEach { perennial ->
            perennial.periods.forEach { period ->
                periods.add(CalendarPeriodInfo(
                    type = period.type,
                    plantName = perennial.name,
                    startMonthDay = MonthDay.from(period.startDate),
                    endMonthDay = MonthDay.from(period.endDate),
                    plantId = perennial.id,
                    plantSource = PlantSource.PERENNIAL
                ))
            }
        }

        _calendarPeriods.value = periods
    }

    companion object {
        fun isDateInPeriod(date: MonthDay, start: MonthDay, end: MonthDay): Boolean {
            return if (start <= end) {
                // Période normale (ex: mars → juin)
                date in start..end
            } else {
                // Période chevauchant le nouvel an (ex: novembre → février)
                date >= start || date <= end
            }
        }

        /**
         * Vérifie si un mois donné a au moins un jour dans la période.
         */
        fun isMonthInPeriod(month: YearMonth, start: MonthDay, end: MonthDay): Boolean {
            val firstOfMonth = MonthDay.of(month.monthValue, 1)
            val lastOfMonth = MonthDay.of(month.monthValue, month.atEndOfMonth().dayOfMonth)

            if (start <= end) {
                // Période normale : vérifier le chevauchement
                return firstOfMonth <= end && lastOfMonth >= start
            } else {
                // Période chevauchant le nouvel an (ex: novembre → février)
                return lastOfMonth >= start || firstOfMonth <= end
            }
        }
    }

    // --- Méthodes pour le panneau d'activités ---

    fun setVisibleMonth(yearMonth: YearMonth) {
        _visibleMonth.value = yearMonth
    }

    fun setHighlightedPeriod(period: CalendarPeriodInfo?) {
        _highlightedPeriod.value = if (period != null) {
            HighlightedPeriod(
                periodInfo = period,
                color = period.type.toColorRes()
            )
        } else {
            null
        }
    }

    fun selectPanelType(type: PeriodType?) {
        if (_selectedPanelType.value == type) {
            // Clic sur le même type → on referme
            _selectedPanelType.value = null
        } else {
            _selectedPanelType.value = type
        }
    }

    // --- Filtres existants ---

    val filteredTodoActivities = combine(
        repository.getFutureActivities(System.currentTimeMillis()),
        _todoFilterTypes
    ) { activities, types ->
        if (types.isEmpty()) activities
        else activities.filter { activity ->
            types.contains(ActivityType.fromStorageKey(activity.typeKey))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val filteredLogActivities = combine(
        repository.getPastActivities(System.currentTimeMillis()),
        _selectedTypeFilters
    ) { activities, types ->
        if (types.isEmpty()) activities
        else activities.filter { activity ->
            types.contains(ActivityType.fromStorageKey(activity.typeKey))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val harvestTotals: StateFlow<List<HarvestTotal>> = _selectedYear
        .flatMapLatest { year ->
            val startDate = LocalDate.of(year, 1, 1)
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val endDate = LocalDate.of(year, 12, 31)
                .atTime(23, 59, 59)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            repository.getHarvestTotalsByCategory(startDate, endDate)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )


    fun updateLogFilter(types: Set<ActivityType>) {
        _selectedTypeFilters.value = types
    }

    fun updateTodoFilter(types: Set<ActivityType>) {
        _todoFilterTypes.value = types
    }

    fun setSelectedYear(year: Int) {
        _selectedYear.value = year
    }

    fun setSelectedDate(date: Long?) {
        _selectedDate.value = date
    }

    fun loadHarvestsForYear(year: Int) {
        viewModelScope.launch {
            val startDate = LocalDate.of(year, 1, 1)
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val endDate = LocalDate.of(year, 12, 31)
                .atTime(23, 59, 59)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

            loadHarvestsForPeriod(startDate, endDate)
        }
    }

    private suspend fun loadHarvestsForPeriod(startDate: Long, endDate: Long) {
        val categories: List<HarvestCategory> = HarvestCategory.entries
        val harvests = categories.associateWith { category ->
            repository.getHarvestsByNameInCategoryAndYear(category, startDate, endDate).first()
        }
        _harvestsByCategory.value = harvests
    }

    suspend fun getAllHarvestsForExport(): List<HarvestSummary> {
        val year = selectedYear.value
        val startDate = LocalDate.of(year, 1, 1)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endDate = LocalDate.of(year, 12, 31)
            .atTime(23, 59, 59)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val categories = HarvestCategory.entries
        val harvests = mutableListOf<HarvestSummary>()

        // Utiliser la même période que pour l'affichage
        categories.forEach { category ->
            repository.getHarvestsByNameInCategoryAndYear(category, startDate, endDate)
                .first()
                .let { harvests.addAll(it) }
        }

        return harvests.sortedBy { it.name }
    }

    fun loadAllHarvests() {
        viewModelScope.launch {
            val categories: List<HarvestCategory> = HarvestCategory.entries
            val harvests = categories.associateWith { category ->
                repository.getHarvestsByNameInCategory(category).first()
            }
            _harvestsByCategory.value = harvests
        }
    }

    suspend fun editActivity(activity: GardenActivity) {
        repository.updateActivity(activity)
        syncActivityToCalendar(activity)
    }

    suspend fun addActivity(activity: GardenActivity): Long {
        val activityId = repository.insertActivity(activity)
        val savedActivity = activity.copy(id = activityId)
        syncActivityToCalendar(savedActivity)
        return activityId
    }

    suspend fun deleteActivity(activity: GardenActivity) {
        // Supprimer l'événement calendrier si présent
        activity.calendarEventId?.let { eventId ->
            calendarSyncService.deleteEvent(eventId)
        }
        repository.deleteActivity(activity)
    }

    suspend fun markActivityAsCompleted(activityId: Long) {
        val activity = repository.getActivityById(activityId) ?: return
        markActivityAsCompleted(activity)
    }

    suspend fun markActivityAsCompleted(activity: GardenActivity) {
        val completedActivity = activity.copy(
            isCompleted = true,
            completedDate = System.currentTimeMillis()
        )
        // Supprimer l'événement calendrier (activité terminée)
        activity.calendarEventId?.let { eventId ->
            calendarSyncService.deleteEvent(eventId)
            repository.updateActivity(completedActivity.copy(calendarEventId = null))
            return
        }
        repository.updateActivity(completedActivity)
    }

    /**
     * Synchronise une activité avec le calendrier si la sync est activée.
     * Crée ou met à jour l'événement selon que l'activité a déjà un calendarEventId.
     */
    private suspend fun syncActivityToCalendar(activity: GardenActivity) {
        val syncEnabled = settingsManager.calendarSyncEnabled.first()
        if (!syncEnabled) return

        // Ne synchroniser que les activités futures non complétées
        if (activity.isCompleted || activity.date < System.currentTimeMillis()) return

        val calendarId = settingsManager.calendarId.first()
        if (calendarId == -1L) return

        // Re-fetch pour éviter une race condition (suppression entre-temps)
        val currentActivity = repository.getActivityById(activity.id) ?: return

        val reminderMinutes = settingsManager.calendarReminderMinutes.first()
        val plantNames = getPlantNamesForActivity(currentActivity.id)

        if (currentActivity.calendarEventId != null) {
            // Mettre à jour l'événement existant
            calendarSyncService.updateEvent(
                currentActivity.calendarEventId, currentActivity, plantNames, reminderMinutes
            )
        } else {
            // Créer un nouvel événement
            val eventId = calendarSyncService.createEvent(
                currentActivity, plantNames, calendarId, reminderMinutes
            )
            if (eventId != null) {
                repository.updateActivity(currentActivity.copy(calendarEventId = eventId))
            }
        }
    }

    /**
     * Récupère les noms des plantes associées à une activité.
     */
    private suspend fun getPlantNamesForActivity(activityId: Long): List<String> {
        val seedNames = activityPlantAssociationRepository
            .getSeedsForActivity(activityId).first()
            .map { it.name }
        val perennialNames = activityPlantAssociationRepository
            .getPerennialsForActivity(activityId).first()
            .map { it.name }
        return seedNames + perennialNames
    }

    /**
     * Exporte toutes les activités futures vers le calendrier.
     * Appelé à l'activation de la sync dans les paramètres.
     */
    suspend fun syncAllFutureActivities(): Int {
        val calendarId = settingsManager.calendarId.first()
        if (calendarId == -1L) return 0

        val reminderMinutes = settingsManager.calendarReminderMinutes.first()
        val now = System.currentTimeMillis()
        val futureActivities = repository.getFutureActivities(now).first()
            .filter { !it.isCompleted && it.calendarEventId == null }

        var count = 0
        for (activity in futureActivities) {
            val plantNames = getPlantNamesForActivity(activity.id)
            val eventId = calendarSyncService.createEvent(
                activity, plantNames, calendarId, reminderMinutes
            )
            if (eventId != null) {
                repository.updateActivity(activity.copy(calendarEventId = eventId))
                count++
            }
        }
        return count
    }

    /**
     * Supprime tous les événements calendrier de l'app.
     * Appelé à la désactivation de la sync dans les paramètres.
     */
    suspend fun removeAllCalendarEvents() {
        val allActivitiesWithEvents = repository.getAllActivities().first()
            .filter { it.calendarEventId != null }

        for (activity in allActivitiesWithEvents) {
            activity.calendarEventId?.let { eventId ->
                calendarSyncService.deleteEvent(eventId)
                repository.updateActivity(activity.copy(calendarEventId = null))
            }
        }
    }
}
