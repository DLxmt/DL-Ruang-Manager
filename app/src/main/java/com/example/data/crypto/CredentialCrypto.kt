package com.example.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.local.AiAccountEntity
import com.example.data.local.ProxyNodeEntity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts credential fields at rest with an AES-256-GCM key that never
 * leaves the Android Keystore. Stored form: `enc:v1:<base64 iv>:<base64 ct>`.
 *
 * Values without the prefix are legacy plaintext from older versions: they
 * are returned as-is on read and re-encrypted on the next write (the
 * repository also migrates them proactively at startup). Because the key is
 * bound to this device, encrypted values must be decrypted before they go
 * into a portable `.dlam` backup, and re-encrypted after import.
 */
object CredentialCrypto {

    private const val PREFIX = "enc:v1:"
    private const val KEY_ALIAS = "dl_ruang_credential_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    fun encrypt(plain: String): String {
        if (plain.isBlank() || isEncrypted(plain)) return plain
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX +
            Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(cipherText, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String {
        if (stored.isBlank() || !isEncrypted(stored)) return stored
        return runCatching {
            val parts = stored.removePrefix(PREFIX).split(":", limit = 2)
            require(parts.size == 2) { "Format kredensial terenkripsi tidak dikenal" }
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        }.getOrElse {
            // Never hand ciphertext to the network layer as if it were a key
            // or cookie. An empty credential fails visibly and can be re-entered.
            ""
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}

fun AiAccountEntity.encryptedForStorage(): AiAccountEntity = copy(
    apiKeyOrToken = CredentialCrypto.encrypt(apiKeyOrToken),
    cookieData = CredentialCrypto.encrypt(cookieData)
)

fun AiAccountEntity.decryptedFromStorage(): AiAccountEntity = copy(
    apiKeyOrToken = CredentialCrypto.decrypt(apiKeyOrToken),
    cookieData = CredentialCrypto.decrypt(cookieData)
)

fun AiAccountEntity.hasPlaintextCredentials(): Boolean =
    (apiKeyOrToken.isNotBlank() && !CredentialCrypto.isEncrypted(apiKeyOrToken)) ||
        (cookieData.isNotBlank() && !CredentialCrypto.isEncrypted(cookieData))

fun ProxyNodeEntity.encryptedForStorage(): ProxyNodeEntity = copy(
    credentialsOrUri = CredentialCrypto.encrypt(credentialsOrUri)
)

fun ProxyNodeEntity.decryptedFromStorage(): ProxyNodeEntity = copy(
    credentialsOrUri = CredentialCrypto.decrypt(credentialsOrUri)
)

fun ProxyNodeEntity.hasPlaintextCredentials(): Boolean =
    credentialsOrUri.isNotBlank() && !CredentialCrypto.isEncrypted(credentialsOrUri)
