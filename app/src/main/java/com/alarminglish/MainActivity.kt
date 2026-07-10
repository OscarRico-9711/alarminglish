package com.alarminglish

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import java.util.Calendar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.alarminglish.data.AlarmItem
import com.alarminglish.data.VocabularyBank

private const val ANKI_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"

class MainActivity : AppCompatActivity() {

    private lateinit var timePicker: TimePicker
    private lateinit var btnAdd: Button
    private lateinit var btnTest: Button
    private lateinit var tvHeader: TextView
    private lateinit var alarmListContainer: LinearLayout
    private var editingAlarmId: Int? = null
    private var pendingHour = 0
    private var pendingMinute = 0

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) checkExactAlarmPermission(pendingHour, pendingMinute)
        else Toast.makeText(this, "Notifications required", Toast.LENGTH_LONG).show()
    }

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { checkAddOrContinue() }

    private val ankiPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, "AnkiDroid permission denied — cards won't be saved", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        VocabularyBank.load(this)

        timePicker = findViewById(R.id.timePicker)
        btnAdd = findViewById(R.id.btnAdd)
        btnTest = findViewById(R.id.btnTest)
        tvHeader = findViewById(R.id.tvHeader)
        alarmListContainer = findViewById(R.id.alarmListContainer)

        timePicker.setIs24HourView(true)
        val now = Calendar.getInstance()
        timePicker.hour = now.get(Calendar.HOUR_OF_DAY)
        timePicker.minute = now.get(Calendar.MINUTE)

        btnAdd.setOnClickListener {
            pendingHour = timePicker.hour
            pendingMinute = timePicker.minute
            val editingId = editingAlarmId
            if (editingId != null) {
                AlarmScheduler.updateAlarmTime(this, editingId, pendingHour, pendingMinute)
                editingAlarmId = null
                btnAdd.text = "ADD ALARM"
                btnAdd.setBackgroundColor(0xFFE94560.toInt())
                Toast.makeText(this, "Alarm updated", Toast.LENGTH_SHORT).show()
                refreshList()
            } else {
                checkAllPermissions(pendingHour, pendingMinute)
            }
        }

        btnTest.setOnClickListener {
            val intent = Intent(this, QuizActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(QuizActivity.EXTRA_FROM_ALARM, true)
            }
            val svcIntent = Intent(this, AlarmService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svcIntent)
            } else {
                startService(svcIntent)
            }
            startActivity(intent)
        }

        refreshList()
        requestAnkiPermission()
    }

    private fun requestAnkiPermission() {
        if (ContextCompat.checkSelfPermission(this, ANKI_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            ankiPermissionLauncher.launch(ANKI_PERMISSION)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun refreshList() {
        val alarms = AlarmScheduler.loadAlarms(this)
        alarmListContainer.removeAllViews()
        if (alarms.isEmpty()) {
            alarmListContainer.addView(TextView(this).apply {
                text = "No alarms yet. Set one above."
                setTextColor(0xFF666666.toInt())
                textSize = 14f
                setPadding(0, 24, 0, 0)
            })
            tvHeader.text = "0 / 20 alarms"
            return
        }
        tvHeader.text = "${alarms.size} / 20 alarms"

        for (alarm in alarms) {
            val card = layoutInflater.inflate(R.layout.item_alarm, alarmListContainer, false)
            val tvTime = card.findViewById<TextView>(R.id.tvAlarmTime)
            val toggle = card.findViewById<Switch>(R.id.swAlarmToggle)
            val btnEdit = card.findViewById<ImageButton>(R.id.btnEdit)
            val btnDelete = card.findViewById<ImageButton>(R.id.btnDelete)

            val display = "${String.format("%02d", alarm.hour)}:${String.format("%02d", alarm.minute)}"
            tvTime.text = display
            toggle.isChecked = alarm.enabled

            toggle.setOnCheckedChangeListener { _, isChecked ->
                AlarmScheduler.toggleAlarm(this, alarm.id, isChecked)
            }

            btnEdit.setOnClickListener {
                editingAlarmId = alarm.id
                timePicker.hour = alarm.hour
                timePicker.minute = alarm.minute
                btnAdd.text = "UPDATE"
                btnAdd.setBackgroundColor(0xFF2196F3.toInt())
            }

            btnDelete.setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle("Delete alarm?")
                    .setMessage("Delete $display?")
                    .setPositiveButton("Delete") { _, _ ->
                        AlarmScheduler.deleteAlarm(this, alarm.id)
                        if (editingAlarmId == alarm.id) {
                            editingAlarmId = null
                            btnAdd.text = "ADD ALARM"
                            btnAdd.setBackgroundColor(0xFFE94560.toInt())
                        }
                        refreshList()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }

            alarmListContainer.addView(card)
        }
    }

    private fun checkAllPermissions(hour: Int, minute: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                AlertDialog.Builder(this)
                    .setTitle("Notification Permission")
                    .setMessage("AlarmInglish needs notification permission to show the alarm and quiz.")
                    .setPositiveButton("Allow") { _, _ ->
                        requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
                return
            }
        }
        checkExactAlarmPermission(hour, minute)
    }

    private fun checkExactAlarmPermission(hour: Int, minute: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                AlertDialog.Builder(this)
                    .setTitle("Exact Alarm Permission")
                    .setMessage("Required for accurate alarm timing.")
                    .setPositiveButton("Open Settings") { _, _ ->
                        val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        startActivity(i)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
                return
            }
        }
        checkFullScreenIntentPermission(hour, minute)
    }

    private fun checkFullScreenIntentPermission(hour: Int, minute: Int) {
        if (Build.VERSION.SDK_INT >= 34) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.canUseFullScreenIntent()) {
                checkOverlayPermission(hour, minute)
                return
            }
            val i = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:$packageName")
            }
            if (i.resolveActivity(packageManager) != null) {
                AlertDialog.Builder(this)
                    .setTitle("Full-Screen Intent Permission")
                    .setMessage("Required to show quiz on lock screen. Enable it in Settings.")
                    .setPositiveButton("Open Settings") { _, _ ->
                        startActivity(i)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
                return
            }
        }
        checkOverlayPermission(hour, minute)
    }

    private fun checkOverlayPermission(hour: Int, minute: Int) {
        pendingHour = hour
        pendingMinute = minute
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (Settings.canDrawOverlays(this)) {
                addAlarm(hour, minute)
                return
            }
            AlertDialog.Builder(this)
                .setTitle("Overlay Permission")
                .setMessage("Required to show quiz over other apps and on lock screen.")
                .setPositiveButton("Open Settings") { _, _ ->
                    val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    overlayPermissionLauncher.launch(i)
                }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }
        addAlarm(hour, minute)
    }

    private fun checkAddOrContinue() {
        // Called after returning from overlay settings
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Overlay permission not granted", Toast.LENGTH_LONG).show()
            return
        }
        addAlarm(pendingHour, pendingMinute)
    }

    private fun addAlarm(hour: Int, minute: Int) {
        val existing = AlarmScheduler.loadAlarms(this).any {
            it.hour == hour && it.minute == minute
        }
        if (existing) {
            Toast.makeText(this, "Already have an alarm at ${String.format("%02d", hour)}:${String.format("%02d", minute)}", Toast.LENGTH_SHORT).show()
            return
        }
        val result = AlarmScheduler.addAlarm(this, hour, minute)
        if (result == null) {
            Toast.makeText(this, "Max 10 alarms reached!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Alarm set for ${String.format("%02d", hour)}:${String.format("%02d", minute)}", Toast.LENGTH_SHORT).show()
        }
        refreshList()
    }
}
