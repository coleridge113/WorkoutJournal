package com.luna.workoutjournal.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import com.luna.workoutjournal.WorkoutJournalApp

/** Rest is over: with the app in view a buzz is enough, otherwise it says so. */
class RestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AndroidRestAlarm.endCountdown(context)
        if ((context.applicationContext as WorkoutJournalApp).inView) {
            context.getSystemService(Vibrator::class.java)
                .vibrate(VibrationEffect.createWaveform(REST_OVER_VIBRATION, -1))
        } else {
            AndroidRestAlarm.showOver(context, intent)
        }
    }
}
