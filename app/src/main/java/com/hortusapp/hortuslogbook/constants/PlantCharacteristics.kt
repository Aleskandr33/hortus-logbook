package com.hortusapp.hortuslogbook.constants

/**
 * Characteristics of plant families for better rotation advice
 */

enum class NutritionLevel {
    HEAVY_FEEDER,    // Consomme beaucoup de nutriments (choux, tomates, courges)
    MEDIUM_FEEDER,   // Consommation modérée
    LIGHT_FEEDER,    // Consomme peu (radis, laitue, aromates)
    SOIL_IMPROVER    // Améliore le sol (légumineuses, engrais verts)
}

enum class RootDepth {
    SHALLOW,  // Racines superficielles (laitue, radis)
    MEDIUM,   // Racines moyennes (haricots, carottes)
    DEEP      // Racines profondes (arbres, tournesol, topinambour)
}

enum class GrowthSpeed {
    FAST,     // Croissance rapide (radis, épinards) - 30-60 jours
    MEDIUM,   // Croissance moyenne (haricots, courgettes) - 60-90 jours  
    SLOW      // Croissance lente (choux, tomates) - 90+ jours
}

/**
 * Extension functions to get characteristics for plant families
 */
fun PlantFamily.getNutritionLevel(): NutritionLevel {
    return when (this) {
        PlantFamily.SOLANACEAE -> NutritionLevel.HEAVY_FEEDER
        PlantFamily.BRASSICACEAE -> NutritionLevel.HEAVY_FEEDER
        PlantFamily.CUCURBITACEAE -> NutritionLevel.HEAVY_FEEDER
        PlantFamily.CHENOPODIACEAE -> NutritionLevel.MEDIUM_FEEDER
        PlantFamily.POACEAE -> NutritionLevel.MEDIUM_FEEDER
        PlantFamily.AMARANTHACEAE -> NutritionLevel.MEDIUM_FEEDER
        PlantFamily.POLYGONACEAE -> NutritionLevel.MEDIUM_FEEDER
        PlantFamily.APIACEAE -> NutritionLevel.LIGHT_FEEDER
        PlantFamily.ASTERACEAE -> NutritionLevel.LIGHT_FEEDER
        PlantFamily.LAMIACEAE -> NutritionLevel.LIGHT_FEEDER
        PlantFamily.ALLIUM -> NutritionLevel.LIGHT_FEEDER
        PlantFamily.ROSACEAE -> NutritionLevel.LIGHT_FEEDER
        PlantFamily.FABACEAE -> NutritionLevel.SOIL_IMPROVER
        PlantFamily.OTHER -> NutritionLevel.MEDIUM_FEEDER
    }
}

fun PlantFamily.getRootDepth(): RootDepth {
    return when (this) {
        PlantFamily.SOLANACEAE -> RootDepth.DEEP
        PlantFamily.CUCURBITACEAE -> RootDepth.DEEP
        PlantFamily.POACEAE -> RootDepth.DEEP
        PlantFamily.AMARANTHACEAE -> RootDepth.DEEP
        PlantFamily.ASTERACEAE -> RootDepth.MEDIUM // Artichaut profond, laitue superficiel
        PlantFamily.BRASSICACEAE -> RootDepth.MEDIUM
        PlantFamily.FABACEAE -> RootDepth.MEDIUM
        PlantFamily.CHENOPODIACEAE -> RootDepth.MEDIUM
        PlantFamily.POLYGONACEAE -> RootDepth.MEDIUM
        PlantFamily.ROSACEAE -> RootDepth.MEDIUM
        PlantFamily.APIACEAE -> RootDepth.SHALLOW // Sauf panais qui est profond
        PlantFamily.LAMIACEAE -> RootDepth.SHALLOW
        PlantFamily.ALLIUM -> RootDepth.SHALLOW
        PlantFamily.OTHER -> RootDepth.MEDIUM
    }
}

fun PlantFamily.getGrowthSpeed(): GrowthSpeed {
    return when (this) {
        PlantFamily.BRASSICACEAE -> GrowthSpeed.FAST // Radis, roquette
        PlantFamily.ASTERACEAE -> GrowthSpeed.FAST // Laitue, épinards
        PlantFamily.LAMIACEAE -> GrowthSpeed.FAST // Basilic, aromates
        PlantFamily.ALLIUM -> GrowthSpeed.FAST // Ciboulette, radis
        PlantFamily.APIACEAE -> GrowthSpeed.MEDIUM // Carottes, persil
        PlantFamily.FABACEAE -> GrowthSpeed.MEDIUM // Haricots, pois
        PlantFamily.CUCURBITACEAE -> GrowthSpeed.MEDIUM // Courgettes
        PlantFamily.CHENOPODIACEAE -> GrowthSpeed.MEDIUM // Épinards, betteraves
        PlantFamily.POLYGONACEAE -> GrowthSpeed.MEDIUM // Sarrasin
        PlantFamily.ROSACEAE -> GrowthSpeed.MEDIUM // Fraises
        PlantFamily.SOLANACEAE -> GrowthSpeed.SLOW // Tomates, aubergines
        PlantFamily.POACEAE -> GrowthSpeed.SLOW // Maïs
        PlantFamily.AMARANTHACEAE -> GrowthSpeed.SLOW // Quinoa
        PlantFamily.OTHER -> GrowthSpeed.MEDIUM
    }
}

/**
 * Get rotation benefits explanation with proper localization
 */
fun PlantFamily.getRotationBenefits(context: android.content.Context): List<String> {
    return when (this.getNutritionLevel()) {
        NutritionLevel.SOIL_IMPROVER -> listOf(
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_nitrogen_fixation),
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_soil_improvement),
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_pest_cycle_break)
        )
        NutritionLevel.HEAVY_FEEDER -> listOf(
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_nitrogen_usage),
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_soil_structure),
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_high_production)
        )
        NutritionLevel.LIGHT_FEEDER -> listOf(
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_soil_rest),
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_fast_growth),
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_plot_cleaning)
        )
        NutritionLevel.MEDIUM_FEEDER -> listOf(
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_nutritional_balance),
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_versatility),
            context.getString(com.hortusapp.hortuslogbook.R.string.benefit_smooth_transition)
        )
    }
}