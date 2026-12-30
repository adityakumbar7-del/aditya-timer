package com.aditya.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var isReceiverRegistered = false

    private val overlaySavedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_OVERLAY_SAVED) return
            val section = (intent.getStringExtra("section") ?: "All").replace("'", "\\'")
            val mode = (intent.getStringExtra("mode") ?: "stopwatch").replace("'", "\\'")
            val ms = intent.getLongExtra("ms", 0L)
            if (ms <= 0L) return

            val js = "window.receiveNativeLog && window.receiveNativeLog('$section', '$mode', $ms);"
            runOnUiThread {
                if (::webView.isInitialized) {
                    webView.evaluateJavascript(js, null)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            addJavascriptInterface(NativeBridge(), "AndroidBridge")
            loadUrl("file:///android_asset/index.html")
        }

        setContentView(webView)
        registerOverlayReceiver()
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) {
            webView.evaluateJavascript(
                "if (typeof renderSummaryAndHistory === 'function') { renderSummaryAndHistory(); }",
                null
            )
        }
    }

    override fun onDestroy() {
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(overlaySavedReceiver)
            } catch (_: Exception) {
            }
            isReceiverRegistered = false
        }
        super.onDestroy()
    }

    private fun registerOverlayReceiver() {
        if (isReceiverRegistered) return
        val filter = IntentFilter(ACTION_OVERLAY_SAVED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(overlaySavedReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(overlaySavedReceiver, filter)
        }
        isReceiverRegistered = true
    }

    inner class NativeBridge {
        @JavascriptInterface
        fun startFloatingTimer(section: String, mode: String) {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                    return@runOnUiThread
                }

                val intent = Intent(this@MainActivity, TimerOverlayService::class.java).apply {
                    putExtra("section", section)
                    putExtra("mode", mode)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            }
        }

        @JavascriptInterface
        fun notifyHistoryUpdated() {
            runOnUiThread {
                webView.evaluateJavascript(
                    "if (typeof renderSummaryAndHistory === 'function') { renderSummaryAndHistory(); }",
                    null
                )
            }
        }
    }

    companion object {
        const val ACTION_OVERLAY_SAVED = "com.aditya.timer.OVERLAY_SAVED"
    }
}
