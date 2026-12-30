package com.aftd.moink

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/** Minimal accessibility entry point. No window text is retrieved or transmitted. */
class ReaderAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}
