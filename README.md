# CLbox Gen 2.2 · 2.2.0
用于 Android 6.0/API 23 及以上已 Root 的小天才 Z7–Z10 的独立工具箱工程。包名 `cn.clbox.toolbox`，版本码 220。

**交付类型是待真机验收的候选源码，而不是已认证量产版本。** 本次环境没有 Android SDK/Gradle 或 Z7–Z10 真机，未生成 APK。GitHub Actions 已配置编译、单元测试、APK 签名校验和产物下载。请先按 [手机打包说明](docs/GITHUB_MOBILE_BUILD.md) 获取 APK。

## 功能
- 29 个页面；四个主分页；上下弹性、左右切换、边缘回弹、退出确认。系统固件接管的全局手势仍可能无法拦截。
- 104 个来自所提供 IUT/Luna APK 的去重链接目录；搜索、收藏、复制、打开、分享。
- 文字、图片、视频、本地音频、文件、音乐链接、第三方独立 APK 分享；扫描公开 ACTION_SEND 入口，可选择目标或手动复制打开。
- 积分说明与手动微聊红包辅助；真正积分转移由平台界面确认。
- Root 授权、DPI/分辨率备份和恢复、旋转、自检、触摸/震动/传感器、第三方应用管理。
- 省电界面亮度与动画控制、网络诊断、存储管理、Wi-Fi ADB（受授权状态限制）、Activity 检查、限时 PCAP（需设备自带 tcpdump/timeout）。
- AES-GCM、Base64、URL 编解码、SHA-256、JSON 格式化及本机加密往返自检。
- 可选固定 PKCS12 签名；使用同一签名可覆盖安装后续版本。

## 使用条件
普通功能不强制 Root；涉及系统维护须由 Root 管理器授权。定制固件可能没有系统文件选择器、设置页或公开分享目标。内置链接不等于得到平台白名单认证，不保证当前网页有效。官方分享 SDK 仍需官方 AAR 和分配给 CLbox 的 AppKey；反射适配未经过 SDK/真机验证。没有二者时采用标准系统分享，不保证微聊/好友圈固件支持。积分转移、专用音乐卡片、授权绕过、检测规避及私有消息接口未实现。PCAP 工具不能解密 HTTPS。

## 构建
- 手机：详见 docs/GITHUB_MOBILE_BUILD.md。
- Android Studio：打开包含 settings.gradle.kts 的工程目录，使用 JDK 17、Gradle 8.9、Android SDK 35；执行 `gradle :app:testDebugUnitTest :app:assembleDebug`。
- 当前工程没有 Gradle wrapper 二进制文件；CI 负责准备固定 Gradle 版本。Android Studio 可选择本地 Gradle 8.9 分发版。
- 设备验收见 docs/DEVICE_TEST_PLAN.md；实际验证状态见 docs/BUILD_STATUS.md。
