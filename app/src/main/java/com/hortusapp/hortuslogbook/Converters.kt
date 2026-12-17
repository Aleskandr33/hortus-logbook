package com.hortusapp.hortuslogbook

import androidx.room.TypeConverter
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.serialization.LocalDateSerializer
import com.hortusapp.hortuslogbook.serialization.PeriodTypeSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import java.time.LocalDate

class Converters {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        serializersModule = SerializersModule {
            contextual(LocalDate::class, LocalDateSerializer)
            contextual(PeriodType::class, PeriodTypeSerializer)
        }
    }

    @TypeConverter
    fun fromSeedPeriods(periods: List<SeedPeriod>): String = json.encodeToString(periods)

    @TypeConverter
    fun toSeedPeriods(periodsString: String): List<SeedPeriod> =
        try { json.decodeFromString(periodsString) } catch (e: Exception) { emptyList() }

    @TypeConverter
    fun fromIdList(ids: List<Int>): String = json.encodeToString(ids)

    @TypeConverter
    fun toIdList(idsString: String): List<Int> =
        try { json.decodeFromString(idsString) } catch (e: Exception) { emptyList() }

    @TypeConverter
    fun fromPerennialPeriods(periods: List<PerennialPeriod>): String = json.encodeToString(periods)

    @TypeConverter
    fun toPerennialPeriods(periodsString: String): List<PerennialPeriod> =
        try { json.decodeFromString(periodsString) } catch (e: Exception) { emptyList() }
}