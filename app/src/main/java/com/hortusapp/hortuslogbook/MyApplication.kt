package com.hortusapp.hortuslogbook

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MyApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var consentManager: ConsentManager

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()

    override fun onCreate() {
        super.onCreate()

        try {
            FirebaseApp.initializeApp(this)
        } catch (_: Exception) {
            // Firebase non configuré (build staging sans google-services.json)
        }

        try {
            consentManager.initDefaultConsentSettings()
        } catch (_: Exception) {
            // Ignoré si Firebase non disponible
        }

        try {
            MobileAds.initialize(this)
            MobileAds.setRequestConfiguration(
                RequestConfiguration.Builder()
                    .build()
            )
        } catch (_: Exception) {
            // Ignoré si les ads ne sont pas configurées
        }

        // Observer le cycle de vie de l'application pour marquer les arrêts propres
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                // L'app passe en arrière-plan : marquer un arrêt propre
                getSharedPreferences("db_health", Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("clean_shutdown", true)
                    .apply()
            }
        })
    }
}
