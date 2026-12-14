package com.hortusapp.hortuslogbook

import android.content.Context
import android.content.SharedPreferences
import android.view.ViewGroup
import android.widget.LinearLayout
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gestionnaire de publicités qui respecte les préférences utilisateur et les règles de fréquence.
 * Prend en charge l'internationalisation et reconnaît le statut premium de l'utilisateur.
 */
@Singleton
class AdManager @Inject constructor(@ApplicationContext private val context: Context, private val settingsManager: SettingsManager) {
    private var interstitialAd: InterstitialAd? = null

    private val bannerAds = CopyOnWriteArrayList<AdView>()

    private val adScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private val adPreferences: SharedPreferences = context.getSharedPreferences("ad_preferences", Context.MODE_PRIVATE)
    
    companion object {
        private const val HOUR_IN_MILLIS = 60 * 60 * 1000L // 1 heure en millisecondes
        private const val LAST_INTERSTITIAL_TIMESTAMP_KEY = "last_interstitial_timestamp"
    }


    init {
        adScope.launch {
            val isPremium = isPremiumUserSuspend()
            if (!isPremium) {
                loadInterstitialAd()
            }
        }
    }

    /**
     * Crée et renvoie une bannière publicitaire
     * @param container Le conteneur où la bannière sera affichée
     * @return La bannière créée ou null si l'utilisateur est premium
     */
    suspend fun createBannerAd(container: ViewGroup): AdView? {
        if (isPremiumUserSuspend()) {
            return null
        }

        // Vérifier si une bannière existe déjà dans ce conteneur
        val existingBanner = bannerAds.find { adView ->
            adView.parent == container
        }

        // Si une bannière existe déjà dans ce conteneur, la retourner
        if (existingBanner != null) {
            return existingBanner
        }

        return withContext(Dispatchers.Main) {
            // Si le conteneur a déjà des enfants, le nettoyer d'abord
            if (container.childCount > 0) {
                container.removeAllViews()
            }

            val bannerAd = AdView(context)

            bannerAd.adUnitId = AdHelper.getBannerId()
            bannerAd.setAdSize(AdSize.BANNER)

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            container.addView(bannerAd, params)

            val adRequest = AdRequest.Builder().build()
            bannerAd.loadAd(adRequest)

            bannerAds.add(bannerAd)

            bannerAd
        }
    }

    /**
     * Nettoie toutes les bannières si l'utilisateur devient premium
     */
    fun removeBannerAds() {
        adScope.launch(Dispatchers.Main) {
            bannerAds.forEach { adView ->
                val parent = adView.parent as? ViewGroup
                parent?.removeView(adView)
                adView.destroy()
            }
            bannerAds.clear()
        }
    }

    /**
     * Charge une publicité interstitielle
     */
    private fun loadInterstitialAd() {
        InterstitialAd.load(
            context,
            AdHelper.getInterstitialId(),
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                }
            }
        )
    }


    /**
     * Vérifie si l'utilisateur est premium (version asynchrone)
     */
    private suspend fun isPremiumUserSuspend(): Boolean {
        return withContext(Dispatchers.IO) {
            settingsManager.isPremiumUser().first()
        }
    }
    
    /**
     * Vérifie si au moins une heure s'est écoulée depuis la dernière publicité interstitielle
     */
    private fun canShowInterstitialAd(): Boolean {
        val lastTimestamp = adPreferences.getLong(LAST_INTERSTITIAL_TIMESTAMP_KEY, 0L)
        val currentTime = System.currentTimeMillis()
        return currentTime - lastTimestamp >= HOUR_IN_MILLIS
    }
    
    /**
     * Enregistre le timestamp de la dernière publicité interstitielle affichée
     */
    private fun saveInterstitialTimestamp() {
        adPreferences.edit()
            .putLong(LAST_INTERSTITIAL_TIMESTAMP_KEY, System.currentTimeMillis())
            .apply()
    }

    /**
     * Affiche une publicité interstitielle si l'utilisateur remplit les conditions :
     * - N'est pas un utilisateur premium
     * - Une publicité est disponible
     * - Au moins une heure s'est écoulée depuis la dernière publicité
     */
    fun showInterstitialIfEligible(activity: android.app.Activity, onAdClosed: () -> Unit) {
        adScope.launch {
            val isPremium = isPremiumUserSuspend()

            // Vérifications : premium, publicité disponible, et limitation temporelle
            if (isPremium || interstitialAd == null || !canShowInterstitialAd()) {
                onAdClosed()
                return@launch
            }

            withContext(Dispatchers.Main) {
                interstitialAd?.fullScreenContentCallback = object : com.google.android.gms.ads.FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        interstitialAd = null
                        loadInterstitialAd()
                        onAdClosed()
                    }

                    override fun onAdFailedToShowFullScreenContent(error: com.google.android.gms.ads.AdError) {
                        interstitialAd = null
                        onAdClosed()
                    }

                    override fun onAdShowedFullScreenContent() {
                        saveInterstitialTimestamp()
                    }
                }

                interstitialAd?.show(activity)
            }
        }
    }

    fun destroy() {
        adScope.cancel()
        bannerAds.forEach { it.destroy() }
        bannerAds.clear()
        interstitialAd = null
    }
}