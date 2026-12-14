package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.PlantFamily
import java.time.LocalDate
import java.time.Month

/**
 * Helper class for intelligent crop rotation recommendations based on agricultural best practices
 */
object CropRotationHelper {
    
    /**
     * Get the best plant families to follow after the given family
     * Uses the centralized rotation logic from PlantFamily
     */
    fun getBestSuccessionFamilies(family: PlantFamily): List<PlantFamily> {
        return PlantFamily.getRotationSequence(family)
    }
    
    /**
     * Get plant families that should be avoided after the given family
     * Based on avoiding same nutrient depletion and disease/pest cycles
     */
    fun getFamiliesToAvoid(family: PlantFamily): List<PlantFamily> {
        return when (family) {
            // Same family always avoided + cross-family avoidances based on shared diseases/pests
            PlantFamily.SOLANACEAE -> listOf(PlantFamily.SOLANACEAE, PlantFamily.CUCURBITACEAE) // Shared soil pathogens
            PlantFamily.BRASSICACEAE -> listOf(PlantFamily.BRASSICACEAE, PlantFamily.CHENOPODIACEAE) // Club root risk
            PlantFamily.CUCURBITACEAE -> listOf(PlantFamily.CUCURBITACEAE, PlantFamily.SOLANACEAE)
            PlantFamily.FABACEAE -> listOf(PlantFamily.FABACEAE)
            PlantFamily.APIACEAE -> listOf(PlantFamily.APIACEAE)
            PlantFamily.ALLIUM -> listOf(PlantFamily.ALLIUM)
            PlantFamily.ASTERACEAE -> listOf(PlantFamily.ASTERACEAE)
            PlantFamily.POACEAE -> listOf(PlantFamily.POACEAE)
            PlantFamily.AMARANTHACEAE -> listOf(PlantFamily.AMARANTHACEAE)
            PlantFamily.LAMIACEAE -> listOf(PlantFamily.LAMIACEAE)
            PlantFamily.CHENOPODIACEAE -> listOf(PlantFamily.CHENOPODIACEAE, PlantFamily.BRASSICACEAE)
            PlantFamily.POLYGONACEAE -> listOf(PlantFamily.POLYGONACEAE)
            PlantFamily.ROSACEAE -> listOf(PlantFamily.ROSACEAE)
            else -> emptyList()
        }
    }
    
    /**
     * Get example crops for a plant family that are suitable for the given season
     */
    fun getSuitableCropsForFamilyAndSeason(family: PlantFamily, season: Season, context: android.content.Context): List<String> {
        val allCrops = getSuitableCropsForFamily(family, context)
        return allCrops.filter { crop ->
            isPlantableInSeason(crop, season, context)
        }
    }
    
    /**
     * Get common crops for each plant family using localized strings
     */
    private fun getSuitableCropsForFamily(family: PlantFamily, context: android.content.Context): List<String> {
        return when (family) {
            PlantFamily.SOLANACEAE -> listOf(
                context.getString(R.string.crop_tomato),
                context.getString(R.string.crop_pepper),
                context.getString(R.string.crop_eggplant),
                context.getString(R.string.crop_potato)
            )
            PlantFamily.BRASSICACEAE -> listOf(
                context.getString(R.string.crop_cabbage),
                context.getString(R.string.crop_radish),
                context.getString(R.string.crop_turnip),
                context.getString(R.string.crop_arugula),
                context.getString(R.string.crop_broccoli)
            )
            PlantFamily.FABACEAE -> listOf(
                context.getString(R.string.crop_bean),
                context.getString(R.string.crop_pea),
                context.getString(R.string.crop_broad_bean),
                context.getString(R.string.crop_lentil)
            )
            PlantFamily.CUCURBITACEAE -> listOf(
                context.getString(R.string.crop_zucchini),
                context.getString(R.string.crop_cucumber),
                context.getString(R.string.crop_squash),
                context.getString(R.string.crop_melon)
            )
            PlantFamily.ALLIUM -> listOf(
                context.getString(R.string.crop_onion),
                context.getString(R.string.crop_garlic),
                context.getString(R.string.crop_shallot),
                context.getString(R.string.crop_leek)
            )
            PlantFamily.APIACEAE -> listOf(
                context.getString(R.string.crop_carrot),
                context.getString(R.string.crop_parsley),
                context.getString(R.string.crop_celery),
                context.getString(R.string.crop_parsnip)
            )
            PlantFamily.ASTERACEAE -> listOf(
                context.getString(R.string.crop_lettuce),
                context.getString(R.string.crop_corn_salad),
                context.getString(R.string.crop_chicory)
            )
            PlantFamily.CHENOPODIACEAE -> listOf(
                context.getString(R.string.crop_spinach),
                context.getString(R.string.crop_beet),
                context.getString(R.string.crop_chard)
            )
            else -> listOf(
                context.getString(R.string.crop_green_manure),
                context.getString(R.string.crop_cover_plants)
            )
        }
    }
    
