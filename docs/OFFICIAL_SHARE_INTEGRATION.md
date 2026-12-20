# 小天才官方分享 API 接入

## 官方要求
官方公开文档：
https://developer.okii.com/docs/develop/03-function.html

文档要求：
1. 向小天才官方对接人员申请支持分享的 AppKey。
2. 联系官方获取 Share SDK AAR 与 Demo。
3. 使用 `ShareMessageManager` 检查目标版本支持情况。
4. 文本分享构造 `XTCTextObject` → `XTCShareMessage` → `SendMessageToXTC.Request`，再调用 `ShareMessageManager.sendRequestToXTC(request, appKey)`。
5. 图片分享使用 `XTCImageObject`，可设置 Bitmap 或图片路径。
6. `ShareMessageManager` 的 Context 必须为 Activity。
7. 官方文档要求实现分享回调，并在 `onCreate` / `onNewIntent` 中处理 SDK callback。
8. 开启混淆时保留 `com.xtc.shareapi.**`。

## 将 SDK 放入工程
把官方提供的 AAR 放在：
`app/libs/xtc-share-sdk.aar`

工程在 AAR 存在时自动添加文件依赖。没有 AAR 时仍可构建，系统分享备用通道继续可用。

## 配置 AppKey
本机 Gradle 可使用：
`gradle :app:assembleDebug -PxtcShareAppKey=YOUR_OFFICIAL_APP_KEY`

不要将 AppKey 明文提交到公开 Git 仓库。GitHub Actions 可在仓库 Settings → Secrets and variables → Actions 中添加：
`XTC_SHARE_APP_KEY`

工作流会将 Secret 作为构建环境变量读取。AppKey 会进入客户端 APK 的 BuildConfig，因此它不是适合存放服务器私钥的地方；任何 AppSecret、签名私钥、用户令牌都不得放入 APK。

## 当前代码状态
`OfficialXtcShareGateway` 通过反射调用官方文档公开的文字/图片 API，避免没有 AAR 时编译失败。添加 AAR 和 AppKey 后可尝试调用；必须在真实手表与对应微聊/好友圈版本上测试 SDK 类名、构造函数、回调与兼容性。

当前不保证 SDK 回调已经完整接入。UI 不会将“请求已启动”冒充“服务器已发送成功”；正式发布前需用官方 AAR/Demo 补齐 `IResponseCallback` / `IXTCCallback` 的准确接口和 `onResp` / `onReq` 生命周期处理。

## 不实现的方式
用户给出的方案截图提到通过 LSPosed Hook 拦截官方 API 请求并替换 AppKey。CLbox 不实现此步骤：它会绕过 AppKey 校验/应用授权边界，也不是官方 API 正常接入。CLbox 只使用官方签发给本应用的 AppKey 和 SDK。
