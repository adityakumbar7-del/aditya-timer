package com.aditya.timer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvHistory: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }

        val sections = listOf("Reasoning", "Maths", "English", "GA", "Mocks")
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, sections)
        }

        val btnStart = Button(this).apply { text = "Start Floating Timer" }
        val btnRefresh = Button(this).apply { text = "Refresh History" }
        tvHistory = TextView(this).apply {
            textSize = 14f
            setPadding(0, 32, 0, 0)
        }

        btnStart.setOnClickListener {
            if (!canDrawOverlays()) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } else {
                val sec = spinner.selectedItem.toString()
                val svc = Intent(this, TimerOverlayService::class.java).apply {
                    putExtra("section", sec)
                }
                ContextCompat.startForegroundService(this, svc)
            }
        }

        btnRefresh.setOnClickListener { loadHistory() }

        root.addView(spinner)
        root.addView(btnStart)
        root.addView(btnRefresh)
        root.addView(tvHistory)
        setContentView(root)

        loadHistory()
    }

    override fun onResume() {
        super.onResume()
        loadHistory()
    }

    private fun canDrawOverlays(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }
    }

    private fun loadHistory() {
        val prefs = getSharedPreferences("timer_logs", Context.MODE_PRIVATE)
        val hist = prefs.getString("history", "No saved sessions yet.")
        tvHistory.text = hist
    }
}
