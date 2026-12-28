package com.shadowrunner.game

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max

class MainActivity : Activity(), GameRenderer.Listener {

    private lateinit var glView: GameGLSurfaceView
    private lateinit var txtScore: TextView
    private lateinit var txtTimer: TextView
    private lateinit var txtAcc: TextView
    private lateinit var txtAmmo: TextView
    private lateinit var txtHint: TextView
    private lateinit var resultOverlay: LinearLayout
    private lateinit var txtResultStats: TextView
    private lateinit var txtResultRecord: TextView
    private lateinit var btnPlayAgain: TextView
    private lateinit var btnFire: FrameLayout
    private lateinit var btnReload: FrameLayout

    private val uiHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        glView = findViewById(R.id.glView)
        txtScore = findViewById(R.id.txtScore)
        txtTimer = findViewById(R.id.txtTimer)
        txtAcc = findViewById(R.id.txtAcc)
        txtAmmo = findViewById(R.id.txtAmmo)
        txtHint = findViewById(R.id.txtHint)
        resultOverlay = findViewById(R.id.resultOverlay)
        txtResultStats = findViewById(R.id.txtResultStats)
        txtResultRecord = findViewById(R.id.txtResultRecord)
        btnPlayAgain = findViewById(R.id.btnPlayAgain)
        btnFire = findViewById(R.id.btnFire)
        btnReload = findViewById(R.id.btnReload)

        glView.renderer.listener = this
        Sfx.init(this)

        btnFire.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    glView.renderer.fireHeld = true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    glView.renderer.fireHeld = false
                }
            }
            true
        }

        btnReload.setOnClickListener {
            glView.renderer.requestReload()
        }

        btnPlayAgain.setOnClickListener {
            startRound()
        }

        // Hide hint after a few seconds
        uiHandler.postDelayed({ txtHint.visibility = View.GONE }, 5000L)

        startRound()
    }

    private fun startRound() {
        resultOverlay.visibility = View.GONE
        glView.resetLook()
        glView.queueEvent {
            glView.renderer.resetRound()
        }
        glView.renderer.fireHeld = false
    }

    override fun onHudUpdate(score: Int, timeLeft: Float, shots: Int, hits: Int, ammo: Int, magSize: Int) {
        uiHandler.post {
            if (isFinishing) return@post
            txtScore.text = "Счёт: $score"
            txtTimer.text = String.format("%.1f c", max(0f, timeLeft))
            val acc = if (shots > 0) (hits * 100f / shots) else 0f
            txtAcc.text = String.format("Точность: %.0f%%", acc)
            txtAmmo.text = "$ammo/$magSize"
            if (ammo <= 0) txtAmmo.setTextColor(0xFFFF5252.toInt()) else txtAmmo.setTextColor(0xFFFF8A65.toInt())
        }
    }

    override fun onRoundOver(score: Int, shots: Int, hits: Int, best: Int) {
        uiHandler.post {
            if (isFinishing) return@post
            glView.renderer.fireHeld = false
            val acc = if (shots > 0) (hits * 100f / shots) else 0f
            txtResultStats.text = String.format(
                "Попадания: %d\nВыстрелы: %d\nТочность: %.1f%%\nСчёт: %d",
                hits, shots, acc, score
            )
            txtResultRecord.text = "Рекорд: $best"
            resultOverlay.visibility = View.VISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
    }

    override fun onPause() {
        super.onPause()
        glView.renderer.fireHeld = false
        glView.onPause()
    }

    override fun onDestroy() {
        glView.renderer.listener = null
        try { Sfx.release() } catch (_: Throwable) {}
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
        }
    }
}
