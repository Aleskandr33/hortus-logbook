package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.constants.HarvestCategory


data class HarvestSummary(
    val name: String,
    val categoryKey: String,
    val lastHarvests: String?,
    val total: Float,
    val harvestCount: Int = 0
) {
    val category: HarvestCategory
        get() = HarvestCategory.fromStorageKey(categoryKey)

    fun getLocalizedCategory(context: Context): String = category.toLocalizedString(context)
}