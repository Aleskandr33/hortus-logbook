package com.hortusapp.hortuslogbook

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object DateUtils {

    fun getStartOfDay(timestamp: Long): Long {
        return LocalDateTime.ofInstant(
            Instant.ofEpochMilli(timestamp),
            ZoneId.systemDefault()
        )
            .with(LocalTime.MIN)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    }

    fun getEndOfDay(timestamp: Long): Long {
        return LocalDateTime.ofInstant(
            Instant.ofEpochMilli(timestamp),
            ZoneId.systemDefault()
        )
            .with(LocalTime.MAX)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    }

    fun formatDateMedium(timestamp: Long): String {
        Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()

        return java.text.SimpleDateFormat("dd MMMM yyyy", java.util.Locale.getDefault())
            .format(java.util.Date(timestamp))
    }

    fun clearCache() {
        // Vider les caches si nécessaire
    }

    fun getDatesForPeriod(start: LocalDate, end: LocalDate): List<LocalDate> {
        val dates = mutableListOf<LocalDate>()
        var currentDate = start
        while (!currentDate.isAfter(end)) {
            dates.add(currentDate)
            currentDate = currentDate.plusDays(1)
        }
        return dates
    }
    
    fun getDatesForPeriod(startMillis: Long, endMillis: Long): List<LocalDate> {
        val startDate = millisToLocalDate(startMillis)
        val endDate = millisToLocalDate(endMillis)
        return getDatesForPeriod(startDate, endDate)
    }
    
    private fun millisToLocalDate(millis: Long): LocalDate {
        return Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
    }
    fun LocalDate.toEpochMilli(): Long {
        return this.atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    }

    fun Long.toLocalDate(): LocalDate {
        return Instant.ofEpochMilli(this)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
    }
}