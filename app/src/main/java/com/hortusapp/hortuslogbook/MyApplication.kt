package com.hortusapp.hortuslogbook

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.work.Configuration
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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

        // Le consentement est refusé par défaut (manifeste) ; le choix enregistré
        // est appliqué en arrière-plan sans bloquer le démarrage
        ProcessLifecycleOwner.get().lifecycleScope.launch(Dispatchers.IO) {
            consentManager.initDefaultConsentSettings()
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
