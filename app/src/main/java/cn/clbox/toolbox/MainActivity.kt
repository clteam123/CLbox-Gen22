package cn.clbox.toolbox
import android.view.ViewGroup.LayoutParams

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Intent
import android.content.ClipboardManager
import android.content.ClipData
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import androidx.core.content.FileProvider
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import cn.clbox.toolbox.core.LocalLog
import cn.clbox.toolbox.core.CryptoBox
import cn.clbox.toolbox.core.OfficialXtcShareGateway
import cn.clbox.toolbox.core.RootShell
import cn.clbox.toolbox.core.ShareBridge
import cn.clbox.toolbox.data.LinkCatalog
import cn.clbox.toolbox.model.LinkEntry
import cn.clbox.toolbox.ui.ElasticScrollView
import cn.clbox.toolbox.ui.SwipeHost
import cn.clbox.toolbox.ui.TouchTestView
import java.util.Locale
import java.net.URLEncoder
import java.net.URLDecoder
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private enum class Screen {
        HOME, SHARE, TOOLS, APPS, SETTINGS,
        LINKS, SCORE, MUSIC, FILES, DEVICE, ROOT,
        DISPLAY, ROTATION, DIAGNOSTICS, TOUCH, SENSORS,
        ADB, ENTERTAINMENT, LOGS, ABOUT,
        ADVANCED, POWER, WIFI_ADB, ACTIVITY_MANAGER, PACKET_CAPTURE, HTTP_TOOLS, OFFICIAL_SHARE, NETWORK, STORAGE
    }

    private data class Palette(
        val background: Int,
        val surface: Int,
        val text: Int,
        val muted: Int,
        val accent: Int,
        val accentSoft: Int,
        val heroStart: Int,
        val heroEnd: Int
    )

    private val tabScreens = listOf(Screen.HOME, Screen.SHARE, Screen.TOOLS, Screen.APPS)
    private val history = ArrayList<Screen>()
    private val prefs by lazy { getSharedPreferences("clbox_settings", MODE_PRIVATE) }
    private val links: List<LinkEntry> by lazy { LinkCatalog(this).load() }
    private val protectedPackages = setOf(
        "com.xtc.moment",
        "com.xtc.weichat",
        "com.xtc.i3launcher",
        "com.xtc.selftest",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.providers.settings",
        "com.android.providers.media"
    )

    private lateinit var host: SwipeHost
    private var renderedContent: View? = null
    private var currentScreen = Screen.HOME
    private var rootAvailable = false
    private var rootChecking = false
    private var rootChecked = false
    private var rootBusy = false
    private var captureBusy = false
    private var quickShareDraft = ""
    private var transitioning = false
    private var rootBadge: TextView? = null
    private var selectedLinkCategory = "全部"
    private var favoritesOnly = false
    private var showSystemApps = false
    private var appSearchQuery = ""
    private var wallpaperCache: Bitmap? = null
    private var wallpaperCacheUri: String? = null

    private val requestShareMedia = 201
    private val requestShareFile = 202
    private val requestShareMusic = 203
    private val requestWallpaper = 301

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentScreen = savedInstanceState?.getString("page")?.let { runCatching { Screen.valueOf(it) }.getOrNull() } ?: Screen.HOME
        applySystemBars()
        host = SwipeHost(this)
        host.onSwipe = { dx -> handleSwipe(dx) }
        setContentView(host)
        render()
    }

    override fun onResume() {
        super.onResume()
        refreshRootStatus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", currentScreen.name)
        super.onSaveInstanceState(outState)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        render()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun palette(): Palette {
        val dark = prefs.getBoolean("dark_mode", false)
        return if (dark) {
            Palette(
                background = Color.rgb(15, 18, 27),
                surface = Color.rgb(29, 34, 47),
                text = Color.rgb(242, 245, 255),
                muted = Color.rgb(159, 169, 190),
                accent = Color.rgb(104, 129, 230),
                accentSoft = Color.rgb(42, 53, 87),
                heroStart = Color.rgb(31, 41, 73),
                heroEnd = Color.rgb(76, 94, 170)
            )
        } else {
            Palette(
                background = Color.rgb(245, 247, 252),
                surface = Color.WHITE,
                text = Color.rgb(27, 34, 51),
                muted = Color.rgb(112, 122, 145),
                accent = Color.rgb(91, 119, 239),
                accentSoft = Color.rgb(231, 237, 255),
                heroStart = Color.rgb(35, 48, 83),
                heroEnd = Color.rgb(89, 112, 204)
            )
        }
    }

    private fun applySystemBars() {
        val p = palette()
        window.attributes = window.attributes.apply { screenBrightness = if (prefs.getBoolean("dim_screen", false)) 0.25f else -1f }
        window.statusBarColor = p.background
        window.navigationBarColor = if (Build.VERSION.SDK_INT >= 26 || prefs.getBoolean("dark_mode", false)) {
            p.background
        } else {
            Color.rgb(28, 32, 45)
        }
        var flags = 0
        if (!prefs.getBoolean("dark_mode", false)) {
            flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= 26) {
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        }
        window.decorView.systemUiVisibility = flags
    }

    private fun rounded(color: Int, radiusDp: Int = 18): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun gradient(start: Int, end: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(start, end)
        ).apply {
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun label(
        value: String,
        size: Float = 12f,
        color: Int = palette().text,
        bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
        includeFontPadding = true
    }

    private fun gap(parent: LinearLayout, heightDp: Int) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(heightDp)))
    }

    private fun pill(textValue: String, action: () -> Unit): TextView {
        val p = palette()
        return label(textValue, 12f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(40)
            setPadding(dp(9), dp(9), dp(9), dp(9))
            background = rounded(p.accent, 30)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                action()
            }
        }
    }

    private fun softPill(textValue: String, action: () -> Unit): TextView {
        val p = palette()
        return label(textValue, 11f, p.accent, true).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(36)
            setPadding(dp(5), dp(8), dp(5), dp(8))
            background = rounded(p.accentSoft, 30)
            isClickable = true
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                action()
            }
        }
    }

    private fun card(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        action: () -> Unit
    ) {
        val p = palette()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(p.surface, 20)
            elevation = dp(1).toFloat()
            isClickable = true
            isFocusable = true
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                action()
            }
        }
        box.addView(label(title, 13f, p.text, true))
        gap(box, 4)
        box.addView(label(subtitle, 10f, p.muted))
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.setMargins(dp(4), dp(4), dp(4), dp(4))
        parent.addView(box, lp)
    }

    private fun infoCard(parent: LinearLayout, heading: String, value: String) {
        val p = palette()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(p.surface, 17)
        }
        box.addView(label(heading, 10f, p.muted, true))
        gap(box, 3)
        box.addView(label(value, 12f, p.text))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = dp(7)
        parent.addView(box, lp)
    }

    private fun section(parent: LinearLayout, title: String, subtitle: String? = null) {
        val p = palette()
        parent.addView(label(title, 14f, p.text, true))
        if (!subtitle.isNullOrBlank()) {
            gap(parent, 2)
            parent.addView(label(subtitle, 10f, p.muted))
        }
        gap(parent, 7)
    }

    private fun input(hintText: String, multiLine: Boolean = false): EditText {
        val p = palette()
        return EditText(this).apply {
            hint = hintText
            textSize = 12f
            setTextColor(p.text)
            setHintTextColor(p.muted)
            setPadding(dp(11), dp(9), dp(11), dp(9))
            background = rounded(p.surface, 15)
            if (multiLine) {
                minLines = 2
                gravity = Gravity.TOP
            } else {
                setSingleLine(true)
            }
        }
    }

    private fun render() {
        applySystemBars()
        renderedContent?.animate()?.cancel()
        transitioning = false
        host.removeAllViews()
        val p = palette()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.background)
        }
        val scroll = ElasticScrollView(this).apply { effectsEnabled = !prefs.getBoolean("low_power_mode", false) }
        host.effectsEnabled = scroll.effectsEnabled
        rootBadge = null
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            setBackgroundColor(p.background)
        }
        scroll.addView(
            body,
            ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        column.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        if (currentScreen in tabScreens) {
            column.addView(buildBottomNavigation())
        }
        host.addView(
            column,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        renderedContent = column
        updateSystemGestureExclusion()
        addPageHeader(body)
        when (currentScreen) {
            Screen.HOME -> buildHome(body)
            Screen.SHARE -> buildShare(body)
            Screen.TOOLS -> buildTools(body)
            Screen.APPS -> buildApps(body)
            Screen.SETTINGS -> buildSettings(body)
            Screen.LINKS -> buildLinks(body)
            Screen.SCORE -> buildScore(body)
            Screen.MUSIC -> buildMusic(body)
            Screen.FILES -> buildFiles(body)
            Screen.DEVICE -> buildDeviceInfo(body)
            Screen.ROOT -> buildRootInfo(body)
            Screen.DISPLAY -> buildDisplayTools(body)
            Screen.ROTATION -> buildRotationTools(body)
            Screen.DIAGNOSTICS -> buildDiagnostics(body)
            Screen.TOUCH -> buildTouchTest(body)
            Screen.SENSORS -> buildSensors(body)
            Screen.ADB -> buildAdbTools(body)
            Screen.ENTERTAINMENT -> buildEntertainment(body)
            Screen.LOGS -> buildLogs(body)
            Screen.ABOUT -> buildAbout(body)
            Screen.ADVANCED -> buildAdvancedTools(body)
            Screen.POWER -> buildPowerTools(body)
            Screen.WIFI_ADB -> buildWifiAdbTools(body)
            Screen.ACTIVITY_MANAGER -> buildActivityManager(body)
            Screen.PACKET_CAPTURE -> buildPacketCapture(body)
            Screen.HTTP_TOOLS -> buildHttpTools(body)
            Screen.OFFICIAL_SHARE -> buildOfficialShareInfo(body)
            Screen.NETWORK -> buildNetworkTools(body)
            Screen.STORAGE -> buildStorageTools(body)
        }
    }

    private fun updateSystemGestureExclusion() {
        if (Build.VERSION.SDK_INT < 29) return
        host.post {
            if (host.width <= 0 || host.height <= 0) return@post
            val edge = dp(18)
            host.systemGestureExclusionRects = listOf(
                Rect(0, 0, edge, host.height),
                Rect(host.width - edge, 0, host.width, host.height)
            )
        }
    }

    private fun addPageHeader(body: LinearLayout) {
        val p = palette()
        if (currentScreen in tabScreens) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val title = label("CLbox", 22f, p.text, true)
            row.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            val badge = softPill(
                if (rootAvailable) "ROOT ✓" else if (rootChecked) "ROOT 未授权" else "ROOT 检测中"
            ) { navigate(Screen.ROOT) }
            rootBadge = badge
            row.addView(badge)
            body.addView(row)
            gap(body, 3)
            body.addView(
                label(
                    "${Build.MANUFACTURER} ${Build.MODEL}  ·  Android ${Build.VERSION.RELEASE}",
                    10f,
                    p.muted
                )
            )
            gap(body, 12)
        } else {
            body.addView(pill("‹  返回") { goBack() })
            gap(body, 9)
            body.addView(label(screenTitle(currentScreen), 21f, p.text, true))
            gap(body, 3)
            body.addView(label("CLbox  ·  手表专属工具", 10f, p.muted))
            gap(body, 12)
        }
    }

    private fun screenTitle(screen: Screen): String = when (screen) {
        Screen.LINKS -> "内置链接库"
        Screen.SCORE -> "积分分享"
        Screen.MUSIC -> "我分享音乐"
        Screen.FILES -> "文件分享"
        Screen.DEVICE -> "设备信息"
        Screen.ROOT -> "Root 状态"
        Screen.DISPLAY -> "屏幕参数"
        Screen.ROTATION -> "旋转管理"
        Screen.DIAGNOSTICS -> "设备诊断"
        Screen.TOUCH -> "触摸测试"
        Screen.SENSORS -> "传感器"
        Screen.ADB -> "ADB 与调试"
        Screen.ENTERTAINMENT -> "娱乐工具"
        Screen.LOGS -> "操作记录"
        Screen.ABOUT -> "关于 CLbox"
        Screen.SETTINGS -> "设置"
        Screen.APPS -> "应用管理"
        Screen.SHARE -> "分享中心"
        Screen.TOOLS -> "工具中心"
        Screen.HOME -> "首页"
        Screen.ADVANCED -> "高级工具"
        Screen.POWER -> "省电模式"
        Screen.WIFI_ADB -> "Wi-Fi ADB"
        Screen.ACTIVITY_MANAGER -> "Activity 管理器"
        Screen.PACKET_CAPTURE -> "网络抓包"
        Screen.HTTP_TOOLS -> "HTTP 数据工具"
        Screen.OFFICIAL_SHARE -> "官方分享 SDK"
        Screen.NETWORK -> "网络诊断"
        Screen.STORAGE -> "存储管理"
    }

    private fun buildBottomNavigation(): View {
        val p = palette()
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(6), dp(7), dp(7))
            background = rounded(p.surface, 24)
        }
        val names = listOf("首页", "分享", "工具", "应用")
        tabScreens.forEachIndexed { index, screen ->
            val active = currentScreen == screen
            val item = label(
                names[index],
                11f,
                if (active) Color.WHITE else p.muted,
                true
            ).apply {
                gravity = Gravity.CENTER
                minimumHeight = dp(36)
                setPadding(dp(3), dp(8), dp(3), dp(8))
                background = if (active) rounded(p.accent, 30) else rounded(p.surface, 30)
                setOnClickListener { switchTab(screen) }
            }
            val lp = LinearLayout.LayoutParams(0, -2, 1f)
            lp.setMargins(dp(2), 0, dp(2), 0)
            bar.addView(item, lp)
        }
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(2), dp(10), dp(8))
            setBackgroundColor(p.background)
            addView(bar)
        }
        return outer
    }

    private fun buildHome(body: LinearLayout) {
        val p = palette()
        val hero = FrameLayout(this).apply {
            background = gradient(p.heroStart, p.heroEnd, 24)
            minimumHeight = dp(142)
        }
        hero.clipToOutline = true
        val wallpaperUri = prefs.getString("wallpaper_uri", null)
        if (!wallpaperUri.isNullOrBlank()) {
            val image = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            hero.addView(image, FrameLayout.LayoutParams(-1, -1))
            val shade = View(this).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(0xA9000000.toInt(), 0xCC101827.toInt())
                ).apply { cornerRadius = dp(24).toFloat() }
            }
            hero.addView(shade, FrameLayout.LayoutParams(-1, -1))
            thread {
                val bitmap = loadWallpaper()
                runOnUiThread {
                    if (bitmap != null && image.parent != null && currentScreen == Screen.HOME) {
                        image.setImageBitmap(bitmap)
                    }
                }
            }
        }
        val heroText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
        }
        heroText.addView(label("腕上工具，一触即达", 15f, Color.WHITE, true))
        gap(heroText, 5)
        heroText.addView(
            label(
                "${Build.MODEL}  ·  API ${Build.VERSION.SDK_INT}",
                10f,
                Color.rgb(225, 232, 255)
            )
        )
        gap(heroText, 12)
        heroText.addView(
            label(
                if (rootAvailable) "● Root 已授权" else "○ Root 未授权 / 待检测",
                11f,
                Color.WHITE,
                true
            )
        )
        hero.addView(
            heroText,
            FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL)
        )
        val heroLp = LinearLayout.LayoutParams(-1, -2)
        heroLp.bottomMargin = dp(12)
        body.addView(hero, heroLp)

        section(body, "设备概览")
        val snapshot = deviceSnapshot()
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        card(row, "电池", snapshot.battery, { navigate(Screen.DEVICE) })
        card(row, "可用内存", snapshot.ram, { navigate(Screen.DEVICE) })
        card(row, "存储", snapshot.storage, { navigate(Screen.DEVICE) })
        body.addView(row)

        section(body, "常用入口")
        val row1 = LinearLayout(this)
        card(row1, "分享中心", "链接 · 积分 · 音乐", { switchTab(Screen.SHARE) })
        card(row1, "设备工具", "屏幕 · Root · 诊断", { switchTab(Screen.TOOLS) })
        body.addView(row1)
        val row2 = LinearLayout(this)
        card(row2, "应用管理", "启动 · 冻结 · 卸载", { switchTab(Screen.APPS) })
        card(row2, "内置链接库", "${links.size} 个去重地址", { navigate(Screen.LINKS) })
        body.addView(row2)
        val row3 = LinearLayout(this)
        card(row3, "娱乐工具", "骰子 · 抛硬币 · 木鱼", { navigate(Screen.ENTERTAINMENT) })
        card(row3, "个性设置", "主题 · 自定义背景", { navigate(Screen.SETTINGS) })
        body.addView(row3)
        val row4 = LinearLayout(this)
        card(row4, "高级工具", "省电 · ADB · 抓包 · 加密", { navigate(Screen.ADVANCED) })
        card(row4, "官方分享", "SDK 接入状态", { navigate(Screen.OFFICIAL_SHARE) })
        body.addView(row4)
        gap(body, 5)
        infoCard(
            body,
            "兼容提示",
            "CLbox 会根据当前 Android API 和 Root 授权状态启用功能。Z7、Z8、Z9、Z10 仍需分别真机验证。"
        )
    }

    private data class Snapshot(
        val battery: String,
        val ram: String,
        val storage: String
    )

    private fun deviceSnapshot(): Snapshot {
        val batteryManager = getSystemService(BATTERY_SERVICE) as BatteryManager
        val battery = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val activityManager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memory)
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeMb = stat.availableBytes / 1024L / 1024L
        return Snapshot(
            battery = if (battery in 0..100) "$battery%" else "未知",
            ram = "${memory.availMem / 1024L / 1024L} MB",
            storage = "$freeMb MB"
        )
    }

    private fun buildShare(body: LinearLayout) {
        section(body, "快速分享", "文字、网页、文件和媒体统一入口")
        val message = input("输入文字或网页链接", true)
        message.setText(quickShareDraft)
        message.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { quickShareDraft = s?.toString().orEmpty() }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        body.addView(message, LinearLayout.LayoutParams(-1, -2))
        gap(body, 7)
        body.addView(pill("官方优先分享") {
            val value = message.text.toString().trim()
            if (value.isBlank()) toast("请先输入内容")
            else {
                ShareBridge.shareText(this, value)
                LocalLog.add(this, "发起文字 / 链接分享")
            }
        })
        gap(body, 7)
        val targets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val moment = softPill("好友圈") {
            val value = message.text.toString().trim()
            if (value.isBlank()) toast("请先输入内容")
            else ShareBridge.shareText(this, value, ShareBridge.MOMENT_PACKAGE, "分享到好友圈")
        }
        val chat = softPill("微聊") {
            val value = message.text.toString().trim()
            if (value.isBlank()) toast("请先输入内容")
            else ShareBridge.shareText(this, value, ShareBridge.WEICHAT_PACKAGE, "分享到微聊")
        }
        targets.addView(moment, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginEnd = dp(5)
        })
        targets.addView(chat, LinearLayout.LayoutParams(0, -2, 1f))
        body.addView(targets)
        gap(body, 7)
        body.addView(softPill("复制内容") {
            val value = message.text.toString().trim()
            if (value.isBlank()) toast("请先输入内容") else copyText(value)
        })

        section(body, "内容类型")
        val row1 = LinearLayout(this)
        card(row1, "链接库", "内置地址 · 搜索收藏", { navigate(Screen.LINKS) })
        card(row1, "积分分享", "积分说明 · 文本卡片", { navigate(Screen.SCORE) })
        body.addView(row1)
        val row2 = LinearLayout(this)
        card(row2, "我分享音乐", "音乐链接 · 本地音频", { navigate(Screen.MUSIC) })
        card(row2, "图片 / 视频 / 文件", "从系统文件选择器选取", { navigate(Screen.FILES) })
        body.addView(row2)
        gap(body, 4)
        body.addView(softPill("官方 SDK 接入状态") { navigate(Screen.OFFICIAL_SHARE) })
        gap(body, 7)
        infoCard(
            body,
            "分享兼容性",
            "配置官方 SDK AAR 与小天才签发的 AppKey 后，文字/链接和图片会优先尝试官方公开 Share API；未配置或不支持的类型回退 Android 系统分享。"
        )
    }

    private fun buildTools(body: LinearLayout) {
        section(body, "系统维护")
        val row1 = LinearLayout(this)
        card(row1, "设备信息", "型号 · 电池 · 内存", { navigate(Screen.DEVICE) })
        card(row1, "Root 管理", "授权状态 · 环境检测", { navigate(Screen.ROOT) })
        body.addView(row1)
        val row2 = LinearLayout(this)
        card(row2, "屏幕参数", "DPI · 分辨率备份恢复", { navigate(Screen.DISPLAY) })
        card(row2, "旋转管理", "自动 · 0° · 90°", { navigate(Screen.ROTATION) })
        body.addView(row2)
        val row3 = LinearLayout(this)
        card(row3, "设备诊断", "触摸 · 马达 · 传感器", { navigate(Screen.DIAGNOSTICS) })
        card(row3, "ADB 调试", "状态查看 · 开发者选项", { navigate(Screen.ADB) })
        body.addView(row3)

        section(body, "高级工具箱")
        val advancedRow1 = LinearLayout(this)
        card(advancedRow1, "省电模式", "低动画 · 系统省电", { navigate(Screen.POWER) })
        card(advancedRow1, "Wi-Fi ADB", "可信网络 · 调试端口", { navigate(Screen.WIFI_ADB) })
        body.addView(advancedRow1)
        val advancedRow2 = LinearLayout(this)
        card(advancedRow2, "Activity 管理器", "前台 Activity · 任务信息", { navigate(Screen.ACTIVITY_MANAGER) })
        card(advancedRow2, "抓包工具", "tcpdump · PCAP", { navigate(Screen.PACKET_CAPTURE) })
        body.addView(advancedRow2)
        val advancedRow3 = LinearLayout(this)
        card(advancedRow3, "HTTP 数据工具", "AES-GCM · Base64 · URL", { navigate(Screen.HTTP_TOOLS) })
        card(advancedRow3, "官方分享 SDK", "接口接入状态", { navigate(Screen.OFFICIAL_SHARE) })
        body.addView(advancedRow3)
        gap(body, 8)

        val maintenanceRow = LinearLayout(this)
        card(maintenanceRow, "网络诊断", "连接 · DNS · 流量", { navigate(Screen.NETWORK) })
        card(maintenanceRow, "存储管理", "CLbox 缓存 · 文件", { navigate(Screen.STORAGE) })
        body.addView(maintenanceRow)
        section(body, "小天才快捷入口")
        body.addView(pill("打开系统自检") { openSelfTest() })
        gap(body, 7)
        body.addView(pill("微聊 / 好友圈缓存管理") { navigate(Screen.DIAGNOSTICS) })
        gap(body, 7)
        body.addView(pill("娱乐工具") { navigate(Screen.ENTERTAINMENT) })
        gap(body, 7)
        body.addView(pill("操作记录") { navigate(Screen.LOGS) })
        gap(body, 8)
        infoCard(
            body,
            "安全说明",
            "系统维护操作均需 Root 检测和确认。CLbox 不关闭厂商云控、不绕过家长控制，也不清除微聊聊天数据。"
        )
    }

    private fun buildSettings(body: LinearLayout) {
        val p = palette()
        section(body, "外观")
        val darkSwitch = Switch(this).apply {
            text = "深色模式"
            textSize = 12f
            setTextColor(p.text)
            isChecked = prefs.getBoolean("dark_mode", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("dark_mode", checked).apply()
                render()
            }
        }
        body.addView(darkSwitch)
        gap(body, 8)
        body.addView(pill("选择自定义背景图片") { chooseWallpaper() })
        gap(body, 7)
        body.addView(softPill("恢复默认背景") {
            prefs.edit().remove("wallpaper_uri").apply()
            wallpaperCache = null
            wallpaperCacheUri = null
            render()
            LocalLog.add(this, "恢复默认背景")
        })
        section(body, "维护")
        body.addView(pill("打开 Android 系统设置") {
            openSettings(Settings.ACTION_SETTINGS)
        })
        gap(body, 7)
        body.addView(pill("开发者选项 / ADB") {
            openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        })
        gap(body, 7)
        body.addView(pill("操作记录") { navigate(Screen.LOGS) })
        gap(body, 7)
        body.addView(pill("关于 CLbox") { navigate(Screen.ABOUT) })
        gap(body, 8)
        infoCard(
            body,
            "本地数据",
            "主题、收藏、背景 URI 和操作记录仅保存在本机 SharedPreferences，不上传到服务器。"
        )
    }

    private fun buildLinks(body: LinearLayout) {
        section(body, "内置链接目录", "来自 IUT Share 与 LunaToolbox 的预置 URL，按地址去重")
        val search = input("搜索名称、分类或网址")
        body.addView(search, LinearLayout.LayoutParams(-1, -2))
        gap(body, 7)

        val categories = listOf("全部") + links.map { it.category }.distinct()
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val filterScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(filterRow)
        }
        body.addView(filterScroll, LinearLayout.LayoutParams(-1, -2))
        gap(body, 7)

        var rerenderRows: (() -> Unit)? = null
        var visibleLinkCount = 24
        var favoriteToggleText: TextView? = null
        val favoriteToggle = softPill(if (favoritesOnly) "★ 只看收藏" else "☆ 全部链接") {
            favoritesOnly = !favoritesOnly
            favoriteToggleText?.text = if (favoritesOnly) "★ 只看收藏" else "☆ 全部链接"
            visibleLinkCount = 24
            rerenderRows?.invoke()
        }
        favoriteToggleText = favoriteToggle
        body.addView(favoriteToggle)
        gap(body, 7)
        val count = label("", 10f, palette().muted)
        body.addView(count)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)

        fun renderRows(query: String) {
            list.removeAllViews()
            val favorites = favoriteSet()
            val q = query.trim().lowercase(Locale.ROOT)
            val filtered = links.filter { entry ->
                val categoryOk = selectedLinkCategory == "全部" ||
                    entry.category == selectedLinkCategory
                val favoriteOk = !favoritesOnly || favorites.contains(entry.url)
                val queryOk = q.isEmpty() ||
                    entry.name.lowercase(Locale.ROOT).contains(q) ||
                    entry.url.lowercase(Locale.ROOT).contains(q) ||
                    entry.category.lowercase(Locale.ROOT).contains(q) ||
                    entry.aliases.any { it.lowercase(Locale.ROOT).contains(q) }
                categoryOk && favoriteOk && queryOk
            }
            val shown = filtered.take(visibleLinkCount)
            count.text = "显示 ${shown.size} / ${filtered.size} 条（目录共 ${links.size} 条）"
            shown.forEach { entry ->
                val p = palette()
                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(11), dp(10), dp(11), dp(10))
                    background = rounded(p.surface, 17)
                }
                val heading = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                heading.addView(label(entry.name, 12f, p.text, true),
                    LinearLayout.LayoutParams(0, -2, 1f))
                val star = softPill(if (favorites.contains(entry.url)) "★" else "☆") {
                    toggleFavorite(entry.url)
                    renderRows(search.text.toString())
                }
                heading.addView(star)
                box.addView(heading)
                gap(box, 4)
                box.addView(label(entry.url, 9f, p.muted))
                gap(box, 3)
                box.addView(
                    label(
                        "${entry.category}  ·  ${entry.sources.joinToString(" / ")}",
                        9f,
                        p.muted
                    )
                )
                if (entry.aliases.isNotEmpty()) {
                    gap(box, 2)
                    box.addView(label("别名：${entry.aliases.joinToString("、")}", 9f, p.muted))
                }
                gap(box, 7)
                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                actions.addView(
                    softPill("打开") {
                        openCatalogLink(entry)
                    },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) }
                )
                actions.addView(
                    softPill("分享") {
                        ShareBridge.shareText(this@MainActivity, "${entry.name}\n${entry.url}")
                        LocalLog.add(this@MainActivity, "发起链接分享")
                    },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) }
                )
                actions.addView(
                    softPill("复制") { copyText("${entry.name}\n${entry.url}") },
                    LinearLayout.LayoutParams(0, -2, 1f)
                )
                box.addView(actions)
                val lp = LinearLayout.LayoutParams(-1, -2)
                lp.bottomMargin = dp(6)
                list.addView(box, lp)
            }
            if (filtered.isEmpty()) {
                infoCard(list, "没有找到链接", "试试其他关键词或切换分类。")
            } else if (shown.size < filtered.size) {
                gap(list, 3)
                list.addView(pill("加载更多（${filtered.size - shown.size}）") {
                    visibleLinkCount += 24
                    renderRows(search.text.toString())
                })
            }
        }

        rerenderRows = { renderRows(search.text.toString()) }

        fun renderFilterButtons() {
            filterRow.removeAllViews()
            categories.forEach { category ->
                val active = category == selectedLinkCategory
                val button = softPill(category) {
                    selectedLinkCategory = category
                    visibleLinkCount = 24
                    renderFilterButtons()
                    renderRows(search.text.toString())
                }
                if (active) {
                    button.background = rounded(palette().accentSoft, 30)
                }
                val lp = LinearLayout.LayoutParams(-2, -2)
                lp.marginEnd = dp(5)
                filterRow.addView(button, lp)
            }
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                visibleLinkCount = 24
                renderRows(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        renderFilterButtons()
        renderRows("")
        gap(body, 8)
        infoCard(
            body,
            "链接来源说明",
            "IUT 清单 78 条，Luna 清单 110 条，合并后 104 个不同 URL。内置不等于官方当前仍认可为白名单；打开 HTTP 地址前会提示未加密连接。"
        )
    }

    private fun favoriteSet(): MutableSet<String> =
        HashSet(prefs.getStringSet("favorite_urls", emptySet()) ?: emptySet())

    private fun toggleFavorite(url: String) {
        val values = favoriteSet()
        if (!values.add(url)) values.remove(url)
        prefs.edit().putStringSet("favorite_urls", values).apply()
        LocalLog.add(this, if (values.contains(url)) "收藏链接" else "取消收藏链接")
    }

    private fun openCatalogLink(entry: LinkEntry) {
        val open = {
            ShareBridge.openUrl(this, entry.url)
            LocalLog.add(this, "打开链接：${entry.name}")
        }
        if (entry.url.startsWith("http://")) {
            AlertDialog.Builder(this)
                .setTitle("非加密网页")
                .setMessage("此链接使用 HTTP，连接内容可能未加密。仍要打开吗？\n${entry.url}")
                .setNegativeButton("取消", null)
                .setPositiveButton("继续") { _, _ -> open() }
                .show()
        } else {
            open()
        }
    }

    private fun openOfficialWeichatForPoints() {
        try {
            val launch = packageManager.getLaunchIntentForPackage(ShareBridge.WEICHAT_PACKAGE)
            if (launch == null) {
                toast("未找到微聊，请先安装或检查应用状态")
                return
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
            LocalLog.add(this, "打开微聊应用")
        } catch (_: Exception) {
            toast("无法打开微聊")
        }
    }

    private fun buildScore(body: LinearLayout) {
        section(body, "积分分享", "生成普通积分说明，不修改账号积分")
        val amount = input("积分数量（正整数）")
        amount.inputType = InputType.TYPE_CLASS_NUMBER
        val note = input("补充说明（可选）", true)
        body.addView(amount, LinearLayout.LayoutParams(-1, -2))
        gap(body, 7)
        body.addView(note, LinearLayout.LayoutParams(-1, -2))
        gap(body, 9)
        fun makeMessage(): String? {
            val points = amount.text.toString().trim().toLongOrNull()
            if (points == null || points <= 0L) {
                toast("请输入大于 0 的整数积分")
                return null
            }
            val extra = note.text.toString().trim()
            return buildString {
                append("积分分享\n积分：")
                append(points)
                append(" 分")
                if (extra.isNotEmpty()) append("\n").append(extra)
                append("\n\n此内容仅为分享信息，不代表平台积分已转移或到账。")
            }
        }
        body.addView(pill("系统分享积分信息") {
            makeMessage()?.let { ShareBridge.shareText(this, it, chooserTitle = "分享积分") }
        })
        gap(body, 7)
        body.addView(softPill("复制积分信息") { makeMessage()?.let { copyText(it) } })
        gap(body, 7)
        val targets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        targets.addView(
            softPill("好友圈") {
                makeMessage()?.let {
                    ShareBridge.shareText(this, it, ShareBridge.MOMENT_PACKAGE, "分享到好友圈")
                }
            },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) }
        )
        targets.addView(
            softPill("微聊") {
                makeMessage()?.let {
                    ShareBridge.shareText(this, it, ShareBridge.WEICHAT_PACKAGE, "分享到微聊")
                }
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        body.addView(targets)
        gap(body, 9)
        section(body, "积分红包辅助")
        infoCard(
            body,
            "官方操作流程",
            "CLbox 可以帮你校验积分数量、整理备注并打开微聊。请在微聊官方界面自行选择好友、核对数量并确认发送；CLbox 不调用私有积分交易方法，也不会自动扣减或转移积分。"
        )
        body.addView(pill("打开微聊，手动发送积分红包") {
            val points = amount.text.toString().trim().toLongOrNull()
            if (points == null || points <= 0L) {
                toast("请先输入大于 0 的整数积分")
            } else {
                confirm(
                    "前往微聊官方界面？",
                    "准备金额：$points 积分。下一步请在微聊中手动选择收件人、确认金额并完成官方发送。CLbox 不会自动发送。"
                ) {
                    openOfficialWeichatForPoints()
                }
            }
        })
        gap(body, 7)
        body.addView(softPill("复制积分红包备注") {
            makeMessage()?.let { copyText(it) }
        })
        gap(body, 9)
        infoCard(
            body,
            "与 IUT 功能的区别",
            "IUT 的受保护载荷未被解密，静态 DEX 只出现积分相关标识。本版实现可用的积分文本分享，不读取、转移或伪造平台积分。"
        )
    }

    private fun buildMusic(body: LinearLayout) {
        section(body, "我分享音乐", "分享音乐网页链接，或选择本地音频文件")
        val url = input("粘贴音乐网页链接", true)
        body.addView(url, LinearLayout.LayoutParams(-1, -2))
        gap(body, 8)
        body.addView(pill("分享音乐链接") {
            val value = url.text.toString().trim()
            if (!value.startsWith("https://") && !value.startsWith("http://")) {
                toast("请输入有效的 http(s) 链接")
            } else {
                ShareBridge.shareText(this, "我分享的音乐\n$value", chooserTitle = "分享音乐")
                LocalLog.add(this, "分享音乐链接")
            }
        })
        gap(body, 7)
        body.addView(softPill("复制音乐链接") {
            val value = url.text.toString().trim()
            if (value.startsWith("https://") || value.startsWith("http://")) {
                copyText("我分享的音乐\n$value")
            } else toast("请先输入有效音乐链接")
        })
        gap(body, 7)
        body.addView(pill("选择本地音乐文件") { pickDocument("audio/*", requestShareMusic) })
        gap(body, 7)
        val targets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        targets.addView(
            softPill("好友圈") {
                val value = url.text.toString().trim()
                if (value.startsWith("https://") || value.startsWith("http://")) {
                    ShareBridge.shareText(
                        this, "我分享的音乐\n$value", ShareBridge.MOMENT_PACKAGE, "分享音乐"
                    )
                } else toast("请先输入音乐链接，或使用本地音频分享")
            },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) }
        )
        targets.addView(
            softPill("微聊") {
                val value = url.text.toString().trim()
                if (value.startsWith("https://") || value.startsWith("http://")) {
                    ShareBridge.shareText(
                        this, "我分享的音乐\n$value", ShareBridge.WEICHAT_PACKAGE, "分享音乐"
                    )
                } else toast("请先输入音乐链接，或使用本地音频分享")
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        body.addView(targets)
        gap(body, 9)
        infoCard(
            body,
            "功能边界",
            "本版支持标准音乐链接和本地音频附件。IUT 的专用曲库/音乐卡片流程位于不可直接验证的程序逻辑中，暂不宣称完全兼容。"
        )
    }

    private fun buildFiles(body: LinearLayout) {
        section(body, "选择要分享的内容")
        body.addView(pill("图片") { pickDocument("image/*", requestShareMedia) })
        gap(body, 7)
        body.addView(pill("视频") { pickDocument("video/*", requestShareMedia) })
        gap(body, 7)
        body.addView(pill("普通文件") { pickDocument("*/*", requestShareFile) })
        gap(body, 7)
        body.addView(pill("音频文件") { pickDocument("audio/*", requestShareMusic) })
        gap(body, 9)
        infoCard(
            body,
            "文件权限",
            "CLbox 使用系统文件选择器和临时 URI 读取授权，不扫描整个相册或文件系统。"
        )
    }

    private fun pickDocument(mime: String, requestCode: Int) {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = mime
            }
            startActivityForResult(intent, requestCode)
        } catch (_: Exception) {
            toast("当前系统没有可用的文件选择器")
        }
    }

    private fun buildDeviceInfo(body: LinearLayout) {
        section(body, "设备信息")
        val batteryManager = getSystemService(BATTERY_SERVICE) as BatteryManager
        val battery = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorage = stat.totalBytes / 1024L / 1024L
        val freeStorage = stat.availableBytes / 1024L / 1024L
        infoCard(body, "品牌 / 型号", "${Build.MANUFACTURER} / ${Build.MODEL}")
        infoCard(body, "Android", "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
        infoCard(body, "Build", Build.DISPLAY)
        infoCard(body, "CPU ABI", Build.SUPPORTED_ABIS.joinToString())
        infoCard(body, "硬件 / 主板", "${Build.HARDWARE} / ${Build.BOARD}")
        infoCard(body, "电池", if (battery in 0..100) "$battery%" else "系统未提供")
        infoCard(
            body,
            "运行内存",
            "可用 ${memory.availMem / 1024L / 1024L} MB · 总计 ${memory.totalMem / 1024L / 1024L} MB"
        )
        infoCard(body, "机身存储", "可用 $freeStorage MB · 总计 $totalStorage MB")
        infoCard(
            body,
            "屏幕",
            "${resources.displayMetrics.widthPixels} × ${resources.displayMetrics.heightPixels} px · ${resources.displayMetrics.densityDpi} dpi"
        )
        infoCard(
            body,
            "运行时长",
            "${SystemClock.elapsedRealtime() / 1000L / 60L} 分钟"
        )
    }

    private fun buildRootInfo(body: LinearLayout) {
        section(body, "Root 授权状态")
        infoCard(body, "检测结果", if (rootAvailable) "已获得 su 授权" else "未检测到 Root 授权")
        body.addView(pill("重新检测 Root") { refreshRootStatus() })
        gap(body, 8)
        body.addView(pill("只读环境检查") { checkRootEnvironment() })
        gap(body, 8)
        infoCard(
            body,
            "权限说明",
            "Root 授权由设备上的管理器控制。CLbox 只在用户确认后执行固定维护命令，不提供隐藏进程、绕过签名或规避平台审核功能。"
        )
    }

    private fun refreshRootStatus() {
        if (rootChecking) return
        rootChecking = true
        thread {
            val result = RootShell.hasRoot()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val changed = !rootChecked || rootAvailable != result
                rootChecked = true
                rootChecking = false
                rootAvailable = result
                rootBadge?.text = if (result) "ROOT ✓" else "ROOT 未授权"
                if (changed && (currentScreen == Screen.ROOT || currentScreen == Screen.HOME)) render()
            }
        }
    }

    private fun requireRoot(): Boolean {
        if (!rootAvailable) {
            toast("请先在 Root 管理页检测并授权")
            return false
        }
        if (rootBusy || captureBusy) {
            toast("有维护操作正在运行，请稍候")
            return false
        }
        return true
    }

    private fun runRootAsync(command: String, callback: (String?) -> Unit) {
        if (!requireRoot()) return
        rootBusy = true
        thread {
            val result = RootShell.run(command)
            runOnUiThread {
                rootBusy = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!result.success) {
                    toast("命令未完成：${result.output.take(90).ifBlank { "退出码 ${result.exitCode}" }}")
                }
                callback(if (result.success) result.output else null)
            }
        }
    }

    private fun checkRootEnvironment() {
        if (!requireRoot()) return
        val command = "for p in /data/adb/modules/lsposed /data/adb/modules/riru_lsposed /system/framework/XposedBridge.jar; do if [ -e \$p ]; then echo FOUND:\$p; fi; done"
        runRootAsync(command) { output ->
            val value = output?.ifBlank { "未发现列出的目录或文件" } ?: "读取失败"
            infoDialog("Root / Xposed 目录检查", value + "\n\n目录存在不代表框架正在运行。")
        }
    }

    private fun buildDisplayTools(body: LinearLayout) {
        section(body, "屏幕参数")
        val result = label("点击下方按钮读取当前 wm size / wm density。", 10f, palette().muted)
        body.addView(result)
        gap(body, 8)
        body.addView(pill("读取当前参数") {
            runRootAsync("wm size && wm density") { output ->
                result.text = output ?: "读取失败"
            }
        })
        gap(body, 7)
        body.addView(pill("备份当前参数") { backupDisplayProfile(result) })
        gap(body, 7)
        body.addView(pill("恢复本机备份参数") { restoreDisplayProfile() })
        gap(body, 7)
        body.addView(softPill("恢复系统默认 DPI / 分辨率") { resetDisplayDefaults() })
        gap(body, 9)
        infoCard(
            body,
            "重要",
            "CLbox 只恢复本机此前保存的 override，不猜测出厂 DPI，也不把其他型号的分辨率套用到当前设备。"
        )
    }

    private fun backupDisplayProfile(resultView: TextView) {
        runRootAsync("wm size && wm density") { output ->
            if (output == null) {
                resultView.text = "读取失败，无法备份"
                return@runRootAsync
            }
            val size = Regex("(?m)^Override size:\\s*(\\d+x\\d+)")
                .find(output)?.groupValues?.get(1).orEmpty()
            val density = Regex("(?m)^Override density:\\s*(\\d+)")
                .find(output)?.groupValues?.get(1).orEmpty()
            val hasPhysical = Regex("(?m)^Physical size:\\s*\\d+x\\d+").containsMatchIn(output)
            val hasDpi = Regex("(?m)^Physical density:\\s*\\d+").containsMatchIn(output)
            if (!hasPhysical || !hasDpi) {
                resultView.text = "系统输出不完整，未保存备份\n$output"
                return@runRootAsync
            }
            prefs.edit()
                .putBoolean("display_backup_exists", true)
                .putString("display_size_override", size)
                .putString("display_density_override", density)
                .apply()
            resultView.text = "备份成功\n$output"
            LocalLog.add(this, "备份屏幕参数")
            toast("当前设备屏幕参数已备份")
        }
    }

    private fun restoreDisplayProfile() {
        if (!requireRoot()) return
        if (!prefs.getBoolean("display_backup_exists", false)) {
            toast("尚无本机备份，请先备份")
            return
        }
        confirm(
            "恢复屏幕参数？",
            "将恢复此设备此前备份的分辨率与 DPI。若显示异常，请使用恢复默认功能。"
        ) {
            val size = prefs.getString("display_size_override", "").orEmpty()
            val density = prefs.getString("display_density_override", "").orEmpty()
            if ((size.isNotBlank() && !Regex("[0-9]{2,5}x[0-9]{2,5}").matches(size)) ||
                (density.isNotBlank() && (density.toIntOrNull() ?: -1) !in 50..1200)) {
                toast("备份参数异常，未执行")
                return@confirm
            }
            val sizeCommand = if (size.isBlank()) "wm size reset" else "wm size $size"
            val densityCommand = if (density.isBlank()) "wm density reset" else "wm density $density"
            runRootAsync("$sizeCommand && $densityCommand") { output ->
                toast(if (output != null) "恢复命令已执行，请检查显示效果" else "恢复失败")
                if (output != null) LocalLog.add(this, "恢复备份屏幕参数")
            }
        }
    }

    private fun resetDisplayDefaults() {
        if (!requireRoot()) return
        confirm(
            "恢复系统默认 DPI / 分辨率？",
            "将执行 wm size reset 和 wm density reset。请先确认已备份当前参数。"
        ) {
            runRootAsync("wm size reset && wm density reset") { output ->
                toast(if (output != null) "恢复默认命令已执行" else "恢复失败")
                if (output != null) LocalLog.add(this, "恢复系统默认 DPI / 分辨率")
            }
        }
    }

    private fun buildRotationTools(body: LinearLayout) {
        section(body, "屏幕方向")
        body.addView(pill("自动旋转") { setRotation(null) })
        gap(body, 7)
        body.addView(pill("锁定 0°") { setRotation(0) })
        gap(body, 7)
        body.addView(pill("锁定 90°") { setRotation(1) })
        gap(body, 8)
        infoCard(
            body,
            "说明",
            "修改前会二次确认。部分固件可能覆盖系统旋转设置；如果显示异常，可重新开启自动旋转或恢复默认屏幕参数。"
        )
    }

    private fun setRotation(value: Int?) {
        if (!requireRoot()) return
        val description = when (value) {
            null -> "开启自动旋转"
            0 -> "关闭自动旋转并锁定 0°"
            else -> "关闭自动旋转并锁定 90°"
        }
        confirm("确认旋转设置？", "将$description。") {
            val command = if (value == null) {
                "settings put system accelerometer_rotation 1"
            } else {
                "settings put system accelerometer_rotation 0 && settings put system user_rotation $value"
            }
            runRootAsync(command) { output ->
                toast(if (output != null) "旋转设置命令已执行" else "修改失败或系统不支持")
                if (output != null) LocalLog.add(this, description)
            }
        }
    }

    private fun buildDiagnostics(body: LinearLayout) {
        section(body, "硬件测试")
        val row1 = LinearLayout(this)
        card(row1, "触摸屏", "点击与拖动测试", { navigate(Screen.TOUCH) })
        card(row1, "振动马达", "短振动测试", { testVibrator() })
        body.addView(row1)
        val row2 = LinearLayout(this)
        card(row2, "传感器", "读取系统传感器列表", { navigate(Screen.SENSORS) })
        card(row2, "设备信息", "电池 · 内存 · 存储", { navigate(Screen.DEVICE) })
        body.addView(row2)

        section(body, "CLbox 功能自检")
        body.addView(pill("执行本地自检") {
            val status = arrayListOf("Android API: ${Build.VERSION.SDK_INT}", "链接目录: ${links.size} 条",
                "Root: ${if (rootAvailable) "已授权" else "未授权"}")
            val plain = "CLbox 自检 2.2"
            val pwd = "clbox-self-test-only"
            toast("正在进行本地加密自检…")
            thread {
                val result = try {
                    val encrypted = CryptoBox.encrypt(plain, pwd)
                    val decrypted = CryptoBox.decrypt(encrypted, pwd)
                    val refused = try { CryptoBox.decrypt(encrypted, "incorrect-test-only"); false } catch (_: Exception) { true }
                    if (decrypted == plain && refused) "AES-GCM 往返及错误密码拒绝: 通过"
                    else "AES-GCM: 失败"
                } catch (e: Exception) { "AES-GCM: 失败 ${e.javaClass.simpleName}" }
                status.add(result)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) infoDialog("本地自检", status.joinToString("\n"))
                }
            }
        })
        gap(body, 8)
        section(body, "常见问题修复")
        body.addView(pill("打开小天才系统自检") { openSelfTest() })
        gap(body, 7)
        body.addView(pill("微聊应用信息 / 缓存") { openPackageSettings(ShareBridge.WEICHAT_PACKAGE) })
        gap(body, 7)
        body.addView(pill("好友圈应用信息 / 缓存") { openPackageSettings(ShareBridge.MOMENT_PACKAGE) })
        gap(body, 7)
        body.addView(pill("触摸轨迹开 / 关") { toggleSystemSetting("show_touches", "显示触摸轨迹") })
        gap(body, 7)
        body.addView(pill("系统触摸反馈开 / 关") {
            toggleSystemSetting("haptic_feedback_enabled", "系统触摸反馈")
        })
        gap(body, 7)
        body.addView(pill("Xposed / LSPosed 环境检测") { checkRootEnvironment() })
        gap(body, 7)
        body.addView(pill("ADB 状态与开发者选项") { navigate(Screen.ADB) })
        gap(body, 9)
        infoCard(
            body,
            "数据安全",
            "清理微聊或好友圈时请只在系统应用信息页操作缓存，不要随意清除应用数据，以免丢失聊天记录和本地文件。"
        )
    }

    private fun toggleSystemSetting(key: String, displayName: String) {
        if (!requireRoot()) return
        val current = try {
            Settings.System.getInt(contentResolver, key, 0) == 1
        } catch (_: Exception) {
            false
        }
        val next = if (current) 0 else 1
        confirm(
            "${if (current) "关闭" else "开启"}$displayName？",
            "此操作会修改系统设置，可再次切换恢复。"
        ) {
            runRootAsync("settings put system $key $next") { output ->
                toast(if (output != null) "设置命令已执行" else "修改失败")
                LocalLog.add(this, "${if (next == 1) "开启" else "关闭"}$displayName")
            }
        }
    }

    private fun buildTouchTest(body: LinearLayout) {
        section(body, "触摸测试", "在下方区域点按和滑动")
        val pad = TouchTestView(this).apply {
            background = rounded(palette().surface, 18)
        }
        body.addView(pad, LinearLayout.LayoutParams(-1, dp(230)))
        gap(body, 8)
        infoCard(body, "测试方法", "检查触摸区域是否有明显断触、偏移或异常拖动。")
    }

    @Suppress("DEPRECATION")
    private fun testVibrator() {
        try {
            val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (!vibrator.hasVibrator()) {
                toast("设备没有可用振动器")
                return
            }
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(130, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                vibrator.vibrate(130L)
            }
            LocalLog.add(this, "振动马达测试")
        } catch (_: Exception) {
            toast("振动测试失败")
        }
    }

    private fun buildSensors(body: LinearLayout) {
        section(body, "系统传感器")
        val manager = getSystemService(SENSOR_SERVICE) as android.hardware.SensorManager
        val sensors = manager.getSensorList(android.hardware.Sensor.TYPE_ALL)
        infoCard(body, "数量", "${sensors.size} 个")
        sensors.forEach { sensor ->
            infoCard(
                body,
                sensor.name,
                "${sensor.vendor} · type ${sensor.type} · version ${sensor.version}"
            )
        }
    }

    private fun buildAdbTools(body: LinearLayout) {
        section(body, "ADB 状态")
        val state = label("点击读取当前调试状态。", 10f, palette().muted)
        body.addView(state)
        gap(body, 8)
        body.addView(pill("读取 ADB 状态") {
            if (!requireRoot()) return@pill
            runRootAsync("settings get global adb_enabled; getprop service.adb.tcp.port") { output ->
                state.text = output ?: "读取失败"
            }
        })
        gap(body, 7)
        body.addView(pill("打开开发者选项") {
            openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        })
        gap(body, 8)
        infoCard(
            body,
            "安全建议",
            "本版不自动开放无线 ADB 端口。调试端口会增加设备被局域网访问的风险，请仅在可信网络中通过系统开发者选项管理。"
        )
    }

    private fun buildAdvancedTools(body: LinearLayout) {
        section(body, "CLbox Gen 2 高级工具")
        val row1 = LinearLayout(this)
        card(row1, "省电模式", "减少动画与后台活动", { navigate(Screen.POWER) })
        card(row1, "Wi-Fi ADB", "安全开启 / 关闭调试", { navigate(Screen.WIFI_ADB) })
        body.addView(row1)
        val row2 = LinearLayout(this)
        card(row2, "Activity 管理器", "前台任务与 Activity", { navigate(Screen.ACTIVITY_MANAGER) })
        card(row2, "抓包工具", "限时 tcpdump / PCAP", { navigate(Screen.PACKET_CAPTURE) })
        body.addView(row2)
        val row3 = LinearLayout(this)
        card(row3, "HTTP 数据工具", "AES-GCM / Base64 / URL", { navigate(Screen.HTTP_TOOLS) })
        card(row3, "官方分享 SDK", "官方 AppKey / SDK 状态", { navigate(Screen.OFFICIAL_SHARE) })
        body.addView(row3)
        gap(body, 8)
        infoCard(
            body,
            "安全设计",
            "抓包只做短时、用户确认的本机网络诊断；不会解密 TLS/HTTPS、安装中间人证书或拦截其他设备流量。"
        )
    }

    private fun buildPowerTools(body: LinearLayout) {
        section(body, "省电模式")
        val manager = getSystemService(POWER_SERVICE) as PowerManager
        infoCard(
            body,
            "Android 系统省电模式",
            if (manager.isPowerSaveMode) "当前已开启" else "当前未开启"
        )
        val lowPowerSwitch = Switch(this).apply {
            text = "CLbox 低功耗界面"
            textSize = 12f
            setTextColor(palette().text)
            isChecked = prefs.getBoolean("low_power_mode", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("low_power_mode", checked).apply()
                LocalLog.add(this@MainActivity, if (checked) "开启 CLbox 低功耗界面" else "关闭 CLbox 低功耗界面")
                render()
                toast(if (checked) "已减少页面转场动画" else "已恢复页面动画")
            }
        }
        body.addView(lowPowerSwitch)
        gap(body, 8)
        val dim = Switch(this).apply {
            text = "CLbox 界面降低亮度"
            textSize = 12f
            setTextColor(palette().text)
            isChecked = prefs.getBoolean("dim_screen", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("dim_screen", checked).apply()
                applySystemBars()
            }
        }
        body.addView(dim)
        gap(body, 8)
        body.addView(pill("打开系统省电设置") {
            openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        })
        gap(body, 7)
        body.addView(softPill("查看应用电池优化设置") {
            openSettings(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        })
        gap(body, 9)
        infoCard(
            body,
            "CLbox 低功耗策略",
            "开启后跳过装饰性页面转场动画，减少 UI 重绘。不会擅自修改 CPU 频率、温控、系统省电策略或其他应用的后台权限。"
        )
        infoCard(
            body,
            "续航建议",
            "降低屏幕亮度、缩短息屏时间；抓包、无线 ADB、持续传感器测试完成后及时关闭。"
        )
    }

    private fun buildWifiAdbTools(body: LinearLayout) {
        section(body, "Wi-Fi ADB")
        val state = label("点击读取 ADB 状态与 WLAN 地址。", 10f, palette().muted)
        body.addView(state)
        gap(body, 7)
        body.addView(pill("读取 ADB / 网络状态") {
            if (!requireRoot()) return@pill
            runRootAsync(
                "settings get global adb_enabled; getprop service.adb.tcp.port; ip -4 addr show wlan0; ip route"
            ) { output ->
                state.text = output ?: "读取失败"
            }
        })
        gap(body, 7)
        body.addView(pill("打开系统无线调试设置") {
            openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        })
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            gap(body, 7)
            body.addView(softPill("Root 开启 TCP ADB · 5555") {
                if (!requireRoot()) return@softPill
                confirm(
                    "开启无线 ADB？",
                    "仅在你自己的可信 Wi-Fi 网络中使用。开启后，同一局域网内具备配对/授权条件的设备可能访问 ADB。用完请关闭。"
                ) {
                    runRootAsync(
                        "if [ \"\$(getprop ro.adb.secure)\" != 1 ]; then echo ADB_AUTH_REQUIRED; exit 1; fi; setprop service.adb.tcp.port 5555 && stop adbd && start adbd && getprop service.adb.tcp.port && ip -4 addr show wlan0"
                    ) { output ->
                        state.text = output ?: "开启失败；请检查 Root 授权与系统 adbd 服务"
                        LocalLog.add(this, "尝试开启 Wi-Fi ADB 5555")
                    }
                }
            })
            gap(body, 7)
            body.addView(softPill("关闭 TCP ADB") {
                if (!requireRoot()) return@softPill
                confirm("关闭无线 ADB？", "将恢复 TCP ADB 默认关闭状态。") {
                    runRootAsync(
                        "setprop service.adb.tcp.port -1 && stop adbd && start adbd && getprop service.adb.tcp.port"
                    ) { output ->
                        state.text = output ?: "关闭失败"
                        LocalLog.add(this, "关闭 Wi-Fi ADB TCP 端口")
                    }
                }
            })
        } else {
            gap(body, 8)
            infoCard(
                body,
                "Android 11 及以上",
                "请在系统无线调试页面完成配对码 / 配对端口流程。CLbox 不会绕过配对或 ADB 授权。"
            )
        }
        gap(body, 8)
        infoCard(
            body,
            "安全提示",
            "不要在公共 Wi-Fi 开启 TCP 5555；不要把配对码、ADB 公钥或调试端口截图发给陌生人。离开可信网络前请关闭调试。"
        )
    }

    private fun buildActivityManager(body: LinearLayout) {
        section(body, "Activity / 任务检查")
        val foreground = label("尚未读取前台 Activity。", 10f, palette().muted)
        body.addView(foreground)
        gap(body, 7)
        body.addView(pill("读取当前前台 Activity") {
            if (!requireRoot()) return@pill
            runRootAsync(
                "dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity|mFocusedApp' | head -n 20"
            ) { output ->
                foreground.text = output?.ifBlank { "系统未返回前台 Activity 信息" } ?: "读取失败"
            }
        })
        gap(body, 8)
        section(body, "当前应用任务")
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val tasks = try {
            manager.appTasks.mapNotNull { task ->
                val info = task.taskInfo
                val base = info.baseActivity?.flattenToShortString()
                val top = info.topActivity?.flattenToShortString()
                "任务 ${info.id} · ${top ?: base ?: "未知 Activity"}"
            }
        } catch (_: Exception) {
            emptyList()
        }
        if (tasks.isEmpty()) {
            infoCard(body, "任务信息", "当前系统未提供可读取的任务列表。")
        } else {
            tasks.forEachIndexed { index, item ->
                infoCard(body, "本应用任务 ${index + 1}", item)
            }
        }
        gap(body, 8)
        body.addView(pill("打开应用管理器") { navigate(Screen.APPS) })
        gap(body, 7)
        body.addView(softPill("查看本机公开启动入口") {
            val entries = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.exported && it.activityInfo.enabled }
                .sortedBy { it.loadLabel(packageManager).toString() }
            val titles = entries.map { "${it.loadLabel(packageManager)}\n${it.activityInfo.packageName}" }.toTypedArray()
            if (entries.isEmpty()) toast("未找到公开启动入口")
            else AlertDialog.Builder(this).setTitle("选择应用")
                .setItems(titles) { _, index ->
                    val entry = entries[index].activityInfo
                    infoDialog("公开 Activity", "${entry.packageName}/${entry.name}")
                }.setNegativeButton("关闭", null).show()
        })
        infoCard(
            body,
            "限制说明",
            "Android 对第三方应用的任务与进程可见性有限。本页只读取当前任务和前台 Activity，不提供强杀进程、结束系统任务或停止微聊/好友圈服务的功能。"
        )
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    private fun buildPacketCapture(body: LinearLayout) {
        section(body, "本机网络抓包")
        infoCard(
            body,
            "工作方式",
            "需要设备已安装 tcpdump，并有 Root 授权。CLbox 只运行限时抓包，默认截断每个数据包长度，生成 PCAP 文件供你在 Wireshark 中查看。"
        )
        var selectedFilter = "tcp"
        val filterLabel = label("当前过滤器：TCP", 11f, palette().accent, true)
        body.addView(filterLabel)
        gap(body, 6)
        val filters = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val filterOptions = listOf(
            "TCP" to "tcp",
            "DNS" to "udp port 53",
            "HTTP" to "tcp port 80",
            "全部 IP" to "ip"
        )
        filterOptions.forEach { (title, expression) ->
            filters.addView(
                softPill(title) {
                    selectedFilter = expression
                    filterLabel.text = "当前过滤器：$title"
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply {
                    marginEnd = dp(3)
                }
            )
        }
        body.addView(filters)
        gap(body, 8)
        val result = label("尚未开始抓包。", 10f, palette().muted)
        body.addView(result)
        gap(body, 7)
        body.addView(pill("开始 20 秒抓包") {
            if (!requireRoot()) return@pill
            confirm(
                "开始抓包？",
                "只抓取本机网络 20 秒。抓包文件可能包含 IP、DNS 查询及未加密 HTTP 数据。请只分析你自己的设备与获准流量。CLbox 不解密 TLS/HTTPS。"
            ) {
                if (!requireRoot()) return@confirm
                val captureDir = File(filesDir, "captures")
                if (!captureDir.exists() && !captureDir.mkdirs()) {
                    toast("无法创建抓包目录")
                    return@confirm
                }
                val captureFile = File(captureDir, "clbox_${System.currentTimeMillis()}.pcap")
                val path = shellQuote(captureFile.absolutePath)
                val filter = selectedFilter
                val command = """
                    if ! command -v tcpdump >/dev/null 2>&1; then echo NO_TCPDUMP; exit 0; fi
                    if ! command -v timeout >/dev/null 2>&1; then echo NO_TIMEOUT; exit 0; fi
                    timeout 20 tcpdump -n -i any -s 96 -c 5000 -w $path $filter
                    capture_code=${'$'}?
                    chown ${android.os.Process.myUid()} $path 2>/dev/null && chmod 600 $path 2>/dev/null
                    echo CAPTURE_EXIT=${'$'}capture_code
                    ls -l $path 2>/dev/null
                    case "${'$'}capture_code" in 0|124|143) exit 0 ;; *) exit 1 ;; esac
                """.trimIndent()
                captureBusy = true
                result.text = "抓包中…请等待约 20 秒"
                thread {
                    val commandResult = RootShell.run(command)
                    runOnUiThread {
                        captureBusy = false
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        val output = commandResult.output
                        when {
                            output.contains("NO_TCPDUMP") -> result.text =
                                "未检测到 tcpdump。请从可信来源为当前 CPU 架构安装 tcpdump 后重试。"
                            output.contains("NO_TIMEOUT") -> result.text =
                                "系统缺少 timeout 命令，无法安全限制抓包时长；已停止本次操作。"
                            captureFile.canRead() && captureFile.length() > 24L && commandResult.success -> {
                                prefs.edit().putString("last_capture_file", captureFile.absolutePath).apply()
                                result.text = "抓包完成：${captureFile.name} · ${captureFile.length()} 字节\n$output"
                                LocalLog.add(this, "生成 PCAP：${captureFile.name}")
                            }
                            else -> result.text = "抓包失败或没有捕获到数据包。\n$output"
                        }
                    }
                }
            }
        })
        gap(body, 7)
        body.addView(softPill("分享最近一次 PCAP 文件") {
            val path = prefs.getString("last_capture_file", null)
            val file = path?.let { File(it) }
            if (file == null || !file.exists() || !file.canRead()) {
                toast("还没有可分享的抓包文件")
            } else {
                try {
                    val uri = FileProvider.getUriForFile(
                        this,
                        "$packageName.fileprovider",
                        file
                    )
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.tcpdump.pcap"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newUri(contentResolver, file.name, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(send, "导出 PCAP"))
                } catch (_: Exception) {
                    toast("无法导出抓包文件")
                }
            }
        })
        gap(body, 8)
        infoCard(
            body,
            "隐私与限制",
            "抓包可能记录访问域名、IP 和明文 HTTP 内容。不要抓取他人设备或未获授权的网络；TLS 加密内容仍保持加密，本工具不提供中间人证书或 HTTPS 解密。"
        )
    }

    private fun buildHttpTools(body: LinearLayout) {
        section(body, "HTTP / 文本数据工具")
        val source = input("输入 HTTP Body、JSON、文本或 URL", true)
        body.addView(source, LinearLayout.LayoutParams(-1, -2))
        gap(body, 7)
        val passphrase = input("AES-GCM 密码（至少 8 个字符）").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        body.addView(passphrase, LinearLayout.LayoutParams(-1, -2))
        gap(body, 7)
        val output = label("转换结果显示在这里。", 10f, palette().text).apply {
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = rounded(palette().surface, 14)
            isTextSelectable = true
        }
        body.addView(output, LinearLayout.LayoutParams(-1, -2))
        gap(body, 7)
        val encrypt = pill("AES-GCM 加密") {
            val plain = source.text.toString()
            val password = passphrase.text.toString()
            if (plain.isBlank()) toast("请先输入要加密的内容")
            else if (password.length < 8) toast("密码至少需要 8 个字符")
            else {
                output.text = "加密中…"
                thread {
                    val value = try { CryptoBox.encrypt(plain, password) } catch (e: Exception) {
                        "加密失败：${e.message ?: "未知错误"}"
                    }
                    runOnUiThread { output.text = value }
                }
            }
        }
        body.addView(encrypt)
        gap(body, 6)
        body.addView(softPill("AES-GCM 解密") {
            val cipherText = source.text.toString()
            val password = passphrase.text.toString()
            if (cipherText.isBlank()) toast("请先粘贴 CLbox 密文")
            else if (password.length < 8) toast("密码至少需要 8 个字符")
            else {
                output.text = "解密中…"
                thread {
                    val value = try { CryptoBox.decrypt(cipherText, password) } catch (e: Exception) {
                        "解密失败：密码错误或密文已损坏"
                    }
                    runOnUiThread { output.text = value }
                }
            }
        })
        gap(body, 7)
        val transformRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        transformRow.addView(
            softPill("URL 编码") {
                output.text = try {
                    URLEncoder.encode(source.text.toString(), "UTF-8")
                } catch (e: Exception) { "编码失败：${e.message}" }
            },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
        )
        transformRow.addView(
            softPill("URL 解码") {
                output.text = try {
                    URLDecoder.decode(source.text.toString(), "UTF-8")
                } catch (e: Exception) { "解码失败：${e.message}" }
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        body.addView(transformRow)
        gap(body, 7)
        val base64Row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        base64Row.addView(
            softPill("Base64 编码") {
                output.text = android.util.Base64.encodeToString(
                    source.text.toString().toByteArray(Charsets.UTF_8),
                    android.util.Base64.NO_WRAP
                )
            },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
        )
        base64Row.addView(
            softPill("Base64 解码") {
                output.text = try {
                    String(
                        android.util.Base64.decode(source.text.toString().trim(), android.util.Base64.DEFAULT),
                        Charsets.UTF_8
                    )
                } catch (_: Exception) { "Base64 数据格式无效" }
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        body.addView(base64Row)
        gap(body, 7)
        body.addView(softPill("SHA-256 摘要") {
            output.text = java.security.MessageDigest.getInstance("SHA-256")
                .digest(source.text.toString().toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 255) }
        })
        gap(body, 7)
        body.addView(softPill("格式化 JSON") {
            val raw = source.text.toString().trim()
            output.text = try {
                if (raw.startsWith("[")) org.json.JSONArray(raw).toString(2)
                else org.json.JSONObject(raw).toString(2)
            } catch (_: Exception) { "JSON 格式无效" }
        })
        gap(body, 7)
        body.addView(softPill("复制结果") {
            val value = output.text.toString()
            if (value.isBlank()) toast("没有可复制的结果") else copyText(value)
        })
        gap(body, 8)
        infoCard(
            body,
            "重要边界",
            "AES-GCM 只加密/解密你主动输入的文本或 HTTP Body。它不会抓取网络 HTTPS 流量、破解 TLS、读取其他 App 的密钥或解密第三方通信。"
        )
    }

    private fun buildOfficialShareInfo(body: LinearLayout) {
        section(body, "当前固件分享入口")
        for ((title, target) in listOf("好友圈" to ShareBridge.MOMENT_PACKAGE, "微聊" to ShareBridge.WEICHAT_PACKAGE)) {
            val supported = listOf("text/plain" to "文字", "image/*" to "图片", "video/*" to "视频",
                "audio/*" to "音频", "application/vnd.android.package-archive" to "APK")
                .filter { ShareBridge.supported(this, target, it.first) }.joinToString("、") { it.second }
            infoCard(body, title, supported.ifBlank { "未发现公开 ACTION_SEND 入口" })
        }
        section(body, "小天才官方分享 SDK")
        val status = OfficialXtcShareGateway.status(
            BuildConfig.XTC_SHARE_SDK_PRESENT,
            BuildConfig.XTC_SHARE_APP_KEY.isNotBlank()
        )
        infoCard(body, "SDK 状态", if (status.sdkPresent) "检测到工程配置了官方 SDK AAR" else "尚未添加官方 SDK AAR")
        infoCard(body, "AppKey 状态", if (status.appKeyConfigured) "已配置官方签发的 AppKey" else "尚未配置官方签发的 AppKey")
        infoCard(body, "接入说明", status.message)
        body.addView(pill("打开小天才官方分享 API 文档") {
            ShareBridge.openUrl(this, "https://developer.okii.com/docs/develop/03-function.html")
        })
        gap(body, 7)
        body.addView(softPill("查看 SDK 文件放置说明") {
            infoDialog(
                "SDK 接入",
                "请将小天才官方提供的 xtc-share-sdk.aar 放入 app/libs/，并通过 Gradle 属性 xtcShareAppKey 或 GitHub Actions Secret XTC_SHARE_APP_KEY 配置官方分配给 CLbox 的 AppKey。"
            )
        })
        gap(body, 8)
        infoCard(
            body,
            "官方 API 使用原则",
            "仅调用小天才公开文档和官方 SDK 支持的对象、场景与回调。没有官方 AppKey 或 SDK 时不伪造成功、不修改 AppKey 校验、不通过 LSPosed Hook 替换参数。"
        )
        infoCard(
            body,
            "当前分享状态",
            "文字/链接与图片已加入官方公开 API 反射桥接；没有 AAR / AppKey 时使用 Android 标准分享。官方回调生命周期和各固件兼容性仍需使用小天才 AAR / Demo 真机验证。"
        )
    }

    private fun buildEntertainment(body: LinearLayout) {
        section(body, "轻量娱乐")
        val prefs = getSharedPreferences("clbox_fun", MODE_PRIVATE)
        val wooden = prefs.getInt("wooden_fish", 0)
        infoCard(body, "电子木鱼", "累计敲击 $wooden 次")
        body.addView(pill("敲一下 · 功德 +1") {
            val next = prefs.getInt("wooden_fish", 0) + 1
            prefs.edit().putInt("wooden_fish", next).apply()
            render()
        })
        gap(body, 8)
        body.addView(pill("抛硬币") {
            val result = if (kotlin.random.Random.nextBoolean()) "正面" else "反面"
            infoDialog("抛硬币", result)
            LocalLog.add(this, "抛硬币：$result")
        })
        gap(body, 7)
        body.addView(pill("摇骰子") {
            val result = (1..6).random()
            infoDialog("摇骰子", "点数：$result")
            LocalLog.add(this, "摇骰子：$result")
        })
        gap(body, 7)
        body.addView(pill("2048 小游戏") {
            infoDialog("2048", "轻量版小游戏将在后续版本加入。")
        })
    }

    private fun buildLogs(body: LinearLayout) {
        section(body, "本机操作记录", "最多保留最近 80 条，不上传")
        body.addView(softPill("清空记录") {
            confirm("清空操作记录？", "此操作无法撤销。") {
                LocalLog.clear(this)
                render()
            }
        })
        gap(body, 8)
        val logs = LocalLog.read(this)
        if (logs.isEmpty()) {
            infoCard(body, "暂无记录", "执行分享或设备维护操作后会在这里显示记录。")
        } else {
            logs.forEach { entry ->
                infoCard(body, "记录", entry)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun buildApps(body: LinearLayout) {
        section(body, "已安装应用", "普通应用可启动、查看详情；冻结仅对第三方应用开放")
        val search = input("搜索应用名称或包名")
        body.addView(search, LinearLayout.LayoutParams(-1, -2))
        gap(body, 6)
        val showSystemSwitch = Switch(this).apply {
            text = "显示系统应用"
            textSize = 11f
            setTextColor(palette().text)
            isChecked = showSystemApps
        }
        body.addView(showSystemSwitch)
        gap(body, 7)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        var visibleAppCount = 24

        fun renderApps() {
            list.removeAllViews()
            val pm = packageManager
            val installed = try {
                pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
            } catch (_: Exception) {
                pm.getInstalledApplications(0)
            }
            val filtered = installed
                .filter { showSystemApps || (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
                .filter {
                    val name = try { pm.getApplicationLabel(it).toString() } catch (_: Exception) { it.packageName }
                    appSearchQuery.isBlank() ||
                        name.contains(appSearchQuery, true) ||
                        it.packageName.contains(appSearchQuery, true)
                }
                .sortedBy {
                    try { pm.getApplicationLabel(it).toString().lowercase(Locale.ROOT) }
                    catch (_: Exception) { it.packageName }
                }
                .take(120)

            val shown = filtered.take(visibleAppCount)
            infoCard(list, "应用数量", "显示 ${shown.size} / ${filtered.size} 个匹配应用")
            shown.forEach { app ->
                val system = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val protected = isProtectedPackage(app.packageName) || system
                val enabled = try {
                    val state = pm.getApplicationEnabledSetting(app.packageName)
                    state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
                        state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER &&
                        state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED && app.enabled
                } catch (_: Exception) {
                    app.enabled
                }
                val appName = try { pm.getApplicationLabel(app).toString() } catch (_: Exception) {
                    app.packageName
                }
                val p = palette()
                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(9), dp(10), dp(9))
                    background = rounded(p.surface, 16)
                }
                val titleRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val icon = ImageView(this).apply {
                    try { setImageDrawable(pm.getApplicationIcon(app)) } catch (_: Exception) {}
                }
                titleRow.addView(icon, LinearLayout.LayoutParams(dp(28), dp(28)))
                val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                names.addView(label(appName, 11f, p.text, true))
                names.addView(label(app.packageName, 8f, p.muted))
                titleRow.addView(
                    names,
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) }
                )
                titleRow.addView(label(if (system) "系统" else "用户", 9f, p.muted))
                box.addView(titleRow)
                gap(box, 7)
                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                actions.addView(
                    softPill("打开") {
                        val launch = pm.getLaunchIntentForPackage(app.packageName)
                        if (launch != null) {
                            try { startActivity(launch) } catch (_: Exception) { toast("无法启动此应用") }
                        } else toast("此应用没有启动入口")
                    },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
                )
                actions.addView(
                    softPill("详情") { openPackageSettings(app.packageName) },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
                )
                if (!protected) {
                    actions.addView(
                        softPill(if (enabled) "冻结" else "解冻") {
                            setAppFrozen(app.packageName, !enabled)
                        },
                        LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
                    )
                    actions.addView(
                        softPill("卸载") { requestUninstall(app.packageName, appName) },
                        LinearLayout.LayoutParams(0, -2, 1f)
                    )
                }
                box.addView(actions)
                if (!protected) {
                    gap(box, 6)
                    val shareActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    shareActions.addView(
                        softPill("分享应用信息") { shareAppInfo(app, appName) },
                        LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) }
                    )
                    shareActions.addView(
                        softPill("分享 APK") { shareInstalledApk(app, appName) },
                        LinearLayout.LayoutParams(0, -2, 1f)
                    )
                    box.addView(shareActions)
                }
                val lp = LinearLayout.LayoutParams(-1, -2)
                lp.bottomMargin = dp(6)
                list.addView(box, lp)
            }
            if (shown.size < filtered.size) {
                gap(list, 3)
                list.addView(pill("加载更多（${filtered.size - shown.size}）") {
                    visibleAppCount += 24
                    renderApps()
                })
            }
        }

        search.setText(appSearchQuery)
        showSystemSwitch.setOnCheckedChangeListener { _, checked ->
            showSystemApps = checked
            visibleAppCount = 24
            renderApps()
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                appSearchQuery = s?.toString().orEmpty()
                visibleAppCount = 24
                renderApps()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        renderApps()
    }

    private fun isProtectedPackage(packageName: String): Boolean {
        return packageName == this.packageName || protectedPackages.contains(packageName) ||
            packageName.startsWith("com.xtc.") ||
            packageName.startsWith("com.android.") ||
            packageName.startsWith("com.google.android.")
    }

    private fun setAppFrozen(packageName: String, freeze: Boolean) {
        if (!requireRoot()) return
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        val ime = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
        val systemApp = try { (packageManager.getApplicationInfo(packageName, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0 } catch (_: Exception) { true }
        if (!RootShell.isSafePackageName(packageName) || isProtectedPackage(packageName) || systemApp || packageName == home || packageName == ime) {
            toast("为避免手表无法启动，此应用不允许冻结")
            return
        }
        confirm(
            if (freeze) "冻结应用？" else "解冻应用？",
            "$packageName\n冻结会停止应用运行，但不删除数据。若依赖此应用的功能异常，请立即解冻。"
        ) {
            val command = if (freeze) {
                "pm disable-user --user 0 $packageName"
            } else {
                "pm enable $packageName"
            }
            runRootAsync(command) { output ->
                toast(if (output != null) "命令已执行，请刷新应用列表" else "操作失败")
                if (output != null) LocalLog.add(this, "${if (freeze) "冻结" else "解冻"}应用：$packageName")
                render()
            }
        }
    }

    private fun requestUninstall(packageName: String, appName: String) {
        if (isProtectedPackage(packageName)) {
            toast("系统关键应用受保护")
            return
        }
        confirm("卸载 $appName？", "将打开 Android 系统卸载确认页面。") {
            try {
                startActivity(
                    Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
                toast("无法打开系统卸载页面")
            }
        }
    }

    private fun copyText(value: String) {
        try {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("CLbox", value))
            toast("已复制，可以粘贴到好友圈或微聊")
        } catch (_: Exception) {
            toast("复制失败")
        }
    }

    @Suppress("DEPRECATION")
    private fun shareAppInfo(app: ApplicationInfo, appName: String) {
        val version = try {
            packageManager.getPackageInfo(app.packageName, 0).versionName ?: "未知"
        } catch (_: Exception) {
            "未知"
        }
        val message = "应用：$appName\n包名：${app.packageName}\n版本：$version"
        ShareBridge.shareText(this, message, chooserTitle = "分享应用信息")
        LocalLog.add(this, "分享应用信息：${app.packageName}")
    }

    private fun shareInstalledApk(app: ApplicationInfo, appName: String) {
        if ((app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 || isProtectedPackage(app.packageName)) {
            toast("系统或受保护应用不支持导出 APK")
            return
        }
        toast("正在准备 APK…")
        thread {
            try {
                if (!app.splitSourceDirs.isNullOrEmpty()) {
                    runOnUiThread { toast("该应用采用拆分 APK，单独导出 base.apk 无法安装") }
                    return@thread
                }
                val source = File(app.sourceDir)
                val directory = File(cacheDir, "shared_apks")
                if (!directory.exists() && !directory.mkdirs()) {
                    throw IllegalStateException("无法创建临时目录")
                }
                val safeName = app.packageName.replace(Regex("[^A-Za-z0-9_.]"), "_")
                val output = File(directory, "${safeName}_${System.currentTimeMillis()}.apk")
                source.inputStream().use { input ->
                    output.outputStream().use { target -> input.copyTo(target) }
                }
                runOnUiThread {
                    try {
                        val uri = FileProvider.getUriForFile(
                            this,
                            "$packageName.fileprovider",
                            output
                        )
                        ShareBridge.shareUri(
                            this,
                            uri,
                            "application/vnd.android.package-archive",
                            chooserTitle = "分享 $appName 安装包"
                        )
                        LocalLog.add(this, "分享 APK：${app.packageName}")
                    } catch (_: Exception) {
                        toast("APK 分享失败")
                    }
                }
            } catch (_: Exception) {
                runOnUiThread { toast("读取 APK 失败") }
            }
        }
    }

    private fun buildNetworkTools(body: LinearLayout) {
        section(body, "本机网络诊断")
        val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val network = cm.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val props = network?.let { cm.getLinkProperties(it) }
        val type = when {
            caps == null -> "未连接"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "移动网络"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "以太网"
            else -> "其他网络"
        }
        infoCard(body, "活动网络", type)
        infoCard(body, "互联网验证", if (caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) "Android 已验证" else "未验证 / 系统未提供")
        infoCard(body, "网络接口", props?.interfaceName ?: "未知")
        infoCard(body, "IP 地址", props?.linkAddresses?.joinToString("\n") ?: "未知")
        infoCard(body, "DNS", props?.dnsServers?.joinToString("\n") { it.hostAddress ?: "未知" } ?: "未知")
        body.addView(pill("刷新网络状态") { render() })
        gap(body, 7)
        body.addView(softPill("打开 Wi-Fi 设置") { openSettings(Settings.ACTION_WIFI_SETTINGS) })
        gap(body, 7)
        body.addView(softPill("打开网络设置") { openSettings(Settings.ACTION_WIRELESS_SETTINGS) })
    }

    private fun buildStorageTools(body: LinearLayout) {
        section(body, "本机存储")
        val stat = StatFs(filesDir.absolutePath)
        val dirs = listOf(File(cacheDir, "shared_apks"), File(cacheDir, "xtc_share_images"))
        val captureDir = File(filesDir, "captures")
        fun bytes(dir: File): Long = dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        infoCard(body, "可用空间", "${stat.availableBytes / 1048576L} MB")
        infoCard(body, "CLbox 分享缓存", "${dirs.sumOf { bytes(it) } / 1024L} KB")
        infoCard(body, "CLbox 本地 PCAP", "${bytes(captureDir) / 1024L} KB")
        body.addView(pill("清除 CLbox 分享缓存") {
            confirm("清除临时文件？", "只清理 CLbox 暂存的 APK 与图片；不会清除好友圈、微聊或其他应用的数据。") {
                val files = dirs.flatMap { it.listFiles()?.filter { f -> f.isFile } ?: emptyList() }
                val count = files.count { it.delete() }
                toast("删除 $count / ${files.size} 个文件")
                render()
            }
        })
        gap(body, 7)
        body.addView(softPill("清理本机 PCAP") {
            if (captureBusy) { toast("抓包正在运行"); return@softPill }
            confirm("删除本机 PCAP？", "仅删除 CLbox 自己创建的本机抓包文件。") {
                val files = captureDir.listFiles()?.filter { it.isFile && it.extension == "pcap" } ?: emptyList()
                val count = files.count { it.delete() }
                prefs.edit().remove("last_capture_file").apply()
                toast("删除 $count / ${files.size} 个文件")
                render()
            }
        })
        gap(body, 7)
        body.addView(softPill("打开系统存储设置") { openSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) })
    }

    private fun buildAbout(body: LinearLayout) {
        section(body, "CLbox ${BuildConfig.VERSION_NAME}")
        infoCard(body, "应用 ID", "cn.clbox.toolbox")
        infoCard(body, "目标设备", "小天才 Z7 / Z8 / Z9 / Z10")
        infoCard(body, "最低 Android", "API 23（Android 6.0）")
        infoCard(body, "当前系统", "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
        infoCard(body, "内置链接", "${links.size} 个不同 URL")
        infoCard(
            body,
            "分享实现",
            "官方 SDK AAR 与正式 AppKey 配置后，文字/链接和图片优先调用官方公开 Share API；其它类型按支持情况回退系统 Chooser。"
        )
        infoCard(
            body,
            "未实现 / 待验证",
            "IUT 专用积分转移、专用音乐卡片、厂商私有分享参数、云控修改和 Z7–Z10 真机兼容测试。"
        )
        infoCard(
            body,
            "隐私",
            "不含广告 SDK、统计 SDK 或后台上传逻辑。链接库为本地 JSON 资源。"
        )
    }

    private fun chooseWallpaper() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            startActivityForResult(intent, requestWallpaper)
        } catch (_: Exception) {
            toast("当前系统没有可用的图片选择器")
        }
    }

    private fun loadWallpaper(): Bitmap? {
        val raw = prefs.getString("wallpaper_uri", null) ?: return null
        if (raw == wallpaperCacheUri && wallpaperCache != null) return wallpaperCache
        return try {
            val uri = Uri.parse(raw)
            val options = BitmapFactory.Options().apply { inSampleSize = 8 }
            val decoded = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            wallpaperCacheUri = raw
            wallpaperCache = decoded
            decoded
        } catch (_: Exception) {
            null
        }
    }

    private fun openSelfTest() {
        try {
            val launch = packageManager.getLaunchIntentForPackage("com.xtc.selftest")
            if (launch == null) {
                toast("未找到小天才系统自检应用")
            } else {
                startActivity(launch)
                LocalLog.add(this, "打开小天才系统自检")
            }
        } catch (_: Exception) {
            toast("无法打开系统自检")
        }
    }

    private fun openPackageSettings(packageName: String) {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (_: Exception) {
            toast("无法打开应用信息页面")
        }
    }

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action))
        } catch (_: Exception) {
            toast("当前系统不支持此设置入口")
        }
    }

    private fun confirm(title: String, message: String, action: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("取消", null)
            .setPositiveButton("确认") { _, _ -> action() }
            .show()
    }

    private fun infoDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("确定", null)
            .show()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun navigate(screen: Screen) {
        if (screen == currentScreen) return
        history.add(currentScreen)
        currentScreen = screen
        render()
    }

    private fun goBack() {
        if (history.isEmpty()) {
            currentScreen = Screen.HOME
        } else {
            currentScreen = history.removeAt(history.lastIndex)
        }
        render()
    }

    private fun switchTab(screen: Screen) {
        if (screen !in tabScreens) return
        history.clear()
        currentScreen = screen
        render()
    }

    private fun handleSwipe(dx: Float): Boolean {
        if (transitioning) return true
        if (history.isNotEmpty()) {
            if (dx > 0) {
                transitionTo(dx) { goBack() }
                return true
            }
            return false
        }
        val index = tabScreens.indexOf(currentScreen)
        if (index < 0) {
            if (dx > 0) { transitionTo(dx) { goBack() }; return true }
            return false
        }
        val next = if (dx < 0) index + 1 else index - 1
        if (next !in tabScreens.indices) return false
        val target = tabScreens[next]
        transitionTo(dx) { switchTab(target) }
        return true
    }

    private fun transitionTo(dx: Float, change: () -> Unit) {
        if (prefs.getBoolean("low_power_mode", false)) {
            change()
            return
        }
        val old = renderedContent
        if (old == null) {
            change()
            return
        }
        transitioning = true
        old.animate().cancel()
        val sign = if (dx < 0f) -1f else 1f
        old.animate()
            .alpha(0.86f)
            .translationX(dp(18).toFloat() * sign)
            .setDuration(95L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                transitioning = false
                change()
                val fresh = renderedContent
                fresh?.apply {
                    alpha = 0.82f
                    translationX = -dp(16).toFloat() * sign
                    animate()
                        .alpha(1f)
                        .translationX(0f)
                        .setDuration(175L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
            }
            .start()
    }

    private fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            requestWallpaper -> {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
                prefs.edit().putString("wallpaper_uri", uri.toString()).apply()
                wallpaperCache = null
                wallpaperCacheUri = null
                LocalLog.add(this, "设置自定义背景")
                render()
            }
            requestShareMedia, requestShareFile, requestShareMusic -> {
                val mime = contentResolver.getType(uri) ?: when (requestCode) {
                    requestShareMusic -> "audio/*"
                    requestShareMedia -> "*/*"
                    else -> "*/*"
                }
                val targets = arrayOf("系统分享 / 官方 SDK（若配置）", "好友圈", "微聊")
                AlertDialog.Builder(this)
                    .setTitle("选择附件分享目标")
                    .setItems(targets) { _, which ->
                        val target = when (which) {
                            1 -> ShareBridge.MOMENT_PACKAGE
                            2 -> ShareBridge.WEICHAT_PACKAGE
                            else -> null
                        }
                        ShareBridge.shareUri(this, uri, mime, target,
                            chooserTitle = if (requestCode == requestShareMusic) "分享音乐" else "分享文件")
                        LocalLog.add(this, "发起附件分享（未确认送达）")
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        handleActivityResult(requestCode, resultCode, data)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (history.isNotEmpty() || currentScreen !in tabScreens) {
            goBack()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("退出 CLbox？")
            .setMessage("确认离开工具箱吗？")
            .setNegativeButton("继续使用", null)
            .setPositiveButton("退出") { _, _ -> finish() }
            .show()
    }
}
