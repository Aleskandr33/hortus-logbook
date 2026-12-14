package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class ProductCategory : EnumWithLocalizedString {
    VEGETABLE,
    FLOWER,
    HERB,
    GREEN_MANURE,
    OTHER;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            VEGETABLE -> R.string.category_vegetable
            FLOWER -> R.string.category_flower
            HERB -> R.string.category_herb
            GREEN_MANURE -> R.string.category_green_manure
            OTHER -> R.string.category_other
        })
    }

    companion object {
        fun fromStorageKey(key: String): ProductCategory {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid product category: $key")
        }

        fun fromLocalizedString(value: String, context: Context): ProductCategory {
            return entries.find { it.toLocalizedString(context) == value }
                ?: throw IllegalArgumentException(
                    context.getString(R.string.error_invalid_category)
                )
        }
    }
}