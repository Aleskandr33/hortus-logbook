package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.ProductCategory
import com.hortusapp.hortuslogbook.constants.PlantType
import com.hortusapp.hortuslogbook.constants.PurchaseCategory
import kotlinx.serialization.Serializable

/**
 * Classement d'une plante par valeur monétaire produite
 */
@Serializable
data class PlantValueRanking(
    val plantName: String,
    val plantVariety: String? = null,
    val producedValue: Float,      // valeur en devise
    val harvestedKg: Float,        // quantité récoltée (kg)
    val isPerennial: Boolean = false
) {
    val displayName: String
        get() = if (plantVariety != null) "$plantName ($plantVariety)" else plantName
}

/**
 * Classe principale contenant toutes les statistiques générales du jardin
 */
@Serializable
data class GeneralStatistics(
    // Vue d'ensemble du jardin
    val gardenOverview: GardenOverviewStats,
    
    // Classements et comparaisons
    val rankings: GardenRankings,
    
    // Tendances temporelles
    val trends: GardenTrends,
    
    // Analyses des associations de plantes
    val associations: PlantAssociationStats,
    
    // Recommandations
    val recommendations: GardenRecommendations
)

/**
 * Statistiques générales du jardin (vue d'ensemble)
 */
@Serializable
data class GardenOverviewStats(
    val totalCultivatedArea: Float = 0f,           // m² (parcelles + vivaces)
    val plotsArea: Float = 0f,                     // m² (parcelles uniquement)
    val perennialsArea: Float = 0f,                // m² (vivaces uniquement)
    val totalPlants: Int = 0,                      // nombre total de plantes
    val biodiversityCount: Int = 0,                // nombre d'espèces différentes
    val annualProduction: Float = 0f,              // kg/an
    val yieldPerSquareMeter: Float = 0f,           // kg/m²
    val peakProductionMonth: Int? = null,          // 1-12
    val categoryDistribution: Map<String, Int> = emptyMap(), // CategoryKey -> count
    val plantTypeDistribution: Map<String, Int> = emptyMap(), // TypeKey -> count
    val annualPlantsDistribution: Map<String, Int> = emptyMap(), // CategoryKey annuelles -> count
    val perennialPlantsDistribution: Map<String, Int> = emptyMap(), // TypeKey vivaces -> count
    val totalActivities: Int = 0,                  // nombre total d'activités
    val totalNotes: Int = 0,                       // nombre total de notes
    val plantedThisYear: Int = 0,                  // nombre de placements plantés cette année
    val averageActivitiesPerPlant: Float = 0f,     // activités par plante en moyenne
    val annualProductionSeeds: Float = 0f,         // production des annuelles (kg)
    val annualProductionPerennials: Float = 0f,    // production des vivaces (kg)
    val yieldPerM2Seeds: Float = 0f,               // rendement annuelles (kg/m²)
    val yieldPerM2Perennials: Float = 0f,          // rendement vivaces (kg/m²)
    val harvestCategoryDistribution: Map<String, Float> = emptyMap(), // HarvestCategory -> percentage
    val totalPurchaseCost: Float? = null,                  // coût total des achats (nullable si aucun achat)
    val purchaseCategoryBreakdown: Map<String, Float> = emptyMap(), // PurchaseCategoryKey -> coût total
    val producedValue: Float? = null,                      // valeur totale des récoltes (kg × prix au kg)
    val estimatedSavings: Float? = null,                   // producedValue - totalPurchaseCost
    val yearlyPurchaseCost: Map<Int, Float> = emptyMap(), // année -> coût total achats (pour graphique)
    val purchaseCount: Int = 0,                            // nombre total d'activités Achat
    val producedValueByPlant: List<PlantValueRanking> = emptyList(), // top plantes par valeur produite
    val producedValueByCategory: Map<String, Float> = emptyMap(),  // CategoryKey -> valeur produite (€)
    val yearlyProducedValue: Map<Int, Float> = emptyMap(),         // année -> valeur récoltes (€)
    val yearlySavings: Map<Int, Float> = emptyMap(),               // année -> économies nettes (€)
    val activeYearCount: Int = 0                                   // nb d'années distinctes avec au moins 1 activité (mode Moyenne)
) {
    fun formatTotalArea(context: Context): String = 
        context.getString(R.string.area_format, totalCultivatedArea)
    
    fun formatPlotsArea(context: Context): String = 
        context.getString(R.string.area_format, plotsArea)
    
    fun formatPerennialsArea(context: Context): String = 
        context.getString(R.string.area_format, perennialsArea)
    
    fun formatProduction(context: Context): String = 
        context.getString(R.string.weight_format_with_unit, annualProduction)
    
    fun formatYieldPerM2(context: Context): String = 
        context.getString(R.string.weight_format_with_unit, yieldPerSquareMeter)
    
    fun formatPeakMonth(context: Context): String {
        return if (peakProductionMonth != null) {
            val monthNames = context.resources.getStringArray(R.array.month_names)
            monthNames[peakProductionMonth - 1]
        } else {
            context.getString(R.string.no_data_general)
        }
    }
    
    fun formatBiodiversity(context: Context): String = 
        context.getString(R.string.species_count_format, biodiversityCount)
    
    fun formatSeedsProduction(context: Context): String = 
        context.getString(R.string.weight_format_with_unit, annualProductionSeeds)
    
    fun formatPerennialsProduction(context: Context): String = 
        context.getString(R.string.weight_format_with_unit, annualProductionPerennials)
    
    fun formatSeedsYield(context: Context): String = 
        context.getString(R.string.weight_format_with_unit, yieldPerM2Seeds)
    
    fun formatPerennialsYield(context: Context): String = 
        context.getString(R.string.weight_format_with_unit, yieldPerM2Perennials)
    
    fun formatTotalPurchaseCost(context: Context, currencySymbol: String = "€"): String =
        if (totalPurchaseCost != null) {
            context.getString(R.string.purchase_cost_format, totalPurchaseCost, currencySymbol)
        } else {
            context.getString(R.string.purchase_no_data)
        }

    fun hasPurchaseData(): Boolean = totalPurchaseCost != null && totalPurchaseCost > 0f

    fun hasEconomiesData(): Boolean = totalPurchaseCost != null || producedValue != null

    fun formatProducedValue(context: Context, currencySymbol: String = "€"): String =
        if (producedValue != null) {
            context.getString(R.string.produced_value_format, producedValue, currencySymbol)
        } else {
            context.getString(R.string.no_data_general)
        }

    fun formatEstimatedSavings(context: Context, currencySymbol: String = "€"): String {
        return if (estimatedSavings != null) {
            if (estimatedSavings >= 0f) {
                context.getString(R.string.estimated_savings_positive, estimatedSavings, currencySymbol)
            } else {
                context.getString(R.string.estimated_savings_negative, -estimatedSavings, currencySymbol)
            }
        } else {
            context.getString(R.string.no_data_general)
        }
    }

    fun formatPurchaseCount(context: Context): String =
        context.getString(R.string.purchase_count_format, purchaseCount)

    /**
     * Retourne la liste des plantes triées par valeur produite décroissante avec formatage monétaire
     */
    fun getLocalizedProducedValueByCategory(context: Context): List<Triple<String, Float, Float>> {
        if (producedValueByCategory.isEmpty()) return emptyList()
        val total = producedValueByCategory.values.sum()
        return producedValueByCategory.entries
            .sortedByDescending { it.value }
            .map { (key, value) ->
                val localizedName = try {
                    com.hortusapp.hortuslogbook.constants.ProductCategory.fromStorageKey(key).toLocalizedString(context)
                } catch (e: Exception) {
                    try {
                        com.hortusapp.hortuslogbook.constants.PlantType.fromStorageKey(key).toLocalizedString(context)
                    } catch (e2: Exception) {
                        key
                    }
                }
                val percentage = if (total > 0) (value / total) * 100f else 0f
                Triple(localizedName, value, percentage)
            }
    }

    /**
     * Retourne la répartition des achats par catégorie avec montants et pourcentages localisés
     */
    fun getLocalizedPurchaseBreakdown(context: Context): List<Triple<String, Float, Float>> {
        if (purchaseCategoryBreakdown.isEmpty()) return emptyList()
        val total = purchaseCategoryBreakdown.values.sum()
        return purchaseCategoryBreakdown.entries
            .sortedByDescending { it.value }
            .map { (key, cost) ->
                val localizedName = try {
                    PurchaseCategory.fromStorageKey(key).toLocalizedString(context)
                } catch (e: Exception) {
                    key
                }
                val percentage = if (total > 0) (cost / total) * 100f else 0f
                Triple(localizedName, cost, percentage)
            }
    }

    /**
     * Convertit la distribution par catégorie/type en version localisée
     */
    fun getLocalizedCategoryDistribution(context: Context): Map<String, Int> {
        return categoryDistribution.mapKeys { (key, _) ->
            try {
                // Essayer d'abord comme ProductCategory
                ProductCategory.fromStorageKey(key).toLocalizedString(context)
            } catch (e: IllegalArgumentException) {
                try {
                    // Sinon essayer comme PlantType
                    PlantType.fromStorageKey(key).toLocalizedString(context)
                } catch (e: IllegalArgumentException) {
                    // Si aucun des deux, retourner la clé telle quelle
                    key
                }
            }
        }
    }
    
    /**
     * Convertit la distribution des récoltes par catégorie en version localisée
     */
    fun getLocalizedHarvestCategoryDistribution(context: Context): Map<String, Float> {
        return harvestCategoryDistribution.mapKeys { (key, _) ->
            try {
                com.hortusapp.hortuslogbook.constants.HarvestCategory.fromStorageKey(key).toLocalizedString(context)
            } catch (e: IllegalArgumentException) {
                key
            }
        }
    }
}

