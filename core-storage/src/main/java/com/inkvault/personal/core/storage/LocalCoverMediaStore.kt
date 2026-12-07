package com.inkvault.personal.core.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.inkvault.personal.core.common.ports.CoverMediaPort
import com.inkvault.personal.core.common.result.AppResult
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalCoverMediaStore(
  private val context: Context,
  private val privateStorageManager: PrivateStorageManager,
) : CoverMediaPort {

  override suspend fun importPickedImage(uriString: String, targetName: String): AppResult<String> =
    withContext(Dispatchers.IO) {
      runCatching {
          val uri = Uri.parse(uriString)
          val bytes =
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
              ?: error("Unable to read selected image")
          val decoded =
            decodeBoundedBitmap(bytes, maxDimension = 1800)
              ?: error("Selected file is not a supported image")
          val encodedBytes =
            ByteArrayOutputStream().use { stream ->
              decoded.compress(Bitmap.CompressFormat.JPEG, 92, stream)
              decoded.recycle()
              stream.toByteArray()
            }
          val safeName = targetName.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".jpg"
          val outFile = File(privateStorageManager.coversDirectory(), safeName)
          when (val enc = privateStorageManager.fileCrypto().writeEncryptedBytes(outFile, encodedBytes)) {
            is AppResult.Success -> outFile.absolutePath
            is AppResult.Error -> error(enc.message)
          }
        }
        .fold(
          onSuccess = { AppResult.Success(it) },
          onFailure = { AppResult.Error(it.message ?: "Image import failed", it) },
        )
    }

  override suspend fun saveRenderedCoverPng(
    fileName: String,
    pngBytes: ByteArray,
  ): AppResult<String> =
    withContext(Dispatchers.IO) {
      runCatching {
          val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
          val outFile = File(privateStorageManager.coversDirectory(), safeName)
          when (val enc = privateStorageManager.fileCrypto().writeEncryptedBytes(outFile, pngBytes)) {
            is AppResult.Success -> outFile.absolutePath
            is AppResult.Error -> error(enc.message)
          }
        }
        .fold(
          onSuccess = { AppResult.Success(it) },
          onFailure = { AppResult.Error(it.message ?: "Failed saving cover thumbnail", it) },
        )
    }

  override suspend fun deletePrivateCoverFile(filePath: String) {
    withContext(Dispatchers.IO) {
      val coversRoot = privateStorageManager.coversDirectory().canonicalPath
      val target = File(filePath)
      if (target.exists() && target.canonicalPath.startsWith(coversRoot)) {
        privateStorageManager.fileCrypto().secureWipeFile(target)
      }
    }
  }

  private fun decodeBoundedBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (
      bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension
    ) {
      sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }
}
