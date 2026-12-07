package com.inkvault.personal.feature.reader

import kotlinx.serialization.Serializable

@Serializable
data class ReaderRoute(
  val bookId: String,
  val initialPageIndex: Int? = null,
  val initialChapterId: String? = null,
)

@Serializable data object BookmarksRoute

object ReaderModuleContract {
  const val MODULE_ID = "feature-reader"
}
