package com.aftd.moink

import android.app.AlertDialog
import android.content.Context
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

object RefreshSettingsDialog {
    fun show(context: Context, engine: RefreshEngine, onRedraw: () -> Unit, onHardwareFullRefresh: (() -> String)? = null) {
        val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 12, 28, 8) }
        fun caption(text: String) {
            panel.addView(TextView(context).apply { this.text = text; textSize = 14f; setPadding(0, 12, 0, 5) })
        }
        fun spinner(items: List<String>, selected: Int): Spinner {
            val view = Spinner(context)
            view.adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, items)
            view.setSelection(selected)
            panel.addView(view, ViewGroup.LayoutParams(-1, -2))
            return view
        }
        caption("刷新质量模式")
        val qualities = RefreshEngine.Quality.values()
        val qualitySpinner = spinner(qualities.map { it.label }, qualities.indexOf(engine.quality))
        caption("刷新类型")
        val types = RefreshEngine.RefreshType.values()
        val typeSpinner = spinner(types.map { it.label }, types.indexOf(engine.refreshType))
        caption("自动刷新策略")
        val strategies = RefreshEngine.Strategy.values()
        val strategySpinner = spinner(strategies.map { it.label }, strategies.indexOf(engine.strategy))
        caption("全屏刷新页数阈值")
        val intervalLabel = TextView(context)
        val intervalSeek = SeekBar(context).apply { max = 49; progress = engine.interval - 1 }
        fun updateInterval() { intervalLabel.text = "每 ${intervalSeek.progress + 1} 页作为全刷判断阈值" }
        intervalSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = updateInterval()
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        updateInterval(); panel.addView(intervalLabel); panel.addView(intervalSeek, ViewGroup.LayoutParams(-1, -2))
        caption("最长连续阅读时间")
        val timeLabel = TextView(context)
        val timeSeek = SeekBar(context).apply { max = 59; progress = engine.timeMinutes - 1 }
        fun updateTime() { timeLabel.text = "每 ${timeSeek.progress + 1} 分钟检查一次" }
        timeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = updateTime()
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        updateTime(); panel.addView(timeLabel); panel.addView(timeSeek, ViewGroup.LayoutParams(-1, -2))
        val auto = CheckBox(context).apply { text = "启用智能自动刷新建议"; isChecked = engine.autoRefresh }
        panel.addView(auto)
        caption("设备识别")
        panel.addView(TextView(context).apply {
            val caps = engine.hardwareCapabilities
            text = "${engine.deviceProfile.label}\n厂商：${engine.deviceProfile.vendor}\n型号：${engine.deviceProfile.model}\n${engine.deviceProfile.note}\n\n硬件适配器：${caps.providerName}\n硬件刷新：${if (caps.hardwareAvailable) "可用" else "不可用"}\n全刷：${caps.supportsFullRefresh}；局刷：${caps.supportsPartialRefresh}\n${caps.details}\n\n${engine.stats()}"
            textSize = 12f
        })
        AlertDialog.Builder(context).setTitle("墨浪 · 专业刷新控制").setView(panel)
            .setNeutralButton("手动清除/刷新") { _, _ ->
                onRedraw()
                val message = onHardwareFullRefresh?.invoke() ?: engine.manualFullRefreshCapability()
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                engine.quality = qualities[qualitySpinner.selectedItemPosition]
                engine.refreshType = types[typeSpinner.selectedItemPosition]
                engine.strategy = strategies[strategySpinner.selectedItemPosition]
                engine.interval = intervalSeek.progress + 1
                engine.timeMinutes = timeSeek.progress + 1
                engine.autoRefresh = auto.isChecked
                Toast.makeText(context, "刷新策略已保存", Toast.LENGTH_SHORT).show()
            }.show()
    }
}
