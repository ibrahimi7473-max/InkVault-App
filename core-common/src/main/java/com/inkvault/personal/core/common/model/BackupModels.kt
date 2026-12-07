package com.inkvault.personal.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class BackupArchiveMode {
  FULL,
  INCREMENTAL,
}

@Serializable
enum class RestoreConflictStrategy(val label: String) {
  MERGE_KEEP_EXISTING("Merge (Keep Local)"),
  MERGE_UPDATE_EXISTING("Merge (Update Matching)"),
  REPLACE_ALL("Replace Vault"),
}

@Serializable
enum class AutoBackupFrequency(val label: String, val intervalHours: Long) {
  OFF("Off", 0L),
  DAILY("Daily", 24L),
  WEEKLY("Weekly", 168L),
}

@Serializable
data class VaultPreferencesSnapshot(
  val themeMode: AppThemeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
  val appLanguage: AppLanguage = AppLanguage.ENGLISH,
  val bookshelfLayoutMode: BookshelfLayoutMode = BookshelfLayoutMode.TWO_COLUMN_GRID,
)

@Serializable
data class VaultDatabaseSnapshot(
  val categories: List<Category> = emptyList(),
  val books: List<Book> = emptyList(),
  val chapters: List<Chapter> = emptyList(),
  val templates: List<BookTemplate> = emptyList(),
  val coverDesigns: List<CoverDesign> = emptyList(),
  val versionSnapshots: List<VersionSnapshot> = emptyList(),
  val editorDrafts: List<EditorDraftCheckpoint> = emptyList(),
  val bookmarks: List<Bookmark> = emptyList(),
  val readingProgress: List<ReadingProgress> = emptyList(),
  val captures: List<CaptureItem> = emptyList(),
  val searchHistory: List<SearchHistoryEntry> = emptyList(),
  val deletedBookIds: List<String> = emptyList(),
  val exportedAtMillis: Long = 0L,
)

@Serializable
data class BackupBookSummary(
  val id: String,
  val title: String,
  val author: String = "",
  val chapterCount: Int = 0,
  val updatedAtMillis: Long = 0L,
)

@Serializable
data class BackupMediaEntry(
  val archivePath: String,
  val category: String,
  val fileName: String,
  val sha256: String,
  val byteSize: Long,
)

data class BackupPreview(
  val sourceLabel: String,
  val formatVersion: Int,
  val appVersionName: String,
  val createdAtMillis: Long,
  val isIncremental: Boolean,
  val baseBackupTimestampMillis: Long?,
  val bookCount: Int,
  val chapterCount: Int,
  val mediaCount: Int,
  val totalMediaBytes: Long,
  val books: List<BackupBookSummary>,
  val deletedBookIds: List<String>,
  val includesPreferences: Boolean,
)

data class LocalBackupRecord(
  val fileName: String,
  val filePath: String,
  val isSafetySnapshot: Boolean,
  val isAutoBackup: Boolean,
  val sizeBytes: Long,
  val createdAtMillis: Long,
)

data class BackupScheduleConfig(
  val frequency: AutoBackupFrequency = AutoBackupFrequency.OFF,
  val retentionCount: Int = 5,
  val hasAutoBackupPassphrase: Boolean = false,
  val lastBackupAtMillis: Long = 0L,
  val lastBackupWasIncremental: Boolean = false,
  val lastBackupSummary: String = "",
)

data class BackupCreationResult(
  val archivePath: String?,
  val fileName: String,
  val bytesWritten: Long,
  val isIncremental: Boolean,
  val bookCount: Int,
  val chapterCount: Int,
  val mediaCount: Int,
  val createdAtMillis: Long,
)

data class RestoreExecutionResult(
  val restoredBooksCount: Int,
  val restoredChaptersCount: Int,
  val restoredMediaCount: Int,
  val restoredSettings: Boolean,
  val safetySnapshotPath: String?,
  val strategyUsed: RestoreConflictStrategy,
)

sealed class BackupInspectOutcome {
  data class Success(val preview: BackupPreview) : BackupInspectOutcome()

  data class WrongPasswordOrCorrupted(val message: String) : BackupInspectOutcome()

  data class IntegrityFailed(val message: String) : BackupInspectOutcome()

  data class InvalidArchive(val message: String) : BackupInspectOutcome()
}

sealed class BackupRestoreOutcome {
  data class Success(val result: RestoreExecutionResult) : BackupRestoreOutcome()

  data class WrongPasswordOrCorrupted(val message: String) : BackupRestoreOutcome()

  data class IntegrityFailed(val message: String) : BackupRestoreOutcome()

  data class InvalidArchive(val message: String) : BackupRestoreOutcome()

  data class Failed(val message: String) : BackupRestoreOutcome()
}
