package com.aftd.moink

import android.content.Context
import android.os.Build
import android.view.View

/** Schedules app redraws and tracks likely e-ink ghosting. A View redraw is not a hardware panel refresh. */
class RefreshEngine(context: Context) {
    private val prefs = context.getSharedPreferences("moink_refresh", Context.MODE_PRIVATE)
    private var pagesSinceFull = prefs.getInt("pages_since_full", 0)
    private var lastFullAt = prefs.getLong("last_full_at", System.currentTimeMillis())

    enum class Quality(val label: String, val defaultInterval: Int) {
        FAST("极速", 18), BALANCED("均衡", 10), HD("高清", 5), POWER("省电", 24)
    }
    enum class RefreshType(val label: String) { PARTIAL("仅局部刷新"), FULL("仅全屏刷新"), MIXED("局部 + 定期全屏") }
    enum class Strategy(val label: String) { SMART("智能综合策略"), COUNT("按翻页次数"), TIME("按阅读时间"), MANUAL("仅手动") }
    data class DeviceProfile(val label: String, val vendor: String, val model: String, val note: String)
    data class Decision(val redraw: Boolean, val recommendFull: Boolean, val reason: String, val pageCount: Int)

    var quality: Quality
        get() = Quality.values().firstOrNull { it.name == prefs.getString("quality", "BALANCED") } ?: Quality.BALANCED
        set(value) { prefs.edit().putString("quality", value.name).apply() }
    var refreshType: RefreshType
        get() = RefreshType.values().firstOrNull { it.name == prefs.getString("type", "MIXED") } ?: RefreshType.MIXED
        set(value) { prefs.edit().putString("type", value.name).apply() }
    var strategy: Strategy
        get() = Strategy.values().firstOrNull { it.name == prefs.getString("strategy", "SMART") } ?: Strategy.SMART
        set(value) { prefs.edit().putString("strategy", value.name).apply() }
    var interval: Int
        get() = prefs.getInt("interval", quality.defaultInterval).coerceIn(1, 100)
        set(value) { prefs.edit().putInt("interval", value.coerceIn(1, 100)).apply() }
    var timeMinutes: Int
        get() = prefs.getInt("time_minutes", 15).coerceIn(1, 180)
        set(value) { prefs.edit().putInt("time_minutes", value.coerceIn(1, 180)).apply() }
    var autoRefresh: Boolean
        get() = prefs.getBoolean("auto", true)
        set(value) { prefs.edit().putBoolean("auto", value).apply() }

    val deviceProfile: DeviceProfile
        get() {
            val maker = Build.MANUFACTURER.orEmpty()
            val brand = Build.BRAND.orEmpty()
            val model = Build.MODEL.orEmpty()
            val all = "$maker $brand $model".lowercase()
            return when {
                "onyx" in all || "boox" in all -> DeviceProfile("文石设备", maker, model, "已识别文石；当前未接入可验证的厂商刷新 SDK")
                "ireader" in all || "掌阅" in all -> DeviceProfile("掌阅设备", maker, model, "已识别掌阅；使用通用 Android 绘制策略")
                else -> DeviceProfile("通用 Android 墨水屏", maker, model, "未识别专有刷新接口，使用通用兼容策略")
            }
        }

    @Synchronized
    fun onPageTurn(now: Long = System.currentTimeMillis()): Decision {
        pagesSinceFull++
        val elapsed = (now - lastFullAt).coerceAtLeast(0L)
        val intervalDue = pagesSinceFull >= interval
        val timeDue = elapsed >= timeMinutes * 60_000L
        val due = when (strategy) {
            Strategy.MANUAL -> false
            Strategy.COUNT -> intervalDue
            Strategy.TIME -> timeDue
            Strategy.SMART -> intervalDue || timeDue
        }
        val recommend = autoRefresh && refreshType != RefreshType.PARTIAL && due
        prefs.edit().putInt("pages_since_full", pagesSinceFull).apply()
        val reason = when {
            recommend && intervalDue && timeDue -> "翻页次数与阅读时间均达到阈值"
            recommend && intervalDue -> "已连续翻页 $pagesSinceFull 页"
            recommend -> "距离上次确认全刷已超过 $timeMinutes 分钟"
            else -> "常规页面更新"
        }
        return Decision(true, recommend, reason, pagesSinceFull)
    }

    @Synchronized
    fun markHardwareFullRefreshSucceeded(now: Long = System.currentTimeMillis()) {
        pagesSinceFull = 0
        lastFullAt = now
        prefs.edit().putInt("pages_since_full", 0).putLong("last_full_at", now).apply()
    }

    fun requestSoftwareRedraw(view: View) { view.postInvalidateOnAnimation() }

    fun manualFullRefreshCapability(): String =
        "当前设备：${deviceProfile.label}（${deviceProfile.model}）。普通 Android 应用只能请求 View 重绘，不能保证墨水屏面板执行全屏硬件刷新。当前工程尚未集成文石/掌阅厂商 SDK，因此不会伪报全刷成功。"

    fun stats(): String = "自上次确认全刷后翻页：${pagesSinceFull} 页；全刷阈值：${interval} 页；阅读时间阈值：${timeMinutes} 分钟"
}
