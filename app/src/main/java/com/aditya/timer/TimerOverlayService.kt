package com.aditya.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.core.app.NotificationCompat

class TimerOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var params: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var elapsedSec = 0L
    private var section = "Reasoning"

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (running) {
                elapsedSec++
                updateTimerText()
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        overlayView = LayoutInflater.from(this).inflate(R.layout.overlay_timer, null)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 180
        }

        val tvSection = overlayView.findViewById<TextView>(R.id.tvSection)
        val btnToggle = overlayView.findViewById<Button>(R.id.btnToggle)
        val btnSaveReset = overlayView.findViewById<Button>(R.id.btnSaveReset)
        val btnClose = overlayView.findViewById<Button>(R.id.btnClose)

        tvSection.text = section

        btnToggle.setOnClickListener {
            running = !running
            btnToggle.text = if (running) "⏸" else "▶"
        }

        btnSaveReset.setOnClickListener {
            running = false
            btnToggle.text = "▶"
            saveLog(section, elapsedSec)
            elapsedSec = 0L
            updateTimerText()
        }

        btnClose.setOnClickListener {
            stopSelf()
        }

        setupDrag(overlayView)
        windowManager.addView(overlayView, params)
        handler.post(tickRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra("section")?.let {
            section = it
            overlayView.findViewById<TextView>(R.id.tvSection)?.text = section
        }
        return START_STICKY
    }

    private fun setupDrag(view: View) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX - (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(view, params)
                    true
                }
                else -> false
            }
        }
    }

    private fun updateTimerText() {
        val h = elapsedSec / 3600
        val m = (elapsedSec % 3600) / 60
        val s = elapsedSec % 60
        overlayView.findViewById<TextView>(R.id.tvTimer)?.text =
            String.format("%02d:%02d:%02d", h, m, s)
    }

    private fun saveLog(secName: String, seconds: Long) {
        if (seconds <= 0L) return
        val prefs = getSharedPreferences("timer_logs", Context.MODE_PRIVATE)
        val old = prefs.getString("history", "") ?: ""
        val entry = "$secName: ${seconds}s"
        val updated = if (old.isEmpty()) entry else "$entry\n$old"
        prefs.edit().putString("history", updated).apply()
    }

    private fun startForegroundNotification() {
        val channelId = "timer_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Timer Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Timer Overlay Active")
            .setContentText("Floating study timer running")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .build()

        startForeground(101, notification)
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(tickRunnable)
        if (::overlayView.isInitialized) {
            try {
                windowManager.removeView(overlayView)
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
