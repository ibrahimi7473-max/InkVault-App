package com.inkvault.personal.core.common.pagination

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Pure JVM deterministic text/image measurer used both as fallback and in fast JVM benchmarks/tests.
 */
class HeuristicTextLayoutMeasurer : TextLayoutMeasurer {

  override fun measureText(spec: TextMeasureSpec): MeasuredLineBreak {
    val text = spec.text
    if (text.isEmpty()) {
      val singleLineH = spec.fontSizeSp * spec.lineSpacingMultiplier
      return MeasuredLineBreak(
        lineEndOffsets = intArrayOf(0),
        cumulativeLineBottomsPt = floatArrayOf(singleLineH),
        totalHeightPt = singleLineH,
      )
    }

    val safeWidth = max(40f, spec.widthPt)
    // Nastaliq glyphs require slightly wider average advance and vertical ascender/descender clearance
    val avgGlyphWidth =
      when (spec.fontId) {
        "noto_nastaliq_urdu" -> spec.fontSizeSp * 0.56f
        "noto_naskh_arabic" -> spec.fontSizeSp * 0.54f
        else -> spec.fontSizeSp * (if (spec.isBold) 0.53f else 0.49f)
      }
    val charsPerLine = max(4, (safeWidth / avgGlyphWidth).toInt())
    val lineHeightPt = spec.fontSizeSp * spec.lineSpacingMultiplier

    val ends = ArrayList<Int>(max(4, text.length / charsPerLine + 2))
    var start = 0
    val n = text.length

    while (start < n) {
      val hardBreak = text.indexOf('\n', start)
      val segEnd = if (hardBreak >= 0) hardBreak else n
      if (segEnd - start <= charsPerLine) {
        val lineEnd = if (hardBreak >= 0) hardBreak + 1 else segEnd
        ends.add(lineEnd)
        start = lineEnd
      } else {
        var splitAt = start + charsPerLine
        var spaceBack = splitAt
        while (spaceBack > start + (charsPerLine / 3)) {
          if (text[spaceBack].isWhitespace()) {
            splitAt = spaceBack + 1
            break
          }
          spaceBack--
        }
        ends.add(splitAt)
        start = splitAt
      }
    }

    if (ends.isEmpty()) ends.add(n)

    val bottoms = FloatArray(ends.size)
    for (i in ends.indices) {
      bottoms[i] = (i + 1) * lineHeightPt
    }
    return MeasuredLineBreak(
      lineEndOffsets = ends.toIntArray(),
      cumulativeLineBottomsPt = bottoms,
      totalHeightPt = bottoms.last(),
    )
  }

  override fun measureImageSizePt(
    imagePath: String?,
    maxWidthPt: Float,
    maxHeightPt: Float,
  ): Pair<Float, Float> {
    val w = max(80f, maxWidthPt * 0.86f)
    val h = min(maxHeightPt, w * 0.62f).coerceAtLeast(80f)
    return w to h
  }
}

