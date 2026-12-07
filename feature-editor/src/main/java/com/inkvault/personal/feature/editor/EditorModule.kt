package com.inkvault.personal.feature.editor

import kotlinx.serialization.Serializable

@Serializable data class EditorRoute(val bookId: String, val chapterId: String? = null)

object EditorModuleContract {
  const val MODULE_ID = "feature-editor"
}
