package com.inkvault.personal.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplateKind
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.common.model.ReaderThemeChoice
import com.inkvault.personal.core.common.model.ReadingModeLayout
import com.inkvault.personal.core.common.model.ScriptDirection

@Entity(tableName = "categories")
data class CategoryEntity(
  @PrimaryKey val id: String,
  val name: String,
  val localizedUrduName: String,
  val sortOrder: Int,
  val createdAtMillis: Long,
)

@Entity(
  tableName = "books",
  foreignKeys =
    [
      ForeignKey(
        entity = CategoryEntity::class,
        parentColumns = ["id"],
        childColumns = ["categoryId"],
        onDelete = ForeignKey.SET_NULL,
      )
    ],
  indices = [Index("categoryId"), Index("status"), Index("updatedAtMillis")],
)
data class BookEntity(
  @PrimaryKey val id: String,
  val title: String,
  val subtitle: String,
  val author: String,
  val categoryId: String?,
  val description: String,
  val status: BookStatus,
  val primaryScript: ScriptDirection,
  val defaultFontId: String,
  val coverDesignId: String?,
  val pageCountEstimate: Int,
  val sortOrder: Int,
  val syncEnabled: Boolean,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
  val deletedAtMillis: Long?,
)

@Entity(
  tableName = "chapters",
  foreignKeys =
    [
      ForeignKey(
        entity = BookEntity::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("bookId"), Index(value = ["bookId", "orderIndex"])],
)
data class ChapterEntity(
  @PrimaryKey val id: String,
  val bookId: String,
  val title: String,
  val orderIndex: Int,
  val contentJson: String,
  val plainTextPreview: String,
  val normalizedSearchText: String,
  val wordCount: Int,
  val scriptDirection: ScriptDirection,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Entity(tableName = "book_templates")
data class TemplateEntity(
  @PrimaryKey val id: String,
  val name: String,
  val kind: BookTemplateKind,
  val description: String,
  val defaultScript: ScriptDirection,
  val defaultFontId: String,
  val initialDocumentJson: String,
  val isBuiltIn: Boolean,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Entity(
  tableName = "cover_designs",
  indices = [Index("isTemplate"), Index("updatedAtMillis")],
)
data class CoverDesignEntity(
  @PrimaryKey val id: String,
  val name: String,
  val backgroundHex: String,
  val accentHex: String,
  val isTemplate: Boolean,
  val isBuiltIn: Boolean,
  val layersJson: String,
  val thumbnailPath: String?,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Entity(
  tableName = "version_snapshots",
  foreignKeys =
    [
      ForeignKey(
        entity = BookEntity::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("bookId"), Index("chapterId"), Index("createdAtMillis")],
)
data class VersionSnapshotEntity(
  @PrimaryKey val id: String,
  val bookId: String,
  val chapterId: String?,
  val label: String,
  val isAutoSnapshot: Boolean,
  val snapshotJson: String,
  val createdAtMillis: Long,
)

@Entity(
  tableName = "editor_drafts",
  foreignKeys =
    [
      ForeignKey(
        entity = ChapterEntity::class,
        parentColumns = ["id"],
        childColumns = ["chapterId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("bookId")],
)
data class EditorDraftEntity(
  @PrimaryKey val chapterId: String,
  val bookId: String,
  val chapterTitle: String,
  val contentJson: String,
  val updatedAtMillis: Long,
)

@Entity(
  tableName = "bookmarks",
  foreignKeys =
    [
      ForeignKey(
        entity = BookEntity::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("bookId"), Index("createdAtMillis")],
)
data class BookmarkEntity(
  @PrimaryKey val id: String,
  val bookId: String,
  val chapterId: String,
  val pageIndex: Int,
  val note: String,
  val createdAtMillis: Long,
  val chapterTitle: String,
  val blockId: String,
  val charOffset: Int,
)

@Entity(
  tableName = "reading_progress",
  foreignKeys =
    [
      ForeignKey(
        entity = BookEntity::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("lastReadAtMillis")],
)
data class ReadingProgressEntity(
  @PrimaryKey val bookId: String,
  val lastChapterId: String,
  val lastPageIndex: Int,
  val totalPagesSnapshot: Int,
  val readingMode: ReadingModeLayout,
  val readerTheme: ReaderThemeChoice,
  val fontScale: Float,
  val lineSpacingMultiplier: Float,
  val marginPt: Float,
  val fontOverrideId: String?,
  val totalReadingSeconds: Long,
  val sessionsCount: Int,
  val lastReadAtMillis: Long,
)

@Entity(
  tableName = "captures",
  indices = [Index("createdAtMillis"), Index("kind")],
)
data class CaptureEntity(
  @PrimaryKey val id: String,
  val title: String,
  val body: String,
  val kind: CaptureKind,
  val audioPath: String?,
  val audioDurationMillis: Long,
  val isVoiceTranscribed: Boolean,
  val movedToBookId: String?,
  val movedToChapterId: String?,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

@Entity(
  tableName = "search_history",
  indices = [Index("searchedAtMillis"), Index("normalizedQuery")],
)
data class SearchHistoryEntity(
  @PrimaryKey val id: String,
  val query: String,
  val normalizedQuery: String,
  val resultCount: Int,
  val includeAliases: Boolean,
  val includeFuzzy: Boolean,
  val searchedAtMillis: Long,
)
