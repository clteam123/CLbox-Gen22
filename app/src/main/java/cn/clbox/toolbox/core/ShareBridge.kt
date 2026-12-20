package cn.clbox.toolbox.core

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import cn.clbox.toolbox.BuildConfig

object ShareBridge {
    const val MOMENT_PACKAGE = "com.xtc.moment"
    const val WEICHAT_PACKAGE = "com.xtc.weichat"

    fun shareText(activity: Activity, text: String, targetPackage: String? = null,
                  chooserTitle: String = "通过…分享") {
        if (text.isBlank()) { toast(activity, "内容为空"); return }
        // Explicit target selection always honors the user's selected package.
        if (targetPackage == null && BuildConfig.XTC_SHARE_SDK_PRESENT && BuildConfig.XTC_SHARE_APP_KEY.isNotBlank()) {
            val attempt = OfficialXtcShareGateway.shareText(activity, text, BuildConfig.XTC_SHARE_APP_KEY)
            if (attempt.started) { toast(activity, "已交给 SDK；请在接收界面确认发送"); return }
            toast(activity, attempt.message + "；改用系统分享")
        }
        dispatch(activity, Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }, targetPackage, chooserTitle)
    }

    fun shareUri(activity: Activity, uri: Uri, mimeType: String, targetPackage: String? = null,
                 chooserTitle: String = "分享附件") {
        // Use the document provider's read grant; do not read another app's private files.
        if (uri.scheme != "content") { toast(activity, "请选择可授权读取的文件"); return }
        if (targetPackage == null && mimeType.startsWith("image/") &&
            BuildConfig.XTC_SHARE_SDK_PRESENT && BuildConfig.XTC_SHARE_APP_KEY.isNotBlank()) {
            val attempt = OfficialXtcShareGateway.shareImage(activity, uri, BuildConfig.XTC_SHARE_APP_KEY)
            if (attempt.started) { toast(activity, "已交给 SDK；请在接收界面确认发送"); return }
            toast(activity, attempt.message + "；改用系统分享")
        }
        dispatch(activity, Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(activity.contentResolver, "CLbox attachment", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, targetPackage, chooserTitle)
    }

    fun supported(activity: Activity, target: String, mime: String): Boolean =
        try { activity.packageManager.queryIntentActivities(Intent(Intent.ACTION_SEND).apply {
            setPackage(target)
            type = mime
        }, 0).any { it.activityInfo.exported && it.activityInfo.enabled } }
        catch (_: Exception) { false }

    private fun dispatch(activity: Activity, send: Intent, target: String?, chooserTitle: String) {
        if (target != null) {
            if (supported(activity, target, send.type ?: "*/*")) {
                try { activity.startActivity(Intent(send).setPackage(target)); return }
                catch (_: Exception) { /* Firmware rejected the public entry. */ }
            }
            val text = send.getStringExtra(Intent.EXTRA_TEXT)
            val launch = activity.packageManager.getLaunchIntentForPackage(target)
            val builder = AlertDialog.Builder(activity).setTitle("目标没有可用分享入口")
                .setMessage("当前版本不接收此类型的标准分享。可选择其他分享应用，或在目标应用内手动操作。内容尚未发送。")
                .setNegativeButton("取消", null)
                .setPositiveButton("系统分享") { _, _ -> showChooser(activity, send, chooserTitle) }
            if (text != null && launch != null) {
                builder.setNeutralButton("复制并打开") { _, _ ->
                    try {
                        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("CLbox", text))
                        activity.startActivity(launch)
                    } catch (_: Exception) { toast(activity, "复制或打开失败") }
                }
            }
            builder.show()
        } else showChooser(activity, send, chooserTitle)
    }

    private fun showChooser(activity: Activity, send: Intent, title: String) {
        try {
            if (activity.packageManager.queryIntentActivities(send, 0).isEmpty()) {
                toast(activity, "没有可用的分享应用")
                return
            }
            activity.startActivity(Intent.createChooser(send, title))
        } catch (_: Exception) { toast(activity, "无法启动系统分享") }
    }

    private fun toast(activity: Activity, value: String) =
        Toast.makeText(activity, value, Toast.LENGTH_LONG).show()

    fun openUrl(activity: Activity, url: String) {
        try {
            val uri = Uri.parse(url)
            require(uri.scheme in listOf("https", "http") && !uri.host.isNullOrBlank())
            activity.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) { toast(activity, "链接无效或没有可打开的应用") }
    }
}
