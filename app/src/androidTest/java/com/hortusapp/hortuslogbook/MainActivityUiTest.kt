package com.hortusapp.hortuslogbook

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests UI Espresso pour les flux critiques de l'application.
 * L'onboarding et la fenêtre de confidentialité sont marqués comme déjà faits
 * avant chaque test, pour arriver directement sur l'écran principal.
 */
@RunWith(AndroidJUnit4::class)
class MainActivityUiTest {

    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking {
            val settings = SettingsManager.getInstance(context)
            settings.setOnboardingCompleted(true)
            settings.dataStore.edit { it[booleanPreferencesKey("analytics_consent")] = false }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario.close()
    }

    @Test
    fun mainActivity_displaysToolbar() {
        onView(withId(R.id.toolbar))
            .check(matches(isDisplayed()))
    }

    @Test
    fun mainActivity_displaysBottomNavigation() {
        onView(withId(R.id.bottomNavigation))
            .check(matches(isDisplayed()))
    }

    @Test
    fun mainActivity_displaysFragmentContainer() {
        onView(withId(R.id.fragmentContainer))
            .check(matches(isDisplayed()))
    }

    @Test
    fun menuButton_isClickable() {
        onView(withId(R.id.menuButton))
            .check(matches(isDisplayed()))
            .check(matches(isClickable()))
    }

    @Test
    fun menuButton_opensPopupMenu() {
        onView(withId(R.id.menuButton))
            .perform(click())

        // Vérifier qu'au moins un item du menu est visible
        // (dans la popup, pour ne pas confondre avec l'onglet "Calendrier" de la barre du bas)
        onView(withText(R.string.calendar_menu_title))
            .inRoot(isPlatformPopup())
            .check(matches(isDisplayed()))
    }

    @Test
    fun bottomNavigation_hasItems() {
        // La bottom navigation devrait avoir des éléments affichés
        onView(withId(R.id.bottomNavigation))
            .check(matches(isDisplayed()))
            .check(matches(hasMinimumChildCount(1)))
    }
}
