package cn.clbox.toolbox.core

import android.util.Base64
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based AES-256-GCM for text the user owns.
 *
 * Format: CLB2:<salt-b64>:<nonce-b64>:<ciphertext+tag-b64>
 * PBKDF2-HMAC-SHA256 is implemented with JCA primitives for Android API 23+.
 */
object CryptoBox {
    private const val PREFIX = "CLB2"
    private const val MAX_PLAINTEXT = 256 * 1024
    private const val ITERATIONS = 120_000
    private const val KEY_BYTES = 32
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private val random = SecureRandom()

    fun encrypt(plainText: String, passphrase: String): String {
        require(passphrase.length >= 8) { "密码至少需要 8 个字符" }
        val bytes = plainText.toByteArray(StandardCharsets.UTF_8)
        require(bytes.size <= MAX_PLAINTEXT) { "文本超过 256 KB" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        val encrypted = cipher.doFinal(bytes)
        return listOf(
            PREFIX,
            Base64.encodeToString(salt, Base64.NO_WRAP),
            Base64.encodeToString(nonce, Base64.NO_WRAP),
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        ).joinToString(":")
    }

    fun decrypt(payload: String, passphrase: String): String {
        require(passphrase.length >= 8) { "密码至少需要 8 个字符" }
        require(payload.length <= MAX_PLAINTEXT * 2) { "密文过大" }
        val parts = payload.trim().split(":")
        require(parts.size == 4 && parts[0] == PREFIX) { "不是 CLbox AES-GCM 密文" }
        val salt = Base64.decode(parts[1], Base64.NO_WRAP)
        val nonce = Base64.decode(parts[2], Base64.NO_WRAP)
        val encrypted = Base64.decode(parts[3], Base64.NO_WRAP)
        require(encrypted.size in 16..(MAX_PLAINTEXT + 16)) { "密文长度无效" }
        require(salt.size == SALT_BYTES && nonce.size == NONCE_BYTES) { "密文格式无效" }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        return String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(passphrase.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val blockInput = ByteBuffer.allocate(salt.size + 4)
            .put(salt)
            .putInt(1)
            .array()
        var u = mac.doFinal(blockInput)
        val output = u.copyOf()
        for (round in 1 until ITERATIONS) {
            u = mac.doFinal(u)
            for (index in output.indices) {
                output[index] = (output[index].toInt() xor u[index].toInt()).toByte()
            }
        }
        return output.copyOf(KEY_BYTES)
    }
}