class PaginationEngine(
  private val measurer: TextLayoutMeasurer = HeuristicTextLayoutMeasurer(),
  private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {

  suspend fun paginateBook(
    book: Book,
    chapters: List<Chapter>,
    config: PaginationConfig = PaginationConfig(),
  ): PaginatedDocument =
    withContext(dispatcher) {
      val orderedChapters = chapters.sortedBy { it.orderIndex }
      val decodedPairs =
        orderedChapters.map { ch ->
          coroutineContext.ensureActive()
          val doc =
            RichDocumentCodec.decodeFromTipTapJson(
              rawJson = ch.contentJson,
              fallbackScript = ch.scriptDirection,
              fallbackFontId = book.defaultFontId,
            )
          ch to doc
        }
      paginateDecodedChapters(
        bookId = book.id,
        bookTitle = book.title,
        chapters = decodedPairs,
        config = config,
      )
    }

  suspend fun paginateSingleDocument(
    bookId: String,
    bookTitle: String,
    chapterId: String,
    chapterTitle: String,
    document: RichDocument,
    config: PaginationConfig = PaginationConfig(),
  ): PaginatedDocument =
    withContext(dispatcher) {
      val syntheticChapter =
        Chapter(
          id = chapterId,
          bookId = bookId,
          title = chapterTitle,
          orderIndex = 0,
          contentJson = "",
          createdAtMillis = 0L,
          updatedAtMillis = 0L,
        )
      paginateDecodedChapters(
        bookId = bookId,
        bookTitle = bookTitle,
        chapters = listOf(syntheticChapter to document),
        config = config,
      )
    }

  internal suspend fun paginateDecodedChapters(
    bookId: String,
    bookTitle: String,
    chapters: List<Pair<Chapter, RichDocument>>,
    config: PaginationConfig,
  ): PaginatedDocument {
    val startNanos = System.nanoTime()
    val maxWidthPt = config.contentWidthPt
    val maxHeightPt = config.contentHeightPt

    val pages = ArrayList<PaginatedPage>(max(8, chapters.size * 2))
    val tocEntries = ArrayList<TocEntry>(max(4, chapters.size))

    var currentSlices = ArrayList<PaginatedBlockSlice>()
    var currentHeightUsedPt = 0f
    var activeChapterId = chapters.firstOrNull()?.first?.id ?: "ch_0"
    var activeChapterTitle = chapters.firstOrNull()?.first?.title ?: bookTitle
    var pendingChapterStartFlag = true

    fun flushPage(endedWithManualBreak: Boolean = false) {
      val pageIdx = pages.size
      pages.add(
        PaginatedPage(
          pageIndex = pageIdx,
          pageNumber = pageIdx + 1,
          chapterId = activeChapterId,
          chapterTitle = activeChapterTitle,
          isChapterStart = pendingChapterStartFlag,
          endedWithManualBreak = endedWithManualBreak,
          slices = currentSlices,
        )
      )
      currentSlices = ArrayList()
      currentHeightUsedPt = 0f
      pendingChapterStartFlag = false
    }

    chapters.forEachIndexed { chapterIndex, (chapter, doc) ->
      coroutineContext.ensureActive()

      if (chapterIndex > 0 && config.startEachChapterOnNewPage && currentSlices.isNotEmpty()) {
        flushPage(endedWithManualBreak = false)
      }

      activeChapterId = chapter.id
      activeChapterTitle = chapter.title
      if (currentSlices.isEmpty()) {
        pendingChapterStartFlag = true
      }

      tocEntries.add(
        TocEntry(
          id = "toc_ch_${chapter.id}",
          chapterId = chapter.id,
          title = chapter.title,
          level = 0,
          pageIndex = pages.size,
        )
      )

      val prefs = doc.preferences
      val effectiveLineSpacing =
        (config.lineSpacingOverride ?: prefs.lineSpacingMultiplier).coerceIn(1.1f, 3.0f)
      val paraSpacingPt = prefs.paragraphSpacingDp.coerceIn(2f, 36f)
      val blocks = doc.blocks

      for (bIdx in blocks.indices) {
        if (bIdx % 64 == 0) coroutineContext.ensureActive()
        val block = blocks[bIdx]

        if (block.type == DocumentBlockType.PAGE_BREAK) {
          flushPage(endedWithManualBreak = true)
          continue
        }

        if (block.type == DocumentBlockType.IMAGE) {
          val maxImgHeight = (maxHeightPt * 0.65f).coerceAtLeast(90f)
          val (imgW, imgH) =
            measurer.measureImageSizePt(
              imagePath = block.imagePath,
              maxWidthPt = maxWidthPt,
              maxHeightPt = maxImgHeight,
            )
          val captionHeight =
            if (block.imageCaption.isNotBlank()) {
              val capSize = (prefs.fontSizeSp * config.fontScaleOverride * 0.82f).coerceIn(10f, 20f)
              val capMeasure =
                measurer.measureText(
                  TextMeasureSpec(
                    text = block.imageCaption,
                    widthPt = maxWidthPt - 16f,
                    fontId = config.fontIdOverride ?: block.fontId ?: prefs.fontId,
                    fontSizeSp = capSize,
                    lineSpacingMultiplier = 1.35f,
                    isItalic = true,
                    direction = block.direction,
                    alignment = block.alignment,
                  )
                )
              capMeasure.totalHeightPt + 8f
            } else 0f

          val atomicHeight = imgH + captionHeight + 12f
          if (currentSlices.isNotEmpty() && currentHeightUsedPt + atomicHeight > maxHeightPt) {
            flushPage()
          }
          currentSlices.add(
            PaginatedBlockSlice(
              chapterId = chapter.id,
              blockId = block.id,
              blockType = DocumentBlockType.IMAGE,
              text = "",
              direction = block.direction,
              alignment = block.alignment,
              fontId = config.fontIdOverride ?: block.fontId ?: prefs.fontId,
              fontSizeSp = prefs.fontSizeSp * config.fontScaleOverride,
              lineSpacingMultiplier = effectiveLineSpacing,
              imagePath = block.imagePath,
              imageCaption = block.imageCaption,
              sliceHeightPt = atomicHeight,
              imageWidthPt = imgW,
              imageHeightPt = imgH,
            )
          )
          currentHeightUsedPt += atomicHeight + paraSpacingPt
          continue
        }

        val resolvedFontId = config.fontIdOverride ?: block.fontId ?: prefs.fontId
        val baseFontSizeSp = (block.fontSizeSp ?: prefs.fontSizeSp) * config.fontScaleOverride
        val resolvedSizeSp =
          when (block.type) {
            DocumentBlockType.HEADING ->
              when (block.headingLevel) {
                1 -> baseFontSizeSp * 1.65f
                2 -> baseFontSizeSp * 1.4f
                3 -> baseFontSizeSp * 1.22f
                else -> baseFontSizeSp * 1.1f
              }
            else -> baseFontSizeSp
          }.coerceIn(10f, 44f)

        val indentPt =
          when (block.type) {
            DocumentBlockType.BULLET_LIST_ITEM,
            DocumentBlockType.ORDERED_LIST_ITEM -> 22f
            DocumentBlockType.BLOCKQUOTE -> 18f
            else -> 0f
          }
        val availableTextWidthPt = (maxWidthPt - indentPt).coerceAtLeast(80f)
        val isBold = block.formatting.bold || block.type == DocumentBlockType.HEADING
        val isItalic = block.formatting.italic || block.type == DocumentBlockType.BLOCKQUOTE

        val measured =
          measurer.measureText(
            TextMeasureSpec(
              text = block.text,
              widthPt = availableTextWidthPt,
              fontId = resolvedFontId,
              fontSizeSp = resolvedSizeSp,
              lineSpacingMultiplier = effectiveLineSpacing,
              isBold = isBold,
              isItalic = isItalic,
              direction = block.direction,
              alignment = block.alignment,
            )
          )

        // Keep-with-next rule for headings so a heading is never orphaned at bottom of a page
        if (block.type == DocumentBlockType.HEADING && currentSlices.isNotEmpty()) {
          val nextFollowHeight = estimateKeepWithNextMinHeight(blocks.getOrNull(bIdx + 1), prefs.fontSizeSp * config.fontScaleOverride, effectiveLineSpacing)
          val neededForHeadingAndFollow = measured.totalHeightPt + paraSpacingPt + nextFollowHeight
          if (currentHeightUsedPt + neededForHeadingAndFollow > maxHeightPt) {
            flushPage()
          }
        }

        if (block.type == DocumentBlockType.HEADING && block.text.isNotBlank()) {
          tocEntries.add(
            TocEntry(
              id = "toc_${chapter.id}_${block.id}",
              chapterId = chapter.id,
              title = block.text.trim(),
              level = block.headingLevel.coerceIn(1, 4),
              pageIndex = pages.size,
              direction = block.direction,
            )
          )
        }

        // Fit whole block or split cleanly across measured line boundaries
        val totalBlockHeight = measured.totalHeightPt
        if (currentHeightUsedPt + totalBlockHeight <= maxHeightPt) {
          currentSlices.add(
            PaginatedBlockSlice(
              chapterId = chapter.id,
              blockId = block.id,
              blockType = block.type,
              text = block.text,
              headingLevel = block.headingLevel,
              direction = block.direction,
              alignment = block.alignment,
              fontId = resolvedFontId,
              fontSizeSp = resolvedSizeSp,
              lineSpacingMultiplier = effectiveLineSpacing,
              formatting = block.formatting,
              orderedNumber = block.orderedNumber,
              sliceHeightPt = totalBlockHeight,
              charStartIndex = 0,
              charEndIndex = block.text.length,
              isContinuation = false,
            )
          )
          currentHeightUsedPt += totalBlockHeight + paraSpacingPt
        } else {
          // Overflow splitting across line boundaries
          var startLine = 0
          val totalLines = measured.lineCount
          while (startLine < totalLines) {
            val baseOffsetY = if (startLine == 0) 0f else measured.cumulativeLineBottomsPt[startLine - 1]
            var remainingPt = maxHeightPt - currentHeightUsedPt

            if (remainingPt < measured.cumulativeLineBottomsPt[startLine] - baseOffsetY && currentSlices.isNotEmpty()) {
              flushPage()
              remainingPt = maxHeightPt
            }

            // Binary search for max inclusive endLine where bottom - baseOffsetY <= remainingPt
            var low = startLine
            var high = totalLines - 1
            var fitEndLine = -1
            while (low <= high) {
              val mid = (low + high) ushr 1
              val sliceH = measured.cumulativeLineBottomsPt[mid] - baseOffsetY
              if (sliceH <= remainingPt) {
                fitEndLine = mid
                low = mid + 1
              } else {
                high = mid - 1
              }
            }
            if (fitEndLine < startLine) {
              // At least 1 line per empty page guarantees forward progress
              fitEndLine = startLine
            }

            val rawStartChar = if (startLine == 0) 0 else measured.lineEndOffsets[startLine - 1]
            val rawEndChar = measured.lineEndOffsets[fitEndLine].coerceIn(rawStartChar, block.text.length)
            val sliceText = block.text.substring(rawStartChar, rawEndChar)
            val sliceHeight = measured.cumulativeLineBottomsPt[fitEndLine] - baseOffsetY

            currentSlices.add(
              PaginatedBlockSlice(
                chapterId = chapter.id,
                blockId = block.id,
                blockType = block.type,
                text = sliceText,
                headingLevel = block.headingLevel,
                direction = block.direction,
                alignment = block.alignment,
                fontId = resolvedFontId,
                fontSizeSp = resolvedSizeSp,
                lineSpacingMultiplier = effectiveLineSpacing,
                formatting = block.formatting,
                orderedNumber = block.orderedNumber,
                sliceHeightPt = sliceHeight,
                charStartIndex = rawStartChar,
                charEndIndex = rawEndChar,
                isContinuation = startLine > 0,
              )
            )
            currentHeightUsedPt += sliceHeight + paraSpacingPt
            startLine = fitEndLine + 1
            if (startLine < totalLines) {
              flushPage()
            }
          }
        }
      }
    }

    if (currentSlices.isNotEmpty() || pages.isEmpty()) {
      flushPage(endedWithManualBreak = false)
    }

    val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
    return PaginatedDocument(
      bookId = bookId,
      bookTitle = bookTitle,
      config = config,
      pages = pages,
      tocEntries = tocEntries,
      elapsedMillis = elapsedMs,
    )
  }

  private fun estimateKeepWithNextMinHeight(
    nextBlock: DocumentBlockNode?,
    bodyFontSizeSp: Float,
    lineSpacing: Float,
  ): Float {
    if (nextBlock == null || nextBlock.type == DocumentBlockType.PAGE_BREAK) return 0f
    if (nextBlock.type == DocumentBlockType.IMAGE) return 110f
    return bodyFontSizeSp * lineSpacing * 2f
  }
}
