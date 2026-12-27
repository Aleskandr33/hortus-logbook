package com.hortusapp.hortuslogbook

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.hortusapp.hortuslogbook.constants.ActivityType
import com.hortusapp.hortuslogbook.databinding.DialogGardenAssistantBinding
import com.hortusapp.hortuslogbook.di.DialogEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * BottomSheet dialog showing garden advice with a dashboard overview,
 * urgency banner, expandable cards, and category-filtered tabs.
 */
class GardenAssistantBottomSheet(
    private val activity: AppCompatActivity,
    private val lifecycleOwner: LifecycleOwner,
    private val gardenAssistant: GardenAssistant
) {
    private val context: Context = activity
    private val dialog = BottomSheetDialog(context)
    private val binding = DialogGardenAssistantBinding.inflate(LayoutInflater.from(context))
    private val adviceAdapter = AdviceAdapter { plant, item -> showPlantActions(plant, item) }
    private val dashboardAdapter = DashboardAdapter { type -> selectTabForType(type) }
    private val viewModel by lazy { ViewModelProvider(activity)[GardenViewModel::class.java] }
    private val entryPoint by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, DialogEntryPoint::class.java)
    }
    private var allAdvice: List<GardenAssistant.AdviceItem> = emptyList()
    private var currentTabType: GardenAssistant.AdviceType? = null // null = "Tous" (dashboard)

    // Tab index mapping
    private val typeTabIndexMap = mapOf(
        GardenAssistant.AdviceType.SOWING to 1,
        GardenAssistant.AdviceType.PLANTING to 2,
        GardenAssistant.AdviceType.FLOWERING to 3,
        GardenAssistant.AdviceType.HARVEST to 4,
        GardenAssistant.AdviceType.PRUNING to 5,
        GardenAssistant.AdviceType.MULTIPLICATION to 6,
        GardenAssistant.AdviceType.COMPANION_PLANTING to 7,
        GardenAssistant.AdviceType.ROTATION to 8,
        GardenAssistant.AdviceType.PROBLEMS to 9
    )

    fun show() {
        dialog.setContentView(binding.root)
        setupBottomSheetBehavior()
        setupRecyclerViews()
        setupHeader()
        setupTabs()
        setupCloseButton()
        loadAdvice()
        dialog.show()
    }

    private fun setupBottomSheetBehavior() {
        val bottomSheet = binding.root.parent as? View ?: return
        val behavior = BottomSheetBehavior.from(bottomSheet)
        behavior.state = BottomSheetBehavior.STATE_HALF_EXPANDED
        behavior.skipCollapsed = true
    }

    private fun setupRecyclerViews() {
        binding.adviceRecyclerView.layoutManager = LinearLayoutManager(context)
        binding.adviceRecyclerView.adapter = adviceAdapter

        binding.dashboardGrid.layoutManager = GridLayoutManager(context, 2)
        binding.dashboardGrid.adapter = dashboardAdapter
    }

    private fun setupHeader() {
        val today = LocalDate.now()
        val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
        binding.dateSubtitle.text = today.format(formatter)
    }

    private fun setupTabs() {
        binding.tabLayout.apply {
            addTab(newTab().setText(R.string.assistant_tab_all).setTag(null))
            addTab(newTab().setText(R.string.assistant_tab_sowing).setTag(GardenAssistant.AdviceType.SOWING))
            addTab(newTab().setText(R.string.assistant_tab_planting).setTag(GardenAssistant.AdviceType.PLANTING))
            addTab(newTab().setText(R.string.assistant_tab_flowering).setTag(GardenAssistant.AdviceType.FLOWERING))
            addTab(newTab().setText(R.string.assistant_tab_harvest).setTag(GardenAssistant.AdviceType.HARVEST))
            addTab(newTab().setText(R.string.assistant_tab_pruning).setTag(GardenAssistant.AdviceType.PRUNING))
            addTab(newTab().setText(R.string.assistant_tab_multiplication).setTag(GardenAssistant.AdviceType.MULTIPLICATION))
            addTab(newTab().setText(R.string.companion_planting).setTag(GardenAssistant.AdviceType.COMPANION_PLANTING))
            addTab(newTab().setText(R.string.assistant_tab_rotation).setTag(GardenAssistant.AdviceType.ROTATION))
            addTab(newTab().setText(R.string.assistant_tab_problems).setTag(GardenAssistant.AdviceType.PROBLEMS))

            addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab?) {
                    currentTabType = tab?.tag as? GardenAssistant.AdviceType
                    updateDisplayedContent()
                }
                override fun onTabUnselected(tab: TabLayout.Tab?) {}
                override fun onTabReselected(tab: TabLayout.Tab?) {
                    // Quitter la liste des retards ouverte depuis le bandeau
                    updateDisplayedContent()
                }
            })
        }
    }

    private fun setupCloseButton() {
        binding.closeButton.setOnClickListener { dialog.dismiss() }
    }

    private fun loadAdvice() {
        binding.loadingIndicator.isVisible = true
        binding.adviceRecyclerView.isVisible = false
        binding.dashboardGrid.isVisible = false
        binding.emptyStateText.isVisible = false

        lifecycleOwner.lifecycleScope.launch {
            try {
                allAdvice = gardenAssistant.generateAdvice()
                binding.loadingIndicator.isVisible = false
                setupUrgencyBanner()
                updateTabBadges()
                updateDisplayedContent()
            } catch (e: Exception) {
                binding.loadingIndicator.isVisible = false
                binding.emptyStateText.isVisible = true
            }
        }
    }

    private fun setupUrgencyBanner() {
        val overdueCount = allAdvice.count { it.isOverdue }
        if (overdueCount > 0) {
            binding.urgencyBanner.isVisible = true
            binding.urgencyText.text = context.getString(R.string.assistant_urgency_banner, overdueCount)
            binding.urgencyBanner.setOnClickListener {
                // Switch to "Tous" tab and show overdue items in advice list view
                currentTabType = null
                binding.tabLayout.selectTab(binding.tabLayout.getTabAt(0))
                showOverdueList()
            }
        } else {
            binding.urgencyBanner.isVisible = false
        }
    }

    private fun updateTabBadges() {
        // "Tous" tab badge = total
        val totalCount = allAdvice.size
        if (totalCount > 0) {
            binding.tabLayout.getTabAt(0)?.orCreateBadge?.apply {
                number = totalCount
                isVisible = true
            }
        }

        // Per-type tab badges
        for ((type, tabIndex) in typeTabIndexMap) {
            val count = allAdvice.count { it.type == type }
            val tab = binding.tabLayout.getTabAt(tabIndex)
            if (count > 0) {
                tab?.orCreateBadge?.apply {
                    number = count
                    isVisible = true
                }
            } else {
                tab?.removeBadge()
            }
        }
    }

    private fun updateDisplayedContent() {
        if (currentTabType == null) {
            // "Tous" tab → show dashboard grid
            showDashboard()
        } else {
            // Specific type tab → show advice list
            showAdviceList()
        }
    }

    private fun showDashboard() {
        // Build category items from advice data
        val categories = GardenAssistant.AdviceType.entries.mapNotNull { type ->
            val items = allAdvice.filter { it.type == type }
            if (items.isEmpty()) return@mapNotNull null

            val label = getTypeLabel(type)
            val overdueCount = items.count { it.isOverdue }
            val preview = items.firstOrNull()?.title

            DashboardCategoryItem(
                type = type,
                label = label,
                count = items.size,
                overdueCount = overdueCount,
                previewTitle = preview
            )
        }

        if (categories.isEmpty()) {
            binding.dashboardGrid.isVisible = false
            binding.adviceRecyclerView.isVisible = false
            binding.emptyStateText.isVisible = true
            return
        }

        dashboardAdapter.submitList(categories)
        binding.dashboardGrid.isVisible = true
        binding.adviceRecyclerView.isVisible = false
        binding.emptyStateText.isVisible = false
    }

    private fun showAdviceList() {
        val filtered = allAdvice.filter { it.type == currentTabType }

        if (filtered.isEmpty()) {
            binding.adviceRecyclerView.isVisible = false
            binding.dashboardGrid.isVisible = false
            binding.emptyStateText.isVisible = true
            return
        }

        val listItems = buildSectionedList(filtered)
        adviceAdapter.submitList(listItems)
        binding.adviceRecyclerView.isVisible = true
        binding.dashboardGrid.isVisible = false
        binding.emptyStateText.isVisible = false
    }

    private fun showOverdueList() {
        // Show all overdue items across all types
        val overdueItems = allAdvice.filter { it.isOverdue }

        if (overdueItems.isEmpty()) return

        val listItems = overdueItems.map { AdviceListItem.Advice(it) }
        adviceAdapter.submitList(listItems)
        binding.adviceRecyclerView.isVisible = true
        binding.dashboardGrid.isVisible = false
        binding.emptyStateText.isVisible = false
    }

    private fun buildSectionedList(advice: List<GardenAssistant.AdviceItem>): List<AdviceListItem> {
        val result = mutableListOf<AdviceListItem>()

        val overdue = advice.filter { it.isOverdue }
        val normal = advice.filter { !it.isOverdue }

        if (overdue.isNotEmpty()) {
            result.add(AdviceListItem.SectionHeader(
                context.getString(R.string.assistant_section_overdue),
                R.color.section_overdue
            ))
            result.addAll(overdue.map { AdviceListItem.Advice(it) })
        }

        if (normal.isNotEmpty()) {
            if (overdue.isNotEmpty()) {
                result.add(AdviceListItem.SectionHeader(
                    context.getString(R.string.assistant_section_this_month),
                    R.color.section_this_month
                ))
            }
            result.addAll(normal.map { AdviceListItem.Advice(it) })
        }

        return result
    }

    /** Toucher une plante : noter la tâche ou ouvrir la fiche. */
    private fun showPlantActions(plant: GardenAssistant.PlantInfo, item: GardenAssistant.AdviceItem) {
        val action = item.action
        if (action == null) {
            openSheet(plant)
            return
        }
        val choices = arrayOf(
            context.getString(R.string.assistant_record, action.toLocalizedString(context)),
            context.getString(R.string.assistant_open_sheet)
        )
        MaterialAlertDialogBuilder(context)
            .setTitle(PlantProblemText.plantLabel(plant.name, plant.variety))
            .setItems(choices) { _, which -> if (which == 0) recordActivity(plant, action) else openSheet(plant) }
            .show()
    }

    private fun openSheet(plant: GardenAssistant.PlantInfo) {
        val fragment = plant.seedId?.let { SeedListFragment.newInstanceWithSheet(it) }
            ?: plant.perennialId?.let { PerennialListFragment.newInstanceWithSheet(it) }
            ?: return
        dialog.dismiss()
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }

    /** Formulaire d'activité prérempli à la date du jour ; les conseils sont recalculés ensuite. */
    private fun recordActivity(plant: GardenAssistant.PlantInfo, type: ActivityType) {
        lifecycleOwner.lifecycleScope.launch {
            val prefill = ActivityFormDialog.Prefill(
                type = type,
                seed = plant.seedId?.let { entryPoint.seedRepository().getAllSeeds().first().find { seed -> seed.id == it } },
                perennial = plant.perennialId?.let {
                    entryPoint.perennialRepository().getAllPerennials().first().find { perennial -> perennial.id == it }
                }
            )
            lateinit var form: ActivityFormDialog
            form = ActivityFormDialog(
                context = context,
                lifecycleOwner = lifecycleOwner,
                selectedDate = System.currentTimeMillis(),
                prefill = prefill,
                onActivityCreated = { created, shouldNotify ->
                    lifecycleOwner.lifecycleScope.launch {
                        val id = viewModel.addActivity(created)
                        if (shouldNotify) {
                            NotificationHelper(context).scheduleActivityNotification(
                                created.copy(id = id), entryPoint.settingsManager().daysBeforeNotification.first()
                            )
                        }
                        form.saveAssociatedPlants(id)?.join()
                        loadAdvice()
                    }
                }
            )
            form.show()
        }
    }

    private fun selectTabForType(type: GardenAssistant.AdviceType) {
        val tabIndex = typeTabIndexMap[type] ?: return
        binding.tabLayout.selectTab(binding.tabLayout.getTabAt(tabIndex))
    }

    private fun getTypeLabel(type: GardenAssistant.AdviceType): String {
        return when (type) {
            GardenAssistant.AdviceType.SOWING -> context.getString(R.string.assistant_tab_sowing)
            GardenAssistant.AdviceType.PLANTING -> context.getString(R.string.assistant_tab_planting)
            GardenAssistant.AdviceType.FLOWERING -> context.getString(R.string.assistant_tab_flowering)
            GardenAssistant.AdviceType.HARVEST -> context.getString(R.string.assistant_tab_harvest)
            GardenAssistant.AdviceType.PRUNING -> context.getString(R.string.assistant_tab_pruning)
            GardenAssistant.AdviceType.MULTIPLICATION -> context.getString(R.string.assistant_tab_multiplication)
            GardenAssistant.AdviceType.COMPANION_PLANTING -> context.getString(R.string.companion_planting)
            GardenAssistant.AdviceType.ROTATION -> context.getString(R.string.assistant_tab_rotation)
            GardenAssistant.AdviceType.PROBLEMS -> context.getString(R.string.assistant_tab_problems)
        }
    }
}
