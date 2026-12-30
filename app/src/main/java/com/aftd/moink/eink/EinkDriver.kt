package com.aftd.moink.eink

import android.app.Activity
import android.content.Context
import android.graphics.Rect
import android.view.View

/** Hardware refresh modes are hints; each vendor adapter maps only supported modes. */
enum class EinkRefreshMode { FAST, NORMAL, HIGH_QUALITY, FULL }

data class EinkRefreshCapabilities(
    val hardwareAvailable: Boolean,
    val supportsFullRefresh: Boolean = false,
    val supportsPartialRefresh: Boolean = false,
    val supportsFastMode: Boolean = false,
    val providerName: String = "通用 Android",
    val details: String = "未发现可访问的厂商墨水屏刷新接口"
)

data class EinkRefreshRequest(
    val mode: EinkRefreshMode,
    /** Optional view-local rectangle. Adapters must document coordinate expectations. */
    val region: Rect? = null
)

data class EinkRefreshResult(
    val success: Boolean,
    val hardwareOperation: Boolean,
    val message: String
)

/**
 * Implement this interface in an optional vendor adapter.
 * Implementations must use documented/public app-accessible APIs and must never require root.
 */
interface EinkDriver {
    fun probe(context: Context): EinkRefreshCapabilities
    fun refresh(activity: Activity, view: View?, request: EinkRefreshRequest): EinkRefreshResult
}

/** Entry point implemented by optional vendor adapter libraries. */
interface EinkDriverProvider {
    fun create(context: Context): EinkDriver?
}
