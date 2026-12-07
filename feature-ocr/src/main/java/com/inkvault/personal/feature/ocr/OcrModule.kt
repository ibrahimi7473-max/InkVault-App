package com.inkvault.personal.feature.ocr

import kotlinx.serialization.Serializable

@Serializable data class OcrRoute(val initialPdfUriString: String? = null)

object OcrModuleContract {
  const val MODULE_ID = "feature-ocr"
}
