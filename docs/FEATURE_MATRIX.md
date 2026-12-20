# CLbox Gen 2 功能矩阵

| 模块 | 功能 | 当前实现 | 依赖 / 状态 |
|---|---|---|---|
| 分享 | 104 条链接库、搜索收藏 | 已实现 | 本地 JSON |
| 分享 | 文字 / 链接官方 API | 已接入反射桥 | 需官方 AAR + AppKey + 真机回调测试 |
| 分享 | 图片官方 API | 已接入反射桥 | 需官方 AAR + AppKey + 真机测试 |
| 分享 | 视频 / 音乐 / 普通文件 | 系统分享回退 | 专用官方对象需官方文档/SDK |
| 积分 | 积分说明文本 | 已实现 | 不读取或转移账号积分 |
| 设备 | Root / DPI / 旋转 / 触摸 | 已实现 | Root 授权 |
| 省电 | 系统省电状态 / 本地低动画 | 已实现 | Android PowerManager |
| Wi-Fi ADB | 状态、Android 11+ 系统入口 | 已实现 | 用户系统配对 |
| Wi-Fi ADB | Android 10- TCP 5555 临时开关 | 已实现 | Root + 用户确认 |
| Activity | 前台 Activity / 本应用 task | 已实现 | Root 可读取系统前台 Activity |
| 抓包 | 20 秒 tcpdump PCAP | 已实现 | 设备预装 tcpdump + timeout + Root |
| HTTP 数据 | AES-GCM / URL / Base64 | 已实现 | 完全本地 |
| UI | 手表胶囊布局、切页、弹性滚动 | 已实现 | 仍需真机调参 |
| 长期发布 | Debug CI APK | 已配置 | GitHub Actions |
| 长期更新 | 固定 Release 签名 | 待配置 | 用户自己的 keystore |
| 真机 | Z7 / Z8 / Z9 / Z10 | 待测试 | 各型号固件差异 |

| 积分红包助手 | 金额校验、备注整理、打开官方微聊，用户在官方 UI 确认 | 已实现 | 不 Hook 私有交易方法、不自动代发 |

## 2.2 变更
网络诊断、CLbox 存储清理、窗口降亮度、摘要与 JSON 格式化、加密自检、动态公开分享入口检测、Root 超时、可选 PKCS12 长期签名已加入源码。实际运行状态以 BUILD_STATUS.md 和各型号验收记录为准。
