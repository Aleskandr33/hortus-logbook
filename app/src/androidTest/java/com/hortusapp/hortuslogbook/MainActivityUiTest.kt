package com.hortusapp.hortuslogbook

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests UI Espresso pour les flux critiques de l'application.
 * Nécessite un appareil ou émulateur avec l'onboarding déjà complété.
 */
@RunWith(AndroidJUnit4::class)
class MainActivityUiTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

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
        onView(withText(R.string.menu_calendar))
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
