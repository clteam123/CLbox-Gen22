# CLbox 2.2.0 验证状态
- 上一版源码已解包；2.2.0 修改真实 Kotlin、Gradle、CI 源码。
- Python 源码预检：通过。29 个 Screen 均有标题分支和页面渲染分支；104 条去重链接，JSON 与 XML 结构通过检查。
- GitHub Actions：已配置单元测试、Gradle Debug 编译、签名验证、SHA256、可选固定 Release 签名。**未在本环境实际执行。**
- Android SDK / Gradle / adb / Z7–Z10 真机：本环境未提供。未完成 Android 编译、APK 安装、机型适配和官方 SDK 回调测试；**没有生成 APK**。
- IUT / Luna 的真机测试不能代替 CLbox 的独立验证。
- 未获取官方 AAR 或 AppKey；目前标准分享入口按固件动态检测。平台发送结果只能由用户在目标应用验证。
- 新增本机自检可检查 AES-GCM 往返与错误密码拒绝；需安装后运行。
