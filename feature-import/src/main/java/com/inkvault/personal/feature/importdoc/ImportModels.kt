package com.inkvault.personal.feature.importdoc

import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.ScriptDirection

enum class ImportFormat(val label: String) {
  TXT("Plain Text (.txt)"),
  MARKDOWN("Markdown (.md)"),
  DOCX("Word (.docx)"),
  PDF("PDF (.pdf)"),
  RAW_TEXT("Pasted Text"),
}

enum class ChapterSplitMode(val label: String) {
  BY_HEADINGS("Split by Headings"),
  SINGLE_CHAPTER("Single Chapter"),
}

enum class ImportDestinationMode(val label: String) {
  NEW_BOOK("Create New Book"),
  APPEND_TO_BOOK("Append to Existing Book"),
}

data class ImportedChapterDraft(
  val id: String,
  val title: String,
  val blocks: List<DocumentBlockNode>,
  val wordCount: Int,
  val previewText: String,
  val scriptDirection: ScriptDirection,
)

data class ImportedDocumentPreview(
  val sourceName: String,
  val sourceFormat: ImportFormat,
  val suggestedTitle: String,
  val suggestedScript: ScriptDirection,
  val chapters: List<ImportedChapterDraft>,
  val totalWordCount: Int,
  val pageCountHint: Int = 0,
  val requiresOcrFallback: Boolean = false,
  val warnings: List<String> = emptyList(),
  val pdfSourceUriString: String? = null,
)
