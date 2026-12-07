package com.inkvault.personal.feature.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RenderedPdfPreview(
  val totalPages: Int,
  val pageIndex: Int,
  val bitmap: Bitmap,
)

class PdfPageRendererHelper(
  private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  suspend fun inspectPageCount(pdfFile: File): Int? =
    withContext(dispatcher) {
      if (!pdfFile.exists() || pdfFile.length() <= 0L) return@withContext null
      runCatching {
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
          PdfRenderer(pfd).use { renderer -> renderer.pageCount }
        }
      }.getOrNull()
    }

  suspend fun renderPage(
    pdfFile: File,
    pageIndex: Int,
    targetWidthPx: Int = 900,
  ): RenderedPdfPreview? =
    withContext(dispatcher) {
      if (!pdfFile.exists() || pdfFile.length() <= 0L) return@withContext null
      runCatching {
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
          PdfRenderer(pfd).use { renderer ->
            val count = renderer.pageCount
            if (count <= 0) return@runCatching null
            val safeIdx = pageIndex.coerceIn(0, count - 1)
            renderer.openPage(safeIdx).use { page ->
              val safeWidth = targetWidthPx.coerceIn(320, 1600)
              val scale = safeWidth.toFloat() / page.width.coerceAtLeast(1).toFloat()
              val targetHeight = (page.height * scale).roundToInt().coerceAtLeast(320)
              val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
              Canvas(bitmap).drawColor(Color.WHITE)
              page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              RenderedPdfPreview(
                totalPages = count,
                pageIndex = safeIdx,
                bitmap = bitmap,
              )
            }
          }
        }
      }.getOrNull()
    }
}
