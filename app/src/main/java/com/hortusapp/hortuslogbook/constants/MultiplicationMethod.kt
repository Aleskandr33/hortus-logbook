package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class MultiplicationMethod : EnumWithLocalizedString {
    DIVISION,
    CUTTING,
    LAYERING,
    GRAFTING,
    SUCKER,
    SOWING,
    OTHER;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            DIVISION -> R.string.multiplication_method_division
            CUTTING -> R.string.multiplication_method_cutting
            LAYERING -> R.string.multiplication_method_layering
            GRAFTING -> R.string.multiplication_method_grafting
            SUCKER -> R.string.multiplication_method_sucker
            SOWING -> R.string.multiplication_method_sowing
            OTHER -> R.string.multiplication_method_other
        })
    }

    companion object {
        fun fromStorageKey(key: String): MultiplicationMethod {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid multiplication method: $key")
        }

        fun fromLocalizedString(value: String, context: Context): MultiplicationMethod {
            return entries.find { it.toLocalizedString(context) == value }
                ?: throw IllegalArgumentException("Invalid multiplication method")
        }
    }
}