/**
 * Classements et comparaisons
 */
@Serializable
data class GardenRankings(
    val topProductivePlants: List<PlantProductivityRanking> = emptyList(),
    val bestYieldPerArea: List<PlantYieldRanking> = emptyList(),
    val mostCultivatedPlants: List<PlantFrequencyRanking> = emptyList()
)

@Serializable
data class PlantProductivityRanking(
    val plantName: String,
    val plantVariety: String? = null,
    val totalProduction: Float,                    // kg
    val isPerennial: Boolean = false
) {
    val displayName: String
        get() = if (plantVariety != null) "$plantName ($plantVariety)" else plantName
    
    fun formatProduction(context: Context): String = 
        context.getString(R.string.weight_format_with_unit, totalProduction)
}

@Serializable
data class PlantYieldRanking(
    val plantName: String,
    val plantVariety: String? = null,
    val yieldPerPlant: Float,                     // kg par plant
    val plantCount: Float,                        // nombre de plants
    val isPerennial: Boolean = false
) {
    val displayName: String
        get() = if (plantVariety != null) "$plantName ($plantVariety)" else plantName

    fun formatYield(): String =
        "%.2f kg/plant".format(yieldPerPlant)

    fun formatArea(): String =
        "%d plants".format(plantCount.toInt())
}

