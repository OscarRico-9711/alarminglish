package com.alarminglish

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.alarminglish.data.VocabularyBank
import com.alarminglish.data.VocabularyItem

class QuizActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_FROM_ALARM = "from_alarm"
        @Volatile var wasShown = false
    }

    private lateinit var tvWord: TextView
    private lateinit var tvLevel: TextView
    private lateinit var tvHint: TextView
    private lateinit var btnOpt1: Button
    private lateinit var btnOpt2: Button
    private lateinit var btnOpt3: Button
    private lateinit var btnOpt4: Button
    private lateinit var tvFeedback: TextView
    private lateinit var tvExample: TextView
    private lateinit var btnAddToAnki: Button

    private var currentQuestion: VocabularyItem? = null
    private var answered = false
    private var savedToAnki = false
    private var isAlarm = false

    override fun onCreate(savedInstanceState: Bundle?) {
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
            WindowManager.LayoutParams.FLAG_FULLSCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quiz)

        isAlarm = intent.getBooleanExtra(EXTRA_FROM_ALARM, false)
        wasShown = true

        VocabularyBank.load(this)

        tvWord = findViewById(R.id.tvWord)
        tvLevel = findViewById(R.id.tvLevel)
        tvHint = findViewById(R.id.tvHint)
        btnOpt1 = findViewById(R.id.btnOpt1)
        btnOpt2 = findViewById(R.id.btnOpt2)
        btnOpt3 = findViewById(R.id.btnOpt3)
        btnOpt4 = findViewById(R.id.btnOpt4)
        tvFeedback = findViewById(R.id.tvFeedback)
        tvExample = findViewById(R.id.tvExample)
        btnAddToAnki = findViewById(R.id.btnAddToAnki)

        showNextQuestion()

        btnOpt1.setOnClickListener { checkAnswer(btnOpt1) }
        btnOpt2.setOnClickListener { checkAnswer(btnOpt2) }
        btnOpt3.setOnClickListener { checkAnswer(btnOpt3) }
        btnOpt4.setOnClickListener { checkAnswer(btnOpt4) }
        btnAddToAnki.setOnClickListener { saveCurrentCardToAnki() }
    }

    private fun showNextQuestion() {
        currentQuestion = VocabularyBank.getRandomQuestion()
        val q = currentQuestion ?: run {
            tvWord.text = "No more words!"
            disableButtons()
            return
        }

        tvWord.text = q.word
        tvLevel.text = "${q.type.uppercase()} - ${q.level}"
        tvHint.text = if (q.hint.isNotBlank()) "Hint: ${q.hint}" else ""
        tvHint.visibility = View.GONE

        val shuffled = q.options.toMutableList().shuffled()
        btnOpt1.text = shuffled[0]
        btnOpt2.text = shuffled[1]
        btnOpt3.text = shuffled[2]
        btnOpt4.text = shuffled[3]

        tvFeedback.text = ""
        tvFeedback.visibility = View.GONE
        tvExample.text = ""
        tvExample.visibility = View.GONE
        btnAddToAnki.visibility = View.GONE
        btnAddToAnki.isEnabled = true
        btnAddToAnki.text = "Add this card to Anki"
        answered = false
        savedToAnki = false
        enableButtons()
        btnOpt1.background = getDrawable(R.drawable.btn_quiz)
        btnOpt2.background = getDrawable(R.drawable.btn_quiz)
        btnOpt3.background = getDrawable(R.drawable.btn_quiz)
        btnOpt4.background = getDrawable(R.drawable.btn_quiz)
    }

    private fun checkAnswer(clickedBtn: Button) {
        if (answered) return

        val q = currentQuestion ?: return
        val answer = clickedBtn.text.toString()

        if (answer == q.correct) {
            answered = true
            tvFeedback.text = "Correct! \"${q.word}\" = ${q.correct}"
            tvFeedback.setTextColor(0xFF4CAF50.toInt())
            tvFeedback.visibility = View.VISIBLE
            if (q.example.isNotBlank()) {
                tvExample.text = "Example: ${q.example}"
                tvExample.visibility = View.VISIBLE
            }
            clickedBtn.setBackgroundColor(0xFF4CAF50.toInt())
            disableButtons()
            if (!savedToAnki) {
                btnAddToAnki.visibility = View.VISIBLE
            }
            stopAlarmService()
            clickedBtn.postDelayed({ finishAffinity() }, 2000)
        } else {
            saveCurrentCardToAnki()
            tvHint.visibility = View.VISIBLE
            tvFeedback.text = "Wrong! Try again..."
            tvFeedback.setTextColor(0xFFF44336.toInt())
            tvFeedback.visibility = View.VISIBLE
            clickedBtn.setBackgroundColor(0xFFF44336.toInt())
            clickedBtn.postDelayed({
                if (!answered) {
                    clickedBtn.background = getDrawable(R.drawable.btn_quiz)
                }
            }, 500)
            vibrate()
        }
    }

    private fun saveCurrentCardToAnki() {
        val q = currentQuestion ?: return
        if (savedToAnki) return

        savedToAnki = true
        btnAddToAnki.isEnabled = false
        btnAddToAnki.text = "Saving to Anki..."
        Toast.makeText(this, "Saving card to Anki...", Toast.LENGTH_SHORT).show()
        Thread {
            val ok = AnkiHelper.addWrongCard(this@QuizActivity, q)
            if (ok) {
                runOnUiThread {
                    btnAddToAnki.text = "Saved to Anki ✓"
                    Toast.makeText(this@QuizActivity, "Card saved to Anki ✓", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun stopAlarmService() {
        val serviceIntent = Intent(this, AlarmService::class.java)
        stopService(serviceIntent)
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(200)
        }
    }

    private fun disableButtons() {
        btnOpt1.isEnabled = false
        btnOpt2.isEnabled = false
        btnOpt3.isEnabled = false
        btnOpt4.isEnabled = false
    }

    private fun enableButtons() {
        btnOpt1.isEnabled = true
        btnOpt2.isEnabled = true
        btnOpt3.isEnabled = true
        btnOpt4.isEnabled = true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Block back press while alarm is active
    }
}
