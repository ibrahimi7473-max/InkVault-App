package com.inkvault.personal.core.security

import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom
import java.util.UUID

object SecureFileWiper {
  private const val BUFFER_BYTES = 16 * 1024
  private const val MAX_FULL_OVERWRITE_BYTES = 64L * 1024L * 1024L
  private val random = SecureRandom()

  fun wipeFile(file: File) {
    if (!file.exists()) return
    if (file.isDirectory) {
      wipeDirectoryContents(file)
      file.delete()
      return
    }
    runCatching {
      val len = file.length().coerceAtMost(MAX_FULL_OVERWRITE_BYTES)
      if (len > 0L) {
        RandomAccessFile(file, "rw").use { raf ->
          val buffer = ByteArray(BUFFER_BYTES)
          // Pass 1: cryptographically random overwrite
          raf.seek(0L)
          var remaining = len
          while (remaining > 0L) {
            val chunk = minOf(remaining, buffer.size.toLong()).toInt()
            random.nextBytes(buffer)
            raf.write(buffer, 0, chunk)
            remaining -= chunk
          }
          raf.fd.sync()

          // Pass 2: zero overwrite + truncate
          buffer.fill(0)
          raf.seek(0L)
          remaining = len
          while (remaining > 0L) {
            val chunk = minOf(remaining, buffer.size.toLong()).toInt()
            raf.write(buffer, 0, chunk)
            remaining -= chunk
          }
          raf.setLength(0L)
          raf.fd.sync()
        }
      }
      val renamed = File(file.parentFile, ".wiped_${UUID.randomUUID()}")
      if (file.renameTo(renamed)) {
        renamed.delete()
      } else {
        file.delete()
      }
    }.onFailure {
      runCatching { file.delete() }
    }
  }

  fun wipeDirectoryContents(directory: File) {
    if (!directory.exists() || !directory.isDirectory) return
    val children = directory.listFiles() ?: return
    for (child in children) {
      if (child.isDirectory) {
        wipeDirectoryContents(child)
        child.delete()
      } else {
        wipeFile(child)
      }
    }
  }

  fun calculateDirectoryBytes(directory: File): Long {
    if (!directory.exists()) return 0L
    if (directory.isFile) return directory.length()
    return directory.listFiles()?.sumOf { calculateDirectoryBytes(it) } ?: 0L
  }
}
