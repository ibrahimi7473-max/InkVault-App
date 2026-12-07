package com.inkvault.personal.feature.account

import kotlinx.serialization.Serializable

@Serializable data object AccountRoute

object AccountModuleContract {
  const val MODULE_ID = "feature-account"
}
