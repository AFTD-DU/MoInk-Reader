package com.aftd.moink

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.DisplayMetrics
import android.view.View\nimport android.view.WindowManager\nimport android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/**
 * Privacy-conscious device report for e-ink compatibility work.
 * Uses public Android APIs only; no root, shell, hidden APIs or network access.
 */
object DeviceDiagnostics {
    fun buildReport(context: Context, engine: RefreshEngine): String {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        context.windowManager.defaultDisplay.getRealMetrics(metrics)

        val features = try {
            context.packageManager.systemAvailableFeatures
                .mapNotNull { it.name }
                .distinct()
                .sorted()
        } catch (_: Exception) {
            emptyList()
        }
        val einkFeatures = features.filter {
            val value = it.lowercase(Locale.ROOT)
            value.contains("eink") || value.contains("e-paper") ||
                value.contains("epaper") || value.contains("electronic_paper")
        }
        val caps = engine.hardwareCapabilities
        val abis = Build.SUPPORTED_ABIS?.joinToString(", ").orEmpty().ifBlank { "未知" }
        val density = String.format(Locale.US, "%.2f", metrics.density)
        val refreshRate = try {
            @Suppress("DEPRECATION")
            context.windowManager.defaultDisplay.refreshRate
        } catch (_: Exception) { 0f }

        return buildString {
            appendLine("墨浪 · Android 墨水屏设备诊断报告")
            appendLine("报告用途：用于判断公开硬件刷新接口的适配可能性")
            appendLine()
            appendLine("[设备信息]")
            appendLine("厂商：${Build.MANUFACTURER.orEmpty().ifBlank { "未知" }}")
            appendLine("品牌：${Build.BRAND.orEmpty().ifBlank { "未知" }}")
            appendLine("型号：${Build.MODEL.orEmpty().ifBlank { "未知" }}")
            appendLine("产品：${Build.PRODUCT.orEmpty().ifBlank { "未知" }}")
            appendLine("设备代号：${Build.DEVICE.orEmpty().ifBlank { "未知" }}")
            appendLine("主板：${Build.BOARD.orEmpty().ifBlank { "未知" }}")
            appendLine("硬件平台：${Build.HARDWARE.orEmpty().ifBlank { "未知" }}")
            appendLine("CPU ABI：$abis")
            appendLine()
            appendLine("[Android 系统]")
            appendLine("Android 版本：${Build.VERSION.RELEASE.orEmpty().ifBlank { "未知" }}")
            appendLine("API Level：${Build.VERSION.SDK_INT}")
            appendLine("安全补丁：${Build.VERSION.SECURITY_PATCH.orEmpty().ifBlank { "未知" }}")
            appendLine("Build ID：${Build.DISPLAY.orEmpty().ifBlank { "未知" }}")
            appendLine()
            appendLine("[屏幕信息]")
            appendLine("分辨率：${metrics.widthPixels} × ${metrics.heightPixels}")
            appendLine("屏幕密度：$density")
            appendLine("系统报告刷新率：${String.format(Locale.US, "%.1f", refreshRate)} Hz")
            appendLine("注意：系统刷新率不代表墨水屏面板的实际刷新速度。")
            appendLine()
            appendLine("[墨水屏与硬件接口]")
            appendLine("系统公开特征标记：${if (einkFeatures.isEmpty()) "未发现标准墨水屏特征标记（Android 没有统一标记）" else einkFeatures.joinToString(", ")}")
            appendLine("适配器：${caps.providerName}")
            appendLine("硬件接口可用：${caps.hardwareAvailable}")
            appendLine("硬件全刷：${caps.supportsFullRefresh}")
            appendLine("硬件局刷：${caps.supportsPartialRefresh}")
            appendLine("快速刷新模式：${caps.supportsFastMode}")
            appendLine("探测结果：${caps.details}")
            appendLine()
            appendLine("[隐私与检测边界]")
            appendLine("本报告不包含账号、安装应用清单、文件内容、精确位置、IMEI、序列号或完整设备指纹。")
            appendLine("仅使用 Android 公共 API 读取设备/系统/屏幕基本信息和墨浪自身适配器探测结果。")
            appendLine("没有 Root、没有执行 Shell 命令、没有访问 /dev 或 /sys、没有联网。")
            appendLine()
            appendLine("请将完整报告发回开发者，用于选择下一步设备适配方案。")
        }
    }

    fun show(context: Context, engine: RefreshEngine) {
        val report = buildReport(context, engine)
        val text = TextView(context).apply {
            this.text = report
            textSize = 13f
            setTextIsSelectable(true)
            setPadding(24, 16, 24, 16)
        }
        val scroll = ScrollView(context).apply {
            addView(text, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        AlertDialog.Builder(context)
            .setTitle("设备兼容性诊断")
            .setView(scroll)
            .setNeutralButton("复制报告") { _, _ ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("墨浪设备诊断报告", report))
                Toast.makeText(context, "诊断报告已复制，可以粘贴发送", Toast.LENGTH_LONG).show()
            }
            .setPositiveButton("分享报告") { _, _ ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "墨浪设备兼容性诊断报告")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                context.startActivity(Intent.createChooser(intent, "分享设备诊断报告"))
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private object ViewGroupLayoutParams {
        const val MATCH_PARENT = -1
        const val WRAP_CONTENT = -2
    }
}
