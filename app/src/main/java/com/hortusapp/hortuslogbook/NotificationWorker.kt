package com.hortusapp.hortuslogbook

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.runBlocking
import java.util.Calendar
import java.util.concurrent.TimeUnit


@HiltWorker
class NotificationWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val gardenActivityDao: GardenActivityDao
) : Worker(context, params) {

    companion object {
        private const val NOTIFICATION_HOUR = 8
        private const val KEY_ACTIVITY_ID = "activity_id"
        private const val TAG = "NotificationWorker"
        private val MAX_DELAY = TimeUnit.DAYS.toMillis(7L)

        fun createWorkRequest(
            context: Context,
            activityId: String,
            activityDate: Long,
            daysBeforeNotification: Int
        ): WorkRequest {
            val activityCalendar = Calendar.getInstance().apply {
                timeInMillis = activityDate
            }
            Log.d(TAG, "Activity planned for: ${activityCalendar.time}")

            // Calculer la date de notification
            val notificationDay = Calendar.getInstance().apply {
                timeInMillis = activityDate
                // Si daysBeforeNotification est 0, on notifie le jour même
                // sinon on recule de daysBeforeNotification jours
                if (daysBeforeNotification > 0) {
                    add(Calendar.DAY_OF_MONTH, -daysBeforeNotification)
                }
                set(Calendar.HOUR_OF_DAY, NOTIFICATION_HOUR)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            Log.d(TAG, "Notification planned for: ${notificationDay.time}")

            // Le reste du code reste inchangé...
            val currentTime = System.currentTimeMillis()
            val notificationTime = notificationDay.timeInMillis
            val delay = maxOf(notificationTime - currentTime, 0)
            Log.d(TAG, "Current time: ${Calendar.getInstance().time}")
            Log.d(TAG, "Delay in hours: ${delay / (1000 * 60 * 60)}")

            if (delay > MAX_DELAY) {
                Log.d(TAG, "Delay too long, creating chain of work requests")
                return OneTimeWorkRequestBuilder<NotificationWorker>()
                    .setInitialDelay(MAX_DELAY, TimeUnit.MILLISECONDS)
                    .setInputData(
                        Data.Builder()
                            .putString(KEY_ACTIVITY_ID, activityId)
                            .putLong("final_time", notificationTime)
                            .build()
                    )
                    .build()
            } else {
                Log.d(TAG, "Creating notification with delay: ${delay / 1000} seconds")
                return OneTimeWorkRequestBuilder<NotificationWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(
                        Data.Builder()
                            .putString(KEY_ACTIVITY_ID, activityId)
                            .build()
                    )
                    .build()
            }
        }
    }

    override fun doWork(): Result {
        val activityId: String? = inputData.getString(KEY_ACTIVITY_ID)
        Log.d(TAG, "Starting doWork with activityId: $activityId")
        val finalTime: Long = inputData.getLong("final_time", 0L)

        if (activityId == null) {
            Log.e(TAG, "Activity ID is null")
            return Result.failure()
        }

        // Si c'est un work intermédiaire
        if (finalTime > 0) {
            Log.d(TAG, "Processing intermediate work")
            val currentTime: Long = System.currentTimeMillis()
            val remainingDelay: Long = finalTime - currentTime

            // Trop tôt : attendre encore, même s'il reste moins de 7 jours
            if (remainingDelay > 0) {
                Log.d(TAG, "Scheduling next intermediate work, remaining delay: $remainingDelay")
                // Programme le prochain work intermédiaire
                val nextWork = createWorkRequest(applicationContext, activityId, finalTime, 0) as OneTimeWorkRequest
                // Même nom, à la suite de celui-ci : une date modifiée remplace aussi cette étape
                WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                    NotificationHelper.workName(activityId), ExistingWorkPolicy.APPEND_OR_REPLACE, nextWork
                )
                return Result.success()
            }
        }

        // C'est le work final, affiche la notification
        try {
            val id: Long = activityId.toLong()
            Log.d(TAG, "Processing final notification for activity: $id")

            return runBlocking {
                val activity = gardenActivityDao.getActivityById(id)
                if (activity != null) {
                    NotificationHelper(applicationContext).showActivityNotification(activity)
                    Result.success()
                } else {
                    Log.e(TAG, "Activity not found with ID: $id")
                    Result.failure()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing notification", e)
            return Result.failure()
        }
    }
}