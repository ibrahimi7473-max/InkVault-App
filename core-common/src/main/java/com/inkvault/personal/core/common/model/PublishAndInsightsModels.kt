package com.inkvault.personal.core.common.model

import kotlinx.serialization.Serializable

@Serializable
data class WritingGoalsConfig(
  val dailyWordGoal: Int = 500,
  val focusSprintMinutes: Int = 25,
  val todayDateIso: String = "",
  val todayWordsWritten: Int = 0,
  val totalFocusSessionsCompleted: Int = 0,
  val totalFocusMinutes: Int = 0,
) {
  val goalProgressFraction: Float
    get() =
      if (dailyWordGoal <= 0) 0f
      else (todayWordsWritten.toFloat() / dailyWordGoal.toFloat()).coerceIn(0f, 1f)

  val goalPercent: Int
    get() =
      if (dailyWordGoal <= 0) 0
      else ((todayWordsWritten * 100f) / dailyWordGoal).toInt().coerceIn(0, 100)
}

@Serializable
enum class ManuscriptExportFormat(
  val extension: String,
  val mimeType: String,
  val label: String,
) {
  DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word (.docx)"),
  MARKDOWN("md", "text/markdown", "Markdown (.md)"),
  HTML("html", "text/html", "WebBook (.html)"),
  TXT("txt", "text/plain", "Plain Text (.txt)"),
}

@Serializable
data class ManuscriptExportOptions(
  val format: ManuscriptExportFormat = ManuscriptExportFormat.DOCX,
  val includeTableOfContents: Boolean = true,
  val includeAuthorColophon: Boolean = true,
  val includeChapterDividers: Boolean = true,
)

@Serializable
data class ManuscriptExportArtifact(
  val bookId: String,
  val bookTitle: String,
  val format: ManuscriptExportFormat,
  val fileName: String,
  val filePath: String,
  val byteSize: Long,
  val chapterCount: Int,
  val wordCount: Int,
  val sha256Checksum: String,
  val exportedAtMillis: Long,
)

@Serializable
data class ScriptDistributionItem(
  val script: ScriptDirection,
  val bookCount: Int,
  val wordCount: Int,
  val sharePercent: Int,
)

@Serializable
data class TopManuscriptStat(
  val bookId: String,
  val title: String,
  val author: String,
  val status: BookStatus,
  val primaryScript: ScriptDirection,
  val chapterCount: Int,
  val wordCount: Int,
  val readingSeconds: Long,
)

@Serializable
data class VaultPortfolioSummary(
  val activeBooksCount: Int = 0,
  val draftBooksCount: Int = 0,
  val completedBooksCount: Int = 0,
  val archivedBooksCount: Int = 0,
  val totalChaptersCount: Int = 0,
  val totalWordsCount: Int = 0,
  val totalEstimatedPages: Int = 0,
  val totalBookmarksCount: Int = 0,
  val totalCapturesCount: Int = 0,
  val totalReadingSeconds: Long = 0L,
  val scriptDistribution: List<ScriptDistributionItem> = emptyList(),
  val topManuscripts: List<TopManuscriptStat> = emptyList(),
)
