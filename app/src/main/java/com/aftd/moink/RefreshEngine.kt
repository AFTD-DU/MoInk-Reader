package com.aftd.moink

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.View
import com.aftd.moink.eink.EinkDriverManager
import com.aftd.moink.eink.EinkRefreshMode
import com.aftd.moink.eink.EinkRefreshRequest
import com.aftd.moink.eink.EinkRefreshResult

/** Schedules app redraws and tracks likely e-ink ghosting. A View redraw is not a hardware panel refresh. */
class RefreshEngine(context: Context) {
    private val prefs = context.getSharedPreferences("moink_refresh", Context.MODE_PRIVATE)
    private val einkDrivers = EinkDriverManager(context)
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

    val hardwareCapabilities get() = einkDrivers.capabilities

    fun requestHardwareFullRefresh(activity: Activity, view: View?): EinkRefreshResult {
        val result = einkDrivers.request(activity, view, EinkRefreshRequest(EinkRefreshMode.FULL))
        if (result.success && result.hardwareOperation) markHardwareFullRefreshSucceeded()
        return result
    }

    val deviceProfile: DeviceProfile
        get() {
            val maker = Build.MANUFACTURER.orEmpty()
            val brand = Build.BRAND.orEmpty()
            val model = Build.MODEL.orEmpty()
            val all = "$maker $brand $model".lowercase()
            return when {
                "ireader" in all || "掌阅" in all -> DeviceProfile("掌阅设备", maker, model, "已识别设备品牌；硬件刷新能力以适配器探测结果为准")
                else -> DeviceProfile("通用 Android 墨水屏", maker, model, "使用通用设备信息；硬件刷新能力以适配器探测结果为准")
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

    fun manualFullRefreshCapability(): String {
        val caps = hardwareCapabilities
        return "当前设备：${deviceProfile.label}（${deviceProfile.model}）。适配器：${caps.providerName}。全刷支持：${caps.supportsFullRefresh}；局刷支持：${caps.supportsPartialRefresh}。\n${caps.details}"
    }

    fun stats(): String = "自上次确认全刷后翻页：${pagesSinceFull} 页；全刷阈值：${interval} 页；阅读时间阈值：${timeMinutes} 分钟"
}
