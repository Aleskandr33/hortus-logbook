package com.hortusapp.hortuslogbook

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.hortusapp.hortuslogbook.constants.NavItemType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map


private const val SETTINGS_NAME = "settings"

class SettingsManager private constructor(context: Context) {
    companion object {
        private const val ONBOARDING_COMPLETED_KEY = "onboarding_completed"
        private val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val DAYS_BEFORE_NOTIFICATION = intPreferencesKey("days_before_notification")
        private val THEME = stringPreferencesKey("theme")
        private val NAV_ITEM_1 = stringPreferencesKey("nav_item_1")
        private val NAV_ITEM_2 = stringPreferencesKey("nav_item_2")
        private val NAV_ITEM_3 = stringPreferencesKey("nav_item_3")
        private val SHOW_GARDEN_PLAN_HELP = booleanPreferencesKey("show_garden_plan_help")
        private val INCLUDE_PHOTOS = booleanPreferencesKey("include_photos_in_backup")
        private val CURRENCY = stringPreferencesKey("currency")
        private val CALENDAR_SYNC_ENABLED = booleanPreferencesKey("calendar_sync_enabled")
        private val CALENDAR_ID = longPreferencesKey("calendar_id")
        private val CALENDAR_REMINDER_MINUTES = intPreferencesKey("calendar_reminder_minutes")
        private val CALENDAR_VIEW_MODE = stringPreferencesKey("calendar_view_mode")
        // Dates moyennes de gel (phase 10.10)
        private val FROST_LAST_SPRING = stringPreferencesKey("frost_last_spring")
        private val FROST_FIRST_AUTUMN = stringPreferencesKey("frost_first_autumn")
        private val FROST_PLACE = stringPreferencesKey("frost_place")
        private val FROST_SEASONS_WITH_FROST = intPreferencesKey("frost_seasons_with_frost")
        private val FROST_SEASONS = intPreferencesKey("frost_seasons")

        // Instance unique du DataStore créée avec le ApplicationContext
        @Volatile
        private var dataStoreInstance: DataStore<Preferences>? = null

        private fun getDataStore(context: Context): DataStore<Preferences> {
            return dataStoreInstance ?: synchronized(this) {
                val appContext = context.applicationContext
                dataStoreInstance ?: PreferenceDataStoreFactory.create(
                    produceFile = { appContext.preferencesDataStoreFile(SETTINGS_NAME) }
                ).also { dataStoreInstance = it }
            }
        }

        // Instance unique du SettingsManager (singleton)
        @Volatile
        private var INSTANCE: SettingsManager? = null

        // Méthode pour récupérer l'instance unique
        fun getInstance(context: Context): SettingsManager {
            return INSTANCE ?: synchronized(this) {
                // Toujours utiliser applicationContext pour éviter les fuites de mémoire
                val applicationContext = context.applicationContext
                INSTANCE ?: SettingsManager(applicationContext).also { INSTANCE = it }
            }
        }
    }

    // Utilise le DataStore créé dans le companion object
    val dataStore: DataStore<Preferences> = getDataStore(context)


