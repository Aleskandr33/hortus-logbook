package com.hortusapp.hortuslogbook

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import dagger.hilt.android.AndroidEntryPoint
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.hortusapp.hortuslogbook.DateUtils.toLocalDate
import com.hortusapp.hortuslogbook.databinding.FragmentHomeBinding
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.leinardi.android.speeddial.SpeedDialActionItem
import com.leinardi.android.speeddial.SpeedDialView
import kotlinx.coroutines.launch
import java.time.MonthDay
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject


@AndroidEntryPoint
class HomeFragment : Fragment(R.layout.fragment_home) {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val viewModel: GardenViewModel by activityViewModels()

    private val onSurfaceColor by lazy {
        ContextCompat.getColor(requireContext(), R.color.on_surface)
    }
    private val onSurfaceVariantColor by lazy {
        ContextCompat.getColor(requireContext(), R.color.color_on_surface_variant)
    }
    @Inject lateinit var settingsManager: SettingsManager
    @Inject lateinit var activityPlantRepo: ActivityPlantAssociationRepository
    @Inject lateinit var seedPacketRecognizer: SeedPacketRecognizer
    @Inject lateinit var plantIdentificationService: PlantIdentificationService
    @Inject lateinit var seedRepository: SeedRepository
    @Inject lateinit var perennialRepository: PerennialRepository
    @Inject lateinit var gardenAssistant: GardenAssistant

    val photoHandler = PhotoPermissionHandler(this)
    private var isWeekMode = false

    // Initialisation de l'adapter avec ses callbacks
    private val activityAdapter = GardenActivityAdapter(
        onEditClick = { activity -> showEditDialog(activity) },
        onDeleteClick = { activity -> confirmDeleteActivity(activity) }
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHomeBinding.bind(view)

        setupRecyclerView()
        CalendarHelper.setupCalendar(
            binding = binding,
            viewModel = viewModel,
            fragment = this,
            onSurfaceColor = onSurfaceColor,
            onSurfaceVariantColor = onSurfaceVariantColor,
            onDayClicked = { selectedTime -> onCalendarDayClicked(selectedTime) },
            onToggleClick = { toggleCalendarMode() }
        )
        CalendarHelper.setupWeekCalendar(
            binding = binding,
            viewModel = viewModel,
            fragment = this,
            onSurfaceColor = onSurfaceColor,
            onSurfaceVariantColor = onSurfaceVariantColor,
            onDayClicked = { selectedTime -> onCalendarDayClicked(selectedTime) }
        )
        setupMonthScrollListener()
        setupCalendarViewToggle()
        setupTodayButton()
        setupActivityPanel()
        setupAddButton()
        setupAssistantFab()
        observeActivities()
        observeImportantDates()
        observePanelState()
        observeMonthPeriods()
        observeActivitiesByDate()
        handleQuickAction()
    }

    /** Formulaire demandé par un raccourci de l'icône. */
    private fun handleQuickAction() {
        when (QuickAction.consume(this)) {
            QuickAction.NEW_ACTIVITY -> view?.post { if (isAdded) showActivitySelectionDialog() }
            QuickAction.NEW_SEED -> view?.post { if (isAdded) showAddSeedDialog() }
            else -> Unit
        }
    }

    // --- Listeners du calendrier ---

    private fun setupMonthScrollListener() {
        binding.calendarView.monthScrollListener = { calendarMonth ->
            viewModel.setVisibleMonth(calendarMonth.yearMonth)
            // Réinitialiser la sélection de jour pour afficher les activités du mois
            viewModel.setSelectedDate(null)
            // Le bouton "Aujourd'hui" en mode mois est géré par le month header binder
        }
    }

    /** Rafraîchit le calendrier actif (mois ou semaine) */
    private fun notifyActiveCalendarChanged() {
        if (isWeekMode) {
            binding.weekCalendarView.notifyCalendarChanged()
        } else {
            binding.calendarView.notifyCalendarChanged()
        }
    }

    // --- Toggle semaine / mois ---

