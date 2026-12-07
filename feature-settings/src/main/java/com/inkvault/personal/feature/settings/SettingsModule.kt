package com.inkvault.personal.feature.settings

import kotlinx.serialization.Serializable

@Serializable data object SettingsRoute

object SettingsModuleContract {
  const val MODULE_ID = "feature-settings"
}
