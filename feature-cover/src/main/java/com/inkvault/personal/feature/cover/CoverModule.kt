package com.inkvault.personal.feature.cover

import kotlinx.serialization.Serializable

@Serializable data class CoverDesignerRoute(val bookId: String, val coverDesignId: String? = null)

object CoverModuleContract {
  const val MODULE_ID = "feature-cover"
}
