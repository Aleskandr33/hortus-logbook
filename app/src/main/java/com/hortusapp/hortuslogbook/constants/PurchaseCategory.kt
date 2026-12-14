package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class PurchaseCategory : EnumWithLocalizedString {
    SEEDS,
    PLANTS,
    TOOLS,
    AMENDMENTS,
    EQUIPMENT,
    OTHER;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            SEEDS      -> R.string.purchase_category_seeds
            PLANTS     -> R.string.purchase_category_plants
            TOOLS      -> R.string.purchase_category_tools
            AMENDMENTS -> R.string.purchase_category_amendments
            EQUIPMENT  -> R.string.purchase_category_equipment
            OTHER      -> R.string.purchase_category_other
        })
    }

    companion object {
        fun fromStorageKey(key: String): PurchaseCategory {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid purchase category: $key")
        }

        fun fromLocalizedString(value: String, context: Context): PurchaseCategory {
            return entries.find { it.toLocalizedString(context) == value }
                ?: throw IllegalArgumentException(
                    context.getString(R.string.error_invalid_category)
                )
        }
    }
}
