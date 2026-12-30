package com.aftd.moink.eink

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import java.util.ServiceLoader

/**
 * Loads optional vendor adapters without linking the base app to any vendor SDK.
 * The generic fallback is deliberately NO-OP for hardware operations.
 */
class EinkDriverManager(context: Context) {
    private val appContext = context.applicationContext
    private val driver: EinkDriver
    val capabilities: EinkRefreshCapabilities

    init {
        val candidate = discoverProvider()?.let { provider ->
            try { provider.create(appContext) } catch (_: Throwable) { null }
        }
        val candidateCapabilities = try {
            candidate?.probe(appContext)
        } catch (_: Throwable) {
            null
        }
        if (candidate != null && candidateCapabilities?.hardwareAvailable == true) {
            driver = candidate
            capabilities = candidateCapabilities
        } else {
            driver = SoftwareOnlyDriver()
            capabilities = driver.probe(appContext).copy(
                details = "Android ${Build.VERSION.RELEASE}；未发现可用的公开厂商刷新适配器。仅能使用应用层重绘。"
            )
        }
    }

    private fun discoverProvider(): EinkDriverProvider? {
        // Preferred mechanism: optional AAR/JAR contributes META-INF/services entry.
        try {
            val iterator = ServiceLoader.load(EinkDriverProvider::class.java, appContext.classLoader).iterator()
            while (iterator.hasNext()) {
                val provider = try { iterator.next() } catch (_: Throwable) { continue }
                try {
                    val driver = provider.create(appContext) ?: continue
                    if (driver.probe(appContext).hardwareAvailable) return provider
                } catch (_: Throwable) {
                    // A broken or incompatible optional adapter must not prevent app startup.
                }
            }
        } catch (_: Throwable) {
            // Continue to manifest-based discovery.
        }

        // Optional adapter AARs may declare this metadata in their merged manifest.
        return try {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                appContext.packageManager.getApplicationInfo(
                    appContext.packageName,
                    PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getApplicationInfo(appContext.packageName, PackageManager.GET_META_DATA)
            }
            val className = info.metaData?.getString(META_DATA_PROVIDER_CLASS) ?: return null
            val clazz = Class.forName(className)
            clazz.getDeclaredConstructor().newInstance() as? EinkDriverProvider
        } catch (_: Throwable) {
            null
        }
    }

    fun request(activity: Activity, view: View?, request: EinkRefreshRequest): EinkRefreshResult {
        if (!capabilities.hardwareAvailable) {
            return EinkRefreshResult(
                success = false,
                hardwareOperation = false,
                message = capabilities.details
            )
        }
        return try {
            driver.refresh(activity, view, request)
        } catch (security: SecurityException) {
            EinkRefreshResult(false, true, "系统拒绝刷新请求：${security.message ?: "权限不足"}")
        } catch (error: Throwable) {
            EinkRefreshResult(false, true, "厂商刷新接口调用失败：${error.message ?: error.javaClass.simpleName}")
        }
    }

    private class SoftwareOnlyDriver : EinkDriver {
        override fun probe(context: Context) = EinkRefreshCapabilities(
            hardwareAvailable = false,
            providerName = "通用 Android（软件模式）",
            details = "当前设备没有可用的普通应用级硬件刷新接口"
        )

        override fun refresh(activity: Activity, view: View?, request: EinkRefreshRequest) =
            EinkRefreshResult(false, false, "不支持硬件刷新；没有执行底层操作")
    }

    companion object {
        const val META_DATA_PROVIDER_CLASS = "com.aftd.moink.EINK_DRIVER_PROVIDER"
    }
}
