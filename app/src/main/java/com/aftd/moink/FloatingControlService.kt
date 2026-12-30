package com.aftd.moink

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout

/** Floating page-turn pad. Gestures are routed to the enabled accessibility service. */
class FloatingControlService : Service() {
    private var windowManager: WindowManager? = null
    private var panel: LinearLayout? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(5, 5, 5, 5)
            setBackgroundColor(0xFFE0E0E0.toInt())
            addView(control("‹") { sendTurn(-1) })
            addView(control("›") { sendTurn(1) })
            addView(control("×") { stopSelf() })
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 18; y = 180 }
        try {
            windowManager?.addView(view, params)
            panel = view
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun control(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 18f
            minWidth = 42
            setTextColor(Color.BLACK)
            setOnClickListener { action() }
        }

    private fun sendTurn(direction: Int) {
        sendBroadcast(Intent(ReaderAccessibilityService.ACTION_TURN).setPackage(packageName)
            .putExtra(ReaderAccessibilityService.EXTRA_DIRECTION, direction))
    }

    override fun onDestroy() {
        panel?.let { try { windowManager?.removeView(it) } catch (_: Exception) {} }
        panel = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
