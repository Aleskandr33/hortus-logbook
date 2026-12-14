package com.hortusapp.hortuslogbook

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues.TAG
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.Operation
import androidx.work.WorkManager
import com.hortusapp.hortuslogbook.constants.ActivityType

class NotificationHelper(private val context: Context) {
    companion object {
        const val CHANNEL_ID = "garden_activities"
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        val name = context.getString(R.string.channel_name)
        val descriptionText = context.getString(R.string.channel_description)
        val importance = NotificationManager.IMPORTANCE_DEFAULT
        val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
            description = descriptionText
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    fun showActivityNotification(activity: GardenActivity) {
        Log.d(TAG, "Attempting to show notification for activity: ${activity.id}")

        if (!hasNotificationPermission()) {
            Log.w(TAG, "Notification permission not granted")
            return
        }

        val notificationManager = NotificationManagerCompat.from(context)
        val channel = notificationManager.getNotificationChannel(CHANNEL_ID)
        if (channel == null) {
            Log.w(TAG, "Notification channel not found")
            createNotificationChannel()
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE
        )

        // Utilisation de NotificationCompat.Builder qui gère la compatibilité automatiquement
        val activityType = ActivityType.fromStorageKey(activity.typeKey)
        val localizedType = activityType.toLocalizedString(context)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID).apply {
            setSmallIcon(R.drawable.ic_notification)
            setContentTitle(context.getString(R.string.notification_title))
            setContentText(context.getString(R.string.notification_content_format, localizedType, activity.description))
            setPriority(NotificationCompat.PRIORITY_DEFAULT)
            setContentIntent(pendingIntent)
            setAutoCancel(true)
        }

        try {
            NotificationManagerCompat.from(context).notify(activity.id.toInt(), builder.build())
        } catch (e: SecurityException) {
            Log.w("NotificationHelper", "Permission de notification refusée", e)
        }
    }

    fun scheduleActivityNotification(activity: GardenActivity, daysBeforeNotification: Int) {
        Log.d(TAG, context.getString(R.string.log_notification_scheduled, activity.id))
        try {
            val workRequest = NotificationWorker.createWorkRequest(
                context,  // Ajout du context
                activity.id.toString(),  // Conversion du Long en String
                activity.date,
                daysBeforeNotification
            )

            // Enqueue avec gestion explicite de l'opération
            val operation = WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    "notification_${activity.id}",
                    ExistingWorkPolicy.REPLACE,
                    workRequest as OneTimeWorkRequest
                )

            // Observer le résultat de l'opération
            operation.state.observe(context as LifecycleOwner) { state ->
                when (state) {
                    is Operation.State.SUCCESS -> {
                        Log.d(TAG, context.getString(R.string.log_work_request_success))
                    }
                    is Operation.State.FAILURE -> {
                        Log.e(TAG, context.getString(R.string.log_work_request_failure))
                    }
                    else -> {
                        Log.d(TAG, context.getString(R.string.log_work_request_state, state))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, context.getString(R.string.log_scheduling_error), e)
        }
    }

    private fun hasNotificationPermission(): Boolean {
        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        Log.d("NotificationHelper", context.getString(R.string.log_notification_permission, hasPermission))
        return hasPermission
    }
}