    private fun setupCalendarViewToggle() {
        // Charger la préférence sauvegardée
        lifecycleScope.launch {
            val mode = settingsManager.calendarViewMode.first()
            if (mode == "week") {
                isWeekMode = true
                applyCalendarMode(animate = false)
            }
        }

        // Toggle depuis l'en-tête du mode semaine
        binding.weekHeader.weekViewToggle.setOnClickListener {
            toggleCalendarMode()
        }
    }

    private fun toggleCalendarMode() {
        isWeekMode = !isWeekMode
        applyCalendarMode(animate = true)
        updateTodayButtonVisibility()
        lifecycleScope.launch {
            settingsManager.setCalendarViewMode(if (isWeekMode) "week" else "month")
        }
    }

    private fun applyCalendarMode(animate: Boolean) {
        if (isWeekMode) {
            binding.calendarView.isVisible = false
            binding.weekHeader.root.isVisible = true
            binding.weekCalendarView.isVisible = true

            // Synchroniser la semaine visible : date sélectionnée > aujourd'hui > 1er du mois
            val visibleMonth = binding.calendarView.findFirstVisibleMonth()?.yearMonth
            val today = java.time.LocalDate.now()
            val targetDate = viewModel.selectedDate.value?.toLocalDate()
                ?: if (visibleMonth != null && YearMonth.from(today) == visibleMonth) {
                today
            } else {
                visibleMonth?.atDay(1) ?: today
            }
            binding.weekCalendarView.scrollToWeek(targetDate)

            // Mettre à jour le header semaine
            val yearMonth = YearMonth.from(targetDate)
            binding.weekHeader.weekHeaderMonthText.text =
                yearMonth.month.getDisplayName(
                    java.time.format.TextStyle.FULL, Locale.getDefault()
                ).replaceFirstChar { it.titlecase(Locale.getDefault()) }
            binding.weekHeader.weekHeaderYearText.text =
                String.format(Locale.getDefault(), "%d", yearMonth.year)
        } else {
            binding.weekHeader.root.isVisible = false
            binding.weekCalendarView.isVisible = false
            binding.calendarView.isVisible = true

            // Synchroniser le mois visible avec la semaine courante
            val visibleWeek = binding.weekCalendarView.findFirstVisibleWeek()
            if (visibleWeek != null) {
                val middleDay = visibleWeek.days.getOrNull(3)?.date
                if (middleDay != null) {
                    binding.calendarView.scrollToMonth(YearMonth.from(middleDay))
                }
            }
        }
    }

    // --- Bouton "Aujourd'hui" ---

    private fun setupTodayButton() {
        // Le bouton en mode mois est géré dans CalendarHelper.createMonthHeaderBinder()
        // Ici on gère uniquement le bouton du header semaine
        binding.weekHeader.weekTodayButton.setOnClickListener {
            binding.weekCalendarView.smoothScrollToWeek(java.time.LocalDate.now())
        }
    }

    /** Affiche/masque le bouton "Aujourd'hui" du header semaine */
    fun updateTodayButtonVisibility() {
        if (!isWeekMode) return  // En mode mois, c'est géré par le header binder

        val currentMonth = YearMonth.now()
        val visibleWeek = binding.weekCalendarView.findFirstVisibleWeek()
        val middleDay = visibleWeek?.days?.getOrNull(3)?.date
        val isOnCurrentPeriod = middleDay != null && YearMonth.from(middleDay) == currentMonth

        binding.weekHeader.weekTodayButton.visibility =
            if (isOnCurrentPeriod) View.GONE else View.VISIBLE
    }

    // --- Panneau d'activités ---

    private fun setupActivityPanel() {
        // Titre fixe du panneau
        binding.activityPanel.panelTitleText.text = getString(R.string.panel_title)
    }

