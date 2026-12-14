package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.HarvestCategory

data class HarvestCategoryCount(
    val categoryKey: String,
    val count: Int
) {
    val category: HarvestCategory
        get() = HarvestCategory.fromStorageKey(categoryKey)

    fun getLocalizedCategory(context: Context): String = category.toLocalizedString(context)
}