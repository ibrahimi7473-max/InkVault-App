package com.inkvault.personal.feature.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.core.content.FileProvider
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.ScriptDirection
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

enum class OcrScriptHint(val label: String, val hintTag: String) {
  AUTO("Auto (English / Roman Urdu)", "en"),
  ENGLISH("English (LTR)", "en"),
  ROMAN_URDU("Roman Urdu (LTR)", "ur-Latn"),
  URDU_RTL("Urdu Script Note", "ur"),
}

enum class OcrExportDestination(val label: String) {
  NEW_BOOK("New Book"),
  APPEND_TO_BOOK("Append Chapter"),
  CAPTURE_INBOX("Capture Inbox"),
}

data class OcrPageItem(
  val id: String = UUID.randomUUID().toString(),
  val label: String,
  val sourceType: String,
  val rawImageBytes: ByteArray,
  val rotationDegrees: Int = 0,
  val highContrast: Boolean = false,
  val extractedText: String = "",
  val isProcessing: Boolean = false,
  val isRecognized: Boolean = false,
  val errorMessage: String? = null,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is OcrPageItem) return false
    return id == other.id &&
      label == other.label &&
      sourceType == other.sourceType &&
      rotationDegrees == other.rotationDegrees &&
      highContrast == other.highContrast &&
      extractedText == other.extractedText &&
      isProcessing == other.isProcessing &&
      isRecognized == other.isRecognized &&
      errorMessage == other.errorMessage &&
      rawImageBytes.contentEquals(other.rawImageBytes)
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + label.hashCode()
    result = 31 * result + rawImageBytes.contentHashCode()
    result = 31 * result + rotationDegrees
    result = 31 * result + highContrast.hashCode()
    result = 31 * result + extractedText.hashCode()
    return result
  }
}

object OcrImagePreprocessor {

  private const val MAX_DIMENSION_PX = 1800
  private const val MAX_PDF_PAGES = 12

  fun createTempCameraScanUri(context: Context): Pair<Uri, File> {
    val scanDir = File(context.cacheDir, "ocr_scans").apply { mkdirs() }
    val scanFile = File(scanDir, "page_scan_${UUID.randomUUID()}.jpg")
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", scanFile)
    return uri to scanFile
  }

  fun loadImageBytesFromUri(context: Context, uri: Uri): ByteArray {
    val rawBytes =
      context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw IllegalStateException("Unable to read selected scan image.")
    return downscaleIfNeeded(rawBytes)
  }

  fun downscaleIfNeeded(rawBytes: ByteArray): ByteArray {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      return rawBytes
    }
    var sampleSize = 1
    while (
      bounds.outWidth / sampleSize > MAX_DIMENSION_PX ||
        bounds.outHeight / sampleSize > MAX_DIMENSION_PX
    ) {
      sampleSize *= 2
    }
    if (sampleSize == 1 && rawBytes.size <= 1_800_000) {
      return rawBytes
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return rawBytes
    return try {
      val out = ByteArrayOutputStream()
      bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
      out.toByteArray()
    } finally {
      bitmap.recycle()
    }
  }

