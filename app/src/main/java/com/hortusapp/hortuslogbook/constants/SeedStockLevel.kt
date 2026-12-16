package com.hortusapp.hortuslogbook.constants

import android.content.Context
import androidx.annotation.StringRes
import com.hortusapp.hortuslogbook.R

/** Niveau de stock d'une graine, en paliers plutôt qu'en quantité exacte. */
enum class SeedStockLevel(@param:StringRes private val labelRes: Int) : EnumWithLocalizedString {
    FULL(R.string.seed_stock_full),
    PARTIAL(R.string.seed_stock_partial),
    LOW(R.string.seed_stock_low),
    EMPTY(R.string.seed_stock_empty);

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String = context.getString(labelRes)

    companion object {
        fun fromStorageKeyOrNull(key: String?): SeedStockLevel? =
            key?.let { k -> entries.find { it.storageKey == k } }
    }
}
