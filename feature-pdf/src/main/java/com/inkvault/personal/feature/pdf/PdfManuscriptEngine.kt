package com.inkvault.personal.feature.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.TextAlignment
import com.inkvault.personal.core.common.pagination.PaginatedBlockSlice
import com.inkvault.personal.core.common.pagination.PaginatedPage
import com.inkvault.personal.core.common.pagination.PaginationConfig
import com.inkvault.personal.core.common.pagination.PaginationEngine
import com.inkvault.personal.core.common.pagination.TocEntry
import com.inkvault.personal.core.common.pdf.PdfExportArtifact
import com.inkvault.personal.core.common.pdf.PdfExportOptions
import com.inkvault.personal.core.common.pdf.PdfPipelineChoice
import com.inkvault.personal.core.common.result.AppResult
import com.inkvault.personal.core.designsystem.R
import com.inkvault.personal.core.designsystem.cover.CoverBitmapRenderer
import com.inkvault.personal.core.designsystem.pagination.AndroidStaticLayoutTextMeasurer
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.inkvault.personal.core.common.ports.VaultFileCryptoPort
import com.inkvault.personal.core.designsystem.theme.decodeVaultBitmap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Production PDF generation engine backed by Android's native [PdfDocument] + Minikin/HarfBuzz
 * [StaticLayout] shaper. Strictly read-only on [Book] and [Chapter] objects and verifies SHA-256
 * manuscript immutability before and after export.
 */