@Serializable
data class PlantFrequencyRanking(
    val plantName: String,
    val plantVariety: String? = null,
    val cultivationCount: Int,                    // nombre de fois cultivé
    val totalQuantity: Int,                       // nombre total de plants
    val isPerennial: Boolean = false
) {
    val displayName: String
        get() = if (plantVariety != null) "$plantName ($plantVariety)" else plantName
}

/**
 * Tendances temporelles
 */
@Serializable
data class GardenTrends(
    val yearlyProduction: Map<Int, Float> = emptyMap(),     // année -> kg
    val monthlyActivity: Map<Int, Int> = emptyMap(),        // mois -> nombre d'activités
    val seasonalDistribution: Map<String, Float> = emptyMap(), // saison -> %
    val productionGrowthRate: Float? = null,                // % de croissance annuelle
    val diversityEvolution: Map<Int, Int> = emptyMap(),     // année -> nombre d'espèces
    val yieldImprovement: Float? = null                     // % d'amélioration du rendement
) {
    fun formatGrowthRate(context: Context): String {
        return if (productionGrowthRate != null) {
            val sign = if (productionGrowthRate >= 0) "+" else ""
            context.getString(R.string.percentage_format, productionGrowthRate).let { "$sign$it" }
        } else {
            context.getString(R.string.no_data_general)
        }
    }
    
    fun formatYieldImprovement(context: Context): String {
        return if (yieldImprovement != null) {
            val sign = if (yieldImprovement >= 0) "+" else ""
            context.getString(R.string.percentage_format, yieldImprovement).let { "$sign$it" }
        } else {
            context.getString(R.string.no_data_general)
        }
    }
}

