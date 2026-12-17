package com.hortusapp.hortuslogbook

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Accès à Open-Meteo (gratuit, sans clé, données sous licence CC BY 4.0) pour les dates
 * moyennes de gel (phase 10.10) : recherche d'une commune, puis températures minimales
 * quotidiennes des 20 dernières saisons.
 *
 * Seul le nom cherché, puis la position arrondie au dixième de degré (environ 10 km),
 * sont envoyés, et seulement quand l'utilisateur le demande.
 */
@Singleton
class OpenMeteoClient @Inject constructor(private val httpClient: OkHttpClient) {

    data class Place(
        val name: String,
        /** Région et pays, pour distinguer les homonymes */
        val detail: String,
        val latitude: Double,
        val longitude: Double
    )

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun searchPlaces(query: String): List<Place> = withContext(Dispatchers.IO) {
        val url = GEOCODING_URL.toHttpUrl().newBuilder()
            .addQueryParameter("name", query.trim())
            .addQueryParameter("count", "10")
            .addQueryParameter("language", Locale.getDefault().language)
            .addQueryParameter("format", "json")
            .build()
        val root = get(url.toString())
        root["results"]?.jsonArray.orEmpty().mapNotNull { element ->
            val o = element.jsonObject
            val lat = o["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val lon = o["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val detail = listOfNotNull(
                o["admin2"]?.jsonPrimitive?.content,
                o["admin1"]?.jsonPrimitive?.content,
                o["country"]?.jsonPrimitive?.content
            ).distinct().joinToString(", ")
            Place(name, detail, lat, lon)
        }
    }

    /** Dates de gel calculées sur les 20 dernières saisons froides complètes. */
    suspend fun frostDates(latitude: Double, longitude: Double, today: LocalDate = LocalDate.now()): FrostDates =
        withContext(Dispatchers.IO) {
            val southern = latitude < 0
            // Fin : dernier été passé (30 juin) ou 31 décembre dernier dans l'hémisphère sud
            val end = if (southern) LocalDate.of(today.year - 1, 12, 31)
            else LocalDate.of(if (today.monthValue >= 7) today.year else today.year - 1, 6, 30)
            val start = end.plusDays(1).minusYears(SEASONS.toLong())
            val url = ARCHIVE_URL.toHttpUrl().newBuilder()
                .addQueryParameter("latitude", roundCoordinate(latitude))
                .addQueryParameter("longitude", roundCoordinate(longitude))
                .addQueryParameter("start_date", start.toString())
                .addQueryParameter("end_date", end.toString())
                .addQueryParameter("daily", "temperature_2m_min")
                .addQueryParameter("timezone", "auto")
                .build()
            val daily = get(url.toString())["daily"]?.jsonObject ?: throw IOException("No daily data")
            val days = daily["time"]?.jsonArray.orEmpty()
            val minimums = daily["temperature_2m_min"]?.jsonArray.orEmpty()
            val temperatures = days.indices.mapNotNull { i ->
                val t = minimums.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                LocalDate.parse(days[i].jsonPrimitive.content) to t
            }.toMap()
            FrostDates.compute(temperatures, southern)
        }

    private fun get(url: String): JsonObject {
        val request = Request.Builder().url(url).get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body?.string() ?: throw IOException("Empty response")
            return json.parseToJsonElement(body).jsonObject
        }
    }

    companion object {
        private const val GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"
        private const val ARCHIVE_URL = "https://archive-api.open-meteo.com/v1/archive"
        const val SEASONS = 20

        /** Position arrondie au dixième de degré : assez précise pour le climat, sans révéler l'adresse. */
        fun roundCoordinate(value: Double): String =
            ((value * 10).roundToInt() / 10.0).toString()
    }
}
