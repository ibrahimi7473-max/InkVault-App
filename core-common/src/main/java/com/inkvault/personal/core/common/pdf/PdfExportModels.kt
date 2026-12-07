package com.inkvault.personal.core.common.pdf

import com.inkvault.personal.core.common.pagination.PageMargins
import com.inkvault.personal.core.common.pagination.PageSizePreset
import kotlinx.serialization.Serializable

@Serializable
enum class PdfPipelineChoice(
  val title: String,
  val subtitle: String,
) {
  NATIVE_HARFBUZZ_PDF_DOCUMENT(
    title = "Native PdfDocument + HarfBuzz",
    subtitle = "Recommended • Skia/Minikin GSUB Nastaliq shaping, offline, exact TOC sync",
  ),
  HTML_WEBVIEW_PRINT(
    title = "Chromium Print / HTML",
    subtitle = "Blink BiDi + @font-face HTML layout via Android Print framework",
  ),
  RAW_VECTOR_PROTOTYPE(
    title = "Pure Vector Stream (Prototype)",
    subtitle = "Lightweight PDF 1.4 vector generator; Latin/metrics benchmark",
  ),
}

@Serializable
data class PdfExportOptions(
  val pageSizePreset: PageSizePreset = PageSizePreset.A5,
  val customWidthPt: Float = 480f,
  val customHeightPt: Float = 700f,
  val margins: PageMargins = PageMargins(topPt = 48f, bottomPt = 48f, startPt = 44f, endPt = 44f),
  val includeCoverPage: Boolean = true,
  val includeTableOfContents: Boolean = true,
  val showRunningHeader: Boolean = true,
  val showRunningFooter: Boolean = true,
  val showPageNumbers: Boolean = true,
  val startEachChapterOnNewPage: Boolean = true,
  val fontScale: Float = 1.0f,
  val fontIdOverride: String? = null,
  val footerNote: String = "",
  val pipelineChoice: PdfPipelineChoice = PdfPipelineChoice.NATIVE_HARFBUZZ_PDF_DOCUMENT,
)

@Serializable
data class PdfExportArtifact(
  val bookId: String,
  val bookTitle: String,
  val filePath: String,
  val fileName: String,
  val totalPdfPages: Int,
  val frontMatterPages: Int,
  val bodyPages: Int,
  val fileSizeBytes: Long,
  val elapsedMillis: Long,
  val pipelineUsed: PdfPipelineChoice,
  val embeddedFontsSummary: String,
  val manuscriptSha256Before: String,
  val manuscriptSha256After: String,
) {
  val manuscriptUnchanged: Boolean
    get() = manuscriptSha256Before.isNotBlank() && manuscriptSha256Before == manuscriptSha256After
}

@Serializable
data class PdfPrototypeBenchmark(
  val pipeline: PdfPipelineChoice,
  val engineLabel: String,
  val elapsedMillis: Long,
  val outputBytes: Long,
  val renderedPageCount: Int,
  val supportsNastaliqShaping: Boolean,
  val supportsSelectableText: Boolean,
  val offlineCapable: Boolean,
  val tradeOffSummary: String,
  val sampleOutputPath: String? = null,
  val succeeded: Boolean = true,
)
