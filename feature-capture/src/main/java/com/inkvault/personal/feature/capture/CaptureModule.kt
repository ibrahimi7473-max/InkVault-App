package com.inkvault.personal.feature.capture

import kotlinx.serialization.Serializable

@Serializable data object InboxRoute

object CaptureModuleContract {
  const val MODULE_ID = "feature-capture"
}