    private fun observePanelState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.selectedPanelType.collect { selectedType ->
                    withContext(Dispatchers.Main) {
                        // Afficher/masquer la liste des plantes selon la sélection
                        binding.activityPanel.panelExpandedContent.isVisible = selectedType != null

                        // Si un type est sélectionné, afficher ses plantes
                        if (selectedType != null) {
                            updatePanelPlantList(selectedType, viewModel.monthPeriodsByType.value)
                        }

                        // Mettre à jour l'apparence des dots (sélection)
                        updateActivityTypeDots(viewModel.monthPeriodsByType.value)
                    }
                }
            }
        }
    }

    private fun observeMonthPeriods() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.monthPeriodsByType.collect { periodsByType ->
                    withContext(Dispatchers.Main) {
                        updateActivityTypeDots(periodsByType)
                        // Si un type est déjà sélectionné, rafraîchir sa liste de plantes
                        val selectedType = viewModel.selectedPanelType.value
                        if (selectedType != null) {
                            updatePanelPlantList(selectedType, periodsByType)
                        }
                    }
                }
            }
        }
    }

    private fun observeActivitiesByDate() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.activitiesByDate.collect {
                    withContext(Dispatchers.Main) {
                        // Rafraîchir le calendrier pour mettre à jour les indicateurs d'activités
                        notifyActiveCalendarChanged()
                    }
                }
            }
        }
    }

    /**
     * Construit les dots cliquables (pastille colorée + nom) pour chaque type d'activité
     * présent dans le mois courant, affichés dans la barre du panneau.
     */
    private fun updateActivityTypeDots(periodsByType: Map<PeriodType, List<GardenViewModel.CalendarPeriodInfo>>) {
        val container = binding.activityPanel.activityTypeDotsContainer
        container.removeAllViews()

        val orderedTypes = listOf(
            PeriodType.SOWING,
            PeriodType.PLANTING,
            PeriodType.HARVEST,
            PeriodType.PRUNING,
            PeriodType.MULTIPLICATION
        )

        val selectedType = viewModel.selectedPanelType.value
        val density = resources.displayMetrics.density

        for (type in orderedTypes) {
            val periods = periodsByType[type] ?: continue
            if (periods.isEmpty()) continue

            // Conteneur pour un dot : pastille + label, cliquable
            val dotLayout = android.widget.LinearLayout(requireContext()).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                val hPad = (10 * density).toInt()
                val vPad = (4 * density).toInt()
                setPadding(hPad, vPad, hPad, vPad)
                background = ContextCompat.getDrawable(requireContext(), android.R.drawable.list_selector_background)
                isClickable = true
                isFocusable = true

                setOnClickListener {
                    viewModel.selectPanelType(type)
                    // Si on désélectionne le type, on enlève aussi le highlight du calendrier
                    if (viewModel.selectedPanelType.value == null) {
                        viewModel.setHighlightedPeriod(null)
                        notifyActiveCalendarChanged()
                    }
                }
            }

            // Pastille colorée
            val dotSize = (12 * density).toInt()
            val dotView = View(requireContext()).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(dotSize, dotSize)
                background = ContextCompat.getDrawable(requireContext(), R.drawable.dot_sowing)?.mutate()
                val dotColor = ContextCompat.getColor(requireContext(), type.toColorRes())
                DrawableCompat.setTint(background, dotColor)
            }

            // Label du type
            val label = TextView(requireContext()).apply {
                text = type.toLocalizedString(requireContext())
                textSize = 10f
                gravity = android.view.Gravity.CENTER
                val topMargin = (2 * density).toInt()
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, topMargin, 0, 0)
                }
                // Mettre en gras si ce type est sélectionné
                setTypeface(typeface, if (type == selectedType) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                setTextColor(
                    if (type == selectedType)
                        ContextCompat.getColor(requireContext(), type.toColorRes())
                    else
                        onSurfaceVariantColor
                )
            }

            dotLayout.addView(dotView)
            dotLayout.addView(label)

            // Indicateur de sélection : petit trait sous le dot sélectionné
            if (type == selectedType) {
                val indicator = View(requireContext()).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        (20 * density).toInt(),
                        (2 * density).toInt()
                    ).apply {
                        val topMargin = (2 * density).toInt()
                        setMargins(0, topMargin, 0, 0)
                    }
                    setBackgroundColor(ContextCompat.getColor(requireContext(), type.toColorRes()))
                }
                dotLayout.addView(indicator)
            }

            container.addView(dotLayout)
        }
    }

    /**
     * Affiche la liste des plantes (chips) pour le type d'activité sélectionné.
     * Un clic sur une plante déclenche le highlight sur le calendrier.
     */
    private fun updatePanelPlantList(
        selectedType: PeriodType,
        periodsByType: Map<PeriodType, List<GardenViewModel.CalendarPeriodInfo>>
    ) {
        val container = binding.activityPanel.periodGroupsContainer
        container.removeAllViews()

        val periods = periodsByType[selectedType] ?: return
        if (periods.isEmpty()) return

        // ChipGroup pour les plantes de ce type
        val chipGroup = ChipGroup(requireContext()).apply {
            isSingleSelection = true
            chipSpacingHorizontal = (4 * resources.displayMetrics.density).toInt()
            chipSpacingVertical = 0
        }

        // Dédupliquer : une seule chip par nom de plante
        val uniquePeriods = periods.distinctBy { it.plantName }

        for (period in uniquePeriods) {
            val chip = Chip(requireContext()).apply {
                text = period.plantName
                isCheckable = true
                isCheckedIconVisible = false
                chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                    com.google.android.material.color.MaterialColors.getColor(
                        requireContext(), com.google.android.material.R.attr.colorSurfaceVariant, 0
                    )
                )
                setTextColor(
                    com.google.android.material.color.MaterialColors.getColor(
                        requireContext(), com.google.android.material.R.attr.colorOnSurface, 0
                    )
                )
                textSize = 12f

                // Vérifier si cette période est actuellement mise en surbrillance
                val currentHighlight = viewModel.highlightedPeriod.value
                isChecked = currentHighlight != null &&
                        currentHighlight.periodInfo.plantName == period.plantName &&
                        currentHighlight.periodInfo.type == period.type

                setOnClickListener {
                    val highlighted = viewModel.highlightedPeriod.value
                    if (highlighted != null &&
                        highlighted.periodInfo.plantName == period.plantName &&
                        highlighted.periodInfo.type == period.type
                    ) {
                        // Désélectionner si déjà sélectionné
                        viewModel.setHighlightedPeriod(null)
                    } else {
                        // Sélectionner cette période
                        viewModel.setHighlightedPeriod(period)
                    }
                    // Rafraîchir le calendrier pour afficher/masquer la surbrillance
                    notifyActiveCalendarChanged()
                    // Reconstruire la liste pour mettre à jour l'état checked des chips
                    updatePanelPlantList(selectedType, viewModel.monthPeriodsByType.value)
                }
            }
            chipGroup.addView(chip)
        }

        container.addView(chipGroup)
    }

    // --- Clic sur un jour du calendrier ---

    private fun onCalendarDayClicked(selectedTime: Long) {
        val highlighted = viewModel.highlightedPeriod.value ?: return
        val period = highlighted.periodInfo
        val selectedDate = selectedTime.toLocalDate()
        val currentMonthDay = MonthDay.from(selectedDate)

        // Vérifier que le jour est bien dans la période
        if (!GardenViewModel.isDateInPeriod(currentMonthDay, period.startMonthDay, period.endMonthDay)) {
            Toast.makeText(context, getString(R.string.date_outside_period), Toast.LENGTH_SHORT).show()
            return
        }

        // Créer une activité planifiée
        val activityType = period.type.toActivityType()
        val activity = GardenActivity(
            typeKey = activityType.storageKey,
            date = selectedTime,
            description = period.plantName
        )

        lifecycleScope.launch {
            val id = viewModel.addActivity(activity)

            // Sauvegarder l'association plante-activité
            when (period.plantSource) {
                GardenViewModel.PlantSource.SEED ->
                    activityPlantRepo.updateActivitySeedAssociations(id, listOf(period.plantId))
                GardenViewModel.PlantSource.PERENNIAL ->
                    activityPlantRepo.updateActivityPerennialAssociations(id, listOf(period.plantId))
            }

            // Planifier une notification si l'activité est dans le futur
            if (activity.date > System.currentTimeMillis()) {
                val daysBeforeNotification = settingsManager.daysBeforeNotification.first()
                NotificationHelper(requireContext()).scheduleActivityNotification(
                    activity.copy(id = id),
                    daysBeforeNotification
                )
            }

            withContext(Dispatchers.Main) {
                // Toast de confirmation
                val typeName = activityType.toLocalizedString(requireContext())
                Toast.makeText(
                    context,
                    getString(R.string.activity_created_confirmation, typeName),
                    Toast.LENGTH_SHORT
                ).show()

                // Rafraîchir le calendrier pour afficher le chip d'activité
                notifyActiveCalendarChanged()

            }
        }
    }

    // --- Setup existants ---

    private fun setupRecyclerView() {
        binding.activitiesRecyclerView.apply {
            adapter = activityAdapter
            setHasFixedSize(true)
            layoutManager = LinearLayoutManager(context).apply {
                isItemPrefetchEnabled = true
                initialPrefetchItemCount = 4
                recycleChildrenOnDetach = true
            }
            recycledViewPool.setMaxRecycledViews(0, 20)
        }
    }

    private fun observeActivities() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.filteredActivities
                    .collect { activities ->
                        withContext(Dispatchers.Main) {
                            activityAdapter.submitList(activities)
                            updateEmptyState(activities)
                        }
                    }
            }
        }
    }

    private fun observeImportantDates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.calendarPeriods
                    .collect {
                        withContext(Dispatchers.Main) {
                            if (isWeekMode) {
                                binding.weekCalendarView.notifyCalendarChanged()
                            } else {
                                // Ne rafraîchir que le mois visible +/- 1 au lieu de tout le calendrier
                                val visibleMonth = binding.calendarView.findFirstVisibleMonth()?.yearMonth
                                if (visibleMonth != null) {
                                    binding.calendarView.notifyMonthChanged(visibleMonth.minusMonths(1))
                                    binding.calendarView.notifyMonthChanged(visibleMonth)
                                    binding.calendarView.notifyMonthChanged(visibleMonth.plusMonths(1))
                                } else {
                                    binding.calendarView.notifyCalendarChanged()
                                }
                            }
                        }
                    }
            }
        }
    }

    private fun updateEmptyState(activities: List<GardenActivity>) {
        binding.emptyStateText.apply {
            visibility = if (activities.isEmpty()) {
                text = if (viewModel.selectedDate.value != null) {
                    getString(R.string.empty_state_filtered_message)
                } else {
                    getString(R.string.empty_state_message)
                }
                View.VISIBLE
            } else {
                View.GONE
            }
        }
    }

    private fun setupAssistantFab() {
        binding.assistantFab.setOnClickListener {
            GardenAssistantBottomSheet(requireActivity() as AppCompatActivity, viewLifecycleOwner, gardenAssistant).show()
        }
    }

    private fun setupAddButton() {
        val iconTint = ContextCompat.getColor(requireContext(), R.color.on_surface)
        val fabBg = ContextCompat.getColor(requireContext(), R.color.surface_variant)

        binding.speedDialView.addActionItem(
            SpeedDialActionItem.Builder(R.id.fab_add_activity, R.drawable.calendrier)
                .setLabel(getString(R.string.add_activity_description))
                .setFabImageTintColor(iconTint)
                .setFabBackgroundColor(fabBg)
                .create()
        )
        binding.speedDialView.addActionItem(
            SpeedDialActionItem.Builder(R.id.fab_add_seed, R.drawable.annuelles)
                .setLabel(getString(R.string.add_seed_description))
                .setFabImageTintColor(iconTint)
                .setFabBackgroundColor(fabBg)
                .create()
        )
        binding.speedDialView.addActionItem(
            SpeedDialActionItem.Builder(R.id.fab_add_perennial, R.drawable.vivaces)
                .setLabel(getString(R.string.add_perennial_description))
                .setFabImageTintColor(iconTint)
                .setFabBackgroundColor(fabBg)
                .create()
        )

        binding.speedDialView.setOnActionSelectedListener { actionItem ->
            binding.speedDialView.close()
            when (actionItem.id) {
                R.id.fab_add_activity -> showActivitySelectionDialog()
                R.id.fab_add_seed -> showAddSeedDialog()
                R.id.fab_add_perennial -> showAddPerennialDialog()
            }
            true
        }
    }

    private fun confirmDeleteActivity(activity: GardenActivity) {
        viewLifecycleOwner.lifecycleScope.launch {
            // Activité d'une série avec des semis à venir : proposer de les supprimer aussi
            val followers = viewModel.followingInSeries(activity)
            val builder = AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.delete_activity_title))
                .setNegativeButton(getString(R.string.cancel), null)
            if (followers.isEmpty()) {
                builder.setMessage(getString(R.string.delete_activity_confirm))
                    .setPositiveButton(getString(R.string.delete_button)) { _, _ ->
                        lifecycleScope.launch { viewModel.deleteActivity(activity) }
                    }
            } else {
                builder.setMessage(resources.getQuantityString(R.plurals.series_delete_message, followers.size, followers.size))
                    .setPositiveButton(getString(R.string.series_scope_following)) { _, _ ->
                        lifecycleScope.launch {
                            viewModel.deleteActivity(activity)
                            followers.forEach { viewModel.deleteActivity(it) }
                        }
                    }
                    .setNeutralButton(getString(R.string.series_scope_this_one)) { _, _ ->
                        lifecycleScope.launch { viewModel.deleteActivity(activity) }
                    }
            }
            builder.show()
        }
    }

    private fun showActivitySelectionDialog() {
        class DialogHelper {
            lateinit var dialog: ActivityFormDialog

            fun create() {
                dialog = ActivityFormDialog(
                    context = requireContext(),
                    lifecycleOwner = viewLifecycleOwner,
                    selectedDate = viewModel.selectedDate.value,
                    onActivityCreated = { activity, shouldNotify ->
                        lifecycleScope.launch {
                            val id = viewModel.addActivity(activity)
                            if (shouldNotify) {
                                val daysBeforeNotification = settingsManager.daysBeforeNotification.first()
                                NotificationHelper(requireContext()).scheduleActivityNotification(
                                    activity.copy(id = id),
                                    daysBeforeNotification
                                )
                            }
                            dialog.saveAssociatedPlants(id)
                        }
                    }
                )
                dialog.show()
            }
        }

        DialogHelper().create()
    }

    private fun showAddSeedDialog() {
        SeedFormDialog(
            context = requireContext(),
            lifecycleOwner = viewLifecycleOwner,
            photoHandler = photoHandler,
            seedPacketRecognizer = seedPacketRecognizer,
            fragmentManager = parentFragmentManager,
            settingsManager = settingsManager,
            onSeedCreated = { (seed, _) ->
                lifecycleScope.launch {
                    seedRepository.insertSeed(seed)
                }
            }
        ).also { it.show() }
    }

    private fun showAddPerennialDialog() {
        PerennialFormDialog(
            context = requireContext(),
            lifecycleOwner = viewLifecycleOwner,
            photoHandler = photoHandler,
            plantIdentificationService = plantIdentificationService,
            fragmentManager = parentFragmentManager,
            settingsManager = settingsManager,
            onPerennialCreated = { (perennial, _) ->
                lifecycleScope.launch {
                    perennialRepository.insertPerennial(perennial)
                }
            }
        ).also { it.show() }
    }

    private fun showEditDialog(activity: GardenActivity) {
        class DialogHelper {
            lateinit var dialog: ActivityFormDialog

            fun create() {
                dialog = ActivityFormDialog(
                    context = requireContext(),
                    lifecycleOwner = viewLifecycleOwner,
                    selectedDate = activity.date,
                    existingActivity = activity,
                    onActivityCreated = { updatedActivity, _ ->
                        lifecycleScope.launch {
                            viewModel.editActivity(updatedActivity)
                            dialog.saveAssociatedPlants(updatedActivity.id)
                        }
                    }
                )
                dialog.show()
            }
        }

        DialogHelper().create()
    }

    override fun onPause() {
        super.onPause()
        DateUtils.clearCache()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        DateUtils.clearCache()
    }
}
