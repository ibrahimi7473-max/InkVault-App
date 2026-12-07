package com.inkvault.personal.core.common.ports

import com.inkvault.personal.core.common.result.AppResult

interface CoverMediaPort {
  suspend fun importPickedImage(uriString: String, targetName: String): AppResult<String>

  suspend fun saveRenderedCoverPng(fileName: String, pngBytes: ByteArray): AppResult<String>

  suspend fun deletePrivateCoverFile(filePath: String)
}

object NoOpCoverMediaPort : CoverMediaPort {
  override suspend fun importPickedImage(uriString: String, targetName: String): AppResult<String> =
    AppResult.Error("Media storage unavailable")

  override suspend fun saveRenderedCoverPng(
    fileName: String,
    pngBytes: ByteArray,
  ): AppResult<String> = AppResult.Error("Media storage unavailable")

  override suspend fun deletePrivateCoverFile(filePath: String) = Unit
}