    val onboardingCompleted = dataStore.data
        .map { preferences ->
            preferences[booleanPreferencesKey(ONBOARDING_COMPLETED_KEY)] ?: false
        }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { preferences ->
            preferences[booleanPreferencesKey(ONBOARDING_COMPLETED_KEY)] = completed
        }
    }

    // Valeurs par défaut
    private val defaultNav1 = NavItemType.CALENDAR.storageKey
    private val defaultNav2 = NavItemType.SEEDS.storageKey
    private val defaultNav3 = NavItemType.PERENNIALS.storageKey

    // Préférences pour chaque emplacement
    val navItem1 = dataStore.data
        .map { preferences ->
            preferences[NAV_ITEM_1] ?: defaultNav1
        }

    val navItem2 = dataStore.data
        .map { preferences ->
            preferences[NAV_ITEM_2] ?: defaultNav2
        }

    val navItem3 = dataStore.data
        .map { preferences ->
            preferences[NAV_ITEM_3] ?: defaultNav3
        }

    // Fonction pour mettre à jour un élément
    suspend fun updateNavItem(position: Int, itemType: NavItemType) {
        val key = when(position) {
            1 -> NAV_ITEM_1
            2 -> NAV_ITEM_2
            3 -> NAV_ITEM_3
            else -> throw IllegalArgumentException("Position invalide")
        }

        dataStore.edit { preferences ->
            preferences[key] = itemType.storageKey
        }
    }

    // Fonction de réinitialisation
    suspend fun resetNavItems() {
        dataStore.edit { preferences ->
            preferences[NAV_ITEM_1] = defaultNav1
            preferences[NAV_ITEM_2] = defaultNav2
            preferences[NAV_ITEM_3] = defaultNav3
        }
    }



    val notificationsEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            val enabled = preferences[NOTIFICATIONS_ENABLED] ?: false
            Log.d("SettingsManager", "Notifications enabled: $enabled")
            enabled
        }

    val daysBeforeNotification: Flow<Int> = dataStore.data
        .map { preferences ->
            val days = preferences[DAYS_BEFORE_NOTIFICATION] ?: 1
            Log.d("SettingsManager", "Days before notification: $days")
            days
        }

    val theme: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[THEME] ?: "system"
        }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setDaysBeforeNotification(days: Int) {
        dataStore.edit { preferences ->
            preferences[DAYS_BEFORE_NOTIFICATION] = days
        }
    }

    suspend fun setTheme(theme: String) {
        dataStore.edit { preferences ->
            preferences[THEME] = theme
        }
    }


    // Garden Plan Help Dialog preference
    val shouldShowGardenPlanHelp = dataStore.data
        .map { preferences ->
            // Default to true to show the help dialog on first use
            preferences[SHOW_GARDEN_PLAN_HELP] ?: true
        }

    suspend fun setShouldShowGardenPlanHelp(shouldShow: Boolean) {
        dataStore.edit { preferences ->
            preferences[SHOW_GARDEN_PLAN_HELP] = shouldShow
        }
    }

    // Include photos in backup preference
    val includePhotosInBackup: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[INCLUDE_PHOTOS] ?: false
        }

    suspend fun setIncludePhotosInBackup(include: Boolean) {
        dataStore.edit { preferences ->
            preferences[INCLUDE_PHOTOS] = include
        }
    }

    /**
     * Dates moyennes de gel. [place] : commune utilisée pour le calcul (Open-Meteo),
     * ou null pour des dates saisies à la main. Null si rien n'est réglé.
     */
    data class FrostSettings(val dates: FrostDates, val place: String?)

    val frostSettings: Flow<FrostSettings?> = dataStore.data
        .map { preferences ->
            val spring = preferences[FROST_LAST_SPRING]?.let { parseMonthDay(it) }
            val autumn = preferences[FROST_FIRST_AUTUMN]?.let { parseMonthDay(it) }
            val place = preferences[FROST_PLACE]
            if (spring == null && autumn == null && place == null) null
            else FrostSettings(
                FrostDates(
                    lastSpringFrost = spring,
                    firstAutumnFrost = autumn,
                    seasonsWithFrost = preferences[FROST_SEASONS_WITH_FROST] ?: 0,
                    seasons = preferences[FROST_SEASONS] ?: 0
                ),
                place
            )
        }

    suspend fun setFrostSettings(settings: FrostSettings?) {
        dataStore.edit { preferences ->
            listOf(FROST_LAST_SPRING, FROST_FIRST_AUTUMN, FROST_PLACE).forEach { preferences.remove(it) }
            listOf(FROST_SEASONS_WITH_FROST, FROST_SEASONS).forEach { preferences.remove(it) }
            if (settings == null) return@edit
            settings.dates.lastSpringFrost?.let { preferences[FROST_LAST_SPRING] = it.toString() }
            settings.dates.firstAutumnFrost?.let { preferences[FROST_FIRST_AUTUMN] = it.toString() }
            settings.place?.let { preferences[FROST_PLACE] = it }
            preferences[FROST_SEASONS_WITH_FROST] = settings.dates.seasonsWithFrost
            preferences[FROST_SEASONS] = settings.dates.seasons
        }
    }

    private fun parseMonthDay(text: String): java.time.MonthDay? =
        runCatching { java.time.MonthDay.parse(text) }.getOrNull()

    // Devise (symbole) — par défaut "€"
    val currency: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[CURRENCY] ?: "€"
        }

    suspend fun setCurrency(symbol: String) {
        dataStore.edit { preferences ->
            preferences[CURRENCY] = symbol
        }
    }

    // Synchronisation calendrier
    val calendarSyncEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[CALENDAR_SYNC_ENABLED] ?: false
        }

    suspend fun setCalendarSyncEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[CALENDAR_SYNC_ENABLED] = enabled
        }
    }

    val calendarId: Flow<Long> = dataStore.data
        .map { preferences ->
            preferences[CALENDAR_ID] ?: -1L
        }

    suspend fun setCalendarId(id: Long) {
        dataStore.edit { preferences ->
            preferences[CALENDAR_ID] = id
        }
    }

    val calendarReminderMinutes: Flow<Int> = dataStore.data
        .map { preferences ->
            preferences[CALENDAR_REMINDER_MINUTES] ?: 60
        }

    suspend fun setCalendarReminderMinutes(minutes: Int) {
        dataStore.edit { preferences ->
            preferences[CALENDAR_REMINDER_MINUTES] = minutes
        }
    }

    // Mode d'affichage du calendrier ("month" ou "week")
    val calendarViewMode: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[CALENDAR_VIEW_MODE] ?: "month"
        }

    suspend fun setCalendarViewMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[CALENDAR_VIEW_MODE] = mode
        }
    }
}