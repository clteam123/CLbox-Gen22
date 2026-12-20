# CLbox Gen 2 — 功能说明

## 新增高级工具

### 省电模式
- 显示 Android 系统省电状态。
- CLbox 本地低功耗模式：跳过装饰性页面转场，减少 UI 动画。
- 提供系统电池省电设置和电池优化设置入口。
- 不修改 CPU 频率、温控策略或其它应用的后台权限。

### Wi-Fi ADB
- Root 只读读取 ADB 状态、TCP 调试端口和 WLAN IPv4 信息。
- Android 11+ 打开系统无线调试设置，使用系统配对码/配对端口流程。
- Android 10 及以下可在用户确认后临时设置 `service.adb.tcp.port=5555` 并重启 adbd；提供关闭操作。
- 使用可信 Wi-Fi，调试完成立即关闭。没有开放端口扫描、口令爆破或绕过 ADB 授权功能。

### Activity 管理器
- 读取当前前台 Activity（需要 Root）。
- 显示本应用可见的 task 信息。
- 提供跳转到应用管理器入口。
- 不提供强杀系统进程、停止其它用户应用或绕过 Android 任务权限的功能。

### 抓包工具
- 需要设备已有 `tcpdump` 和 `timeout`，并取得 Root。
- 一次最多抓 20 秒，snaplen 96 字节，预设过滤器：TCP、DNS、HTTP、全部 IP。
- 输出 PCAP 到应用专属 external files 目录，可通过 FileProvider 分享。
- 抓包前有确认提示。数据包仍可能包含敏感 IP、域名或部分未加密数据。
- 不安装中间人 CA，不解密 TLS/HTTPS，不抓取其它设备流量。

### HTTP 数据工具
- AES-256-GCM 加密/解密用户输入的文本或 HTTP Body。
- 密钥使用 PBKDF2-HMAC-SHA256（120,000 轮）派生；每次加密使用随机 salt 和 nonce。
- 支持 URL 编码/解码、Base64 编码/解码。
- 所有变换本地完成，不上传输入内容。
- 这不是 HTTPS/TLS 流量解密器，不读取其它 App 的密钥。

## 官方分享 SDK

- `ShareBridge` 在存在官方 SDK AAR 且配置官方签发的 AppKey 时，优先尝试调用官方公开的 `ShareMessageManager.sendRequestToXTC(Request, appKey)`。
- 当前反射桥仅覆盖官方公开文档示例中的文字 `XTCTextObject` 和图片 `XTCImageObject`。
- 链接作为文字内容分享。
- 文件、视频和音乐暂时回退 Android 系统分享；官方公开文档没有给出这些附件类型的完整第三方调用流程。虽然用户上传的好友圈 APK 中可见 `XTCMusicObject` / `XTCWebObject` 类标识，但仅有类名不足以确认第三方调用契约。
- 官方 SDK AAR 和 AppKey 不包含在本源码包中；必须向小天才官方对接人员申请。
- 没有 AppKey / AAR 时，功能会明确回退到 Android 分享面板。
- 不使用 LSPosed/Xposed Hook，不替换 AppKey，不修改签名校验，不伪造成功回调。

## 官方资料
- https://developer.okii.com/docs/develop/03-function.html
- 文档要求申请分享 AppKey 并引入官方 SDK；`ShareMessageManager` 需要 Activity Context；分享回调需要按 SDK 文档处理。
