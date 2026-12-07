package com.inkvault.personal.core.common.pagination

import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.InlineFormatting
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.TextAlignment
import kotlinx.serialization.Serializable

@Serializable
enum class PageSizePreset(
  val label: String,
  val widthPt: Float,
  val heightPt: Float,
) {
  READER_STANDARD("Reader (6×9\")", 432f, 648f),
  A4("A4 (210×297mm)", 595f, 842f),
  A5("A5 (148×210mm)", 420f, 595f),
  CUSTOM("Custom", 480f, 700f),
}

@Serializable
data class PageMargins(
  val topPt: Float = 44f,
  val bottomPt: Float = 44f,
  val startPt: Float = 40f,
  val endPt: Float = 40f,
)

@Serializable
data class PaginationConfig(
  val pageSizePreset: PageSizePreset = PageSizePreset.A5,
  val customWidthPt: Float = 480f,
  val customHeightPt: Float = 700f,
  val margins: PageMargins = PageMargins(),
  val startEachChapterOnNewPage: Boolean = true,
  val showPageNumbers: Boolean = true,
  val showRunningHeader: Boolean = true,
  val headerFooterReservePt: Float = 24f,
  val fontScaleOverride: Float = 1f,
  val lineSpacingOverride: Float? = null,
  val fontIdOverride: String? = null,
) {
  val effectivePageWidthPt: Float
    get() =
      (if (pageSizePreset == PageSizePreset.CUSTOM) customWidthPt else pageSizePreset.widthPt)
        .coerceIn(220f, 1200f)

  val effectivePageHeightPt: Float
    get() =
      (if (pageSizePreset == PageSizePreset.CUSTOM) customHeightPt else pageSizePreset.heightPt)
        .coerceIn(280f, 1800f)

  val contentWidthPt: Float
    get() = (effectivePageWidthPt - margins.startPt - margins.endPt).coerceAtLeast(120f)

  val contentHeightPt: Float
    get() {
      val headerReserve = if (showRunningHeader) headerFooterReservePt else 0f
      val footerReserve = if (showPageNumbers) headerFooterReservePt else 0f
      return (effectivePageHeightPt - margins.topPt - margins.bottomPt - headerReserve - footerReserve)
        .coerceAtLeast(140f)
    }
}

@Serializable
data class TocEntry(
  val id: String,
  val chapterId: String,
  val title: String,
  val level: Int,
  val pageIndex: Int,
  val direction: ParagraphDirection = ParagraphDirection.AUTO,
)

@Serializable
data class PaginatedBlockSlice(
  val chapterId: String,
  val blockId: String,
  val blockType: DocumentBlockType,
  val text: String,
  val headingLevel: Int = 1,
  val direction: ParagraphDirection = ParagraphDirection.AUTO,
  val alignment: TextAlignment = TextAlignment.START,
  val fontId: String = "noto_nastaliq_urdu",
  val fontSizeSp: Float = 19f,
  val lineSpacingMultiplier: Float = 1.65f,
  val formatting: InlineFormatting = InlineFormatting(),
  val imagePath: String? = null,
  val imageCaption: String = "",
  val orderedNumber: Int = 1,
  val sliceHeightPt: Float = 0f,
  val imageWidthPt: Float = 0f,
  val imageHeightPt: Float = 0f,
  val charStartIndex: Int = 0,
  val charEndIndex: Int = 0,
  val isContinuation: Boolean = false,
)

@Serializable
data class PaginatedPage(
  val pageIndex: Int,
  val pageNumber: Int,
  val chapterId: String,
  val chapterTitle: String,
  val isChapterStart: Boolean = false,
  val endedWithManualBreak: Boolean = false,
  val slices: List<PaginatedBlockSlice>,
)

@Serializable
data class PaginatedDocument(
  val bookId: String,
  val bookTitle: String,
  val config: PaginationConfig,
  val pages: List<PaginatedPage>,
  val tocEntries: List<TocEntry>,
  val elapsedMillis: Long = 0L,
) {
  val totalPages: Int
    get() = pages.size
}

data class MeasuredLineBreak(
  val lineEndOffsets: IntArray,
  val cumulativeLineBottomsPt: FloatArray,
  val totalHeightPt: Float,
) {
  val lineCount: Int
    get() = lineEndOffsets.size
}

data class TextMeasureSpec(
  val text: String,
  val widthPt: Float,
  val fontId: String,
  val fontSizeSp: Float,
  val lineSpacingMultiplier: Float,
  val isBold: Boolean = false,
  val isItalic: Boolean = false,
  val direction: ParagraphDirection = ParagraphDirection.AUTO,
  val alignment: TextAlignment = TextAlignment.START,
)

interface TextLayoutMeasurer {
  fun measureText(spec: TextMeasureSpec): MeasuredLineBreak

  fun measureImageSizePt(
    imagePath: String?,
    maxWidthPt: Float,
    maxHeightPt: Float,
  ): Pair<Float, Float>
}