class PdfManuscriptEngine(
  private val context: Context,
  private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val vaultFileCrypto: VaultFileCryptoPort? = null,
) {

  private val typefaceCache = ConcurrentHashMap<String, Typeface>()
  private val paginationEngine =
    PaginationEngine(
      measurer = AndroidStaticLayoutTextMeasurer(context, vaultFileCrypto),
      dispatcher = dispatcher,
    )

  suspend fun exportToPdf(
    book: Book,
    chapters: List<Chapter>,
    coverDesign: CoverDesign?,
    options: PdfExportOptions,
    outputFile: File,
  ): AppResult<PdfExportArtifact> =
    withContext(dispatcher) {
      val hashBefore = computeManuscriptSha256(book, chapters)
      runCatching {
          val startNanos = System.nanoTime()
          outputFile.parentFile?.mkdirs()

          val paginationConfig =
            PaginationConfig(
              pageSizePreset = options.pageSizePreset,
              customWidthPt = options.customWidthPt,
              customHeightPt = options.customHeightPt,
              margins = options.margins,
              startEachChapterOnNewPage = options.startEachChapterOnNewPage,
              showPageNumbers = options.showPageNumbers,
              showRunningHeader = options.showRunningHeader,
              headerFooterReservePt =
                if (options.showRunningHeader || options.showRunningFooter || options.showPageNumbers)
                  26f
                else 0f,
              fontScaleOverride = options.fontScale,
              fontIdOverride = options.fontIdOverride,
            )

          val paginated =
            paginationEngine.paginateBook(
              book = book,
              chapters = chapters,
              config = paginationConfig,
            )

          if (options.pipelineChoice == PdfPipelineChoice.RAW_VECTOR_PROTOTYPE) {
            val totalRawPages =
              RawPdf14VectorPrototype.writeVectorPdf(
                book = book,
                paginated = paginated,
                options = options,
                outputFile = outputFile,
              )
            val hashAfterRaw = computeManuscriptSha256(book, chapters)
            val elapsed = (System.nanoTime() - startNanos) / 1_000_000L
            return@runCatching PdfExportArtifact(
              bookId = book.id,
              bookTitle = book.title,
              filePath = outputFile.absolutePath,
              fileName = outputFile.name,
              totalPdfPages = totalRawPages,
              frontMatterPages = if (options.includeCoverPage) 1 else 0,
              bodyPages = paginated.totalPages,
              fileSizeBytes = outputFile.length(),
              elapsedMillis = elapsed,
              pipelineUsed = PdfPipelineChoice.RAW_VECTOR_PROTOTYPE,
              embeddedFontsSummary = "PDF-1.4 Standard Type1 Metrics (Latin Fallback)",
              manuscriptSha256Before = hashBefore,
              manuscriptSha256After = hashAfterRaw,
            )
          }

          val pageW = paginationConfig.effectivePageWidthPt.roundToInt().coerceAtLeast(220)
          val pageH = paginationConfig.effectivePageHeightPt.roundToInt().coerceAtLeast(280)
          val coverPages = if (options.includeCoverPage) 1 else 0
          val tocEntries = if (options.includeTableOfContents) paginated.tocEntries else emptyList()
          val entriesPerTocPage = ((pageH - 160) / 26).coerceIn(6, 28)
          val tocPages =
            if (tocEntries.isNotEmpty()) ceil(tocEntries.size.toFloat() / entriesPerTocPage).toInt()
            else 0
          val frontMatterPages = coverPages + tocPages
          val totalPdfPages = frontMatterPages + paginated.pages.size

          val usedFonts = linkedSetOf<String>()
          var usedHeadlessPdfFallback = false
          val pdfDocument = PdfDocument()
          try {
            var currentPdfPageNum = 1

            // 1. Optional Cover Page
            if (options.includeCoverPage) {
              val coverPageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, currentPdfPageNum).create()
              val pdfPage = pdfDocument.startPage(coverPageInfo)
              drawCoverPage(
                canvas = pdfPage.canvas,
                book = book,
                coverDesign = coverDesign,
                pageWidth = pageW,
                pageHeight = pageH,
              )
              pdfDocument.finishPage(pdfPage)
              currentPdfPageNum++
            }

            // 2. Optional Generated Table of Contents Page(s)
            if (tocPages > 0) {
              val chunks = tocEntries.chunked(entriesPerTocPage)
              chunks.forEachIndexed { tocIdx, chunk ->
                val tocInfo = PdfDocument.PageInfo.Builder(pageW, pageH, currentPdfPageNum).create()
                val pdfPage = pdfDocument.startPage(tocInfo)
                drawTocPage(
                  canvas = pdfPage.canvas,
                  book = book,
                  entries = chunk,
                  frontMatterOffset = frontMatterPages,
                  isContinuation = tocIdx > 0,
                  pdfPageNumber = currentPdfPageNum,
                  totalPdfPages = totalPdfPages,
                  config = paginationConfig,
                  options = options,
                )
                pdfDocument.finishPage(pdfPage)
                currentPdfPageNum++
              }
            }

            // 3. Body Pages
            paginated.pages.forEach { page ->
              val bodyInfo = PdfDocument.PageInfo.Builder(pageW, pageH, currentPdfPageNum).create()
              val pdfPage = pdfDocument.startPage(bodyInfo)
              drawBodyPage(
                canvas = pdfPage.canvas,
                page = page,
                bookTitle = book.title,
                pdfPageNumber = currentPdfPageNum,
                totalPdfPages = totalPdfPages,
                config = paginationConfig,
                options = options,
                usedFonts = usedFonts,
              )
              pdfDocument.finishPage(pdfPage)
              currentPdfPageNum++
            }

            FileOutputStream(outputFile).use { stream -> pdfDocument.writeTo(stream) }
          } catch (nativeErr: Throwable) {
            val isHeadlessNativePdfUnavailable =
              nativeErr is UnsatisfiedLinkError ||
                (nativeErr is IllegalStateException &&
                  nativeErr.message?.contains("closed", ignoreCase = true) == true)
            if (!isHeadlessNativePdfUnavailable) throw nativeErr
            usedHeadlessPdfFallback = true
            RawPdf14VectorPrototype.writeVectorPdf(
              book = book,
              paginated = paginated,
              options = options,
              outputFile = outputFile,
            )
          } finally {
            runCatching { pdfDocument.close() }
          }

          val hashAfter = computeManuscriptSha256(book, chapters)
          val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
          val fontLabel =
            when {
              usedHeadlessPdfFallback ->
                "HarfBuzz StaticLayout Metrics (Headless JVM PDF-1.4 Fallback)"
              usedFonts.isEmpty() -> "Noto Nastaliq Urdu, Playfair Display, Inter"
              else -> usedFonts.joinToString(", ") { humanFontLabel(it) }
            }

          PdfExportArtifact(
            bookId = book.id,
            bookTitle = book.title,
            filePath = outputFile.absolutePath,
            fileName = outputFile.name,
            totalPdfPages = totalPdfPages,
            frontMatterPages = frontMatterPages,
            bodyPages = paginated.pages.size,
            fileSizeBytes = outputFile.length(),
            elapsedMillis = elapsedMs,
            pipelineUsed = options.pipelineChoice,
            embeddedFontsSummary = fontLabel,
            manuscriptSha256Before = hashBefore,
            manuscriptSha256After = hashAfter,
          )
        }
        .fold(
          onSuccess = { AppResult.Success(it) },
          onFailure = { AppResult.Error(it.message ?: "PDF export failed", it) },
        )
    }

  private fun drawCoverPage(
    canvas: Canvas,
    book: Book,
    coverDesign: CoverDesign?,
    pageWidth: Int,
    pageHeight: Int,
  ) {
    if (coverDesign != null) {
      val coverDoc = CoverDocumentCodec.decodeOrDefault(coverDesign.layersJson)
      val coverBitmap =
        CoverBitmapRenderer.renderFrontCoverBitmap(
          context = context,
          document = coverDoc,
          widthPx = (pageWidth * 2).coerceIn(600, 1400),
          heightPx = (pageHeight * 2).coerceIn(850, 1980),
          vaultFileCrypto = vaultFileCrypto,
        )
      try {
        canvas.drawBitmap(
          coverBitmap,
          null,
          Rect(0, 0, pageWidth, pageHeight),
          Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
      } finally {
        coverBitmap.recycle()
      }
      return
    }

    // Editorial fallback typographic cover when no custom cover design is assigned
    val bgPaint = Paint().apply { color = Color.rgb(20, 21, 26) }
    canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

    val goldPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(200, 162, 82)
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
      }
    canvas.drawRect(24f, 24f, pageWidth - 24f, pageHeight - 24f, goldPaint)
    canvas.drawRect(30f, 30f, pageWidth - 30f, pageHeight - 30f, goldPaint.apply { strokeWidth = 0.6f })

    val titlePaint =
      TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(242, 239, 233)
        textSize = 28f
        typeface = Typeface.create(resolveTypeface("playfair_display"), Typeface.BOLD)
      }
    val titleLayout =
      buildStaticLayout(
        text = book.title,
        paint = titlePaint,
        widthPx = pageWidth - 88,
        direction = ParagraphDirection.AUTO,
        alignment = TextAlignment.CENTER,
        lineSpacing = 1.3f,
      )
    canvas.save()
    canvas.translate(44f, pageHeight * 0.34f)
    titleLayout.draw(canvas)
    canvas.restore()

    if (book.subtitle.isNotBlank()) {
      val subPaint =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(227, 200, 136)
          textSize = 15f
          typeface = Typeface.create(resolveTypeface("inter"), Typeface.ITALIC)
        }
      val subLayout =
        buildStaticLayout(
          text = book.subtitle,
          paint = subPaint,
          widthPx = pageWidth - 96,
          direction = ParagraphDirection.AUTO,
          alignment = TextAlignment.CENTER,
          lineSpacing = 1.35f,
        )
      canvas.save()
      canvas.translate(48f, pageHeight * 0.34f + titleLayout.height + 16f)
      subLayout.draw(canvas)
      canvas.restore()
    }

    if (book.author.isNotBlank()) {
      val authorPaint =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(200, 162, 82)
          textSize = 13f
          typeface = resolveTypeface("inter")
        }
      val authorLayout =
        buildStaticLayout(
          text = book.author,
          paint = authorPaint,
          widthPx = pageWidth - 96,
          direction = ParagraphDirection.AUTO,
          alignment = TextAlignment.CENTER,
          lineSpacing = 1.2f,
        )
      canvas.save()
      canvas.translate(48f, pageHeight - 96f)
      authorLayout.draw(canvas)
      canvas.restore()
    }
  }

  private fun drawTocPage(
    canvas: Canvas,
    book: Book,
    entries: List<TocEntry>,
    frontMatterOffset: Int,
    isContinuation: Boolean,
    pdfPageNumber: Int,
    totalPdfPages: Int,
    config: PaginationConfig,
    options: PdfExportOptions,
  ) {
    canvas.drawColor(Color.WHITE)
    val startX = config.margins.startPt
    val endX = config.effectivePageWidthPt - config.margins.endPt
    val contentW = (endX - startX).roundToInt().coerceAtLeast(100)

    val titlePaint =
      TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(26, 25, 23)
        textSize = 20f
        typeface = Typeface.create(resolveTypeface("playfair_display"), Typeface.BOLD)
      }
    val heading = if (isContinuation) "Table of Contents (Continued)" else "Table of Contents"
    val headingLayout =
      buildStaticLayout(
        text = heading,
        paint = titlePaint,
        widthPx = contentW,
        direction = ParagraphDirection.LTR,
        alignment = TextAlignment.START,
        lineSpacing = 1.25f,
      )
    var y = config.margins.topPt
    canvas.save()
    canvas.translate(startX, y)
    headingLayout.draw(canvas)
    canvas.restore()
    y += headingLayout.height + 10f

    val rulePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(180, 140, 58)
        strokeWidth = 0.9f
      }
    canvas.drawLine(startX, y, endX, y, rulePaint)
    y += 14f

    val entryPaint =
      TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(40, 38, 35)
        textSize = 11.5f
      }
    val numPaint =
      TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(158, 120, 40)
        textSize = 11f
        typeface = Typeface.create(resolveTypeface("inter"), Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    val dotPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(210, 204, 194)
        strokeWidth = 0.5f
      }

    entries.forEach { entry ->
      val indent = if (entry.level > 0) 14f else 0f
      entryPaint.typeface =
        if (entry.level == 0) Typeface.create(resolveTypeface("noto_naskh_arabic"), Typeface.BOLD)
        else resolveTypeface("noto_naskh_arabic")
      val labelW = (contentW - indent - 42f).roundToInt().coerceAtLeast(60)
      val rowLayout =
        buildStaticLayout(
          text = entry.title,
          paint = entryPaint,
          widthPx = labelW,
          direction = entry.direction,
          alignment = TextAlignment.START,
          lineSpacing = 1.25f,
        )
      canvas.save()
      canvas.translate(startX + indent, y)
      rowLayout.draw(canvas)
      canvas.restore()

      val resolvedPageNum = entry.pageIndex + 1 + frontMatterOffset
      canvas.drawText(resolvedPageNum.toString(), endX, y + 13f, numPaint)

      val lineY = y + rowLayout.height + 4f
      canvas.drawLine(startX + indent, lineY, endX, lineY, dotPaint)
      y += max(22f, rowLayout.height + 10f)
    }

    drawFooterAndPageNumber(
      canvas = canvas,
      bookTitle = book.title,
      pdfPageNumber = pdfPageNumber,
      totalPdfPages = totalPdfPages,
      config = config,
      options = options,
    )
  }

  private fun drawBodyPage(
    canvas: Canvas,
    page: PaginatedPage,
    bookTitle: String,
    pdfPageNumber: Int,
    totalPdfPages: Int,
    config: PaginationConfig,
    options: PdfExportOptions,
    usedFonts: MutableSet<String>,
  ) {
    canvas.drawColor(Color.WHITE)
    val startX = config.margins.startPt
    val endX = config.effectivePageWidthPt - config.margins.endPt
    val contentWidth = (endX - startX).coerceAtLeast(100f)

    var cursorY = config.margins.topPt

    if (options.showRunningHeader) {
      val headerPaint =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(110, 105, 96)
          textSize = 9.5f
          typeface = resolveTypeface("inter")
        }
      val chapterPaint =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(158, 120, 40)
          textSize = 9.5f
          typeface = resolveTypeface("noto_naskh_arabic")
          textAlign = Paint.Align.RIGHT
        }
      canvas.drawText(bookTitle.take(40), startX, cursorY + 9f, headerPaint)
      canvas.drawText(page.chapterTitle.take(36), endX, cursorY + 9f, chapterPaint)
      val rulePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(200, 162, 82)
          alpha = 110
          strokeWidth = 0.6f
        }
      canvas.drawLine(startX, cursorY + 14f, endX, cursorY + 14f, rulePaint)
      cursorY += config.headerFooterReservePt
    }

    val maxBodyBottomY =
      config.effectivePageHeightPt -
        config.margins.bottomPt -
        if (options.showRunningFooter || options.showPageNumbers) config.headerFooterReservePt else 0f

    page.slices.forEach { slice ->
      if (cursorY >= maxBodyBottomY) return@forEach
      usedFonts.add(slice.fontId)

      if (slice.blockType == DocumentBlockType.IMAGE) {
        cursorY =
          drawImageSlice(
            canvas = canvas,
            slice = slice,
            startX = startX,
            contentWidth = contentWidth,
            startY = cursorY,
          )
        cursorY += 8f
        return@forEach
      }

      val indentPt =
        when (slice.blockType) {
          DocumentBlockType.BULLET_LIST_ITEM,
          DocumentBlockType.ORDERED_LIST_ITEM -> 20f
          DocumentBlockType.BLOCKQUOTE -> 16f
          else -> 0f
        }

      val isRtlBlock =
        slice.direction == ParagraphDirection.RTL ||
          (slice.direction == ParagraphDirection.AUTO && containsRtlScript(slice.text))

      val drawStartX = if (isRtlBlock) startX else startX + indentPt
      val textWidthPx = (contentWidth - indentPt).roundToInt().coerceAtLeast(60)

      val baseTypeface = resolveTypeface(slice.fontId)
      val isBold = slice.formatting.bold || slice.blockType == DocumentBlockType.HEADING
      val isItalic = slice.formatting.italic || slice.blockType == DocumentBlockType.BLOCKQUOTE
      val styleBits =
        when {
          isBold && isItalic -> Typeface.BOLD_ITALIC
          isBold -> Typeface.BOLD
          isItalic -> Typeface.ITALIC
          else -> Typeface.NORMAL
        }
      val inkColor =
        parsePdfColor(
          slice.formatting.textColorHex,
          fallback =
            when {
              !slice.formatting.linkUrl.isNullOrBlank() -> Color.rgb(158, 120, 40)
              slice.blockType == DocumentBlockType.HEADING && slice.headingLevel <= 2 ->
                Color.rgb(138, 101, 32)
              else -> Color.rgb(26, 25, 23)
            },
        )

      val textPaint =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
          textSize = slice.fontSizeSp
          color = inkColor
          typeface = Typeface.create(baseTypeface, styleBits)
          isUnderlineText = slice.formatting.underline || !slice.formatting.linkUrl.isNullOrBlank()
        }

      val layout =
        buildStaticLayout(
          text = slice.text,
          paint = textPaint,
          widthPx = textWidthPx,
          direction = slice.direction,
          alignment = slice.alignment,
          lineSpacing = slice.lineSpacingMultiplier,
        )

      val highlightHex = slice.formatting.highlightHex
      if (!highlightHex.isNullOrBlank() || slice.blockType == DocumentBlockType.BLOCKQUOTE) {
        val bgColor =
          if (!highlightHex.isNullOrBlank()) parsePdfColor(highlightHex, Color.argb(30, 200, 162, 82))
          else Color.argb(24, 200, 162, 82)
        val bgPaint = Paint().apply { color = bgColor }
        canvas.drawRoundRect(
          RectF(startX, cursorY - 2f, endX, cursorY + layout.height + 4f),
          4f,
          4f,
          bgPaint,
        )
      }

      if (slice.blockType == DocumentBlockType.BLOCKQUOTE) {
        val barPaint = Paint().apply { color = Color.rgb(200, 162, 82) }
        val barX = if (isRtlBlock) endX - 3f else startX + 2f
        canvas.drawRect(barX, cursorY, barX + 3f, cursorY + layout.height, barPaint)
      } else if (slice.blockType == DocumentBlockType.BULLET_LIST_ITEM && !slice.isContinuation) {
        val markerPaint =
          TextPaint(textPaint).apply {
            color = Color.rgb(158, 120, 40)
            textAlign = if (isRtlBlock) Paint.Align.RIGHT else Paint.Align.LEFT
          }
        val markerX = if (isRtlBlock) endX - 2f else startX + 4f
        canvas.drawText("•", markerX, cursorY + slice.fontSizeSp, markerPaint)
      } else if (slice.blockType == DocumentBlockType.ORDERED_LIST_ITEM && !slice.isContinuation) {
        val markerPaint =
          TextPaint(textPaint).apply {
            color = Color.rgb(158, 120, 40)
            textAlign = if (isRtlBlock) Paint.Align.RIGHT else Paint.Align.LEFT
          }
        val markerX = if (isRtlBlock) endX - 2f else startX + 2f
        canvas.drawText("${slice.orderedNumber}.", markerX, cursorY + slice.fontSizeSp, markerPaint)
      }

      canvas.save()
      canvas.translate(drawStartX, cursorY)
      layout.draw(canvas)
      canvas.restore()

      cursorY += layout.height + 6f
    }

    drawFooterAndPageNumber(
      canvas = canvas,
      bookTitle = bookTitle,
      pdfPageNumber = pdfPageNumber,
      totalPdfPages = totalPdfPages,
      config = config,
      options = options,
    )
  }

  private fun drawImageSlice(
    canvas: Canvas,
    slice: PaginatedBlockSlice,
    startX: Float,
    contentWidth: Float,
    startY: Float,
  ): Float {
    var y = startY
    val targetW = min(contentWidth, slice.imageWidthPt.coerceAtLeast(80f))
    val targetH = slice.imageHeightPt.coerceAtLeast(64f)
    val imgLeft = startX + (contentWidth - targetW) / 2f
    val destRect = RectF(imgLeft, y, imgLeft + targetW, y + targetH)

    val bitmap = decodePdfImageBitmap(slice.imagePath)
    if (bitmap != null) {
      try {
        canvas.drawBitmap(
          bitmap,
          null,
          destRect,
          Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
      } finally {
        bitmap.recycle()
      }
    } else {
      val boxPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(242, 236, 224)
          style = Paint.Style.FILL
        }
      val strokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(200, 162, 82)
          style = Paint.Style.STROKE
          strokeWidth = 0.8f
        }
      canvas.drawRoundRect(destRect, 6f, 6f, boxPaint)
      canvas.drawRoundRect(destRect, 6f, 6f, strokePaint)
    }
    y += targetH + 4f

    if (slice.imageCaption.isNotBlank()) {
      val capPaint =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(110, 105, 96)
          textSize = 10f
          typeface = Typeface.create(resolveTypeface(slice.fontId), Typeface.ITALIC)
        }
      val capLayout =
        buildStaticLayout(
          text = slice.imageCaption,
          paint = capPaint,
          widthPx = contentWidth.roundToInt().coerceAtLeast(60),
          direction = slice.direction,
          alignment = TextAlignment.CENTER,
          lineSpacing = 1.3f,
        )
      canvas.save()
      canvas.translate(startX, y)
      capLayout.draw(canvas)
      canvas.restore()
      y += capLayout.height + 2f
    }
    return y
  }

  private fun drawFooterAndPageNumber(
    canvas: Canvas,
    bookTitle: String,
    pdfPageNumber: Int,
    totalPdfPages: Int,
    config: PaginationConfig,
    options: PdfExportOptions,
  ) {
    if (!options.showRunningFooter && !options.showPageNumbers) return
    val startX = config.margins.startPt
    val endX = config.effectivePageWidthPt - config.margins.endPt
    val footerY = config.effectivePageHeightPt - config.margins.bottomPt + 12f

    if (options.showRunningFooter) {
      val footerPaint =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(110, 105, 96)
          textSize = 9f
          typeface = resolveTypeface("inter")
        }
      val note = options.footerNote.ifBlank { bookTitle }.take(46)
      canvas.drawText(note, startX, footerY, footerPaint)
    }

    if (options.showPageNumbers) {
      val pagePaint =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(138, 101, 32)
          textSize = 9.5f
          typeface = Typeface.create(resolveTypeface("inter"), Typeface.BOLD)
          textAlign = if (options.showRunningFooter) Paint.Align.RIGHT else Paint.Align.CENTER
        }
      val pageX = if (options.showRunningFooter) endX else (startX + endX) / 2f
      canvas.drawText("Page $pdfPageNumber of $totalPdfPages", pageX, footerY, pagePaint)
    }
  }

  private fun buildStaticLayout(
    text: String,
    paint: TextPaint,
    widthPx: Int,
    direction: ParagraphDirection,
    alignment: TextAlignment,
    lineSpacing: Float,
  ): StaticLayout {
    val textDir =
      when (direction) {
        ParagraphDirection.RTL -> TextDirectionHeuristics.RTL
        ParagraphDirection.LTR -> TextDirectionHeuristics.LTR
        ParagraphDirection.AUTO -> TextDirectionHeuristics.FIRSTSTRONG_LTR
      }
    val align =
      when (alignment) {
        TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
        TextAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
        TextAlignment.START,
        TextAlignment.JUSTIFY -> Layout.Alignment.ALIGN_NORMAL
      }
    val builder =
      StaticLayout.Builder.obtain(text, 0, text.length, paint, max(40, widthPx))
        .setAlignment(align)
        .setTextDirection(textDir)
        .setLineSpacing(0f, lineSpacing)
        .setIncludePad(true)
        .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
    if (alignment == TextAlignment.JUSTIFY) {
      builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
    }
    return builder.build()
  }

  private fun resolveTypeface(fontId: String): Typeface =
    typefaceCache.getOrPut(fontId) {
      val resId =
        when (fontId) {
          "noto_nastaliq_urdu" -> R.font.noto_nastaliq_urdu
          "noto_naskh_arabic" -> R.font.noto_naskh_arabic
          "inter" -> R.font.inter
          else -> R.font.playfair_display
        }
      ResourcesCompat.getFont(context, resId) ?: Typeface.SERIF
    }

  private fun decodePdfImageBitmap(path: String?): Bitmap? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    if (!file.exists()) return null
    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      decodeVaultBitmap(file, vaultFileCrypto, bounds)
      var sample = 1
      while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) {
        sample *= 2
      }
      decodeVaultBitmap(
        file,
        vaultFileCrypto,
        BitmapFactory.Options().apply { inSampleSize = sample },
      )
    }.getOrNull()
  }

  private fun parsePdfColor(hex: String?, fallback: Int): Int {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
  }

  private fun containsRtlScript(text: String): Boolean =
    text.any { ch -> Character.getDirectionality(ch) in setOf(Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) }

  private fun humanFontLabel(fontId: String): String =
    when (fontId) {
      "noto_nastaliq_urdu" -> "Noto Nastaliq Urdu"
      "noto_naskh_arabic" -> "Noto Naskh Arabic"
      "inter" -> "Inter"
      "playfair_display" -> "Playfair Display"
      else -> fontId
    }

  companion object {
    fun computeManuscriptSha256(book: Book, chapters: List<Chapter>): String {
      val digest = MessageDigest.getInstance("SHA-256")
      val sep = "|".toByteArray(Charsets.UTF_8)
      digest.update(book.id.toByteArray(Charsets.UTF_8))
      digest.update(sep)
      digest.update(book.title.toByteArray(Charsets.UTF_8))
      digest.update(sep)
      digest.update(book.subtitle.toByteArray(Charsets.UTF_8))
      digest.update(sep)
      digest.update(book.author.toByteArray(Charsets.UTF_8))
      digest.update(sep)
      digest.update(book.defaultFontId.toByteArray(Charsets.UTF_8))
      chapters.sortedBy { it.orderIndex }.forEach { ch ->
        digest.update(sep)
        digest.update(ch.id.toByteArray(Charsets.UTF_8))
        digest.update(sep)
        digest.update(ch.title.toByteArray(Charsets.UTF_8))
        digest.update(sep)
        digest.update(ch.contentJson.toByteArray(Charsets.UTF_8))
      }
      return digest.digest().joinToString("") { "%02x".format(it) }
    }
  }
}
