package com.example.financeapp

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Optional password protection for backup files.
 * File layout: "FAENC1" | 16 byte salt | 12 byte IV | AES-256-GCM ciphertext (with tag).
 * The key comes from the password with PBKDF2-HMAC-SHA256.
 */
object BackupCrypto {
    private val MAGIC = "FAENC1".toByteArray(Charsets.US_ASCII)
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BYTES = 16
    private const val ITERATIONS = 120_000

    fun isEncrypted(data: ByteArray): Boolean =
        data.size > MAGIC.size && data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(plain: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(TAG_BYTES * 8, iv))
        return MAGIC + salt + iv + cipher.doFinal(plain)
    }

    /** @throws WrongPasswordException when the password is wrong or the file was changed. */
    fun decrypt(data: ByteArray, password: String): ByteArray {
        val start = MAGIC.size
        if (!isEncrypted(data) || data.size < start + SALT_BYTES + IV_BYTES + TAG_BYTES) {
            throw StatementException("This backup file is damaged.")
        }
        val salt = data.copyOfRange(start, start + SALT_BYTES)
        val iv = data.copyOfRange(start + SALT_BYTES, start + SALT_BYTES + IV_BYTES)
        val body = data.copyOfRange(start + SALT_BYTES + IV_BYTES, data.size)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(TAG_BYTES * 8, iv))
            cipher.doFinal(body)
        } catch (e: GeneralSecurityException) {
            throw WrongPasswordException()
        }
    }
}
