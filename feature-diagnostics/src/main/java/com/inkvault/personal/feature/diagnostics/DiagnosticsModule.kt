package com.inkvault.personal.feature.diagnostics

import kotlinx.serialization.Serializable

@Serializable data object DiagnosticsRoute

object DiagnosticsModuleContract {
  const val MODULE_ID = "feature-diagnostics"
}
