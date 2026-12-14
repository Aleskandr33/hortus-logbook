package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class PlantType : EnumWithLocalizedString {
    BULB,
    GROUND_COVER,
    BUSH,
    SHRUB,
    TREE,
    CLIMBING,
    MUSHROOM,
    OTHER;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            BULB -> R.string.plant_type_bulb
            GROUND_COVER -> R.string.plant_type_ground_cover
            BUSH -> R.string.plant_type_bush
            SHRUB -> R.string.plant_type_shrub
            TREE -> R.string.plant_type_tree
            CLIMBING -> R.string.plant_type_climbing
            MUSHROOM -> R.string.plant_type_mushroom
            OTHER -> R.string.plant_type_other
        })
    }

    companion object {
        fun fromStorageKey(key: String): PlantType {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid plant type: $key")
        }

        fun fromLocalizedString(value: String, context: Context): PlantType {
            return entries.find { it.toLocalizedString(context) == value }
                ?: throw IllegalArgumentException(
                    context.getString(R.string.error_invalid_plant_type)
                )
        }
    }
}