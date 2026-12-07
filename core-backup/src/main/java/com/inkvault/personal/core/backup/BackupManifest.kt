package com.inkvault.personal.core.backup

import com.inkvault.personal.core.common.model.BackupBookSummary
import com.inkvault.personal.core.common.model.BackupMediaEntry
import com.inkvault.personal.core.common.model.VaultDatabaseSnapshot
import com.inkvault.personal.core.common.model.VaultPreferencesSnapshot
import kotlinx.serialization.Serializable

@Serializable
data class BackupManifest(
  val formatVersion: Int = CURRENT_FORMAT_VERSION,
  val appVersionName: String,
  val createdAtMillis: Long,
  val isIncremental: Boolean = false,
  val baseBackupTimestampMillis: Long? = null,
  val bookCount: Int,
  val chapterCount: Int,
  val mediaCount: Int = 0,
  val totalMediaBytes: Long = 0L,
  val payloadSha256: String,
  val includesPreferences: Boolean = true,
  val bookSummaries: List<BackupBookSummary> = emptyList(),
  val mediaEntries: List<BackupMediaEntry> = emptyList(),
  val deletedBookIds: List<String> = emptyList(),
) {
  companion object {
    const val CURRENT_FORMAT_VERSION = 1
    const val ARCHIVE_EXTENSION = ".inkvault"
    const val MANIFEST_ENTRY = "manifest.json"
    const val PAYLOAD_ENTRY = "vault_payload.json"
  }
}

@Serializable
data class VaultBackupPayload(
  val formatVersion: Int = BackupManifest.CURRENT_FORMAT_VERSION,
  val preferences: VaultPreferencesSnapshot = VaultPreferencesSnapshot(),
  val snapshot: VaultDatabaseSnapshot = VaultDatabaseSnapshot(),
)

@Serializable
data class BackupBaselineState(
  val lastBackupTimestampMillis: Long = 0L,
  val bookUpdatedAt: Map<String, Long> = emptyMap(),
  val chapterUpdatedAt: Map<String, Long> = emptyMap(),
  val coverUpdatedAt: Map<String, Long> = emptyMap(),
  val templateUpdatedAt: Map<String, Long> = emptyMap(),
  val captureUpdatedAt: Map<String, Long> = emptyMap(),
)
