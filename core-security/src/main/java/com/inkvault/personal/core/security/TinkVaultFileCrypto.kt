package com.inkvault.personal.core.security

import com.inkvault.personal.core.common.ports.VaultFileCryptoPort
import com.inkvault.personal.core.common.result.AppResult
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TinkVaultFileCrypto(
  private val keyStore: VaultKeyStore,
) : VaultFileCryptoPort {
  override val isEncryptionActive: Boolean = true

  private val streamingAead by lazy { keyStore.getOrCreateStreamingAead() }

  override fun isEncryptedFile(file: File): Boolean {
    if (!file.exists() || !file.isFile || file.length() < MAGIC_HEADER.size) return false
    return runCatching {
        FileInputStream(file).use { input ->
          val header = ByteArray(MAGIC_HEADER.size)
          val read = input.read(header)
          read == MAGIC_HEADER.size && header.contentEquals(MAGIC_HEADER)
        }
      }
      .getOrDefault(false)
  }

  override fun openDecryptingInputStream(file: File): InputStream {
    val pushback = PushbackInputStream(BufferedInputStream(FileInputStream(file)), MAGIC_HEADER.size)
    val header = ByteArray(MAGIC_HEADER.size)
    val bytesRead = readFullyUpTo(pushback, header)
    return if (bytesRead == MAGIC_HEADER.size && header.contentEquals(MAGIC_HEADER)) {
      streamingAead.newDecryptingStream(pushback, FILE_AAD)
    } else {
      if (bytesRead > 0) {
        pushback.unread(header, 0, bytesRead)
      }
      pushback
    }
  }

  override fun openEncryptingOutputStream(file: File): OutputStream {
    file.parentFile?.mkdirs()
    val raw = BufferedOutputStream(FileOutputStream(file))
    raw.write(MAGIC_HEADER)
    raw.flush()
    val encrypted = streamingAead.newEncryptingStream(raw, FILE_AAD)
    return object : FilterOutputStream(encrypted) {
      override fun write(b: ByteArray, off: Int, len: Int) {
        out.write(b, off, len)
      }

      override fun close() {
        out.close()
      }
    }
  }

  override suspend fun readDecryptedBytes(file: File): ByteArray =
    withContext(Dispatchers.IO) {
      if (!file.exists() || !file.isFile) return@withContext ByteArray(0)
      openDecryptingInputStream(file).use { input ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
          val n = input.read(buf)
          if (n <= 0) break
          out.write(buf, 0, n)
        }
        buf.fill(0)
        out.toByteArray()
      }
    }

  override suspend fun writeEncryptedBytes(file: File, plainBytes: ByteArray): AppResult<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
          file.parentFile?.mkdirs()
          val tempTarget = File(file.parentFile, ".enc_${UUID.randomUUID()}.tmp")
          try {
            openEncryptingOutputStream(tempTarget).use { stream ->
              stream.write(plainBytes)
            }
            if (file.exists()) {
              SecureFileWiper.wipeFile(file)
            }
            if (!tempTarget.renameTo(file)) {
              tempTarget.copyTo(file, overwrite = true)
              SecureFileWiper.wipeFile(tempTarget)
            }
          } catch (t: Throwable) {
            SecureFileWiper.wipeFile(tempTarget)
            throw t
          }
        }
        .fold(
          onSuccess = { AppResult.Success(Unit) },
          onFailure = { AppResult.Error(it.message ?: "Failed encrypting vault file", it) },
        )
    }

  override suspend fun encryptExistingFileInPlace(file: File): AppResult<Unit> =
    withContext(Dispatchers.IO) {
      if (!file.exists() || !file.isFile) {
        return@withContext AppResult.Error("File does not exist for encryption.")
      }
      if (isEncryptedFile(file)) {
        return@withContext AppResult.Success(Unit)
      }
      runCatching {
          val tempEncrypted = File(file.parentFile, ".mig_${UUID.randomUUID()}.tmp")
          try {
            FileInputStream(file).use { input ->
              openEncryptingOutputStream(tempEncrypted).use { out ->
                input.copyTo(out)
              }
            }
            SecureFileWiper.wipeFile(file)
            if (!tempEncrypted.renameTo(file)) {
              tempEncrypted.copyTo(file, overwrite = true)
              SecureFileWiper.wipeFile(tempEncrypted)
            }
          } catch (t: Throwable) {
            SecureFileWiper.wipeFile(tempEncrypted)
            throw t
          }
        }
        .fold(
          onSuccess = { AppResult.Success(Unit) },
          onFailure = { AppResult.Error(it.message ?: "Failed migrating file to encrypted storage", it) },
        )
    }

  suspend fun migrateDirectoryToEncrypted(directory: File): Int =
    withContext(Dispatchers.IO) {
      if (!directory.exists() || !directory.isDirectory) return@withContext 0
      var count = 0
      val files = directory.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.toList()
      for (file in files) {
        if (!isEncryptedFile(file)) {
          val res = encryptExistingFileInPlace(file)
          if (res is AppResult.Success) {
            count++
          }
        }
      }
      count
    }

  override suspend fun secureWipeFile(file: File) {
    withContext(Dispatchers.IO) { SecureFileWiper.wipeFile(file) }
  }

  override suspend fun secureWipeDirectoryContents(directory: File) {
    withContext(Dispatchers.IO) { SecureFileWiper.wipeDirectoryContents(directory) }
  }

  private fun readFullyUpTo(input: InputStream, dest: ByteArray): Int {
    var total = 0
    while (total < dest.size) {
      val count = input.read(dest, total, dest.size - total)
      if (count < 0) break
      total += count
    }
    return total
  }

  companion object {
    internal val MAGIC_HEADER = "IKVTENC1".toByteArray(Charsets.US_ASCII)
    private val FILE_AAD = "inkvault_vault_file_v1".toByteArray(Charsets.UTF_8)
  }
}
