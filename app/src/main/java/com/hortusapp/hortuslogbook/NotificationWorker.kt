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
            Log.d(TAG, context.getString(R.string.log_activity_planned, activityCalendar.time))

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
            Log.d(TAG, context.getString(R.string.log_notification_planned, notificationDay.time))

            // Le reste du code reste inchangé...
            val currentTime = System.currentTimeMillis()
            val notificationTime = notificationDay.timeInMillis
            val delay = maxOf(notificationTime - currentTime, 0)
            Log.d(TAG, context.getString(R.string.log_current_time, Calendar.getInstance().time))
            Log.d(TAG, context.getString(R.string.log_delay_hours, delay / (1000 * 60 * 60)))

            if (delay > MAX_DELAY) {
                Log.d(TAG, context.getString(R.string.log_delay_too_long))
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
                Log.d(TAG, context.getString(R.string.log_creating_notification, delay / 1000))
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
        Log.d(TAG, applicationContext.getString(R.string.log_starting_work, activityId))
        val finalTime: Long = inputData.getLong("final_time", 0L)

        if (activityId == null) {
            Log.e(TAG, applicationContext.getString(R.string.log_activity_id_null))
            return Result.failure()
        }

        // Si c'est un work intermédiaire
        if (finalTime > 0) {
            Log.d(TAG, applicationContext.getString(R.string.log_processing_intermediate))
            val currentTime: Long = System.currentTimeMillis()
            val remainingDelay: Long = finalTime - currentTime

            if (remainingDelay > MAX_DELAY) {
                Log.d(TAG, applicationContext.getString(R.string.log_scheduling_next, remainingDelay))
                // Programme le prochain work intermédiaire
                val nextWork = createWorkRequest(applicationContext, activityId, finalTime, 0)
                WorkManager.getInstance(applicationContext)
                    .enqueue(nextWork)
                return Result.success()
            }
        }

        // C'est le work final, affiche la notification
        try {
            val id: Long = activityId.toLong()
            Log.d(TAG, applicationContext.getString(R.string.log_processing_final, id))

            return runBlocking {
                val activity = gardenActivityDao.getActivityById(id)
                if (activity != null) {
                    NotificationHelper(applicationContext).showActivityNotification(activity)
                    Result.success()
                } else {
                    Log.e(TAG, applicationContext.getString(R.string.log_activity_not_found, id))
                    Result.failure()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, applicationContext.getString(R.string.log_error_processing), e)
            return Result.failure()
        }
    }
}