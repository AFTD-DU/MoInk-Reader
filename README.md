# 墨韵翻页 MoInk Reader

Android 墨水屏阅读器开发预览，面向运行 Android 系统的墨水屏设备。

## 第一阶段格式支持

- EPUB：读取 EPUB 容器、OPF manifest/spine、章节 XHTML 正文。
- PDF：使用 Android 原生 PdfRenderer 逐页渲染，保留原始版式。
- TXT：尝试 UTF-8、UTF-16、GB18030 解码，提供基础分页预览。
- 仅面向合法无 DRM 文件，不破解或绕过数字版权保护。

## 当前限制

0.1.0 是开发预览，不是成熟的全功能阅读器。EPUB 尚未完整实现 CSS、图片、脚注和复杂排版；TXT 为基础字符分页；PDF 依赖系统 PdfRenderer。书架、书签、进度记忆、翻页动画及设备专用刷新适配仍需开发和实机验证。

普通 Android 应用不能任意替换第三方阅读器内部动画。悬浮窗和无障碍服务也不代表可以接管第三方应用的内部渲染。

## 构建

安装 JDK 17 与 Android SDK 35，在 Android Studio 打开项目，或运行 gradle assembleDebug。GitHub Actions 会构建 Debug APK 并上传为 Artifact。

MIT License，见 LICENSE。
