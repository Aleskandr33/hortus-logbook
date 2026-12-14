package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class HarvestCategory : EnumWithLocalizedString {
    VEGETABLE,
    FRUIT,
    HERB,
    OTHER;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            VEGETABLE -> R.string.category_vegetable
            FRUIT -> R.string.category_fruit
            HERB -> R.string.category_herb
            OTHER -> R.string.category_other
        })
    }

    companion object {
        fun fromStorageKey(key: String): HarvestCategory {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid harvest category: $key")
        }

        fun fromLocalizedString(value: String, context: Context): HarvestCategory {
            return entries.find { it.toLocalizedString(context) == value }
                ?: throw IllegalArgumentException(
                    context.getString(R.string.error_invalid_category)
                )
        }
    }
}