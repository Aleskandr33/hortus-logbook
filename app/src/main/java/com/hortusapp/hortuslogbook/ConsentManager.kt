package com.hortusapp.hortuslogbook

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/**
 * Gestionnaire des consentements utilisateur pour la conformité RGPD.
 */
class ConsentManager(context: Context, settingsManager: SettingsManager) {
    // Utilisation du contexte de l'application pour éviter les fuites de mémoire
    private val applicationContext = context.applicationContext
    private val dataStore = settingsManager.dataStore

    companion object {
        private val ANALYTICS_CONSENT = booleanPreferencesKey("analytics_consent")
        private val ADS_CONSENT = booleanPreferencesKey("ads_consent")
    }

    /**
     * Flux observable pour le consentement analytique.
     */
    val analyticsConsent: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[ANALYTICS_CONSENT] ?: false
    }

    /**
     * Flux observable pour le consentement publicitaire.
     */
    val adsConsent: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[ADS_CONSENT] ?: false
    }

    /**
     * Met à jour le consentement analytique.
     */
    suspend fun updateAnalyticsConsent(granted: Boolean) {
        dataStore.edit { preferences ->
            preferences[ANALYTICS_CONSENT] = granted
        }
        applyConsentSettings()
    }

    /**
     * Met à jour le consentement publicitaire.
     */
    suspend fun updateAdsConsent(granted: Boolean) {
        dataStore.edit { preferences ->
            preferences[ADS_CONSENT] = granted
        }
        applyConsentSettings()
    }

    /**
     * Applique les paramètres de consentement à Firebase Analytics.
     */
    private suspend fun applyConsentSettings() {
        val hasAnalyticsConsent = analyticsConsent.first()
        val hasAdsConsent = adsConsent.first()

        val analytics = FirebaseAnalytics.getInstance(applicationContext)

        // Configure les signaux de consentement pour l'analyse du comportement
        analytics.setConsent(mapOf(
            FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE to
                if (hasAnalyticsConsent) FirebaseAnalytics.ConsentStatus.GRANTED
                else FirebaseAnalytics.ConsentStatus.DENIED
        ))

        // Configure les signaux de consentement pour la publicité
        analytics.setConsent(mapOf(
            FirebaseAnalytics.ConsentType.AD_STORAGE to
                if (hasAdsConsent) FirebaseAnalytics.ConsentStatus.GRANTED
                else FirebaseAnalytics.ConsentStatus.DENIED,
            FirebaseAnalytics.ConsentType.AD_USER_DATA to
                if (hasAdsConsent) FirebaseAnalytics.ConsentStatus.GRANTED
                else FirebaseAnalytics.ConsentStatus.DENIED,
            FirebaseAnalytics.ConsentType.AD_PERSONALIZATION to
                if (hasAdsConsent) FirebaseAnalytics.ConsentStatus.GRANTED
                else FirebaseAnalytics.ConsentStatus.DENIED
        ))
    }

    /**
     * Initialise les paramètres de consentement à l'appli Firebase Analytics.
     * À appeler lors de l'initialisation de l'application.
     */
    fun initDefaultConsentSettings() {
        try {
            runBlocking {
                applyConsentSettings()
            }
        } catch (_: Exception) {
            // Firebase non disponible (build staging)
        }
    }
}
