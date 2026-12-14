package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class PlacementShape : EnumWithLocalizedString {
    CIRCLE,
    RECTANGLE,
    PATH;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            CIRCLE -> R.string.shape_circle
            RECTANGLE -> R.string.shape_rectangle
            PATH -> R.string.shape_path
        })
    }

    companion object {
        fun fromStorageKey(key: String): PlacementShape {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid placement shape: $key")
        }

        fun fromLocalizedString(value: String, context: Context): PlacementShape {
            return entries.find { it.toLocalizedString(context) == value }
                ?: throw IllegalArgumentException("Invalid placement shape string")
        }
    }
}