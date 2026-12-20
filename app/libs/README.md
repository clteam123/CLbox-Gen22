# 小天才官方 Share SDK

请联系小天才官方对接人员申请：
- 官方 Share SDK AAR（放在本目录并命名为 `xtc-share-sdk.aar`）
- 官方 Demo / 对应版本 API 文档
- 分配给 CLbox 的 AppKey

工程会在 AAR 存在时自动加入依赖。没有 AAR 时，普通分享和其它工具仍可编译。

AppKey 通过 Gradle 属性 `xtcShareAppKey` 或环境变量 `XTC_SHARE_APP_KEY` 传入。GitHub Actions 可使用同名 Repository Secret。AppKey 会被编译进客户端 APK，不能视为服务器端秘密；不要把 AppSecret、私钥或用户令牌放入 APK 或 Git 仓库。

本工程不实现 LSPosed/Xposed Hook，不替换 AppKey，不修改签名校验，也不仿造官方 SDK 的私有协议。
