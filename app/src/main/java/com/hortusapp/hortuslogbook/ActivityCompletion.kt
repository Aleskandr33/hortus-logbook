package com.hortusapp.hortuslogbook

import javax.inject.Inject

/**
 * Marque une activité comme terminée, depuis l'application ou depuis l'action
 * « Fait » d'une notification : même règle partout (date de fin, retrait de
 * l'événement du calendrier synchronisé).
 */
class ActivityCompletion @Inject constructor(
    private val repository: GardenRepository,
    private val calendarSyncService: CalendarSyncService
) {
    suspend fun complete(activityId: Long): Boolean {
        val activity = repository.getActivityById(activityId) ?: return false
        complete(activity)
        return true
    }

    suspend fun complete(activity: GardenActivity) {
        if (activity.isCompleted) return
        var completed = activity.copy(
            isCompleted = true,
            completedDate = System.currentTimeMillis()
        )
        // Activité terminée : son événement n'a plus sa place dans le calendrier
        activity.calendarEventId?.let { eventId ->
            calendarSyncService.deleteEvent(eventId)
            completed = completed.copy(calendarEventId = null)
        }
        repository.updateActivity(completed)
    }
}
