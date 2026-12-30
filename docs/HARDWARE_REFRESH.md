# 墨浪硬件刷新适配架构

## 目标与边界

墨浪采用不 Root 的方案。基础 APK 不直接访问 `/dev`、`/sys`、驱动 ioctl 或隐藏系统 API，也不发送未经验证的厂商广播。基础版本在没有适配器时只执行普通 Android View 重绘，并明确报告硬件刷新不可用。

Android 墨水屏设备没有统一的第三方应用硬件刷新 API。刷新能力由设备固件、显示驱动和厂商 SDK 决定。因此“尽可能兼容”采用能力探测和可选适配器，而不是假定所有设备都支持相同的调用。

## 适配器接口

基础模块位于 `com.aftd.moink.eink`：

- `EinkDriver`：能力探测与刷新请求。
- `EinkDriverProvider`：可选厂商适配器入口。
- `EinkDriverManager`：发现、探测、调用和安全降级。
- `EinkRefreshCapabilities`：声明设备真实支持的全刷、局刷、快速模式。

适配器可以通过 Java `ServiceLoader` 的 `META-INF/services/com.aftd.moink.eink.EinkDriverProvider` 注册，也可以在合并后的 AndroidManifest.xml 中声明 application metadata：

```xml
<meta-data
    android:name="com.aftd.moink.EINK_DRIVER_PROVIDER"
    android:value="your.vendor.adapter.YourEinkDriverProvider" />
```

可选适配器应作为独立 Android library/AAR 依赖接入，不应让基础 APK 强制依赖单一厂商 SDK。

## 安全规则

1. 不 Root，不申请或执行 su。
2. 只调用厂商公开且允许普通应用使用的 API。
3. 每个适配器必须先探测设备/SDK/固件兼容性。
4. 不支持的模式必须明确返回不支持，不得假报成功。
5. 调用异常或权限拒绝时安全降级，不影响阅读器启动。
6. 只有硬件适配器明确返回成功，刷新引擎才重置“上次全刷”统计。
7. 局部刷新区域坐标必须由适配器明确转换；未验证前不开放局刷能力。

## 新增厂商适配器的验收清单

- SDK 来源、许可证和版本已确认。
- SDK 在普通第三方应用中可调用，不需要系统签名或 Root。
- 真机验证全刷/局刷/快速模式，记录型号、固件和 Android 版本。
- 验证在不兼容设备上不会崩溃或误调用。
- 结果回报真实硬件操作状态。
- 在对应设备真机通过测试后，才将能力标记为可用。

## 当前阶段

本次提交只建立通用接口、适配器发现机制和无硬件接口时的安全降级。基础 APK 不包含未经设备验证的厂商驱动；硬件能力仍取决于后续加入并实测的适配器。
