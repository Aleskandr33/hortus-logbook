package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.serialization.LocalDateSerializer
import com.hortusapp.hortuslogbook.serialization.PeriodTypeSerializer
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class PerennialPeriod(
    @Serializable(with = PeriodTypeSerializer::class)
    val type: PeriodType,
    @Serializable(with = LocalDateSerializer::class)
    val startDate: LocalDate,
    @Serializable(with = LocalDateSerializer::class)
    val endDate: LocalDate
) {
    init {
        require(type in setOf(
            PeriodType.FLOWERING,
            PeriodType.HARVEST,
            PeriodType.PRUNING,
            PeriodType.MULTIPLICATION
        )) { "Invalid period type for perennial: $type" }
    }
}