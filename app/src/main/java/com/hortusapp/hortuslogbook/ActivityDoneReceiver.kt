package com.hortusapp.hortuslogbook

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Action « Fait » d'une notification d'activité : marque l'activité comme
 * terminée sans ouvrir l'application, puis retire la notification.
 */
@AndroidEntryPoint
class ActivityDoneReceiver : BroadcastReceiver() {

    @Inject lateinit var activityCompletion: ActivityCompletion

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MARK_DONE) return
        val activityId = intent.getLongExtra(EXTRA_ACTIVITY_ID, -1L)
        if (activityId < 0) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                activityCompletion.complete(activityId)
                NotificationManagerCompat.from(context).cancel(activityId.toInt())
            } catch (e: Exception) {
                Log.e(TAG, "Could not mark activity $activityId as done", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "ActivityDoneReceiver"
        const val ACTION_MARK_DONE = "com.hortusapp.hortuslogbook.action.MARK_ACTIVITY_DONE"
        const val EXTRA_ACTIVITY_ID = "activity_id"

        fun intent(context: Context, activityId: Long): Intent =
            Intent(context, ActivityDoneReceiver::class.java).apply {
                action = ACTION_MARK_DONE
                putExtra(EXTRA_ACTIVITY_ID, activityId)
            }
    }
}
