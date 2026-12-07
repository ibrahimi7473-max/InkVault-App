package com.inkvault.personal.core.backup

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed class BackupCryptoException(message: String, cause: Throwable? = null) :
  Exception(message, cause) {
  class WrongPasswordOrCorrupted(message: String, cause: Throwable? = null) :
    BackupCryptoException(message, cause)

  class InvalidFormat(message: String, cause: Throwable? = null) :
    BackupCryptoException(message, cause)
}

/**
 * Device-independent portable archive crypto engine using PBKDF2-HMAC-SHA256 + Chunked AES-256-GCM.
 * Never depends on Android Keystore so archives restore onto any device given the passphrase.
 */
object BackupArchiveCrypto {
  private val MAGIC = "IKVBAK01".toByteArray(Charsets.US_ASCII)
  private const val FORMAT_VERSION = 1
  const val DEFAULT_PBKDF2_ITERATIONS = 600_000
  private const val MIN_ITERATIONS = 1_000
  private const val MAX_ITERATIONS = 2_000_000
  private const val SALT_BYTES = 32
  private const val IV_BYTES = 12
  private const val GCM_TAG_BITS = 128
  private const val DEFAULT_CHUNK_BYTES = 65_536
  private const val MIN_CHUNK_BYTES = 4_096
  private const val MAX_CHUNK_BYTES = 1_048_576
  private const val HEADER_BYTES = 8 + 4 + 4 + SALT_BYTES + 4 // 52 bytes
  private val secureRandom = SecureRandom()

  fun encryptStream(
    plaintextInput: InputStream,
    encryptedOutput: OutputStream,
    passphrase: CharArray,
    iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    chunkSize: Int = DEFAULT_CHUNK_BYTES,
  ) {
    require(passphrase.isNotEmpty()) { "Backup passphrase must not be empty." }
    require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
      "PBKDF2 iterations out of bounds."
    }
    require(chunkSize in MIN_CHUNK_BYTES..MAX_CHUNK_BYTES) { "Chunk size out of bounds." }

    val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
    val header =
      ByteBuffer.allocate(HEADER_BYTES)
        .put(MAGIC)
        .putInt(FORMAT_VERSION)
        .putInt(iterations)
        .put(salt)
        .putInt(chunkSize)
        .array()

    val key = deriveAesKey(passphrase, salt, iterations)
    val bufferedIn = BufferedInputStream(plaintextInput)
    val bufferedOut = BufferedOutputStream(encryptedOutput)
    val readBuf = ByteArray(chunkSize)

