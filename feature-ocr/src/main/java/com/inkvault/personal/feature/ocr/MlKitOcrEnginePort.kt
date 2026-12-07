package com.inkvault.personal.feature.ocr

import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.inkvault.personal.core.common.ports.OcrEnginePort
import com.inkvault.personal.core.common.result.AppResult
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Bundled offline ML Kit Text Recognition implementation of [OcrEnginePort].
 * Uses bundled Latin recognizer (supports English & Roman Urdu); zero network calls required.
 */
class MlKitOcrEnginePort : OcrEnginePort {
  override val engineName: String = "ML Kit On-Device OCR"
  override val isOfflineCapable: Boolean = true

  override suspend fun extractText(imageBytes: ByteArray, languageHint: String): AppResult<String> {
    if (imageBytes.isEmpty()) {
      return AppResult.Error("No image bytes provided for OCR recognition.")
    }
    val bitmap =
      BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        ?: return AppResult.Error("Unable to decode scan image for OCR.")

    return try {
      val inputImage = InputImage.fromBitmap(bitmap, 0)
      val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
      suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { recognizer.close() } }
        recognizer
          .process(inputImage)
          .addOnSuccessListener { result ->
            runCatching { recognizer.close() }
            val text = result.text.trim()
            if (cont.isActive) {
              cont.resume(AppResult.Success(text))
            }
          }
          .addOnFailureListener { exc ->
            runCatching { recognizer.close() }
            if (cont.isActive) {
              cont.resume(AppResult.Error(exc.message ?: "On-device text recognition failed.", exc))
            }
          }
      }
    } catch (t: Throwable) {
      AppResult.Error(t.message ?: "ML Kit recognizer could not initialize on this device.", t)
    } finally {
      bitmap.recycle()
    }
  }
}
