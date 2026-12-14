package com.hortusapp.hortuslogbook

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.provider.CalendarContract
import android.util.Log
import com.hortusapp.hortuslogbook.constants.ActivityType
import java.util.TimeZone

data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val color: Int
)

class CalendarSyncService(private val context: Context) {

    companion object {
        private const val TAG = "CalendarSyncService"
    }

    /**
     * Liste les calendriers disponibles sur l'appareil.
     */
    fun getAvailableCalendars(): List<CalendarInfo> {
        val calendars = mutableListOf<CalendarInfo>()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR
        )

        var cursor: Cursor? = null
        try {
            cursor = context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR}",
                null,
                "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
            )

            cursor?.let {
                while (it.moveToNext()) {
                    val id = it.getLong(0)
                    val name = it.getString(1) ?: ""
                    val accountName = it.getString(2) ?: ""
                    val color = it.getInt(3)
                    calendars.add(CalendarInfo(id, name, accountName, color))
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Calendar permission not granted", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error reading calendars", e)
        } finally {
            cursor?.close()
        }

        return calendars
    }

    /**
     * Crée un événement dans le calendrier Android.
     * @return l'ID de l'événement créé, ou null en cas d'erreur
     */
    fun createEvent(
        activity: GardenActivity,
        plantNames: List<String>,
        calendarId: Long,
        reminderMinutes: Int
    ): Long? {
        try {
            val title = buildEventTitle(activity, plantNames)
            val description = activity.description

            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, description)
                put(CalendarContract.Events.DTSTART, activity.date)
                put(CalendarContract.Events.DTEND, activity.date + 24 * 60 * 60 * 1000) // +1 jour
                put(CalendarContract.Events.ALL_DAY, 1)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                put(CalendarContract.Events.HAS_ALARM, if (reminderMinutes > 0) 1 else 0)
            }

            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            val eventId = uri?.lastPathSegment?.toLongOrNull()

            if (eventId != null && reminderMinutes > 0) {
                addReminder(eventId, reminderMinutes)
            }

            Log.d(TAG, "Event created: id=$eventId")
            return eventId
        } catch (e: SecurityException) {
            Log.e(TAG, "Calendar permission not granted", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating event", e)
        }
        return null
    }

    /**
     * Met à jour un événement existant.
     */
    fun updateEvent(
        eventId: Long,
        activity: GardenActivity,
        plantNames: List<String>,
        reminderMinutes: Int
    ): Boolean {
        try {
            val title = buildEventTitle(activity, plantNames)

            val values = ContentValues().apply {
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, activity.description)
                put(CalendarContract.Events.DTSTART, activity.date)
                put(CalendarContract.Events.DTEND, activity.date + 24 * 60 * 60 * 1000)
                put(CalendarContract.Events.HAS_ALARM, if (reminderMinutes > 0) 1 else 0)
            }

            val eventUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            val rows = context.contentResolver.update(eventUri, values, null, null)

            // Mettre à jour le rappel
            deleteReminders(eventId)
            if (reminderMinutes > 0) {
                addReminder(eventId, reminderMinutes)
            }

            Log.d(TAG, "Event updated: id=$eventId, rows=$rows")
            return rows > 0
        } catch (e: SecurityException) {
            Log.e(TAG, "Calendar permission not granted", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating event: $eventId", e)
        }
        return false
    }

    /**
     * Supprime un événement du calendrier.
     */
    fun deleteEvent(eventId: Long): Boolean {
        try {
            val eventUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            val rows = context.contentResolver.delete(eventUri, null, null)
            Log.d(TAG, "Event deleted: id=$eventId, rows=$rows")
            return rows > 0
        } catch (e: SecurityException) {
            Log.e(TAG, "Calendar permission not granted", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting event: $eventId", e)
        }
        return false
    }

    /**
     * Supprime tous les événements de l'app qui ont un calendarEventId enregistré.
     * Appelé à la désactivation de la sync.
     */
    fun deleteEvents(eventIds: List<Long>) {
        eventIds.forEach { eventId ->
            deleteEvent(eventId)
        }
    }

    private fun addReminder(eventId: Long, minutes: Int) {
        val values = ContentValues().apply {
            put(CalendarContract.Reminders.EVENT_ID, eventId)
            put(CalendarContract.Reminders.MINUTES, minutes)
            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
        }
        context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, values)
    }

    private fun deleteReminders(eventId: Long) {
        context.contentResolver.delete(
            CalendarContract.Reminders.CONTENT_URI,
            "${CalendarContract.Reminders.EVENT_ID} = ?",
            arrayOf(eventId.toString())
        )
    }

    /**
     * Construit le titre de l'événement calendrier.
     * Format : "Type — Plante1, Plante2" ou "Type" si pas de plantes
     */
    private fun buildEventTitle(activity: GardenActivity, plantNames: List<String>): String {
        val typeName = activity.type.toLocalizedString(context)
        return if (plantNames.isNotEmpty()) {
            "$typeName — ${plantNames.joinToString(", ")}"
        } else {
            typeName
        }
    }
}
