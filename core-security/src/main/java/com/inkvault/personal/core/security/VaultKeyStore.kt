package com.inkvault.personal.core.security

import com.google.crypto.tink.BinaryKeysetReader
import com.google.crypto.tink.BinaryKeysetWriter
import com.google.crypto.tink.CleartextKeysetHandle
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class WrappedKeyBundle(
  val version: Int = 1,
  val dbPassphrase: String,
  val tinkStreamingKeysetBase64: String,
)

class VaultKeyStore(
  private val keysDir: File,
  private val masterKeyWrapper: MasterKeyWrapper,
) {
  private val json = Json { ignoreUnknownKeys = true }
  private val random = SecureRandom()
  private val bundleFile: File = File(keysDir, "vault_keybundle.enc")

  @Volatile private var cachedBundle: WrappedKeyBundle? = null

  val isKeystoreBacked: Boolean
    get() = masterKeyWrapper.isHardwareKeystoreBacked

  @Synchronized
  fun getOrCreateDatabasePassphraseBytes(): ByteArray {
    val bundle = getOrCreateBundle()
    return bundle.dbPassphrase.toByteArray(Charsets.UTF_8)
  }

  @Synchronized
  fun getOrCreateStreamingAead(): StreamingAead {
    StreamingAeadConfig.register()
    val bundle = getOrCreateBundle()
    val keysetBytes = Base64.getDecoder().decode(bundle.tinkStreamingKeysetBase64)
    return try {
      val handle = CleartextKeysetHandle.read(BinaryKeysetReader.withBytes(keysetBytes))
      handle.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
    } finally {
      keysetBytes.fill(0)
    }
  }

  private fun getOrCreateBundle(): WrappedKeyBundle {
    cachedBundle?.let { return it }
    keysDir.mkdirs()

    if (bundleFile.exists() && bundleFile.length() > 0L) {
      val decrypted =
        runCatching {
          val encrypted = bundleFile.readBytes()
          val plain = masterKeyWrapper.decrypt(encrypted, BUNDLE_AAD)
          try {
            json.decodeFromString<WrappedKeyBundle>(plain.toString(Charsets.UTF_8))
          } finally {
            plain.fill(0)
          }
        }
      if (decrypted.isSuccess) {
        return decrypted.getOrThrow().also { cachedBundle = it }
      }
    }

    StreamingAeadConfig.register()
    val dbKeyBytes = ByteArray(32).also { random.nextBytes(it) }
    val dbPassphrase = "ivk1_" + dbKeyBytes.joinToString("") { "%02x".format(it) }
    dbKeyBytes.fill(0)

    val streamHandle = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
    val keysetStream = ByteArrayOutputStream()
    CleartextKeysetHandle.write(streamHandle, BinaryKeysetWriter.withOutputStream(keysetStream))
    val keysetRaw = keysetStream.toByteArray()
    val keysetBase64 = Base64.getEncoder().encodeToString(keysetRaw)
    keysetRaw.fill(0)

    val newBundle =
      WrappedKeyBundle(
        version = 1,
        dbPassphrase = dbPassphrase,
        tinkStreamingKeysetBase64 = keysetBase64,
      )
    val plainPayload = json.encodeToString(newBundle).toByteArray(Charsets.UTF_8)
    val wrappedPayload =
      try {
        masterKeyWrapper.encrypt(plainPayload, BUNDLE_AAD)
      } finally {
        plainPayload.fill(0)
      }
    val tmp = File(keysDir, "vault_keybundle.enc.tmp")
    tmp.writeBytes(wrappedPayload)
    if (bundleFile.exists()) {
      SecureFileWiper.wipeFile(bundleFile)
    }
    if (!tmp.renameTo(bundleFile)) {
      bundleFile.writeBytes(wrappedPayload)
      SecureFileWiper.wipeFile(tmp)
    }
    cachedBundle = newBundle
    return newBundle
  }

  companion object {
    private val BUNDLE_AAD = "inkvault_keybundle_v1".toByteArray(Charsets.UTF_8)
  }
}
