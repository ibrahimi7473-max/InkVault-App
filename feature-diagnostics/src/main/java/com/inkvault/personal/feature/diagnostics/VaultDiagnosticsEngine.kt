package com.inkvault.personal.feature.diagnostics

import android.content.Context
import android.os.Build
import com.inkvault.personal.core.backup.InkVaultBackupEngine
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.DirectoryStorageStat
import com.inkvault.personal.core.common.model.VaultIntegrityReport
import com.inkvault.personal.core.common.ports.CloudSyncGateway
import com.inkvault.personal.core.common.ports.DiagnosticsSink
import com.inkvault.personal.core.database.InkVaultDatabase
import com.inkvault.personal.core.database.repository.RoomVaultSnapshotBridge
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import com.inkvault.personal.core.storage.AppPreferencesStore
import com.inkvault.personal.core.storage.PrivateStorageManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class VaultDiagnosticsEngine(
  private val context: Context,
  private val databaseBridge: RoomVaultSnapshotBridge,
  private val securityVault: SecurityVaultCoordinator,
  private val privateStorage: PrivateStorageManager,
  private val preferencesStore: AppPreferencesStore,
  private val backupEngine: InkVaultBackupEngine,
  private val cloudSyncGateway: CloudSyncGateway,
  private val diagnosticsSink: DiagnosticsSink,
  private val appVersionName: String = "1.0.0",
) {
  private val json = Json {
    prettyPrint = true
    encodeDefaults = true
  }

  suspend fun runFullIntegrityAudit(): VaultIntegrityReport =
    withContext(Dispatchers.IO) {
      securityVault.refreshDatabaseAndTempStatus(InkVaultDatabase.DATABASE_NAME)
      val securityState = securityVault.securityState.value
      val ftsHealth = databaseBridge.inspectFtsHealth()
      val snapshot = databaseBridge.exportFullSnapshot()
      val activeBookIds =
        snapshot.books.filter { it.status != BookStatus.DELETED }.mapTo(mutableSetOf()) { it.id }
      val totalWords = snapshot.chapters.sumOf { it.wordCount }
      val schedule = preferencesStore.backupScheduleState.first()
      val backups = runCatching { backupEngine.listLocalBackups() }.getOrDefault(emptyList())
      val regularBackupsCount = backups.count { !it.isSafetySnapshot }
      val safetySnapshotsCount = backups.count { it.isSafetySnapshot }

      val storageStats =
        listOf(
          scanDirectory("Attachments", "attachments", privateStorage.attachmentsDirectory()),
          scanDirectory("Voice Notes", "audio", privateStorage.audioDirectory()),
          scanDirectory("Cover Art", "covers", privateStorage.coversDirectory()),
          scanDirectory("Fonts", "fonts", privateStorage.fontsDirectory()),
          scanDirectory("PDF Exports", "exports", privateStorage.exportsDirectory()),
          scanDirectory("Backups", "backups", privateStorage.backupsDirectory()),
          scanDirectory("Safety Snapshots", "backups_safety", privateStorage.safetyBackupsDirectory()),
          scanDirectory("Temp Cache", "temp", privateStorage.tempDirectory()),
        )

      val manufacturer = Build.MANUFACTURER.orEmpty().trim()
      val model = Build.MODEL.orEmpty().trim()
      val deviceLabel =
        listOf(manufacturer, model).filter { it.isNotEmpty() }.distinct().joinToString(" ").ifBlank {
          "Android Device"
        }

      VaultIntegrityReport(
        generatedAtMillis = System.currentTimeMillis(),
        appVersionName = appVersionName,
        deviceLabel = deviceLabel,
        androidRelease = Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString(),
        sqlCipherActive = securityState.isDatabaseEncrypted,
        keystoreHardwareBacked = securityState.isKeystoreBacked,
        pinConfigured = securityState.isPinConfigured,
        screenShieldEnabled = securityState.isScreenShieldEnabled,
        ftsHealth = ftsHealth,
        totalBooks = snapshot.books.size,
        totalActiveBooks = activeBookIds.size,
        totalChapters = snapshot.chapters.size,
        totalWords = totalWords,
        totalBookmarks = snapshot.bookmarks.size,
        totalCaptures = snapshot.captures.size,
        localBackupsCount = regularBackupsCount,
        safetySnapshotsCount = safetySnapshotsCount,
        lastBackupAtMillis = schedule.lastBackupAtMillis,
        cloudPostureLabel =
          if (cloudSyncGateway.isConfigured) cloudSyncGateway.providerName
          else "${cloudSyncGateway.providerName} (Air-Gapped)",
        storageStats = storageStats,
        recentEvents = diagnosticsSink.recentEventsSnapshot(),
      )
    }

  private fun scanDirectory(label: String, categoryKey: String, root: File): DirectoryStorageStat {
    if (!root.exists()) {
      return DirectoryStorageStat(
        label = label,
        categoryKey = categoryKey,
        fileCount = 0,
        totalBytes = 0L,
        encryptedCount = 0,
      )
    }
    var count = 0
    var bytes = 0L
    var encrypted = 0
    val crypto = privateStorage.fileCrypto()
    root.walkTopDown().filter { it.isFile }.forEach { file ->
      count++
      bytes += file.length()
      if (crypto.isEncryptedFile(file)) {
        encrypted++
      }
    }
    return DirectoryStorageStat(
      label = label,
      categoryKey = categoryKey,
      fileCount = count,
      totalBytes = bytes,
      encryptedCount = encrypted,
    )
  }

  fun serializeSanitizedReport(report: VaultIntegrityReport): String = json.encodeToString(report)
}
