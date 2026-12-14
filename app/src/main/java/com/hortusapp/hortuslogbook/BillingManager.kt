package com.hortusapp.hortuslogbook

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BillingManager @Inject constructor(@ApplicationContext context: Context, private val settingsManager: SettingsManager) {

    private val tag = "BillingManager"
    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val billingTimeoutMs = 15_000L

    private val premiumProductId = BuildConfig.PREMIUM_PRODUCT_ID

    // État des produits achetés
    private val _premiumPurchased = MutableStateFlow(false)
    val premiumPurchased: StateFlow<Boolean> = _premiumPurchased

    // Définir le listener avant de l'utiliser
    private val purchasesUpdatedListener = PurchasesUpdatedListener { result, purchases ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            // Traiter les achats réussis
            coroutineScope.launch {
                processPurchases(purchases)
            }
        } else if (result.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
            // L'utilisateur a annulé l'achat
            Log.d(tag, "L'utilisateur a annulé l'achat")
        } else {
            // Gérer les autres erreurs
            Log.e(tag, "Erreur lors de l'achat: ${result.debugMessage}")
        }
    }

    // Client pour la facturation
    // Depuis Billing v8, enablePendingPurchases() requiert un PendingPurchasesParams
    private val billingClient = BillingClient.newBuilder(context)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    init {
        // Se connecter au service de facturation et vérifier les achats existants
        connectToPlayBillingService()
    }

    private fun connectToPlayBillingService() {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    Log.d(tag, "Connexion établie avec Google Play Billing")
                    reconnectAttempts = 0

                    // Vérifier les achats existants
                    queryPurchases()
                } else {
                    // La connexion a échoué
                    Log.e(tag, "Erreur de connexion à Google Play Billing: ${billingResult.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                Log.d(tag, "Service Google Play Billing déconnecté, tentative de reconnexion...")
                reconnectWithBackoff()
            }
        })
    }

    private var reconnectAttempts = 0
    private val maxReconnectAttempts = 3

    private fun reconnectWithBackoff() {
        if (reconnectAttempts >= maxReconnectAttempts) {
            Log.e(tag, "Nombre maximal de tentatives de reconnexion atteint ($maxReconnectAttempts)")
            return
        }
        reconnectAttempts++
        val delayMs = (1000L * (1 shl (reconnectAttempts - 1))) // Backoff exponentiel : 1s, 2s, 4s
        coroutineScope.launch {
            kotlinx.coroutines.delay(delayMs)
            Log.d(tag, "Tentative de reconnexion #$reconnectAttempts")
            connectToPlayBillingService()
        }
    }

    fun queryPurchases() {
        if (!billingClient.isReady) {
            Log.e(tag, "Billing Client n'est pas prêt")
            return
        }

        coroutineScope.launch {
            try {
                withTimeout(billingTimeoutMs) {
                    val params = QueryPurchasesParams.newBuilder()
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()

                    val purchases = suspendCancellableCoroutine { continuation ->
                        billingClient.queryPurchasesAsync(params) { billingResult, purchasesList ->
                            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                                continuation.resume(purchasesList)
                            } else {
                                Log.e(tag, "Erreur lors de la requête des achats: ${billingResult.debugMessage}")
                                continuation.resume(emptyList())
                            }
                        }
                    }
                    processPurchases(purchases)
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                Log.e(tag, "Timeout lors de la requête des achats")
            } catch (e: Exception) {
                Log.e(tag, "Exception lors de la requête des achats", e)
            }
        }
    }

    private suspend fun processPurchases(purchases: List<Purchase>) {
        for (purchase in purchases) {
            // Rejeter les achats en attente ou dans un état inconnu
            if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
                if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
                    Log.d(tag, "Achat en attente de validation pour: ${purchase.products}")
                }
                continue
            }

            // Vérifier que l'achat contient le produit premium
            if (!purchase.products.contains(premiumProductId)) {
                continue
            }

            // Vérifier la présence du token et de l'orderId (intégrité de l'achat)
            if (purchase.purchaseToken.isBlank()) {
                Log.e(tag, "Achat sans token valide, ignoré")
                continue
            }
            if (purchase.orderId.isNullOrBlank()) {
                Log.w(tag, "Achat sans orderId — achat de test ou problème de signature")
            }

            // Si l'achat n'est pas encore confirmé, le confirmer
            if (!purchase.isAcknowledged) {
                acknowledgePurchase(purchase.purchaseToken)
            }

            // Enregistrer le statut premium
            settingsManager.setPremiumUser(true)
            _premiumPurchased.value = true
        }
    }

    private suspend fun acknowledgePurchase(purchaseToken: String) {
        try {
            withTimeout(billingTimeoutMs) {
                val params = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchaseToken)
                    .build()

                withContext(Dispatchers.IO) {
                    billingClient.acknowledgePurchase(params) { billingResult ->
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            Log.d(tag, "Achat confirmé avec succès")
                        } else {
                            Log.e(tag, "Erreur lors de la confirmation de l'achat: ${billingResult.debugMessage}")
                        }
                    }
                }
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.e(tag, "Timeout lors de la confirmation de l'achat")
        }
    }

    fun launchPurchaseFlow(activity: Activity) {
        if (!billingClient.isReady) {
            Log.e(tag, "Billing Client n'est pas prêt")
            connectToPlayBillingService()
            return
        }

        coroutineScope.launch {
            try {
                withTimeout(billingTimeoutMs) {
                    // Créer la liste des produits à interroger
                    val productList = listOf(
                        QueryProductDetailsParams.Product.newBuilder()
                            .setProductId(premiumProductId)
                            .setProductType(BillingClient.ProductType.INAPP)
                            .build()
                    )

                    // Préparer les paramètres de requête
                    val params = QueryProductDetailsParams.newBuilder()
                        .setProductList(productList)
                        .build()

                    billingClient.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            val productDetailsList = queryProductDetailsResult.productDetailsList
                            if (productDetailsList.isNotEmpty()) {
                                val productDetail = productDetailsList[0]

                                val productDetailsParamsList = listOf(
                                    BillingFlowParams.ProductDetailsParams.newBuilder()
                                        .setProductDetails(productDetail)
                                        .build()
                                )

                                val billingFlowParams = BillingFlowParams.newBuilder()
                                    .setProductDetailsParamsList(productDetailsParamsList)
                                    .build()

                                val flowResult = billingClient.launchBillingFlow(activity, billingFlowParams)

                                if (flowResult.responseCode != BillingClient.BillingResponseCode.OK) {
                                    Log.e(tag, "Erreur lors du lancement du flux d'achat: ${flowResult.debugMessage}")
                                }
                            } else {
                                Log.e(tag, "Aucun détail de produit trouvé")
                            }
                        } else {
                            Log.e(tag, "Erreur lors de la requête des détails du produit: ${billingResult.debugMessage}")
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                Log.e(tag, "Timeout lors de la requête des détails du produit")
            } catch (e: Exception) {
                Log.e(tag, "Exception lors du lancement du flux d'achat", e)
            }
        }
    }

    fun destroy() {
        coroutineScope.cancel()
        billingClient.endConnection()
    }
}