  fun renderPdfPages(context: Context, uri: Uri, maxPages: Int = MAX_PDF_PAGES): List<OcrPageItem> {
    val pfd =
      context.contentResolver.openFileDescriptor(uri, "r")
        ?: throw IllegalStateException("Unable to open PDF for page scanning.")
    val pages = mutableListOf<OcrPageItem>()
    pfd.use { descriptor ->
      PdfRenderer(descriptor).use { renderer ->
        val count = minOf(renderer.pageCount, maxPages)
        for (i in 0 until count) {
          renderer.openPage(i).use { page ->
            val scale =
              minOf(
                MAX_DIMENSION_PX.toFloat() / maxOf(1, page.width),
                MAX_DIMENSION_PX.toFloat() / maxOf(1, page.height),
                2.0f,
              ).coerceAtLeast(1.0f)
            val width = maxOf(1, (page.width * scale).toInt())
            val height = maxOf(1, (page.height * scale).toInt())
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
              bitmap.eraseColor(Color.WHITE)
              page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              val out = ByteArrayOutputStream()
              bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
              pages +=
                OcrPageItem(
                  label = "PDF Page ${i + 1}",
                  sourceType = "PDF",
                  rawImageBytes = out.toByteArray(),
                )
            } finally {
              bitmap.recycle()
            }
          }
        }
      }
    }
    return pages
  }

  fun preprocessForOcr(
    rawBytes: ByteArray,
    rotationDegrees: Int,
    highContrast: Boolean,
  ): ByteArray {
    if (rotationDegrees % 360 == 0 && !highContrast) {
      return rawBytes
    }
    val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return rawBytes
    var rotated: Bitmap? = null
    var contrasted: Bitmap? = null
    return try {
      val source =
        if (rotationDegrees % 360 != 0) {
          val matrix = Matrix().apply { postRotate((rotationDegrees % 360).toFloat()) }
          Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            .also { rotated = it }
        } else {
          decoded
        }

      val finalBitmap =
        if (highContrast) {
          val outBmp = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
          contrasted = outBmp
          val canvas = Canvas(outBmp)
          val grayMatrix = ColorMatrix().apply { setSaturation(0f) }
          val contrast = 1.45f
          val translate = (-0.5f * contrast + 0.5f) * 255f
          val contrastMatrix =
            ColorMatrix(
              floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
              )
            )
          grayMatrix.postConcat(contrastMatrix)
          val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(grayMatrix) }
          canvas.drawBitmap(source, 0f, 0f, paint)
          outBmp
        } else {
          source
        }

      val out = ByteArrayOutputStream()
      finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
      out.toByteArray()
    } finally {
      if (contrasted != null && contrasted !== decoded && contrasted !== rotated) {
        contrasted.recycle()
      }
      if (rotated != null && rotated !== decoded) {
        rotated.recycle()
      }
      decoded.recycle()
    }
  }

  fun decodePreviewBitmap(page: OcrPageItem): Bitmap? {
    val processed =
      preprocessForOcr(
        rawBytes = page.rawImageBytes,
        rotationDegrees = page.rotationDegrees,
        highContrast = page.highContrast,
      )
    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
    return BitmapFactory.decodeByteArray(processed, 0, processed.size, opts)
      ?: BitmapFactory.decodeByteArray(processed, 0, processed.size)
  }

  fun detectScript(text: String): ScriptDirection {
    var rtlChars = 0
    var latinChars = 0
    for (ch in text) {
      when {
        ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' -> rtlChars++
        ch in 'A'..'Z' || ch in 'a'..'z' -> latinChars++
      }
    }
    return when {
      rtlChars > 0 && latinChars > rtlChars -> ScriptDirection.MIXED
      rtlChars > 0 -> ScriptDirection.URDU_RTL
      else -> ScriptDirection.ENGLISH_LTR
    }
  }

  fun textToRichBlocks(text: String, direction: ScriptDirection): List<DocumentBlockNode> {
    val paraDir =
      when (direction) {
        ScriptDirection.URDU_RTL -> ParagraphDirection.RTL
        ScriptDirection.MIXED -> ParagraphDirection.AUTO
        else -> ParagraphDirection.LTR
      }
    val paragraphs =
      text
        .replace("\r\n", "\n")
        .split(Regex("\n{2,}"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (paragraphs.isEmpty()) {
      return listOf(
        DocumentBlockNode(
          id = UUID.randomUUID().toString(),
          type = DocumentBlockType.PARAGRAPH,
          text = "",
          direction = paraDir,
        )
      )
    }
    return paragraphs.map { chunk ->
      DocumentBlockNode(
        id = UUID.randomUUID().toString(),
        type = DocumentBlockType.PARAGRAPH,
        text = chunk,
        direction = paraDir,
      )
    }
  }
}
