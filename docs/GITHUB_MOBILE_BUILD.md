# 手机上使用 GitHub Actions 编译 CLbox 2.1.0 APK（详细步骤）

你只需要 Android 手机、浏览器和 Termux。**Android 编译实际发生在 GitHub 云端**，手机只负责上传源码和下载 APK，不需要手机安装 Android Studio 或 Android SDK。

## A. 手机上准备文件

1. 在本聊天下载 `CLbox-Gen2-AndroidStudio-2.1.0.zip`。
2. 确认文件在手机的 `Download` / `下载` 文件夹。
3. 打开手机浏览器，登录 GitHub。
4. 创建一个新仓库：<https://github.com/new>
   - Repository name：`CLbox-Gen2`
   - 建议选 `Private`
   - 不要勾选 Add a README、.gitignore 或 License，保持仓库为空
   - 点击 Create repository

## B. 安装 Termux

建议使用 F-Droid 官方页面安装 Termux：
<https://f-droid.org/packages/com.termux/>

首次打开 Termux，依次执行：

```sh
pkg update
pkg upgrade
pkg install git openssh unzip
termux-setup-storage
```

Android 会弹出文件访问授权，选择允许。执行完后，Termux 可以访问 `~/storage/downloads`。

检查 ZIP 是否存在：

```sh
ls -lh ~/storage/downloads
```

如果文件名不同，先记下实际文件名。

## C. 给 GitHub 配置 SSH（只需做一次）

在 Termux 执行：

```sh
ssh-keygen -t ed25519 -C "clbox-phone"
```

出现保存路径提示时直接按 Enter。密码短语可设置，也可以留空。

显示公钥：

```sh
cat ~/.ssh/id_ed25519.pub
```

复制整行（以 `ssh-ed25519` 开头）。

在手机浏览器打开：
<https://github.com/settings/keys>

操作：
1. 点击 New SSH key。
2. Title 填 `CLbox phone`。
3. Key type 选择 Authentication Key。
4. 将刚才复制的整行公钥粘贴到 Key。
5. 点击 Add SSH key。

回到 Termux 测试：

```sh
ssh -T git@github.com
```

第一次连接会询问是否信任 GitHub 主机，核对主机提示后输入 `yes`。看到 GitHub 的认证成功提示即可。GitHub 不提供 shell，这个提示正常。

## D. 解压并上传源码

以下命令假设 ZIP 文件名为 `CLbox-Gen2-AndroidStudio-2.1.0.zip`：

```sh
mkdir -p ~/clbox-source
unzip -q ~/storage/downloads/CLbox-Gen2-AndroidStudio-2.1.0.zip -d ~/clbox-source
```

确认解压结构：

```sh
ls -la ~/clbox-source/CLbox-AndroidStudio-2.1.0
```

特别确认 `.github` 文件夹存在：

```sh
ls -la ~/clbox-source/CLbox-AndroidStudio-2.1.0/.github/workflows
```

初始化 Git 仓库并上传。将 `YOUR_GITHUB_NAME` 换成你的 GitHub 用户名：

```sh
mkdir -p ~/CLbox-Gen2
cd ~/CLbox-Gen2

cp -r ~/clbox-source/CLbox-AndroidStudio-2.1.0/. .

git init -b main
git config user.name "你的 GitHub 用户名"
git config user.email "你的 GitHub 邮箱"

git add .
git status
git commit -m "CLbox 2.1.0 source"
git remote add origin git@github.com:YOUR_GITHUB_NAME/CLbox-Gen2.git
git push -u origin main
```

`cp -r 来源/. 目标/` 中的 `/.` 很重要：它会连同隐藏的 `.github` 文件夹一起复制。若漏掉 `.github`，GitHub 就找不到自动构建工作流。

## E. 在 GitHub 手机上启动构建

1. 浏览器打开你的仓库：`https://github.com/YOUR_GITHUB_NAME/CLbox-Gen2`
2. 点击 Actions。
3. 如果页面显示需要启用 Actions，点击 Enable Actions。
4. 找到 `Android APK` 工作流。
5. 因为刚才 push 到 main，工作流通常会自动运行。
6. 点击最新的一条运行记录。
7. 查看 `Build debug APK` 步骤：
   - 绿色勾：编译成功
   - 红色叉：编译失败；点开该步骤，复制最下面的错误日志
8. 成功后回到这次运行记录页面底部，找到 Artifacts。
9. 点击 `CLbox-2.1.0-debug-apk` 下载 Artifact ZIP。
10. 用手机文件管理器解压 Artifact ZIP，得到 `app-debug.apk`。

如果手机浏览器没有显示下载按钮，可以在 Chrome 菜单里打开“桌面版网站”，再进入 Actions 运行详情页。

## F. 安装到手表

1. 把 `app-debug.apk` 从手机传到手表。
2. 在手表文件管理器中打开 APK。
3. 如果系统提示，允许当前文件管理器安装未知来源应用。
4. 安装前确认包名为 `cn.clbox.toolbox`。
5. 首次启动先测试 UI、链接库和只读设备信息；再单独测试 Root 工具。
6. 不要一开始就修改 DPI、启用 TCP ADB 或运行抓包。

## G. 如果 Actions 构建失败

在 Actions 中点开红色失败任务，找到第一个真正报错的位置。常见情况：

- `Permission denied (publickey)`：SSH 公钥没有添加到当前 GitHub 账号，或 remote URL 用户名写错。
- `repository not found`：仓库 URL / 用户名错误，或 Private 仓库权限不匹配。
- `workflow not found`：上传时漏掉隐藏的 `.github/workflows/android.yml`。
- `SDK location not found`：检查工作流是否完整上传；本项目工作流会在 GitHub 云端安装 SDK。
- Kotlin / Gradle 编译错误：复制 `Build debug APK` 的完整错误段发给我，不要只发最后一行。

## H. Debug APK 与长期更新签名

本工程默认生成 Debug APK，适合首次测试。不同 GitHub 运行环境的 Debug 签名不适合作为稳定发布签名；后续更新可能出现签名不一致，无法覆盖安装。

如果准备长期使用，应创建自己的 Release keystore，将 keystore 和密码放在 GitHub Actions Secrets，并在工作流中配置固定 Release 签名。**不要把 `.jks` / `.keystore` 上传到仓库，也不要把密码写进源码。** 请保管好 keystore 备份；丢失后可能无法覆盖更新已安装的版本。

## I. 官方 SDK 资料尚未具备时

没有小天才官方 AAR / AppKey 时，CLbox 仍可构建，普通分享功能使用 Android 系统分享备用通道。积分红包辅助会打开微聊，由用户在官方界面自行确认；不会通过 Hook 代发。
