package com.inkvault.personal.feature.pdf

import kotlinx.serialization.Serializable

@Serializable data class PdfExportRoute(val bookId: String)

object PdfModuleContract {
  const val MODULE_ID = "feature-pdf"
}
