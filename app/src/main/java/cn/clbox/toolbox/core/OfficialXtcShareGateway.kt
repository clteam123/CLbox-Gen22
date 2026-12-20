package cn.clbox.toolbox.core

import android.app.Activity
import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Thin reflective bridge to the documented public XTC Share SDK API.
 *
 * This bridge uses the SDK's public ShareMessageManager / XTCTextObject /
 * XTCImageObject / XTCShareMessage / SendMessageToXTC.Request API. It never
 * hooks another process, changes an AppKey, patches signatures, or fabricates
 * a response. If the official AAR or vendor-issued AppKey is absent, callers
 * must use the regular Android share fallback.
 */
object OfficialXtcShareGateway {
    data class Status(
        val sdkPresent: Boolean,
        val appKeyConfigured: Boolean,
        val message: String
    )

    data class Attempt(
        val started: Boolean,
        val message: String
    )

    private const val MANAGER =
        "com.xtc.shareapi.share.manager.ShareMessageManager"
    private const val TEXT_OBJECT =
        "com.xtc.shareapi.share.shareobject.XTCTextObject"
    private const val IMAGE_OBJECT =
        "com.xtc.shareapi.share.shareobject.XTCImageObject"
    private const val SHARE_MESSAGE =
        "com.xtc.shareapi.share.shareobject.XTCShareMessage"
    private const val REQUEST =
        "com.xtc.shareapi.share.communication.SendMessageToXTC\$Request"

    fun status(sdkConfigured: Boolean, appKeyConfigured: Boolean): Status {
        val sdkPresent = sdkConfigured && classPresent(MANAGER)
        val message = when {
            !sdkPresent -> "未检测到官方 Share SDK。请联系小天才官方对接人员获取 AAR 与 Demo。"
            !appKeyConfigured -> "已检测到 SDK，但尚未配置由小天才签发给 CLbox 的 AppKey。"
            else -> "已检测到官方 SDK 和 AppKey。文字/图片可尝试走官方公开接口；其它媒体类型仍需对应官方对象支持。"
        }
        return Status(sdkPresent, appKeyConfigured, message)
    }

    fun shareText(activity: Activity, text: String, appKey: String): Attempt {
        if (appKey.isBlank()) return Attempt(false, "缺少官方 AppKey")
        return try {
            val loader = activity.classLoader
            val managerClass = loader.loadClass(MANAGER)
            val textClass = loader.loadClass(TEXT_OBJECT)
            val messageClass = loader.loadClass(SHARE_MESSAGE)
            val requestClass = loader.loadClass(REQUEST)

            val manager = createManager(managerClass, activity)
            val textObject = textClass.getDeclaredConstructor().newInstance()
            textClass.getMethod("setText", String::class.java).invoke(textObject, text)

            val message = messageClass.getDeclaredConstructor().newInstance()
            invokeSingleArgumentSetter(messageClass, message, "setShareObject", textObject)

            val request = requestClass.getDeclaredConstructor().newInstance()
            invokeSingleArgumentSetter(requestClass, request, "setMessage", message)

            invokeSend(managerClass, manager, requestClass, request, appKey)
            Attempt(true, "已将文字/链接交给小天才官方 Share SDK")
        } catch (error: Throwable) {
            Attempt(false, "官方 SDK 调用未能启动：${error.cause?.message ?: error.message ?: "接口不匹配"}")
        }
    }

    fun shareImage(activity: Activity, uri: Uri, appKey: String): Attempt {
        if (appKey.isBlank()) return Attempt(false, "缺少官方 AppKey")
        return try {
            val loader = activity.classLoader
            val managerClass = loader.loadClass(MANAGER)
            val imageClass = loader.loadClass(IMAGE_OBJECT)
            val messageClass = loader.loadClass(SHARE_MESSAGE)
            val requestClass = loader.loadClass(REQUEST)

            val imageDir = File(activity.cacheDir, "xtc_share_images")
            if (!imageDir.exists() && !imageDir.mkdirs()) {
                return Attempt(false, "无法创建官方图片分享缓存目录")
            }
            val expiry = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            imageDir.listFiles()?.filter { it.lastModified() < expiry }?.forEach { it.delete() }
            val targetFile = File.createTempFile("clbox_image_", ".jpg", imageDir)
            activity.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output -> input.copyTo(output) }
            } ?: return Attempt(false, "无法读取所选图片")
            if (targetFile.length() > 15L * 1024L * 1024L) {
                targetFile.delete()
                return Attempt(false, "图片超过 15 MB，请先压缩后再分享")
            }

            val manager = createManager(managerClass, activity)
            val imageObject = imageClass.getDeclaredConstructor().newInstance()
            imageClass.getMethod("setImagePath", String::class.java)
                .invoke(imageObject, targetFile.absolutePath)

            val message = messageClass.getDeclaredConstructor().newInstance()
            invokeSingleArgumentSetter(messageClass, message, "setShareObject", imageObject)

            val request = requestClass.getDeclaredConstructor().newInstance()
            invokeSingleArgumentSetter(requestClass, request, "setMessage", message)
            invokeOptionalFlag(requestClass, request)

            invokeSend(managerClass, manager, requestClass, request, appKey)
            Attempt(true, "已将图片交给小天才官方 Share SDK")
        } catch (error: Throwable) {
            Attempt(false, "官方图片分享未能启动：${error.cause?.message ?: error.message ?: "接口不匹配"}")
        } finally {
            // Keep the image briefly for SDK upload; cleanup is deferred to cache maintenance.
        }
    }

    private fun classPresent(name: String): Boolean =
        try {
            Class.forName(name)
            true
        } catch (_: Throwable) {
            false
        }

    private fun createManager(managerClass: Class<*>, activity: Activity): Any {
        val constructor = managerClass.constructors.firstOrNull { constructor ->
            constructor.parameterTypes.size == 1 &&
                constructor.parameterTypes[0].isAssignableFrom(activity.javaClass)
        } ?: managerClass.getConstructor(Context::class.java)
        return constructor.newInstance(activity)
    }

    private fun invokeSingleArgumentSetter(
        ownerClass: Class<*>,
        owner: Any,
        methodName: String,
        value: Any
    ) {
        val setter = ownerClass.methods.firstOrNull { method ->
            method.name == methodName &&
                method.parameterTypes.size == 1 &&
                method.parameterTypes[0].isAssignableFrom(value.javaClass)
        } ?: error("官方 SDK 缺少 $methodName 方法")
        setter.invoke(owner, value)
    }

    private fun invokeOptionalFlag(requestClass: Class<*>, request: Any) {
        requestClass.methods.firstOrNull { method ->
            method.name == "setFlag" &&
                method.parameterTypes.size == 1 &&
                method.parameterTypes[0] == Int::class.javaPrimitiveType
        }?.invoke(request, 0)
    }

    private fun invokeSend(
        managerClass: Class<*>,
        manager: Any,
        requestClass: Class<*>,
        request: Any,
        appKey: String
    ) {
        val send = managerClass.methods.firstOrNull { method ->
            method.name == "sendRequestToXTC" &&
                method.parameterTypes.size == 2 &&
                method.parameterTypes[0].isAssignableFrom(requestClass) &&
                method.parameterTypes[1] == String::class.java
        } ?: error("官方 SDK 缺少 sendRequestToXTC(Request, AppKey)")
        send.invoke(manager, request, appKey)
    }
}