    /**
     * Check if a crop can be planted in the given season
     * This is a simplified version - in a real app, you'd have detailed planting calendars
     */
    private fun isPlantableInSeason(crop: String, season: Season, context: android.content.Context): Boolean {
        val springCrops = listOf(
            context.getString(R.string.crop_tomato), context.getString(R.string.crop_pepper), 
            context.getString(R.string.crop_eggplant), context.getString(R.string.crop_radish),
            context.getString(R.string.crop_lettuce), context.getString(R.string.crop_spinach),
            context.getString(R.string.crop_pea), context.getString(R.string.crop_broad_bean),
            context.getString(R.string.crop_carrot), context.getString(R.string.crop_parsley),
            context.getString(R.string.crop_onion)
        )
        
        val summerCrops = listOf(
            context.getString(R.string.crop_radish), context.getString(R.string.crop_turnip),
            context.getString(R.string.crop_arugula), context.getString(R.string.crop_bean),
            context.getString(R.string.crop_zucchini), context.getString(R.string.crop_cucumber),
            context.getString(R.string.crop_lettuce), context.getString(R.string.crop_corn_salad),
            context.getString(R.string.crop_spinach)
        )
        
        val autumnCrops = listOf(
            context.getString(R.string.crop_radish), context.getString(R.string.crop_turnip),
            context.getString(R.string.crop_corn_salad), context.getString(R.string.crop_spinach),
            context.getString(R.string.crop_garlic), context.getString(R.string.crop_shallot),
            context.getString(R.string.crop_broad_bean), context.getString(R.string.crop_green_manure)
        )
        
        val winterCrops = listOf(
            context.getString(R.string.crop_garlic), context.getString(R.string.crop_shallot),
            context.getString(R.string.crop_corn_salad), context.getString(R.string.crop_spinach),
            context.getString(R.string.crop_green_manure), context.getString(R.string.crop_broad_bean)
        )
        
        return when (season) {
            Season.SPRING -> crop in springCrops
            Season.SUMMER -> crop in summerCrops
            Season.AUTUMN -> crop in autumnCrops
            Season.WINTER -> crop in winterCrops
        }
    }
}

/**
 * Enum representing the four seasons
 */
enum class Season {
    SPRING, SUMMER, AUTUMN, WINTER;
    
    companion object {
        /**
         * Get current season based on the current date
         */
        fun getCurrentSeason(): Season {
            val now = LocalDate.now()
            return when (now.month) {
                Month.MARCH, Month.APRIL, Month.MAY -> SPRING
                Month.JUNE, Month.JULY, Month.AUGUST -> SUMMER
                Month.SEPTEMBER, Month.OCTOBER, Month.NOVEMBER -> AUTUMN
                Month.DECEMBER, Month.JANUARY, Month.FEBRUARY -> WINTER
                else -> SPRING // Fallback par défaut (ne devrait jamais arriver)
            }
        }
        
        /**
         * Get localized season name
         */
        fun getLocalizedName(season: Season, context: android.content.Context): String {
            val stringRes = when (season) {
                SPRING -> R.string.season_spring
                SUMMER -> R.string.season_summer
                AUTUMN -> R.string.season_autumn
                WINTER -> R.string.season_winter
            }
            return context.getString(stringRes)
        }
    }
}