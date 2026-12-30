package com.aditya.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import java.util.Locale

class TimerOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var params: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var elapsedMs = 0L
    private var lastTickRealtime = 0L
    private var section = "Reasoning"
    private var mode = "stopwatch"

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (running) {
                val now = SystemClock.elapsedRealtime()
                val delta = (now - lastTickRealtime).coerceAtLeast(0L)
                lastTickRealtime = now
                elapsedMs += delta
                updateTimerText()
            }
            handler.postDelayed(this, 40L)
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
        val btnToggle = overlayView.findViewById<View>(R.id.btnToggle)
        val btnReset = overlayView.findViewById<View>(
            resources.getIdentifier("btnSaveReset", "id", packageName).let {
                if (it != 0) it else R.id.btnReset
            }
        )
        val btnClose = overlayView.findViewById<View>(R.id.btnClose)

        overlayView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 48f
            setColor(Color.parseColor("#0B101B"))
            setStroke(3, Color.parseColor("#58A6FF"))
        }

        stylePillBtn(btnToggle, "#162A3A")
        stylePillBtn(btnReset, "#2E2712")
        stylePillBtn(btnClose, "#34181E")

        tvSection?.text = section
        updateTimerText()

        btnToggle?.setOnClickListener {
            if (!running) {
                running = true
                lastTickRealtime = SystemClock.elapsedRealtime()
                if (btnToggle is TextView) btnToggle.text = "⏸"
            } else {
                val now = SystemClock.elapsedRealtime()
                elapsedMs += (now - lastTickRealtime).coerceAtLeast(0L)
                running = false
                if (btnToggle is TextView) btnToggle.text = "▶"
                updateTimerText()
            }
        }

        btnReset?.setOnClickListener {
            if (running) {
                val now = SystemClock.elapsedRealtime()
                elapsedMs += (now - lastTickRealtime).coerceAtLeast(0L)
                running = false
            }
            if (btnToggle is TextView) btnToggle.text = "▶"

            val msToSave = elapsedMs
            if (msToSave > 0L) {
                saveLog(section, mode, msToSave)
                sendBroadcast(Intent(MainActivity.ACTION_OVERLAY_SAVED).apply {
                    setPackage(packageName)
                    putExtra("section", section)
                    putExtra("mode", mode)
                    putExtra("ms", msToSave)
                })
            }

            elapsedMs = 0L
            updateTimerText()
        }

        btnClose?.setOnClickListener {
            stopSelf()
        }

        setupDrag(overlayView)
        windowManager.addView(overlayView, params)
        handler.post(tickRunnable)
    }

    private fun stylePillBtn(v: View?, bgHex: String) {
        v?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24f
            setColor(Color.parseColor(bgHex))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra("section")?.let {
            if (it.isNotBlank()) {
                section = it
                overlayView.findViewById<TextView>(R.id.tvSection)?.text = section
            }
        }
        intent?.getStringExtra("mode")?.let {
            if (it.isNotBlank()) {
                mode = it
            }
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
                    params.x = (initialX - (event.rawX - initialTouchX).toInt()).coerceAtLeast(0)
                    params.y = (initialY + (event.rawY - initialTouchY).toInt()).coerceAtLeast(0)
                    windowManager.updateViewLayout(view, params)
                    true
                }
                else -> false
            }
        }
    }

    private fun formatMmSsCs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        val cs = (safe % 1000L) / 10L
        return String.format(Locale.getDefault(), "%02d:%02d:%02d", mins, secs, cs)
    }

    private fun updateTimerText() {
        val formatted = formatMmSsCs(elapsedMs)
        val tv = overlayView.findViewById<TextView>(
            resources.getIdentifier("tvTimer", "id", packageName).let {
                if (it != 0) it else R.id.tvTime
            }
        )
        tv?.text = formatted
    }

    private fun saveLog(secName: String, logMode: String, ms: Long) {
        if (ms <= 0L) return
        val prefs = getSharedPreferences("timer_logs", Context.MODE_PRIVATE)
        val old = prefs.getString("history", "") ?: ""
        val entry = "$secName ($logMode): ${formatMmSsCs(ms)}"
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
