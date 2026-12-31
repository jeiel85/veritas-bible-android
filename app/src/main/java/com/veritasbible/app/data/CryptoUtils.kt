package com.veritasbible.app.data

import android.util.Base64
import java.security.spec.KeySpec
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 메모를 DB 에 담을 때와 1.8.5 까지의 백업에 쓴 옛 형식(AES-CBC, 고정 IV·salt).
 * 이미 저장된 메모와 옛 백업을 읽어야 하므로 형식을 바꾸지 않는다. 새 백업은 [BackupCipher] 가 만든다.
 */
object CryptoUtils {
    private const val ALGORITHM = "AES/CBC/PKCS5Padding"
    private const val INSTANCE = "PBKDF2WithHmacSHA1"
    
    // Fixed salt and IV derived for lightweight localized processing without storage overhead
    private val SALT = byteArrayOf(12, -45, 99, 102, -5, 23, 89, -120, 48, 77, 121, -33, 44, 9, -100, 31)
    private val IV_BYTES = byteArrayOf(-3, 88, 21, -45, 120, 99, 14, -89, 53, 42, -56, 111, 4, -77, 91, 10)

    private fun getSecretKey(password: String): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance(INSTANCE)
        // Responsive local execution constraints with PBKDF2
        val spec: KeySpec = PBEKeySpec(password.toCharArray(), SALT, 128, 256)
        val tmp = factory.generateSecret(spec)
        return SecretKeySpec(tmp.encoded, "AES")
    }

    /**
     * Encrypts plain text (such as user-written memos) with a secure passphrase.
     *
     * @throws java.security.GeneralSecurityException 기기가 암호화를 못 하면 던진다.
     *   예전처럼 평문을 돌려주면 암호화된 줄 알고 저장하게 된다.
     */
    fun encrypt(plainText: String, secretKeyPass: String = "VeritasStudyPassKey"): String {
        if (plainText.isEmpty()) return ""
        val key = getSecretKey(secretKeyPass)
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, IvParameterSpec(IV_BYTES))
        val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encryptedBytes, Base64.NO_WRAP or Base64.URL_SAFE).trim()
    }

    /**
     * Decrypts encrypted base64 payload.
     */
    fun decrypt(encryptedText: String, secretKeyPass: String = "VeritasStudyPassKey"): String {
        if (encryptedText.isEmpty()) return ""
        return try {
            val key = getSecretKey(secretKeyPass)
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(IV_BYTES))
            val decodedBytes = Base64.decode(encryptedText, Base64.NO_WRAP or Base64.URL_SAFE)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            e.printStackTrace()
            encryptedText
        }
    }
}
