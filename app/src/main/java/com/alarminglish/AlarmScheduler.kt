package com.alarminglish

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.alarminglish.data.AlarmItem
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object AlarmScheduler {

    private const val PREFS_NAME = "alarm_prefs"
    private const val KEY_ALARMS = "alarms_json"
    private const val MAX_ALARMS = 20

    fun loadAlarms(context: Context): MutableList<AlarmItem> {
        val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ALARMS, "[]") ?: "[]"
        val arr = JSONArray(json)
        val list = mutableListOf<AlarmItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(AlarmItem(
                id = obj.getInt("id"),
                hour = obj.getInt("hour"),
                minute = obj.getInt("minute"),
                enabled = obj.optBoolean("enabled", true)
            ))
        }
        return list
    }

    private fun saveAlarms(context: Context, list: List<AlarmItem>) {
        val arr = JSONArray()
        for (a in list) {
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("hour", a.hour)
                put("minute", a.minute)
                put("enabled", a.enabled)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ALARMS, arr.toString()).apply()
    }

    private var nextId = 1

    private fun getNextId(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val id = prefs.getInt("next_alarm_id", 1)
        prefs.edit().putInt("next_alarm_id", id + 1).apply()
        return id
    }

    fun addAlarm(context: Context, hour: Int, minute: Int): AlarmItem? {
        val list = loadAlarms(context)
        if (list.size >= MAX_ALARMS) return null
        val id = getNextId(context)
        val alarm = AlarmItem(id = id, hour = hour, minute = minute, enabled = true)
        list.add(alarm)
        saveAlarms(context, list)
        scheduleOne(context, alarm)
        return alarm
    }

    fun toggleAlarm(context: Context, alarmId: Int, enabled: Boolean) {
        val list = loadAlarms(context)
        val idx = list.indexOfFirst { it.id == alarmId }
        if (idx < 0) return
        val updated = list[idx].copy(enabled = enabled)
        list[idx] = updated
        saveAlarms(context, list)
        if (enabled) {
            scheduleOne(context, updated)
        } else {
            cancelOne(context, updated)
        }
    }

    fun updateAlarmTime(context: Context, alarmId: Int, hour: Int, minute: Int) {
        val list = loadAlarms(context)
        val idx = list.indexOfFirst { it.id == alarmId }
        if (idx < 0) return
        val updated = list[idx].copy(hour = hour, minute = minute)
        list[idx] = updated
        saveAlarms(context, list)
        cancelOne(context, list[idx])
        if (updated.enabled) {
            scheduleOne(context, updated)
        }
    }

    fun deleteAlarm(context: Context, alarmId: Int) {
        val list = loadAlarms(context)
        val alarm = list.find { it.id == alarmId } ?: return
        cancelOne(context, alarm)
        list.removeAll { it.id == alarmId }
        saveAlarms(context, list)
    }

    fun rescheduleAll(context: Context) {
        val list = loadAlarms(context)
        for (a in list) {
            if (a.enabled) scheduleOne(context, a)
        }
    }

    fun scheduleOne(context: Context, alarm: AlarmItem) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("alarm_id", alarm.id)
        }
        val pi = PendingIntent.getBroadcast(
            context, alarm.id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(Calendar.getInstance())) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }

        alarmManager.cancel(pi)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    fun cancelOne(context: Context, alarm: AlarmItem) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("alarm_id", alarm.id)
        }
        val pi = PendingIntent.getBroadcast(
            context, alarm.id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
    }

    fun getAlarmById(context: Context, alarmId: Int): AlarmItem? {
        return loadAlarms(context).find { it.id == alarmId }
    }
}
