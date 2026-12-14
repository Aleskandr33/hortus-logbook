package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class PeriodType : EnumWithLocalizedString {
    SOWING,
    PLANTING,
    FLOWERING,
    HARVEST,
    PRUNING,
    MULTIPLICATION;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            SOWING -> R.string.filter_sowing
            PLANTING -> R.string.filter_planting
            FLOWERING -> R.string.filter_flowering
            HARVEST -> R.string.filter_harvest
            PRUNING -> R.string.filter_pruning
            MULTIPLICATION -> R.string.filter_multiplication
        })
    }

    fun toColorRes(): Int = when (this) {
        SOWING -> R.color.sowing_chip_color
        PLANTING -> R.color.planting_chip_color
        FLOWERING -> R.color.flowering_chip_color
        HARVEST -> R.color.harvest_chip_color
        PRUNING -> R.color.pruning_chip_color
        MULTIPLICATION -> R.color.multiplication_chip_color
    }

    fun toActivityType(): ActivityType = when (this) {
        SOWING -> ActivityType.SOWING
        PLANTING -> ActivityType.PLANTING
        FLOWERING -> ActivityType.FLOWERING
        HARVEST -> ActivityType.HARVEST
        PRUNING -> ActivityType.PRUNING
        MULTIPLICATION -> ActivityType.MULTIPLICATION
    }

    companion object {
        fun fromStorageKey(key: String): PeriodType {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid period type: $key")
        }
    }
}
