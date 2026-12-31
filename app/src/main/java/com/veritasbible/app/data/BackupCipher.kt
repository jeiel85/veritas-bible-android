package com.veritasbible.app.data

import android.util.Base64
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 백업 파일의 암호화.
 *
 * 새 형식은 `VB2.<반복 수>.<salt>.<iv>.<암호문>`(URL-safe Base64)이다. 비밀번호에서 PBKDF2-HMAC-SHA256
 * 으로 열쇠를 만들고 AES-256-GCM 으로 잠근다. salt 와 iv 는 백업마다 새로 뽑는다.
 * 1.8.5 까지의 백업(접두어 없음)은 [CryptoUtils] 로 연다.
 */
object BackupCipher {
    private const val PREFIX = "VB2"
    private const val ITERATIONS = 210_000

    /** 남이 만든 파일이 터무니없는 반복 수로 앱을 멈추게 하지 못하도록 막는다. */
    private const val MAX_ITERATIONS = 2_000_000
    private const val FLAGS = Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING

    fun seal(plain: String, password: String, iterations: Int = ITERATIONS): String {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derive(password, salt, iterations), "AES"), GCMParameterSpec(128, iv))
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return listOf(PREFIX, iterations.toString(), encode(salt), encode(iv), encode(body)).joinToString(".")
    }

    /** 비밀번호가 틀렸거나 손상된 백업이면 null. */
    fun open(payload: String, password: String): String? {
        val text = payload.filterNot { it.isWhitespace() }
        if (!text.startsWith("$PREFIX.")) {
            return CryptoUtils.decrypt(text, password).takeIf { it.startsWith("{") }
        }
        val parts = text.split('.')
        if (parts.size != 5) return null
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..MAX_ITERATIONS } ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val key = SecretKeySpec(derive(password, decode(parts[2]), iterations), "AES")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, decode(parts[3])))
            String(cipher.doFinal(decode(parts[4])), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, FLAGS)
    private fun decode(text: String): ByteArray = Base64.decode(text, FLAGS)

    /**
     * PBKDF2-HMAC-SHA256, 32바이트. 이 이름의 SecretKeyFactory 는 API 26 부터 있어서
     * 지원하는 가장 낮은 버전(24)에서도 같은 백업을 열 수 있게 직접 돌린다.
     */
    internal fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password.toByteArray(Charsets.UTF_8).ifEmpty { ByteArray(1) }, "HmacSHA256"))
        mac.update(salt)
        var u = mac.doFinal(byteArrayOf(0, 0, 0, 1))
        val out = u.copyOf()
        repeat(iterations - 1) {
            u = mac.doFinal(u)
            for (i in out.indices) out[i] = (out[i].toInt() xor u[i].toInt()).toByte()
        }
        return out
    }

    private fun ByteArray.ifEmpty(other: () -> ByteArray) = if (isEmpty()) other() else this
}
