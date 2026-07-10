package com.alarminglish

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.alarminglish.data.VocabularyBank
import com.alarminglish.data.VocabularyItem

class AlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var overlayView: View? = null
    private var overlayQuestion: VocabularyItem? = null
    private var overlayAnswered = false
    private var overlaySavedToAnki = false
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        VocabularyBank.load(this)
        createNotificationChannel()
        acquireWakeLock()
        val notification = buildFullScreenNotification()
        startForeground(NOTIFICATION_ID, notification)
        // Try launching QuizActivity first
        launchQuizActivity()
        // Check if QuizActivity appeared; if not, show overlay after 1.5s
        mainHandler.postDelayed({
            if (!QuizActivity.wasShown) {
                showOverlay()
            }
        }, 1500)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAlarmSound()
        startVibration()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or
            PowerManager.ACQUIRE_CAUSES_WAKEUP or
            PowerManager.ON_AFTER_RELEASE,
            "AlarmInglish::WakeLock"
        )
        wakeLock?.acquire(10 * 60 * 1000)
    }

    private fun releaseWakeLock() {
        wakeLock?.run {
            if (isHeld) release()
            wakeLock = null
        }
    }

    private fun launchQuizActivity() {
        mainHandler.postDelayed({
            try {
                val intent = Intent(this, QuizActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(QuizActivity.EXTRA_FROM_ALARM, true)
                }
                startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, 300)
    }

    private fun showOverlay() {
        if (overlayView != null) return
        try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val layoutParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.CENTER }

            val inflater = getSystemService(LAYOUT_INFLATER_SERVICE) as LayoutInflater
            overlayView = inflater.inflate(R.layout.overlay_quiz, null)

            val tvWord = overlayView!!.findViewById<TextView>(R.id.overlayWord)
            val tvLevel = overlayView!!.findViewById<TextView>(R.id.overlayLevel)
            val tvHint = overlayView!!.findViewById<TextView>(R.id.overlayHint)
            val opt1 = overlayView!!.findViewById<Button>(R.id.overlayOpt1)
            val opt2 = overlayView!!.findViewById<Button>(R.id.overlayOpt2)
            val opt3 = overlayView!!.findViewById<Button>(R.id.overlayOpt3)
            val opt4 = overlayView!!.findViewById<Button>(R.id.overlayOpt4)
            val feedback = overlayView!!.findViewById<TextView>(R.id.overlayFeedback)
            val example = overlayView!!.findViewById<TextView>(R.id.overlayExample)
            val addToAnki = overlayView!!.findViewById<Button>(R.id.overlayAddToAnki)

            overlayQuestion = VocabularyBank.getRandomQuestion()
            val q = overlayQuestion
            if (q != null) {
                tvWord.text = q.word
                tvLevel.text = "${q.type.uppercase()} - ${q.level}"
                tvHint.text = if (q.hint.isNotBlank()) "Hint: ${q.hint}" else ""
                tvHint.visibility = View.GONE

                val shuffled = q.options.toMutableList().shuffled()
                opt1.text = shuffled[0]
                opt2.text = shuffled[1]
                opt3.text = shuffled[2]
                opt4.text = shuffled[3]
            }

            val clickHandler = View.OnClickListener { v ->
                if (overlayAnswered) return@OnClickListener
                val btn = v as Button
                val answer = btn.text.toString()
                val qq = overlayQuestion ?: return@OnClickListener

                if (answer == qq.correct) {
                    overlayAnswered = true
                    feedback.text = "Correct! \"${qq.word}\" = ${qq.correct}"
                    feedback.setTextColor(0xFF4CAF50.toInt())
                    feedback.visibility = View.VISIBLE
                    if (qq.example.isNotBlank()) {
                        example.text = "Example: ${qq.example}"
                        example.visibility = View.VISIBLE
                    }
                    btn.setBackgroundColor(0xFF4CAF50.toInt())
                    disableOverlayButtons(opt1, opt2, opt3, opt4)
                    if (!overlaySavedToAnki) {
                        addToAnki.visibility = View.VISIBLE
                    }
                    stopAlarm()
                    mainHandler.postDelayed({ removeOverlay() }, 2000)
                } else {
                    tvHint.visibility = View.VISIBLE
                    feedback.text = "Wrong! Try again..."
                    feedback.setTextColor(0xFFF44336.toInt())
                    feedback.visibility = View.VISIBLE
                    if (!overlaySavedToAnki) {
                        saveOverlayCardToAnki(addToAnki, feedback)
                    }
                    btn.setBackgroundColor(0xFFF44336.toInt())
                    btn.postDelayed({
                        btn.setBackgroundColor(0xFF16213E.toInt())
                    }, 400)
                    vibrateOnce()
                }
            }

            opt1.setOnClickListener(clickHandler)
            opt2.setOnClickListener(clickHandler)
            opt3.setOnClickListener(clickHandler)
            opt4.setOnClickListener(clickHandler)
            addToAnki.setOnClickListener { saveOverlayCardToAnki(addToAnki, feedback) }

            wm.addView(overlayView, layoutParams)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun disableOverlayButtons(vararg btns: Button) {
        for (b in btns) b.isEnabled = false
    }

    private fun saveOverlayCardToAnki(addToAnki: Button, feedback: TextView) {
        val q = overlayQuestion ?: return
        if (overlaySavedToAnki) return

        overlaySavedToAnki = true
        addToAnki.isEnabled = false
        addToAnki.text = "Saving to Anki..."
        feedback.append("\nSaving card to Anki...")
        Thread {
            val ok = AnkiHelper.addWrongCard(this@AlarmService, q)
            if (ok) {
                mainHandler.post {
                    addToAnki.text = "Saved to Anki ✓"
                    feedback.text = feedback.text.toString().replace("Saving card to Anki...", "Saved to Anki ✓")
                }
            }
        }.start()
    }

    private fun removeOverlay() {
        overlayView?.let {
            try {
                val wm = getSystemService(WINDOW_SERVICE) as WindowManager
                wm.removeView(it)
            } catch (_: Exception) {}
            overlayView = null
        }
        stopSelf()
    }

    private fun startAlarmSound() {
        if (mediaPlayer != null) return
        try {
            val uri: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(applicationContext, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun startVibration() {
        if (vibrator != null) return
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator?.let {
            if (it.hasVibrator()) {
                val pattern = longArrayOf(0, 500, 500)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    it.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    it.vibrate(pattern, 0)
                }
            }
        }
    }

    private fun vibrateOnce() {
        try {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                v.vibrate(200)
            }
        } catch (_: Exception) {}
    }

    fun stopAlarm() {
        mainHandler.removeCallbacksAndMessages(null)
        mediaPlayer?.apply {
            if (isPlaying) stop()
            release()
        }
        mediaPlayer = null
        vibrator?.cancel()
        releaseWakeLock()
    }

    override fun onDestroy() {
        QuizActivity.wasShown = false
        removeOverlay()
        stopAlarm()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alarm Service",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alarm sound, vibration and full-screen intent"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableLights(true)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildFullScreenNotification(): Notification {
        val fullScreenIntent = Intent(this, QuizActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(QuizActivity.EXTRA_FROM_ALARM, true)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this, 0, fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AlarmInglish")
            .setContentText("Answer the question to stop")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS or NotificationCompat.DEFAULT_SOUND)
            .setContentIntent(fullScreenPendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "alarm_service_channel"
        private const val NOTIFICATION_ID = 1
    }
}
