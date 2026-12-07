package com.inkvault.personal.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class ScriptDirection {
  URDU_RTL,
  ENGLISH_LTR,
  ROMAN_URDU_LTR,
  MIXED,
}

@Serializable
enum class BookStatus {
  DRAFT,
  COMPLETED,
  ARCHIVED,
  DELETED,
}

@Serializable
enum class BookTemplateKind {
  BLANK_BOOK,
  POETRY_COLLECTION,
  SHAYARI_COLLECTION,
  QUOTES_COLLECTION,
  STORY_NOVEL,
  PERSONAL_JOURNAL,
  NOTES_COLLECTION,
  CUSTOM,
}

@Serializable
enum class AppThemeMode {
  DARK_CHARCOAL_GOLD,
  LIGHT_IVORY_GOLD,
  SEPIA,
}

@Serializable
enum class AppLanguage {
  ENGLISH,
  URDU,
}

@Serializable
enum class BookshelfLayoutMode {
  TWO_COLUMN_GRID,
  COMPACT_LIST,
}

@Serializable
enum class BookshelfSortOrder {
  RECENTLY_EDITED,
  RECENTLY_CREATED,
  ALPHABETICAL,
  CUSTOM,
}

@Serializable
data class Book(
  val id: String,
  val title: String,
  val subtitle: String = "",
  val author: String = "",
  val categoryId: String? = null,
  val description: String = "",
  val status: BookStatus = BookStatus.DRAFT,
  val primaryScript: ScriptDirection = ScriptDirection.MIXED,
  val defaultFontId: String = "noto_nastaliq_urdu",
  val coverDesignId: String? = null,
  val pageCountEstimate: Int = 0,
  val sortOrder: Int = 0,
  val syncEnabled: Boolean = false,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
  val deletedAtMillis: Long? = null,
)

@Serializable
data class Chapter(
  val id: String,
  val bookId: String,
  val title: String,
  val orderIndex: Int,
  val contentJson: String,
  val plainTextPreview: String = "",
  val wordCount: Int = 0,
  val scriptDirection: ScriptDirection = ScriptDirection.MIXED,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Serializable
data class Category(
  val id: String,
  val name: String,
  val localizedUrduName: String = "",
  val sortOrder: Int = 0,
  val createdAtMillis: Long,
)

@Serializable
data class BookTemplate(
  val id: String,
  val name: String,
  val kind: BookTemplateKind,
  val description: String,
  val defaultScript: ScriptDirection,
  val defaultFontId: String,
  val initialDocumentJson: String,
  val isBuiltIn: Boolean = false,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Serializable
enum class ReadingModeLayout {
  HORIZONTAL_PAGE_TURN,
  VERTICAL_CONTINUOUS,
}

@Serializable
enum class ReaderThemeChoice {
  DARK_CHARCOAL_GOLD,
  LIGHT_IVORY_GOLD,
  SEPIA,
}

@Serializable
data class Bookmark(
  val id: String,
  val bookId: String,
  val chapterId: String,
  val pageIndex: Int,
  val note: String = "",
  val createdAtMillis: Long,
  val chapterTitle: String = "",
  val blockId: String = "",
  val charOffset: Int = 0,
)

@Serializable
data class ReadingProgress(
  val bookId: String,
  val lastChapterId: String,
  val lastPageIndex: Int,
  val totalPagesSnapshot: Int,
  val readingMode: ReadingModeLayout = ReadingModeLayout.HORIZONTAL_PAGE_TURN,
  val readerTheme: ReaderThemeChoice = ReaderThemeChoice.SEPIA,
  val fontScale: Float = 1f,
  val lineSpacingMultiplier: Float = 1.65f,
  val marginPt: Float = 40f,
  val fontOverrideId: String? = null,
  val totalReadingSeconds: Long = 0L,
  val sessionsCount: Int = 0,
  val lastReadAtMillis: Long = 0L,
)

@Serializable
enum class CaptureKind {
  TEXT,
  CLIPBOARD,
  VOICE_TO_TEXT,
  AUDIO,
}

@Serializable
data class CaptureItem(
  val id: String,
  val title: String = "",
  val body: String,
  val kind: CaptureKind = CaptureKind.TEXT,
  val audioPath: String? = null,
  val audioDurationMillis: Long = 0L,
  val isVoiceTranscribed: Boolean = false,
  val movedToBookId: String? = null,
  val movedToChapterId: String? = null,
  val createdAtMillis: Long,
  val updatedAtMillis: Long = createdAtMillis,
)

@Serializable
data class TextSpanRange(
  val start: Int,
  val endExclusive: Int,
)

@Serializable
data class SearchQueryOptions(
  val query: String,
  val includeRomanAliases: Boolean = true,
  val includeFuzzyFallback: Boolean = false,
  val bookIdFilter: String? = null,
  val scriptFilter: ScriptDirection? = null,
  val limit: Int = 60,
)

@Serializable
data class SearchHit(
  val bookId: String,
  val bookTitle: String,
  val chapterId: String,
  val chapterTitle: String,
  val chapterOrderIndex: Int,
  val estimatedPageIndex: Int = 0,
  val scriptDirection: ScriptDirection = ScriptDirection.MIXED,
  val snippet: String,
  val matchRanges: List<TextSpanRange> = emptyList(),
  val matchCount: Int = 1,
  val matchedViaAlias: Boolean = false,
  val matchedViaFuzzy: Boolean = false,
  val updatedAtMillis: Long = 0L,
)

@Serializable
data class SearchHistoryEntry(
  val id: String,
  val query: String,
  val normalizedQuery: String,
  val resultCount: Int,
  val includeAliases: Boolean = true,
  val includeFuzzy: Boolean = false,
  val searchedAtMillis: Long,
)

@Serializable
data class CoverDesign(
  val id: String,
  val name: String,
  val backgroundHex: String = "#121216",
  val accentHex: String = "#C8A252",
  val isTemplate: Boolean = false,
  val isBuiltIn: Boolean = false,
  val layersJson: String = "[]",
  val thumbnailPath: String? = null,
  val createdAtMillis: Long = 0L,
  val updatedAtMillis: Long,
)

@Serializable
data class FontAsset(
  val id: String,
  val displayName: String,
  val filePath: String,
  val isBundled: Boolean,
  val supportsUrdu: Boolean,
  val licenseNote: String,
)

@Serializable
data class VersionSnapshot(
  val id: String,
  val bookId: String,
  val chapterId: String?,
  val label: String,
  val isAutoSnapshot: Boolean,
  val snapshotJson: String,
  val createdAtMillis: Long,
)
