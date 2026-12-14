package com.hortusapp.hortuslogbook

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Service injectable (Hilt) qui identifie une plante via l'API REST PlantNet.
 * API gratuite, sans clé pour les usages limités, ou avec clé personnelle gratuite.
 * Documentation : https://my-api.plantnet.org
 */
@Singleton
class PlantIdentificationService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private val API_KEY get() = BuildConfig.PLANTNET_API_KEY
        private const val BASE_URL = "https://my-api.plantnet.org/v2/identify/all"
        private const val MAX_SUGGESTIONS = 3
    }

    /**
     * Organes photographiables, utilisés pour le paramètre "organs" de l'API.
     */
    enum class Organ(val apiValue: String) {
        LEAF("leaf"),
        FLOWER("flower"),
        FRUIT("fruit"),
        BARK("bark"),
        AUTO("auto")
    }

    /**
     * Identifie une plante depuis le chemin d'une image locale.
     * Exécuté sur [Dispatchers.IO].
     */
    suspend fun identify(
        imagePath: String,
        organ: Organ = Organ.AUTO
    ): PlantIdentificationResult = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext PlantIdentificationResult.NoConnection
        }

        try {
            val imageFile = File(imagePath)
            if (!imageFile.exists()) {
                return@withContext PlantIdentificationResult.Error("Fichier image introuvable")
            }

            android.util.Log.d("PlantNet", "Clé API utilisée: '${API_KEY}' (longueur=${API_KEY.length})")
            android.util.Log.d("PlantNet", "URL: $BASE_URL?api-key=$API_KEY&lang=fr&nb-results=$MAX_SUGGESTIONS")

            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "images",
                    imageFile.name,
                    imageFile.asRequestBody("image/jpeg".toMediaType())
                )
                .addFormDataPart("organs", organ.apiValue)
                .build()

            val request = Request.Builder()
                .url("$BASE_URL?api-key=$API_KEY&lang=fr&nb-results=$MAX_SUGGESTIONS")
                .post(requestBody)
                .build()

            val response = okHttpClient.newCall(request).execute()

            android.util.Log.d("PlantNet", "Réponse HTTP: ${response.code}")
            if (response.code == 404) {
                return@withContext PlantIdentificationResult.Error(
                    context.getString(R.string.plantnet_no_result)
                )
            }
            if (!response.isSuccessful) {
                val errorBody = response.body?.string() ?: "(vide)"
                android.util.Log.e("PlantNet", "Erreur ${response.code}: $errorBody")
                return@withContext PlantIdentificationResult.Error(
                    "Erreur API PlantNet : ${response.code}"
                )
            }

            val responseBody = response.body?.string()
                ?: return@withContext PlantIdentificationResult.Error("Réponse vide de l'API")

            parsePlantNetResponse(responseBody)
        } catch (e: Exception) {
            PlantIdentificationResult.Error(e.message ?: "Erreur inconnue")
        }
    }

    private fun parsePlantNetResponse(json: String): PlantIdentificationResult {
        return try {
            val root = JSONObject(json)
            val results = root.optJSONArray("results")
                ?: return PlantIdentificationResult.Error("Format de réponse inattendu")

            val suggestions = mutableListOf<PlantSuggestion>()

            for (i in 0 until minOf(results.length(), MAX_SUGGESTIONS)) {
                val result = results.getJSONObject(i)
                val score = result.optDouble("score", 0.0)
                val species = result.optJSONObject("species")
                if (species == null) continue

                val scientificName = species.optString("scientificNameWithoutAuthor", "")
                if (scientificName.isBlank()) continue

                val commonNames = species.optJSONArray("commonNames")
                val commonName = if (commonNames != null && commonNames.length() > 0) {
                    commonNames.optString(0)
                } else null

                val family = species.optJSONObject("family")?.optString("scientificNameWithoutAuthor")

                val images = result.optJSONArray("images")
                val imageUrl = if (images != null && images.length() > 0) {
                    images.getJSONObject(0).optJSONObject("url")?.optString("m")
                } else null

                suggestions.add(
                    PlantSuggestion(
                        scientificName = scientificName,
                        commonName = commonName,
                        family = family,
                        score = score,
                        imageUrl = imageUrl
                    )
                )
            }

            if (suggestions.isEmpty()) {
                PlantIdentificationResult.Error("Aucune plante identifiée")
            } else {
                PlantIdentificationResult.Success(suggestions)
            }
        } catch (e: Exception) {
            PlantIdentificationResult.Error("Erreur de parsing : ${e.message}")
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
