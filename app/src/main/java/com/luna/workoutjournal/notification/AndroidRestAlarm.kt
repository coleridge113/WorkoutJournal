package com.luna.workoutjournal.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.luna.workoutjournal.MainActivity
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.workout.NextSet
import com.luna.workoutjournal.ui.workout.RestAlarm

private const val COUNTDOWN_CHANNEL = "rest_countdown"
private const val OVER_CHANNEL = "rest_over"

// Two ids: the countdown's timeout must not take the alert with it.
private const val COUNTDOWN_ID = 1
private const val OVER_ID = 2

private const val EXTRA_EXERCISE = "exercise"
private const val EXTRA_SET = "set"

/** Wait, buzz, wait, buzz. */
val REST_OVER_VIBRATION = longArrayOf(0, 400, 200, 400)

/**
 * Ends a rest with an exact Android alarm, which also works with the screen off
 * or the app swiped away, and counts it down in a silent notification.
 */
class AndroidRestAlarm(private val context: Context) : RestAlarm {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    override fun set(endsAt: Long, next: NextSet?) = quietly {
        schedule(endsAt, next)
        notifications.cancel(OVER_ID)
        showCountdown(endsAt - SystemClock.elapsedRealtime(), next)
    }

    override fun cancel() = quietly {
        alarms.cancel(broadcast(null))
        notifications.cancel(COUNTDOWN_ID)
        notifications.cancel(OVER_ID)
    }

    private fun schedule(endsAt: Long, next: NextSet?) {
        val type = AlarmManager.ELAPSED_REALTIME_WAKEUP
        val exact =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) {
            alarms.setExactAndAllowWhileIdle(type, endsAt, broadcast(next))
        } else {
            alarms.setAndAllowWhileIdle(type, endsAt, broadcast(next))
        }
    }

    /** Every one of these is the same alarm to Android, so a new one replaces the last. */
    private fun broadcast(next: NextSet?): PendingIntent {
        val intent = Intent(context, RestReceiver::class.java)
        if (next != null) {
            intent.putExtra(EXTRA_EXERCISE, next.exerciseName)
            intent.putExtra(EXTRA_SET, next.setNumber)
        }
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showCountdown(millisLeft: Long, next: NextSet?) {
        // A timeout of 0 would mean none.
        if (millisLeft <= 0) return
        val notification = notification(context, COUNTDOWN_CHANNEL, R.string.rest, next)
            .setWhen(System.currentTimeMillis() + millisLeft)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(millisLeft)
            .setOnlyAlertOnce(true)
            .build()
        notifications.notify(COUNTDOWN_ID, notification)
    }

    /** A rest that can't be announced must not stop a set being saved. */
    private fun quietly(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            Log.e("AndroidRestAlarm", "Couldn't set up the rest alarm", e)
        }
    }

    companion object {
        /** Android keeps these; making them again changes nothing. */
        fun createChannels(context: Context) {
            val countdown = NotificationChannel(
                COUNTDOWN_CHANNEL,
                context.getString(R.string.countdown_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            val over = NotificationChannel(
                OVER_CHANNEL,
                context.getString(R.string.rest_over),
                NotificationManager.IMPORTANCE_HIGH
            )
            over.setSound(null, null)
            over.enableVibration(true)
            over.vibrationPattern = REST_OVER_VIBRATION
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannels(listOf(countdown, over))
        }

        /** Takes the countdown down, its time being up. */
        fun endCountdown(context: Context) {
            context.getSystemService(NotificationManager::class.java).cancel(COUNTDOWN_ID)
        }

        /** Says rest is over. [alarm] is the broadcast that was set for it. */
        fun showOver(context: Context, alarm: Intent) {
            val next = alarm.getStringExtra(EXTRA_EXERCISE)?.let {
                NextSet(it, alarm.getIntExtra(EXTRA_SET, 1))
            }
            val notification = notification(context, OVER_CHANNEL, R.string.rest_over, next)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .build()
            context.getSystemService(NotificationManager::class.java)
                .notify(OVER_ID, notification)
        }

        private fun notification(
            context: Context,
            channel: String,
            title: Int,
            next: NextSet?
        ): NotificationCompat.Builder {
            // What the launcher sends, so the app comes forward as it is.
            val open = Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                )
            return NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_rest)
                .setContentTitle(context.getString(title))
                .setContentText(
                    next?.let {
                        context.getString(R.string.rest_next, it.exerciseName, it.setNumber)
                    }
                )
                .setContentIntent(
                    PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
                )
        }
    }
}
