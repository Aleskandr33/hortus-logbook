package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.HarvestCategory

data class HarvestTotal(
    val categoryKey: String,
    val totalQuantity: Float
) {
    val category: HarvestCategory
        get() = HarvestCategory.fromStorageKey(categoryKey)

    fun getLocalizedCategory(context: Context): String = category.toLocalizedString(context)
}