    try {
      bufferedOut.write(header)

      var chunkIndex = 0L
      var nextByte = bufferedIn.read()
      if (nextByte == -1) {
        // Empty payload still gets an authenticated final chunk.
        writeEncryptedChunk(bufferedOut, key, header, chunkIndex, isFinal = true, ByteArray(0), 0)
      } else {
        while (nextByte != -1) {
          readBuf[0] = nextByte.toByte()
          var filled = 1
          while (filled < chunkSize) {
            val n = bufferedIn.read(readBuf, filled, chunkSize - filled)
            if (n <= 0) break
            filled += n
          }
          nextByte = bufferedIn.read()
          val isFinal = (nextByte == -1)
          writeEncryptedChunk(bufferedOut, key, header, chunkIndex, isFinal, readBuf, filled)
          chunkIndex++
        }
      }
      bufferedOut.flush()
    } finally {
      readBuf.fill(0)
      key.encoded.fill(0)
    }
  }

  fun decryptStream(
    encryptedInput: InputStream,
    plaintextOutput: OutputStream,
    passphrase: CharArray,
  ) {
    if (passphrase.isEmpty()) {
      throw BackupCryptoException.WrongPasswordOrCorrupted("Backup passphrase is empty.")
    }
    val bufferedIn = BufferedInputStream(encryptedInput)
    val bufferedOut = BufferedOutputStream(plaintextOutput)

    val header = ByteArray(HEADER_BYTES)
    val headerRead = readFully(bufferedIn, header)
    if (headerRead < HEADER_BYTES) {
      throw BackupCryptoException.InvalidFormat("Archive header is incomplete or not an InkVault backup.")
    }

    val headerBuf = ByteBuffer.wrap(header)
    val magicBytes = ByteArray(MAGIC.size).also { headerBuf.get(it) }
    if (!magicBytes.contentEquals(MAGIC)) {
      throw BackupCryptoException.InvalidFormat("Invalid InkVault archive signature.")
    }
    val version = headerBuf.int
    if (version != FORMAT_VERSION) {
      throw BackupCryptoException.InvalidFormat("Unsupported backup format version: $version.")
    }
    val iterations = headerBuf.int
    if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
      throw BackupCryptoException.InvalidFormat("Invalid KDF parameter in backup header.")
    }
    val salt = ByteArray(SALT_BYTES).also { headerBuf.get(it) }
    val chunkSize = headerBuf.int
    if (chunkSize !in MIN_CHUNK_BYTES..MAX_CHUNK_BYTES) {
      throw BackupCryptoException.InvalidFormat("Invalid chunk size in backup header.")
    }

    val key = deriveAesKey(passphrase, salt, iterations)
    val iv = ByteArray(IV_BYTES)
    val lenBuf = ByteArray(4)

    try {
      var chunkIndex = 0L
      var sawFinalChunk = false

      while (true) {
        val ivRead = readFully(bufferedIn, iv)
        if (ivRead == 0) {
          if (!sawFinalChunk) {
            throw BackupCryptoException.WrongPasswordOrCorrupted(
              "Archive is truncated or missing its final authenticated block."
            )
          }
          break
        }
        if (ivRead < IV_BYTES) {
          throw BackupCryptoException.WrongPasswordOrCorrupted("Corrupted chunk IV in archive.")
        }
        if (sawFinalChunk) {
          throw BackupCryptoException.WrongPasswordOrCorrupted(
            "Unexpected trailing bytes after authenticated end of archive."
          )
        }

        val lenRead = readFully(bufferedIn, lenBuf)
        if (lenRead < 4) {
          throw BackupCryptoException.WrongPasswordOrCorrupted("Corrupted chunk frame length.")
        }
        val headerFlaggedLen = ByteBuffer.wrap(lenBuf).int
        val isFinal = (headerFlaggedLen and FINAL_CHUNK_FLAG) != 0
        val cipherLen = headerFlaggedLen and FINAL_CHUNK_FLAG.inv()
        val maxCipherLen = chunkSize + 16
        if (cipherLen < 16 || cipherLen > maxCipherLen) {
          throw BackupCryptoException.WrongPasswordOrCorrupted("Corrupted archive block size.")
        }

        val ciphertext = ByteArray(cipherLen)
        val ctRead = readFully(bufferedIn, ciphertext)
        if (ctRead < cipherLen) {
          throw BackupCryptoException.WrongPasswordOrCorrupted("Truncated encrypted archive block.")
        }

        val aad = buildChunkAad(header, chunkIndex, isFinal)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        val plain =
          try {
            cipher.doFinal(ciphertext)
          } catch (e: AEADBadTagException) {
            throw BackupCryptoException.WrongPasswordOrCorrupted(
              "Incorrect passphrase or tampered/corrupted backup archive.",
              e,
            )
          } catch (e: GeneralSecurityException) {
            throw BackupCryptoException.WrongPasswordOrCorrupted(
              "Archive decryption verification failed.",
              e,
            )
          }
        bufferedOut.write(plain)
        plain.fill(0)
        chunkIndex++
        if (isFinal) {
          sawFinalChunk = true
        }
      }
      bufferedOut.flush()
    } catch (e: EOFException) {
      throw BackupCryptoException.WrongPasswordOrCorrupted("Unexpected end of archive.", e)
    } finally {
      iv.fill(0)
      key.encoded.fill(0)
    }
  }

  fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun sha256Hex(input: InputStream): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16_384)
    while (true) {
      val n = input.read(buf)
      if (n <= 0) break
      md.update(buf, 0, n)
    }
    return md.digest().joinToString("") { "%02x".format(it) }
  }

  private fun writeEncryptedChunk(
    out: OutputStream,
    key: SecretKeySpec,
    header: ByteArray,
    chunkIndex: Long,
    isFinal: Boolean,
    plainBuf: ByteArray,
    plainLen: Int,
  ) {
    val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
    val aad = buildChunkAad(header, chunkIndex, isFinal)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    cipher.updateAAD(aad)
    val ciphertext = cipher.doFinal(plainBuf, 0, plainLen)
    val framedLen = ciphertext.size or (if (isFinal) FINAL_CHUNK_FLAG else 0)
    out.write(iv)
    out.write(ByteBuffer.allocate(4).putInt(framedLen).array())
    out.write(ciphertext)
  }

  private fun buildChunkAad(header: ByteArray, chunkIndex: Long, isFinal: Boolean): ByteArray =
    ByteBuffer.allocate(header.size + 8 + 1)
      .put(header)
      .putLong(chunkIndex)
      .put(if (isFinal) 1.toByte() else 0.toByte())
      .array()

  private fun deriveAesKey(
    passphrase: CharArray,
    salt: ByteArray,
    iterations: Int,
  ): SecretKeySpec {
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(passphrase, salt, iterations, 256)
    return try {
      SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    } finally {
      spec.clearPassword()
    }
  }

  private fun readFully(input: InputStream, dest: ByteArray): Int {
    var total = 0
    while (total < dest.size) {
      val n = input.read(dest, total, dest.size - total)
      if (n <= 0) break
      total += n
    }
    return total
  }

  private const val FINAL_CHUNK_FLAG: Int = 1 shl 30
}
