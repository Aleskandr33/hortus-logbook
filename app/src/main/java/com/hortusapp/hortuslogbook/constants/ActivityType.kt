package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class ActivityType : EnumWithLocalizedString {
    SOWING,
    REPOTTING,
    PLANTING,
    WATERING,
    FLOWERING,
    HARVEST,
    AMENDMENT,
    TREATMENT,
    PRUNING,
    MULTIPLICATION,
    PURCHASE,
    OTHER;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            SOWING -> R.string.type_sowing
            PLANTING -> R.string.type_planting
            REPOTTING -> R.string.type_repotting
            WATERING -> R.string.type_watering
            FLOWERING -> R.string.type_flowering
            HARVEST -> R.string.type_harvest
            AMENDMENT -> R.string.type_amendment
            TREATMENT -> R.string.type_treatment
            PRUNING -> R.string.type_pruning
            MULTIPLICATION -> R.string.type_multiplication
            PURCHASE -> R.string.type_purchase
            OTHER -> R.string.type_other
        })
    }

    fun toColorRes(): Int = when (this) {
        SOWING -> R.color.sowing_chip_color
        PLANTING -> R.color.planting_chip_color
        FLOWERING -> R.color.flowering_chip_color
        HARVEST -> R.color.harvest_chip_color
        PRUNING -> R.color.pruning_chip_color
        MULTIPLICATION -> R.color.multiplication_chip_color
        REPOTTING -> R.color.repotting_chip_color
        WATERING -> R.color.watering_chip_color
        AMENDMENT -> R.color.amendment_chip_color
        TREATMENT -> R.color.treatment_chip_color
        PURCHASE -> R.color.purchase_chip_color
        OTHER -> R.color.other_chip_color
    }

    companion object {
        fun fromStorageKey(key: String): ActivityType {
            return when (key) {
                "CUTTING", "GRAFTING" -> {
                    // Anciens types convertis vers MULTIPLICATION
                    // Ces valeurs ne devraient plus apparaître après la migration 19->20
                    MULTIPLICATION
                }
                else -> entries.find { it.storageKey == key }
                    ?: throw IllegalArgumentException("Invalid activity type: $key")
            }
        }

        fun fromLocalizedString(value: String, context: Context): ActivityType {
            // Vérifier d'abord les anciennes traductions de CUTTING et GRAFTING
            val cuttingStrings = listOf(
                context.getString(R.string.type_cutting),
                "Cutting", "Bouture", "Stecklinge", "Talea"
            )
            val graftingStrings = listOf(
                context.getString(R.string.type_grafting),
                "Grafting", "Greffe", "Veredeln", "Innesto"
            )
            
            return when {
                value in cuttingStrings || value in graftingStrings -> MULTIPLICATION
                else -> entries.find { it.toLocalizedString(context) == value }
                    ?: throw IllegalArgumentException(
                        context.getString(R.string.error_invalid_activity_type)
                    )
            }
        }
    }
}