/**
 * Analyse des associations de plantes
 */
@Serializable
data class PlantAssociationStats(
    val commonAssociations: List<PlantAssociationData> = emptyList(),
    val multiPlantActivities: List<MultiPlantActivityData> = emptyList(),
    val averagePlantsPerActivity: Float = 0f,
    val averageActivitiesPerPlant: Float = 0f
) {
    fun formatPlantsPerActivity(context: Context): String = 
        context.getString(R.string.plants_per_activity_format, averagePlantsPerActivity)
    
    fun formatActivitiesPerPlant(context: Context): String = 
        context.getString(R.string.activities_per_plant_format, averageActivitiesPerPlant)
}

@Serializable
data class PlantAssociationData(
    val plantNames: List<String>,
    val associationFrequency: Int,               // nombre de fois observée
    val averageYield: Float,                     // kg
    val efficiencyBonus: Float? = null           // % de bonus par rapport à la monoculture
) {
    fun formatAssociation(context: Context): String = 
        context.getString(R.string.plants_association_format, plantNames.joinToString(" + "))
    
    fun formatYield(context: Context): String = 
        context.getString(R.string.weight_format_with_unit, averageYield)
    
    fun formatEfficiencyBonus(context: Context): String {
        return if (efficiencyBonus != null) {
            context.getString(R.string.efficiency_format, efficiencyBonus)
        } else {
            context.getString(R.string.no_data_general)
        }
    }
}

@Serializable
data class MultiPlantActivityData(
    val activityType: String,                    // ActivityType.storageKey
    val averagePlantsInvolved: Float,
    val totalActivities: Int,
    val efficiencyGain: Float? = null            // comparé aux activités mono-plante
)

/**
 * Recommandations personnalisées
 */
@Serializable
data class GardenRecommendations(
    val suggestedVarieties: List<VarietySuggestion> = emptyList(),
    val spaceOptimization: List<SpaceOptimizationTip> = emptyList(),
    val seasonalTips: List<SeasonalRecommendation> = emptyList(),
    val associationTips: List<AssociationRecommendation> = emptyList(),
    val improvementSuggestions: List<ImprovementSuggestion> = emptyList()
)

@Serializable
data class VarietySuggestion(
    val plantName: String,
    val reason: String,                          // clé de traduction ou texte
    val expectedYield: Float? = null,            // kg estimé
    val difficulty: String = "MEDIUM",           // EASY, MEDIUM, HARD
    val category: String? = null                 // ProductCategory.storageKey
)

@Serializable
data class SpaceOptimizationTip(
    val plotId: Int?,
    val plotName: String?,
    val recommendation: String,                  // clé de traduction ou texte
    val potentialGain: Float? = null,           // % d'amélioration estimée
    val priority: String = "MEDIUM"             // LOW, MEDIUM, HIGH
)

@Serializable
data class SeasonalRecommendation(
    val month: Int,                             // 1-12
    val activityType: String,                   // ActivityType.storageKey
    val plantName: String?,
    val description: String,                    // clé de traduction ou texte
    val priority: String = "MEDIUM"             // LOW, MEDIUM, HIGH
)

@Serializable
data class AssociationRecommendation(
    val primaryPlant: String,
    val companionPlants: List<String>,
    val benefits: List<String>,                 // liste des bénéfices
    val expectedImprovement: Float? = null,     // % d'amélioration
    val difficulty: String = "MEDIUM"           // EASY, MEDIUM, HARD
)

@Serializable
data class ImprovementSuggestion(
    val area: String,                           // "PRODUCTIVITY", "EFFICIENCY", "DIVERSITY", etc.
    val description: String,                    // clé de traduction ou texte
    val expectedImpact: Float? = null,          // % d'amélioration estimée
    val effort: String = "MEDIUM",              // LOW, MEDIUM, HIGH
    val priority: String = "MEDIUM"             // LOW, MEDIUM, HIGH
)

/**
 * Mode d'agrégation pour la vue "Toutes les années" dans les statistiques.
 * SUM   : totaux cumulés sur toutes les années (comportement par défaut).
 * AVERAGE : moyenne annuelle — divise les métriques cumulatives par le nombre d'années actives.
 */
enum class AggregationMode { SUM, AVERAGE }