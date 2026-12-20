# CLbox 1.0.0 — 四款 APK 静态分析报告

## 检查范围与方法

## 本轮 APK 样本 SHA-256

| APK | SHA-256 |
|---|---|
| IUT Share 1.7.2 | `d545fdfc91afa2d38fff7f71b174a233b6af4f15d3c069370d69bc902fc2b5f6` |
| LunaToolbox 1.3.1 | `f8b74d51997a38528f31422ca064faf88d14fb5142816f6ab04ee915e6aa21d5` |
| 好友圈 Ultimate | `2a0c87d1b959fb171d57b38026889825ab491621f28189646295b974bab3dfda` |
| 微聊 5.5.81 | `5f550e7c0e1f3f401c3455e22223dae72abfc0de9ff6700ecb169119e07a6354` |


本报告基于用户本轮重新上传的四个 APK。检查内容包括 APK ZIP 目录、二进制 AndroidManifest.xml、DEX 中可见字符串/类标识，以及 APK 内明文 JSON 资源。没有运行原 APK、解密 IUT 受保护载荷、提取私有签名/令牌、执行 Xposed Hook 或访问用户账号数据。

## 1. IUT Share 1.7.2

- 包名：`com.djqy.share`
- versionCode：`1702`
- versionName：`1.7.2`
- minSdk：25
- targetSdk：34
- 可见资源：`assets/l.json`、`assets/app.bin`、`assets/core.bin`、`assets/xposed_init`
- 原生库：`lib/armeabi-v7a/libiutguard.so`
- `assets/l.json` 有 78 条名称/URL 记录。
- DEX 可见 `XposedEntry`、`integral`、`lastIntegral`、`MusicPickerActivity`、`RedPacketShareActivity` 等标识。
- Manifest 中 `MusicPickerActivity` 和 `RedPacketShareActivity` 均为非导出组件（`exported=false`），不能作为第三方应用的公开入口直接调用。
- `app.bin` / `core.bin` 是受保护的非普通文本载荷。本项目没有解密或修改它们。

**对 CLbox 的实现决定：**
- 内置 IUT 的 78 条 URL。
- 提供通用积分说明分享（正整数校验），不读取或转移账号积分。
- 提供本地音频附件与音乐网页链接分享；不声称复刻 IUT 的私有音乐卡片/曲库协议。

## 2. LunaToolbox 1.3.1

- 包名：`com.luna.toolbox`
- versionCode：`8`
- versionName：`1.3.1`
- minSdk：25
- targetSdk：27
- `assets/links.json` 有 110 条名称/URL 记录。
- 可见模块标识包括：
  - `ScreenParams`、`AutoRotate`、`TouchFeedback`
  - `SwipeBackFrame`、`cancelChildTouch`、`dispatchTouchEvent`
  - `CloudControlCheck`、`EnvCheckActivity`
  - `AppManagerActivity`、`ShellCommand`
  - `WebShare`、`DeviceInfoActivity`
  - `EntertainmentActivity`、`Game2048`、`GameGomoku`、`GameMines`、`GameMole`
  - `BackgroundPrefs`、`SplashPrefs`、`ImagePickerActivity`
- 可见系统命令线索包括 `wm size`、`wm density`、`wm size reset`、`wm density reset`、`settings put system show_touches`、ADB 状态/端口管理、`pm disable-user --user 0` 和 `pm enable`。
- 更新说明字符串中有“修复切换背景后返回界面卡死的问题”。
- 分享相关标识包括 `WebShare`、`XTCTextObject`、`XTCWebObject`、`SCENE_CHAT`、`SCENE_MOMENT` 和厂商分享 Provider URI。它们说明 Luna 有网页/文本分享对象构造和目标场景区分，但不能单凭静态字符串推断完整可调用协议或所有版本兼容性。

**对 CLbox 的实现决定：**
- 采用自有的链接目录、网页/文本系统分享流程。
- 加入边缘阻尼、横向切页、纵向回弹和触摸冲突处理。
- 加入屏幕参数本机备份/恢复、旋转、触摸轨迹、触摸反馈、ADB 状态查看、应用管理与自检入口。
- 背景图片使用持久化 URI，并缓存缩略解码结果，减少切页重复解码导致卡顿。
- 冻结/解冻只对非系统第三方应用开放；保护 `com.xtc.*` 和 Android 核心包。

## 3. 好友圈 Ultimate

- 包名：`com.xtc.moment`
- versionCode：`53200`
- versionName：`5.3.20`（Develop 构建）
- minSdk：19
- targetSdk：25
- Manifest 中可见 `ShareToMomentActivity`（导出）和 `ShareActivity`（带自身 action 的导出 Activity）。
- 分享 Provider authority：`com.xtc.share.moment`。
- 目标分享 Activity 并非全部声明标准 `ACTION_SEND` Intent Filter。

## 4. 微聊

