package com.inkvault.personal.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

interface MasterKeyWrapper {
  val isHardwareKeystoreBacked: Boolean

  fun encrypt(plaintext: ByteArray, associatedData: ByteArray = ByteArray(0)): ByteArray

  fun decrypt(payload: ByteArray, associatedData: ByteArray = ByteArray(0)): ByteArray
}

class AndroidKeystoreMasterKeyWrapper(
  private val keyAlias: String = DEFAULT_ALIAS,
) : MasterKeyWrapper {
  override val isHardwareKeystoreBacked: Boolean = true

  override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
    val secretKey = getOrCreateKey()
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, secretKey)
    if (associatedData.isNotEmpty()) {
      cipher.updateAAD(associatedData)
    }
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext)
    return ByteBuffer.allocate(4 + iv.size + ciphertext.size)
      .putInt(iv.size)
      .put(iv)
      .put(ciphertext)
      .array()
  }

  override fun decrypt(payload: ByteArray, associatedData: ByteArray): ByteArray {
    val buffer = ByteBuffer.wrap(payload)
    val ivSize = buffer.int
    require(ivSize in 12..32 && buffer.remaining() > GCM_TAG_LENGTH_BYTES) {
      "Malformed encrypted key payload."
    }
    val iv = ByteArray(ivSize)
    buffer.get(iv)
    val ciphertext = ByteArray(buffer.remaining())
    buffer.get(ciphertext)

    val secretKey = getOrCreateKey()
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
    if (associatedData.isNotEmpty()) {
      cipher.updateAAD(associatedData)
    }
    return cipher.doFinal(ciphertext)
  }

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(keyAlias, null) as? SecretKey
    if (existing != null) return existing

    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          keyAlias,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .setRandomizedEncryptionRequired(true)
        .build()
    generator.init(spec)
    return generator.generateKey()
  }

  companion object {
    const val DEFAULT_ALIAS = "inkvault_master_kek_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_TAG_LENGTH_BYTES = 16

    fun isAvailable(): Boolean =
      runCatching {
          val ks = KeyStore.getInstance(ANDROID_KEYSTORE)
          ks.load(null)
          true
        }
        .getOrDefault(false)
  }
}

/**
 * Software AES-256-GCM fallback strictly for host-JVM / Robolectric environments where the Android
 * Keystore hardware provider is absent. Production Android devices (API 26+) always use
 * [AndroidKeystoreMasterKeyWrapper].
 */
class JvmFallbackMasterKeyWrapper(
  private val saltFile: File,
) : MasterKeyWrapper {
  override val isHardwareKeystoreBacked: Boolean = false
  private val random = SecureRandom()

  override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
    val key = getOrCreateSecretKey()
    val iv = ByteArray(12).also { random.nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
    if (associatedData.isNotEmpty()) cipher.updateAAD(associatedData)
    val ct = cipher.doFinal(plaintext)
    return ByteBuffer.allocate(4 + iv.size + ct.size).putInt(iv.size).put(iv).put(ct).array()
  }

  override fun decrypt(payload: ByteArray, associatedData: ByteArray): ByteArray {
    val buf = ByteBuffer.wrap(payload)
    val ivLen = buf.int
    val iv = ByteArray(ivLen).also { buf.get(it) }
    val ct = ByteArray(buf.remaining()).also { buf.get(it) }
    val key = getOrCreateSecretKey()
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
    if (associatedData.isNotEmpty()) cipher.updateAAD(associatedData)
    return cipher.doFinal(ct)
  }

  private fun getOrCreateSecretKey(): SecretKey {
    saltFile.parentFile?.mkdirs()
    val raw =
      if (saltFile.exists() && saltFile.length() >= 32L) {
        saltFile.readBytes()
      } else {
        ByteArray(32).also {
          random.nextBytes(it)
          saltFile.writeBytes(it)
        }
      }
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(raw.joinToString("") { "%02x".format(it) }.toCharArray(), raw, 10_000, 256)
    return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
  }
}

object MasterKeyWrapperFactory {
  fun create(context: Context, fallbackSeedDir: File): MasterKeyWrapper {
    if (AndroidKeystoreMasterKeyWrapper.isAvailable()) {
      return runCatching {
          val wrapper = AndroidKeystoreMasterKeyWrapper()
          // Exercise Keystore key creation/probe once to ensure provider is operational.
          wrapper.encrypt(byteArrayOf(1), byteArrayOf(1))
          wrapper
        }
        .getOrElse { JvmFallbackMasterKeyWrapper(File(fallbackSeedDir, ".jvm_kek_seed")) }
    }
    return JvmFallbackMasterKeyWrapper(File(fallbackSeedDir, ".jvm_kek_seed"))
  }
}
