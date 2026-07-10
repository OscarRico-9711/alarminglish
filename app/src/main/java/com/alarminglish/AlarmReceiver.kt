package com.alarminglish

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra("alarm_id", -1)
        if (alarmId < 0) return

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or
            PowerManager.ACQUIRE_CAUSES_WAKEUP or
            PowerManager.ON_AFTER_RELEASE,
            "AlarmInglish::ReceiverWakeLock"
        )
        wakeLock.acquire(10 * 60 * 1000)

        try {
            // Reschedule for next day if still enabled
            AlarmScheduler.getAlarmById(context, alarmId)?.let { alarm ->
                if (alarm.enabled) {
                    AlarmScheduler.scheduleOne(context, alarm)
                }
            }

            val serviceIntent = Intent(context, AlarmService::class.java).apply {
                putExtra("alarm_id", alarmId)
            }
            context.startForegroundService(serviceIntent)
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }
}
