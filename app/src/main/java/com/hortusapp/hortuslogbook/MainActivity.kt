package com.hortusapp.hortuslogbook

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.PopupMenu
import android.widget.Spinner
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.Firebase
import com.hortusapp.hortuslogbook.databinding.ActivityMainBinding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.initialize
import com.hortusapp.hortuslogbook.constants.NavItemType
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import javax.inject.Inject


@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    @Inject lateinit var settingsManager: SettingsManager
    @Inject lateinit var consentManager: ConsentManager
    @Inject lateinit var gardenAssistant: GardenAssistant
    private var firebaseAnalytics: FirebaseAnalytics? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTheme(R.style.Theme_CarnetDeBordDuJardin)
        try {
            Firebase.initialize(context = this)
            Firebase.appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance(),
            )
            firebaseAnalytics = FirebaseAnalytics.getInstance(this)
            val bundle = Bundle().apply {
                putString(FirebaseAnalytics.Param.ITEM_ID, "1085224348482")
                putString(FirebaseAnalytics.Param.ITEM_NAME, "hortus-logbook")
            }
            firebaseAnalytics?.logEvent(FirebaseAnalytics.Event.SELECT_ITEM, bundle)
        } catch (_: Exception) {
            // Firebase non configuré (build staging)
        }
        applyTheme()
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Gérer les insets pour le contenu (toolbar en haut, barre de navigation en bas)
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainContainer) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(top = insets.top, bottom = insets.bottom)
            WindowInsetsCompat.CONSUMED
        }
        if (savedInstanceState == null) {
            val quickAction = QuickAction.fromIntent(intent)
            supportFragmentManager.beginTransaction()
                .replace(
                    binding.fragmentContainer.id,
                    HomeFragment().apply {
                        if (quickAction != null && quickAction != QuickAction.NEW_NOTE) arguments = quickAction.toArguments()
                    }
                )
                .commit()
            if (quickAction == QuickAction.NEW_NOTE) openQuickAction(quickAction)
        }
        setupMenu()
        setupSearch()
        setupBottomNavigation()
    }

    override fun onStart() {
        super.onStart()
        checkOnboardingStatus()

        // Vérifier si nous devons afficher la boîte de dialogue de consentement
        lifecycleScope.launch {
            if (ConsentDialogFragment.shouldShowConsentDialog(consentManager) &&
                !supportFragmentManager.isStateSaved &&
                supportFragmentManager.findFragmentByTag(ConsentDialogFragment.TAG) == null
            ) {
                ConsentDialogFragment.newInstance().show(supportFragmentManager, ConsentDialogFragment.TAG)
            }
        }
    }

    private fun checkOnboardingStatus() {
        lifecycleScope.launch {
            val completed = settingsManager.onboardingCompleted.first()
            if (!completed) {
                // Si l'onboarding n'a pas encore été complété, démarrer OnboardingActivity
                val intent = Intent(this@MainActivity, OnboardingActivity::class.java)
                startActivity(intent)
                finish()
            }
        }
    }

    private fun applyTheme() {
        lifecycleScope.launch {
            val theme = settingsManager.theme.first()
            val nightMode = when (theme) {
                "light" -> AppCompatDelegate.MODE_NIGHT_NO
                "dark" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            AppCompatDelegate.setDefaultNightMode(nightMode)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        // Use system locale directly - no manual language override
        super.attachBaseContext(newBase)
    }

    private fun setupSearch() {
        binding.searchButton.setOnClickListener { navigateTo(SearchFragment()) }
    }

    private fun setupMenu() {
        binding.menuButton.setOnClickListener { view ->
            showPopupMenu(view)
        }
    }

    private fun setupBottomNavigation() {
        // Observer les préférences de navigation
        lifecycleScope.launch {
            combine(
                settingsManager.navItem1,
                settingsManager.navItem2,
                settingsManager.navItem3
            ) { item1, item2, item3 ->
                Triple(item1, item2, item3)
            }.collect { (item1, item2, item3) ->
                updateBottomNavigation(item1, item2, item3)
            }
        }

        // Configuration du listener de clic
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            val itemId = item.itemId

            if (itemId == NavItemType.EDIT_NAV.ordinal) {
                showNavCustomizationDialog()
                return@setOnItemSelectedListener true
            }

            // Pour les autres éléments, trouver le NavItemType correspondant
            val navItemType = NavItemType.entries.find { it.ordinal == itemId }
            if (navItemType != null) {
                handleNavItemClick(navItemType)
                return@setOnItemSelectedListener true
            }

            false
        }
    }

    private fun updateBottomNavigation(item1: String, item2: String, item3: String) {
        // Vider le menu existant
        val menu = binding.bottomNavigation.menu
        menu.clear()

        // Ajouter les 3 éléments personnalisés
        val items = listOf(item1, item2, item3)
        items.forEachIndexed { index, itemKey ->
            try {
                val navItemType = NavItemType.fromStorageKey(itemKey)
                val menuItem = menu.add(
                    Menu.NONE,
                    navItemType.ordinal, // Utiliser l'ordinal comme ID
                    index,
                    navItemType.toLocalizedString(this)
                )
                menuItem.setIcon(NavItemType.ICONS[navItemType] ?: R.drawable.ic_empty_state)
            } catch (e: IllegalArgumentException) {
                Log.e("MainActivity", "Clé de navigation invalide: $itemKey")
            }
        }

        // Ajouter l'élément d'édition
        val editMenuItem = menu.add(
            Menu.NONE,
            NavItemType.EDIT_NAV.ordinal,
            3,
            getString(R.string.edit_nav_title)
        )
        editMenuItem.setIcon(NavItemType.ICONS[NavItemType.EDIT_NAV] ?: R.drawable.edition)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        QuickAction.fromIntent(intent)?.let { openQuickAction(it) }
    }

    /** Raccourci de l'icône : ouvre l'écran concerné, qui affiche ensuite le formulaire. */
    private fun openQuickAction(action: QuickAction) {
        val fragment = when (action) {
            QuickAction.NEW_NOTE -> NoteListFragment()
            QuickAction.NEW_ACTIVITY, QuickAction.NEW_SEED -> HomeFragment()
        }
        navigateTo(fragment.apply { arguments = action.toArguments() })
    }

    private fun navigateTo(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(binding.fragmentContainer.id, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun handleNavItemClick(navItemType: NavItemType) {
        when (navItemType) {
            NavItemType.CALENDAR -> navigateTo(HomeFragment())
            NavItemType.SEEDS -> navigateTo(SeedListFragment())
            NavItemType.PERENNIALS -> navigateTo(PerennialListFragment())
            NavItemType.LOG -> navigateTo(LogFragment())
            NavItemType.TODO -> navigateTo(TodoFragment())
            NavItemType.HARVESTS -> navigateTo(HarvestsFragment())
            NavItemType.NOTES -> navigateTo(NoteListFragment())
            NavItemType.ASSISTANT -> {
                GardenAssistantBottomSheet(this, this, gardenAssistant).show()
            }
            NavItemType.GARDEN_PLAN -> navigateTo(GardenPlanFragment())
            NavItemType.GENERAL_STATISTICS -> navigateTo(GeneralStatisticsFragment.newInstance())
            NavItemType.PLANT_PROBLEMS -> navigateTo(PlantProblemsFragment())
            else -> Log.w("MainActivity", "Action non définie pour ${navItemType.name}")
        }
    }

    private fun showNavCustomizationDialog() {
        lifecycleScope.launch {
            // Récupérer les éléments actuels
            val item1 = NavItemType.fromStorageKey(settingsManager.navItem1.first())
            val item2 = NavItemType.fromStorageKey(settingsManager.navItem2.first())
            val item3 = NavItemType.fromStorageKey(settingsManager.navItem3.first())

            // Créer le dialogue
            val dialogView = layoutInflater.inflate(R.layout.dialog_customize_nav, null)

            // Configuration des spinners
            setupNavSpinner(dialogView.findViewById(R.id.spinner_nav_1), 1, item1)
            setupNavSpinner(dialogView.findViewById(R.id.spinner_nav_2), 2, item2)
            setupNavSpinner(dialogView.findViewById(R.id.spinner_nav_3), 3, item3)

            MaterialAlertDialogBuilder(this@MainActivity)
                .setTitle(R.string.customize_nav_title)
                .setView(dialogView)
                .setPositiveButton(R.string.save) { _, _ ->
                    // Les changements sont déjà sauvegardés par les listeners des spinners
                }
                .setNeutralButton(R.string.reset_to_default) { _, _ ->
                    lifecycleScope.launch {
                        settingsManager.resetNavItems()
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun setupNavSpinner(spinner: Spinner, position: Int, currentSelection: NavItemType) {
        // Créer l'adaptateur avec tous les éléments disponibles
        val navItems = NavItemType.AVAILABLE_ITEMS
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            navItems.map { it.toLocalizedString(this) }
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter

        // Sélectionner l'élément actuel
        val index = navItems.indexOf(currentSelection)
        if (index >= 0) {
            spinner.setSelection(index)
        }

        // Configurer le listener
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
                if (pos >= 0 && pos < navItems.size) {
                    val selectedItem = navItems[pos]
                    lifecycleScope.launch {
                        settingsManager.updateNavItem(position, selectedItem)
                    }
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>) {
                // Ne rien faire
            }
        }
    }

    private val menuItemToNavType = mapOf(
        R.id.menu_calendar to NavItemType.CALENDAR,
        R.id.menu_seeds to NavItemType.SEEDS,
        R.id.menu_perennials to NavItemType.PERENNIALS,
        R.id.menu_log to NavItemType.LOG,
        R.id.menu_todo to NavItemType.TODO,
        R.id.menu_harvests to NavItemType.HARVESTS,
        R.id.menu_notes to NavItemType.NOTES,
        R.id.menu_assistant to NavItemType.ASSISTANT,
        R.id.menu_garden_plan to NavItemType.GARDEN_PLAN,
        R.id.menu_statistics to NavItemType.GENERAL_STATISTICS,
        R.id.menu_plant_problems to NavItemType.PLANT_PROBLEMS
    )

    private fun showPopupMenu(view: View) {
        PopupMenu(this, view).apply {
            menuInflater.inflate(R.menu.main_menu, menu)
            setOnMenuItemClickListener { item ->
                val navType = menuItemToNavType[item.itemId]
                if (navType != null) {
                    handleNavItemClick(navType)
                    true
                } else when (item.itemId) {
                    R.id.menu_settings -> {
                        navigateTo(SettingsFragment())
                        true
                    }
                    else -> false
                }
            }
            show()
        }
    }

    // Méthodes publiques pour les appelants externes (ActivityFormDialog, PlantPlacementDialog)
    fun showSeedList() {
        navigateTo(SeedListFragment())
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    fun showPerennialList() {
        navigateTo(PerennialListFragment())
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}
