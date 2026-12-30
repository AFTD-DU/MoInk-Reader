package com.aftd.moink

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/**
 * Converts the floating pad's previous/next commands into horizontal swipes.
 * It does not inspect, read, or transmit other apps' window contents.
 */
class ReaderAccessibilityService : AccessibilityService() {
    private val turnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val direction = intent?.getIntExtra(EXTRA_DIRECTION, 1) ?: 1
            dispatchPageSwipe(direction)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val filter = IntentFilter(ACTION_TURN)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(turnReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(turnReceiver, filter)
    }

    private fun dispatchPageSwipe(direction: Int) {
        if (Build.VERSION.SDK_INT < 24) {
            Toast.makeText(this, "当前 Android 版本不支持手势翻页", Toast.LENGTH_SHORT).show()
            return
        }
        val width = resources.displayMetrics.widthPixels.toFloat()
        val height = resources.displayMetrics.heightPixels.toFloat()
        val y = height * 0.52f
        val startX = if (direction > 0) width * 0.82f else width * 0.18f
        val endX = if (direction > 0) width * 0.18f else width * 0.82f
        val path = Path().apply { moveTo(startX, y); lineTo(endX, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 180))
            .build()
        dispatchGesture(gesture, null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        try { unregisterReceiver(turnReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        const val ACTION_TURN = "com.aftd.moink.action.TURN_PAGE"
        const val EXTRA_DIRECTION = "direction"
    }
}