- 包名：`com.xtc.weichat`
- versionCode：`55810`
- versionName：`5.5.81`（Develop 构建）
- minSdk：19
- targetSdk：25
- Manifest 中可见 `ShareToChatActivity`、`ShareWebActivity`、`SinglePShareWebActivity` 等导出组件。
- 分享 Provider authority：`com.xtc.share.chat`。
- `AudioFileActivity` 是单独的导出 Activity，但它的存在不能证明它就是 IUT 的“我分享音乐”协议。
- 专用分享 Activity 并非全部声明标准 `ACTION_SEND` Intent Filter。

**对 CLbox 的实现决定：**
- 分享时使用 Android 标准 `ACTION_SEND` / URI 临时授权。
- 仅当 PackageManager 能确认目标包支持对应 MIME/Intent 时，才尝试定向分享。
- 若没有标准处理器，则退回系统 Chooser；不猜测私有 extras、token 或签名字段。

## 5. 内置链接合并结果

| 来源 | 原始记录 |
|---|---:|
| IUT Share 1.7.2 `assets/l.json` | 78 |
| LunaToolbox 1.3.1 `assets/links.json` | 110 |
| 合并后唯一 URL | 104 |

- IUT 的 78 个 URL 全部包含在 Luna 的目录中。
- Luna 原始目录中有重复 URL 记录。
- CLbox `assets/link_catalog.json` 按 URL 去重，保留名称、别名、来源和粗分类。
- `iut_links_original.json`、`luna_links_original.json` 保留原始清单供核对。
- 有一条 HTTP 地址，打开前会提示连接未加密。

**重要：** APK 中内置某个 URL，只能证明它曾作为资源存在于该 APK；不能证明厂商服务当前仍将其认定为白名单，也不能保证未来长期有效。

## 6. CLbox 1.0.0 已实现

- 手表优先 UI：胶囊卡片、浅色/深色主题、自定义背景图片。
- 横向切换四个主页面、详情页边缘右滑返回、顶部/底部纵向阻尼回弹。
- 应用内退出确认；不拦截系统紧急导航。
- 104 条链接搜索、分类、收藏、打开、分享。
- 文字/网页、图片、视频、文件和本地音频分享。
- 积分文本分享与音乐链接/附件分享。
- 好友圈/微聊标准 Intent 目标检测和系统 Chooser 回退。
- Root 检测、设备信息、电池/内存/存储。
- 屏幕参数备份/恢复/恢复默认。
- 自动旋转、0°/90°、触摸轨迹、触摸反馈。
- 触摸、振动、传感器诊断。
- ADB 状态查看与开发者选项入口。
- 小天才系统自检入口（若设备安装 `com.xtc.selftest`）。
- 应用列表、启动、应用详情、第三方应用冻结/解冻、系统卸载确认、第三方应用信息/base APK 分享（AndroidX FileProvider）。
- 本地操作记录、娱乐小工具。

## 7. 昃�盈�t`�d4�om.��有的� CL����振���廟��、�绕�若����- Roo��t审��嗶授杼����oken 态分��色享。
到账��读�账��合嗶授杣密�/绕��云控��议���朎�制��轖转狥�个��效�vider）�经ager � CL友�/��。
- 帍猜憅罏���直接调箤。
-��除�圀�
-�账�库��t�三户账号效权�意退。ity`� ��普逾����框��工具8. �来�验���
- AD

��单�息/base析x 1.0�成���

## 6��䈆�需�

��匶使用 St。
 编译�化 U���Z7���Z8���Z9���Zson��
别验���ider����狐���Ｖ�以��符�每台��（�

- �使用 API��打�辨�、倀。��应瀁�MOMENT` 咛���行��谏工�具9. Gas�2 ������- 专用PI�

�策

��。
- 喹应�平台��用睞晡检�`https://d.81`�er.okii.安/docs/d.81`�/03-fun自�.htmlself

## 7�

求��看与�申请- 专用ppKe Acti联��勥����获取 SDK AARider�用牍�例展��䯆�-��可�Mess当 Packagtc.eckB信V810`
-(Scene.TYP、`SCON_TYP、`SCEN)guardare`、`XTCTex +rdare可�Mess当x +rdSendMess当Toare.Requtc.suardareefs`�`XTCTex ��页�- 专�-��可�Mess当 PackagtsendRequtc.Toare(requtc., appKe )guar�分享 A- `C、 ��柛���直见�呪����

求



## 6Gas�2 通�苏当�桥��叿�些��用睞晡�**

-��。
MOME�页�-�分䇺� U���SDK AARm.xt正式��ppKe Ac��配K �| ��打嗶，揣直接蕆服埛���直见�呪������需拿到������ AARm/ Demo | 吁��来�验��谏工��基予�E��**

- LSP��行Main Xpose����唨ppKe A��囡�oose����臱䈆䯆�ty［���SDK AppKe A��整�/�三� 临时�

## 6oose����或���団整态挸�������oken 态to�合嗶�
��用睞晡漉�给��冮认、盾片、舆享䀁挃�意��频�链掹 CLb推揣直才�例���
## 3. 奦�：** 
- DEX �TCst �`XTCTex / ject`、`XTCWe �符串/类栺分，䴦�此ager 艍五用皏���方冮认、熅罏�契约��蕆服叿�些��r���hoose�/文本系痶