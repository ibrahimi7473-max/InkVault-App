package com.inkvault.personal.core.common.model

import kotlinx.serialization.Serializable

@Serializable
data class AuthorProfile(
  val authorName: String = "",
  val penName: String = "",
  val vaultSignature: String = "InkVault Personal Edition",
  val preferredScript: ScriptDirection = ScriptDirection.MIXED,
)

@Serializable
data class DiagnosticEvent(
  val id: String,
  val timestampMillis: Long,
  val category: String,
  val summary: String,
  val durationMs: Long? = null,
)

@Serializable
data class FtsHealthStatus(
  val engineVersion: String = "FTS5",
  val indexedChaptersCount: Int = 0,
  val activeChaptersCount: Int = 0,
  val isHealthy: Boolean = true,
)

@Serializable
data class DirectoryStorageStat(
  val label: String,
  val categoryKey: String,
  val fileCount: Int,
  val totalBytes: Long,
  val encryptedCount: Int,
)

@Serializable
data class VaultIntegrityReport(
  val generatedAtMillis: Long,
  val appVersionName: String,
  val deviceLabel: String,
  val androidRelease: String,
  val sqlCipherActive: Boolean,
  val keystoreHardwareBacked: Boolean,
  val pinConfigured: Boolean,
  val screenShieldEnabled: Boolean,
  val ftsHealth: FtsHealthStatus,
  val totalBooks: Int,
  val totalActiveBooks: Int,
  val totalChapters: Int,
  val totalWords: Int,
  val totalBookmarks: Int,
  val totalCaptures: Int,
  val localBackupsCount: Int,
  val safetySnapshotsCount: Int,
  val lastBackupAtMillis: Long,
  val cloudPostureLabel: String,
  val storageStats: List<DirectoryStorageStat>,
  val recentEvents: List<DiagnosticEvent>,
)
