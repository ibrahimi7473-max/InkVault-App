package com.inkvault.personal.core.common.ports

import com.inkvault.personal.core.common.result.AppResult

interface EditorMediaPort {
  suspend fun importAttachmentImage(uriString: String, targetName: String): AppResult<String>

  suspend fun deleteAttachmentFile(filePath: String)
}

object NoOpEditorMediaPort : EditorMediaPort {
  override suspend fun importAttachmentImage(
    uriString: String,
    targetName: String,
  ): AppResult<String> = AppResult.Error("Attachment storage unavailable")

  override suspend fun deleteAttachmentFile(filePath: String) = Unit
}
