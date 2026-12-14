package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.PurchaseCategory

data class PurchaseCategoryTotal(
    val categoryKey: String?,
    val totalCost: Float
) {
    val category: PurchaseCategory?
        get() = categoryKey?.let { PurchaseCategory.fromStorageKey(it) }

    fun getLocalizedCategory(context: Context): String =
        category?.toLocalizedString(context) ?: context.getString(
            com.hortusapp.hortuslogbook.R.string.purchase_category_other
        )
}
