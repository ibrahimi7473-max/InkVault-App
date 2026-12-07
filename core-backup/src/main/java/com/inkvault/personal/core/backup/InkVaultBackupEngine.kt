package com.inkvault.personal.core.backup

import android.content.Context
import android.net.Uri
import com.inkvault.personal.core.common.model.BackupArchiveMode
import com.inkvault.personal.core.common.model.BackupBookSummary
import com.inkvault.personal.core.common.model.BackupCreationResult
import com.inkvault.personal.core.common.model.BackupInspectOutcome
import com.inkvault.personal.core.common.model.BackupMediaEntry
import com.inkvault.personal.core.common.model.BackupPreview
import com.inkvault.personal.core.common.model.BackupRestoreOutcome
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.EditorDraftCheckpoint
import com.inkvault.personal.core.common.model.LocalBackupRecord
import com.inkvault.personal.core.common.model.RestoreConflictStrategy
import com.inkvault.personal.core.common.model.RestoreExecutionResult
import com.inkvault.personal.core.common.model.VaultDatabaseSnapshot
import com.inkvault.personal.core.common.model.VersionSnapshot
import com.inkvault.personal.core.common.result.AppResult
import com.inkvault.personal.core.database.repository.RoomVaultSnapshotBridge
import com.inkvault.personal.core.security.SecureFileWiper
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import com.inkvault.personal.core.storage.AppPreferencesStore
import com.inkvault.personal.core.storage.PrivateStorageManager
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class InkVaultBackupEngine(
  private val context: Context,
  private val databaseBridge: RoomVaultSnapshotBridge,
  private val preferencesStore: AppPreferencesStore,
  private val privateStorage: PrivateStorageManager,
  private val securityVault: SecurityVaultCoordinator,
  private val appVersionName: String = "1.0.0-alpha01",
  private val pbkdf2Iterations: Int = BackupArchiveCrypto.DEFAULT_PBKDF2_ITERATIONS,
  private val clock: () -> Long = System::currentTimeMillis,
) {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }
  private val engineMutex = Mutex()

  suspend fun createLocalBackup(
    passphrase: CharArray,
    mode: BackupArchiveMode,
    isAutoBackup: Boolean = false,
    isSafetySnapshot: Boolean = false,
  ): AppResult<BackupCreationResult> =
    engineMutex.withLock {
      withContext(Dispatchers.IO) {
        val now = clock()
        val prefix =
          when {
            isSafetySnapshot -> SAFETY_PREFIX
            isAutoBackup -> AUTO_PREFIX
            else -> MANUAL_PREFIX
          }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        val suffix = if (mode == BackupArchiveMode.INCREMENTAL && !isSafetySnapshot) "_inc" else ""
        val fileName = "$prefix${stamp}_${now % 1000L}$suffix${BackupManifest.ARCHIVE_EXTENSION}"
        val targetDir =
          if (isSafetySnapshot) privateStorage.safetyBackupsDirectory()
          else privateStorage.backupsDirectory()
        val targetFile = File(targetDir, fileName)
        writeEncryptedArchiveToFile(
          targetFile = targetFile,
          passphrase = passphrase,
          mode = mode,
          recordAsLastBackup = !isSafetySnapshot,
          now = now,
        )
      }
    }

  suspend fun createBackupToFile(
    targetFile: File,
    passphrase: CharArray,
    mode: BackupArchiveMode,
    recordAsLastBackup: Boolean = true,
  ): AppResult<BackupCreationResult> =
    engineMutex.withLock {
      withContext(Dispatchers.IO) {
        writeEncryptedArchiveToFile(
          targetFile = targetFile,
          passphrase = passphrase,
          mode = mode,
          recordAsLastBackup = recordAsLastBackup,
          now = clock(),
        )
      }
    }

  suspend fun createBackupToUri(
    destinationUri: Uri,
    passphrase: CharArray,
    mode: BackupArchiveMode,
  ): AppResult<BackupCreationResult> =
    engineMutex.withLock {
      withContext(Dispatchers.IO) {
        val now = clock()
        val stageZip = File(privateStorage.tempDirectory(), "export_${UUID.randomUUID()}.zip")
        val tempEncrypted = File(privateStorage.tempDirectory(), "export_${UUID.randomUUID()}.inkvault")
        try {
          val built = buildZipArchive(stageZip, mode, now)
          FileInputStream(stageZip).use { zipIn ->
            FileOutputStream(tempEncrypted).use { out ->
              BackupArchiveCrypto.encryptStream(
                plaintextInput = zipIn,
                encryptedOutput = out,
                passphrase = passphrase,
                iterations = pbkdf2Iterations,
              )
            }
          }
          val outStream: OutputStream =
            context.contentResolver.openOutputStream(destinationUri)
              ?: return@withContext AppResult.Error("Unable to open destination URI for backup export.")
          outStream.use { destOut ->
            FileInputStream(tempEncrypted).use { srcIn -> srcIn.copyTo(destOut) }
          }
          val bytesWritten = tempEncrypted.length()
          preferencesStore.saveLastBackupRecord(
            timestampMillis = now,
            isIncremental = built.manifest.isIncremental,
            summary = formatSummary(built.manifest),
            baselineJson = json.encodeToString(built.newBaseline),
          )
          AppResult.Success(
            BackupCreationResult(
              archivePath = destinationUri.toString(),
              fileName = "inkvault_backup_${now}${BackupManifest.ARCHIVE_EXTENSION}",
              bytesWritten = bytesWritten,
              isIncremental = built.manifest.isIncremental,
              bookCount = built.manifest.bookCount,
              chapterCount = built.manifest.chapterCount,
              mediaCount = built.manifest.mediaCount,
              createdAtMillis = now,
            )
          )
        } catch (t: Throwable) {
          AppResult.Error(t.message ?: "Failed to create encrypted backup archive.", t)
        } finally {
          SecureFileWiper.wipeFile(stageZip)
          SecureFileWiper.wipeFile(tempEncrypted)
        }
      }
    }

  suspend fun inspectArchiveFile(file: File, passphrase: CharArray): BackupInspectOutcome =
    withContext(Dispatchers.IO) {
      if (!file.exists() || !file.isFile) {
        return@withContext BackupInspectOutcome.InvalidArchive("Backup file could not be found.")
      }
      val stageDir = File(privateStorage.tempDirectory(), "inspect_${UUID.randomUUID()}").apply { mkdirs() }
      try {
        when (val extracted = decryptAndVerifyToStage(FileInputStream(file), stageDir, passphrase)) {
          is StageExtractionResult.Verified ->
            BackupInspectOutcome.Success(buildPreview(file.name, extracted))
          is StageExtractionResult.WrongPasswordOrCorrupted ->
            BackupInspectOutcome.WrongPasswordOrCorrupted(extracted.message)
          is StageExtractionResult.IntegrityFailed ->
            BackupInspectOutcome.IntegrityFailed(extracted.message)
          is StageExtractionResult.InvalidArchive ->
            BackupInspectOutcome.InvalidArchive(extracted.message)
        }
      } finally {
        SecureFileWiper.wipeDirectoryContents(stageDir)
        stageDir.delete()
      }
    }

  suspend fun inspectArchiveUri(uri: Uri, passphrase: CharArray): BackupInspectOutcome =
    withContext(Dispatchers.IO) {
      val stageDir = File(privateStorage.tempDirectory(), "inspect_${UUID.randomUUID()}").apply { mkdirs() }
      try {
        val stream =
          context.contentResolver.openInputStream(uri)
            ?: return@withContext BackupInspectOutcome.InvalidArchive(
              "Unable to open selected backup archive."
            )
        stream.use { input ->
          when (val extracted = decryptAndVerifyToStage(input, stageDir, passphrase)) {
            is StageExtractionResult.Verified ->
              BackupInspectOutcome.Success(
                buildPreview(uri.lastPathSegment ?: "backup.inkvault", extracted)
              )
            is StageExtractionResult.WrongPasswordOrCorrupted ->
              BackupInspectOutcome.WrongPasswordOrCorrupted(extracted.message)
            is StageExtractionResult.IntegrityFailed ->
              BackupInspectOutcome.IntegrityFailed(extracted.message)
            is StageExtractionResult.InvalidArchive ->
              BackupInspectOutcome.InvalidArchive(extracted.message)
          }
        }
      } finally {
        SecureFileWiper.wipeDirectoryContents(stageDir)
        stageDir.delete()
      }
    }

  suspend fun restoreFromArchiveFile(
    file: File,
    passphrase: CharArray,
    strategy: RestoreConflictStrategy,
    selectedBookIds: Set<String>? = null,
    restorePreferences: Boolean = true,
    createPreRestoreSafetyBackup: Boolean = true,
  ): BackupRestoreOutcome =
    engineMutex.withLock {
      withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) {
          return@withContext BackupRestoreOutcome.InvalidArchive("Backup file does not exist.")
        }
        restoreFromStreamInternal(
          openInput = { FileInputStream(file) },
          passphrase = passphrase,
          strategy = strategy,
          selectedBookIds = selectedBookIds,
          restorePreferences = restorePreferences,
          createPreRestoreSafetyBackup = createPreRestoreSafetyBackup,
        )
      }
    }

  suspend fun restoreFromArchiveUri(
    uri: Uri,
    passphrase: CharArray,
    strategy: RestoreConflictStrategy,
    selectedBookIds: Set<String>? = null,
    restorePreferences: Boolean = true,
    createPreRestoreSafetyBackup: Boolean = true,
  ): BackupRestoreOutcome =
    engineMutex.withLock {
      withContext(Dispatchers.IO) {
        restoreFromStreamInternal(
          openInput = {
            context.contentResolver.openInputStream(uri)
              ?: throw IllegalArgumentException("Unable to read selected backup URI.")
          },
          passphrase = passphrase,
          strategy = strategy,
          selectedBookIds = selectedBookIds,
          restorePreferences = restorePreferences,
          createPreRestoreSafetyBackup = createPreRestoreSafetyBackup,
        )
      }
    }

  suspend fun inspectLocalSafetySnapshot(file: File): BackupInspectOutcome {
    val safetyPass = securityVault.getOrCreateSafetyBackupPassphrase()
    return try {
      inspectArchiveFile(file, safetyPass)
    } finally {
      safetyPass.fill('\u0000')
    }
  }

  suspend fun restoreLocalSafetySnapshot(
    file: File,
    strategy: RestoreConflictStrategy = RestoreConflictStrategy.REPLACE_ALL,
    selectedBookIds: Set<String>? = null,
  ): BackupRestoreOutcome {
    val safetyPass = securityVault.getOrCreateSafetyBackupPassphrase()
    return try {
      restoreFromArchiveFile(
        file = file,
        passphrase = safetyPass,
        strategy = strategy,
        selectedBookIds = selectedBookIds,
        restorePreferences = true,
        createPreRestoreSafetyBackup = false,
      )
    } finally {
      safetyPass.fill('\u0000')
    }
  }

  suspend fun listLocalBackups(): List<LocalBackupRecord> =
    withContext(Dispatchers.IO) {
      val autoAndManual =
        privateStorage.backupsDirectory()
          .listFiles()
          .orEmpty()
          .filter { it.isFile && it.name.endsWith(BackupManifest.ARCHIVE_EXTENSION) }
          .map { file ->
            LocalBackupRecord(
              fileName = file.name,
              filePath = file.absolutePath,
              isSafetySnapshot = false,
              isAutoBackup = file.name.startsWith(AUTO_PREFIX),
              sizeBytes = file.length(),
              createdAtMillis = file.lastModified(),
            )
          }
      val safety =
        privateStorage.safetyBackupsDirectory()
          .listFiles()
          .orEmpty()
          .filter { it.isFile && it.name.endsWith(BackupManifest.ARCHIVE_EXTENSION) }
          .map { file ->
            LocalBackupRecord(
              fileName = file.name,
              filePath = file.absolutePath,
              isSafetySnapshot = true,
              isAutoBackup = false,
              sizeBytes = file.length(),
              createdAtMillis = file.lastModified(),
            )
          }
      (autoAndManual + safety).sortedByDescending { it.createdAtMillis }
    }

  suspend fun enforceRetentionPolicy(retentionCount: Int): Int =
    withContext(Dispatchers.IO) {
      val keep = retentionCount.coerceIn(1, 30)
      var deleted = 0
      val autoFiles =
        privateStorage.backupsDirectory()
          .listFiles()
          .orEmpty()
          .filter { it.isFile && it.name.startsWith(AUTO_PREFIX) && it.name.endsWith(BackupManifest.ARCHIVE_EXTENSION) }
          .sortedByDescending { it.lastModified() }
      if (autoFiles.size > keep) {
        autoFiles.drop(keep).forEach { oldFile ->
          SecureFileWiper.wipeFile(oldFile)
          deleted++
        }
      }

      // Also cap safety snapshots at max(5, keep) so storage stays tidy.
      val safetyKeep = maxOf(5, keep)
      val safetyFiles =
        privateStorage.safetyBackupsDirectory()
          .listFiles()
          .orEmpty()
          .filter { it.isFile && it.name.endsWith(BackupManifest.ARCHIVE_EXTENSION) }
          .sortedByDescending { it.lastModified() }
      if (safetyFiles.size > safetyKeep) {
        safetyFiles.drop(safetyKeep).forEach { oldSafety ->
          SecureFileWiper.wipeFile(oldSafety)
          deleted++
        }
      }
      deleted
    }

  suspend fun deleteLocalBackup(filePath: String): Boolean =
    withContext(Dispatchers.IO) {
      val file = File(filePath)
      val canonicalTarget = file.canonicalPath
      val backupsCanonical = privateStorage.backupsDirectory().canonicalPath
      val safetyCanonical = privateStorage.safetyBackupsDirectory().canonicalPath
      val inVaultBackups =
        canonicalTarget.startsWith(backupsCanonical + File.separator) ||
          canonicalTarget.startsWith(safetyCanonical + File.separator)
      if (!inVaultBackups || !file.exists()) return@withContext false
      SecureFileWiper.wipeFile(file)
      !file.exists()
    }

  private suspend fun writeEncryptedArchiveToFile(
    targetFile: File,
    passphrase: CharArray,
    mode: BackupArchiveMode,
    recordAsLastBackup: Boolean,
    now: Long,
  ): AppResult<BackupCreationResult> {
    targetFile.parentFile?.mkdirs()
    val stageZip = File(privateStorage.tempDirectory(), "stage_${UUID.randomUUID()}.zip")
    val stageOut = File(privateStorage.tempDirectory(), "enc_${UUID.randomUUID()}.tmp")
    return try {
      val built = buildZipArchive(stageZip, mode, now)
      FileInputStream(stageZip).use { zipIn ->
        FileOutputStream(stageOut).use { encOut ->
          BackupArchiveCrypto.encryptStream(
            plaintextInput = zipIn,
            encryptedOutput = encOut,
            passphrase = passphrase,
            iterations = pbkdf2Iterations,
          )
        }
      }
      if (targetFile.exists()) {
        SecureFileWiper.wipeFile(targetFile)
      }
      if (!stageOut.renameTo(targetFile)) {
        stageOut.copyTo(targetFile, overwrite = true)
        SecureFileWiper.wipeFile(stageOut)
      }
      targetFile.setLastModified(now)
      if (recordAsLastBackup) {
        preferencesStore.saveLastBackupRecord(
          timestampMillis = now,
          isIncremental = built.manifest.isIncremental,
          summary = formatSummary(built.manifest),
          baselineJson = json.encodeToString(built.newBaseline),
        )
      }
      AppResult.Success(
        BackupCreationResult(
          archivePath = targetFile.absolutePath,
          fileName = targetFile.name,
          bytesWritten = targetFile.length(),
          isIncremental = built.manifest.isIncremental,
          bookCount = built.manifest.bookCount,
          chapterCount = built.manifest.chapterCount,
          mediaCount = built.manifest.mediaCount,
          createdAtMillis = now,
        )
      )
    } catch (t: Throwable) {
      SecureFileWiper.wipeFile(targetFile)
      AppResult.Error(t.message ?: "Failed to create backup archive.", t)
    } finally {
      SecureFileWiper.wipeFile(stageZip)
      SecureFileWiper.wipeFile(stageOut)
    }
  }

  private suspend fun restoreFromStreamInternal(
    openInput: () -> InputStream,
    passphrase: CharArray,
    strategy: RestoreConflictStrategy,
    selectedBookIds: Set<String>?,
    restorePreferences: Boolean,
    createPreRestoreSafetyBackup: Boolean,
  ): BackupRestoreOutcome {
    val stageDir = File(privateStorage.tempDirectory(), "restore_${UUID.randomUUID()}").apply { mkdirs() }
    try {
      val extraction =
        try {
          openInput().use { input -> decryptAndVerifyToStage(input, stageDir, passphrase) }
        } catch (t: Throwable) {
          return BackupRestoreOutcome.InvalidArchive(t.message ?: "Unable to read backup archive.")
        }

      val verified =
        when (extraction) {
          is StageExtractionResult.Verified -> extraction
          is StageExtractionResult.WrongPasswordOrCorrupted ->
            return BackupRestoreOutcome.WrongPasswordOrCorrupted(extraction.message)
          is StageExtractionResult.IntegrityFailed ->
            return BackupRestoreOutcome.IntegrityFailed(extraction.message)
          is StageExtractionResult.InvalidArchive ->
            return BackupRestoreOutcome.InvalidArchive(extraction.message)
        }

      // Create automatic local pre-restore safety snapshot AFTER verification succeeds, BEFORE mutating live DB.
      var safetySnapshotPath: String? = null
      if (createPreRestoreSafetyBackup) {
        val safetyPass = securityVault.getOrCreateSafetyBackupPassphrase()
        try {
          val safetyDir = privateStorage.safetyBackupsDirectory()
          val now = clock()
          val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
          val safetyFile = File(safetyDir, "${SAFETY_PREFIX}${stamp}_${now % 1000L}${BackupManifest.ARCHIVE_EXTENSION}")
          val safetyResult =
            writeEncryptedArchiveToFile(
              targetFile = safetyFile,
              passphrase = safetyPass,
              mode = BackupArchiveMode.FULL,
              recordAsLastBackup = false,
              now = now,
            )
          if (safetyResult is AppResult.Success) {
            safetySnapshotPath = safetyResult.data.archivePath
          }
        } finally {
          safetyPass.fill('\u0000')
        }
      }

      // Restore & encrypt media files to destination directories, building archivePath -> targetAbsolutePath map.
      val restoredMediaMap = mutableMapOf<String, String>()
      val targetAllowedMediaArchives =
        computeAllowedMediaArchivePaths(verified.payload.snapshot, verified.manifest.mediaEntries, selectedBookIds)

      val fileCrypto = privateStorage.fileCrypto()
      for (entry in verified.manifest.mediaEntries) {
        if (targetAllowedMediaArchives != null && entry.archivePath !in targetAllowedMediaArchives) {
          continue
        }
        val stagedMediaFile = resolveSafePath(verified.contentDir, entry.archivePath)
          ?: return BackupRestoreOutcome.IntegrityFailed("Unsafe media entry path: ${entry.archivePath}")
        if (!stagedMediaFile.exists() || !stagedMediaFile.isFile) {
          return BackupRestoreOutcome.IntegrityFailed("Missing media file in verified stage: ${entry.archivePath}")
        }
        val targetCategoryDir = directoryForMediaCategory(entry.category)
        val safeName = File(entry.fileName).name
        if (safeName.isBlank() || safeName == "." || safeName == "..") {
          return BackupRestoreOutcome.IntegrityFailed("Invalid media file name: ${entry.fileName}")
        }
        val targetMediaFile = File(targetCategoryDir, safeName)
        val targetCanonical = targetMediaFile.canonicalPath
        if (!targetCanonical.startsWith(targetCategoryDir.canonicalPath + File.separator)) {
          return BackupRestoreOutcome.IntegrityFailed("Unsafe target media path for $safeName.")
        }

        val plainBytes = stagedMediaFile.readBytes()
        val writeRes =
          try {
            fileCrypto.writeEncryptedBytes(targetMediaFile, plainBytes)
          } finally {
            plainBytes.fill(0)
          }
        if (writeRes is AppResult.Error) {
          return BackupRestoreOutcome.Failed("Failed re-encrypting restored asset $safeName: ${writeRes.message}")
        }
        restoredMediaMap[MEDIA_URI_PREFIX + entry.archivePath] = targetMediaFile.absolutePath
      }

      val remappedSnapshot =
        remapSnapshotMediaPaths(
          snapshot = verified.payload.snapshot,
          tokenToPath = restoredMediaMap,
        )

      val dbStats =
        databaseBridge.restoreSnapshot(
          snapshot = remappedSnapshot,
          strategy = strategy,
          selectedBookIds = selectedBookIds,
          isIncrementalArchive = verified.manifest.isIncremental,
        )

      if (restorePreferences && selectedBookIds == null) {
        preferencesStore.applyPreferencesSnapshot(verified.payload.preferences)
      }

      return BackupRestoreOutcome.Success(
        RestoreExecutionResult(
          restoredBooksCount = dbStats.restoredBooksCount,
          restoredChaptersCount = dbStats.restoredChaptersCount,
          restoredMediaCount = restoredMediaMap.size,
          restoredSettings = restorePreferences && selectedBookIds == null,
          safetySnapshotPath = safetySnapshotPath,
          strategyUsed = strategy,
        )
      )
    } catch (t: Throwable) {
      return BackupRestoreOutcome.Failed(t.message ?: "Backup restore failed unexpectedly.")
    } finally {
      SecureFileWiper.wipeDirectoryContents(stageDir)
      stageDir.delete()
    }
  }

  private suspend fun buildZipArchive(
    outputZip: File,
    requestedMode: BackupArchiveMode,
    now: Long,
  ): BuiltArchiveData {
    val fullSnapshot = databaseBridge.exportFullSnapshot(now)
    val prefsSnapshot = preferencesStore.exportPreferencesSnapshot()
    val previousBaseline =
      if (requestedMode == BackupArchiveMode.INCREMENTAL) {
        preferencesStore.getLastBackupBaselineJson()?.let { raw ->
          runCatching { json.decodeFromString<BackupBaselineState>(raw) }.getOrNull()
        }
      } else {
        null
      }

    val isIncremental = requestedMode == BackupArchiveMode.INCREMENTAL && previousBaseline != null
    val effectiveSnapshot =
      if (isIncremental) {
        computeIncrementalDeltaSnapshot(fullSnapshot, previousBaseline)
      } else {
        fullSnapshot
      }

    val collectedMedia = mutableMapOf<String, CollectedMediaSource>()
    val remappedSnapshot =
      collectAndRewriteSnapshotMedia(
        snapshot = effectiveSnapshot,
        includeAllVaultFonts = !isIncremental || effectiveSnapshot.books.isNotEmpty(),
        includeUnreferencedMediaDirs = !isIncremental,
        collected = collectedMedia,
      )

    val payload =
      VaultBackupPayload(
        formatVersion = BackupManifest.CURRENT_FORMAT_VERSION,
        preferences = prefsSnapshot,
        snapshot = remappedSnapshot,
      )
    val payloadBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
    val payloadSha256 = BackupArchiveCrypto.sha256Hex(payloadBytes)

    val mediaEntries = mutableListOf<BackupMediaEntry>()
    val chapterCountByBook = remappedSnapshot.chapters.groupingBy { it.bookId }.eachCount()
    val bookSummaries =
      remappedSnapshot.books.map { b ->
        BackupBookSummary(
          id = b.id,
          title = b.title,
          author = b.author,
          chapterCount = chapterCountByBook[b.id] ?: 0,
          updatedAtMillis = b.updatedAtMillis,
        )
      }

    ZipOutputStream(BufferedOutputStream(FileOutputStream(outputZip))).use { zipOut ->
      // Write payload JSON first
      zipOut.putNextEntry(ZipEntry(BackupManifest.PAYLOAD_ENTRY))
      zipOut.write(payloadBytes)
      zipOut.closeEntry()

      val fileCrypto = privateStorage.fileCrypto()
      for ((archivePath, source) in collectedMedia.entries.sortedBy { it.key }) {
        val plainBytes = fileCrypto.readDecryptedBytes(source.sourceFile)
        try {
          val digest = BackupArchiveCrypto.sha256Hex(plainBytes)
          zipOut.putNextEntry(ZipEntry(archivePath))
          zipOut.write(plainBytes)
          zipOut.closeEntry()
          mediaEntries +=
            BackupMediaEntry(
              archivePath = archivePath,
              category = source.category,
              fileName = source.archiveFileName,
              sha256 = digest,
              byteSize = plainBytes.size.toLong(),
            )
        } finally {
          plainBytes.fill(0)
        }
      }

      val manifest =
        BackupManifest(
          formatVersion = BackupManifest.CURRENT_FORMAT_VERSION,
          appVersionName = appVersionName,
          createdAtMillis = now,
          isIncremental = isIncremental,
          baseBackupTimestampMillis = previousBaseline?.lastBackupTimestampMillis,
          bookCount = remappedSnapshot.books.size,
          chapterCount = remappedSnapshot.chapters.size,
          mediaCount = mediaEntries.size,
          totalMediaBytes = mediaEntries.sumOf { it.byteSize },
          payloadSha256 = payloadSha256,
          includesPreferences = true,
          bookSummaries = bookSummaries,
          mediaEntries = mediaEntries,
          deletedBookIds = remappedSnapshot.deletedBookIds,
        )
      val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
      zipOut.putNextEntry(ZipEntry(BackupManifest.MANIFEST_ENTRY))
      zipOut.write(manifestBytes)
      zipOut.closeEntry()

      val newBaseline =
        BackupBaselineState(
          lastBackupTimestampMillis = now,
          bookUpdatedAt = fullSnapshot.books.associate { it.id to it.updatedAtMillis },
          chapterUpdatedAt = fullSnapshot.chapters.associate { it.id to it.updatedAtMillis },
          coverUpdatedAt = fullSnapshot.coverDesigns.associate { it.id to it.updatedAtMillis },
          templateUpdatedAt = fullSnapshot.templates.associate { it.id to it.updatedAtMillis },
          captureUpdatedAt = fullSnapshot.captures.associate { it.id to it.updatedAtMillis },
        )
      return BuiltArchiveData(manifest = manifest, newBaseline = newBaseline)
    }
  }

  private fun computeIncrementalDeltaSnapshot(
    full: VaultDatabaseSnapshot,
    baseline: BackupBaselineState,
  ): VaultDatabaseSnapshot {
    val changedBookIds =
      full.books
        .filter { book ->
          val prev = baseline.bookUpdatedAt[book.id]
          prev == null || book.updatedAtMillis > prev
        }
        .mapTo(mutableSetOf()) { it.id }

    val changedChapters =
      full.chapters.filter { ch ->
        val prev = baseline.chapterUpdatedAt[ch.id]
        prev == null || ch.updatedAtMillis > prev
      }
    changedChapters.forEach { changedBookIds += it.bookId }

    val snapshotsSince =
      full.versionSnapshots.filter { it.createdAtMillis > baseline.lastBackupTimestampMillis }
    snapshotsSince.forEach { changedBookIds += it.bookId }

    val draftsSince =
      full.editorDrafts.filter { it.updatedAtMillis > baseline.lastBackupTimestampMillis }
    draftsSince.forEach { changedBookIds += it.bookId }

    val bookmarksSince =
      full.bookmarks.filter { it.createdAtMillis > baseline.lastBackupTimestampMillis }
    bookmarksSince.forEach { changedBookIds += it.bookId }

    val progressSince =
      full.readingProgress.filter { it.lastReadAtMillis > baseline.lastBackupTimestampMillis }
    progressSince.forEach { changedBookIds += it.bookId }

    val deltaBooks = full.books.filter { it.id in changedBookIds }
    val deltaBookCovers = deltaBooks.mapNotNullTo(mutableSetOf()) { it.coverDesignId }
    val deltaCovers =
      full.coverDesigns.filter { cover ->
        val prev = baseline.coverUpdatedAt[cover.id]
        prev == null || cover.updatedAtMillis > prev || cover.id in deltaBookCovers
      }
    val deltaCategoryIds = deltaBooks.mapNotNullTo(mutableSetOf()) { it.categoryId }
    val deltaCategories =
      full.categories.filter {
        it.createdAtMillis > baseline.lastBackupTimestampMillis || it.id in deltaCategoryIds
      }
    val deltaTemplates =
      full.templates.filter { tpl ->
        val prev = baseline.templateUpdatedAt[tpl.id]
        prev == null || tpl.updatedAtMillis > prev
      }
    val deltaCaptures =
      full.captures.filter { cap ->
        val prev = baseline.captureUpdatedAt[cap.id]
        prev == null || cap.updatedAtMillis > prev || cap.movedToBookId in changedBookIds
      }
    val deltaHistory =
      full.searchHistory.filter { it.searchedAtMillis > baseline.lastBackupTimestampMillis }

    val currentBookIds = full.books.mapTo(mutableSetOf()) { it.id }
    val deletedBooks = baseline.bookUpdatedAt.keys.filter { it !in currentBookIds }

    return VaultDatabaseSnapshot(
      categories = deltaCategories,
      books = deltaBooks,
      chapters = changedChapters,
      templates = deltaTemplates,
      coverDesigns = deltaCovers,
      versionSnapshots = snapshotsSince,
      editorDrafts = draftsSince,
      bookmarks = bookmarksSince,
      readingProgress = progressSince,
      captures = deltaCaptures,
      searchHistory = deltaHistory,
      deletedBookIds = deletedBooks,
      exportedAtMillis = full.exportedAtMillis,
    )
  }

  private fun collectAndRewriteSnapshotMedia(
    snapshot: VaultDatabaseSnapshot,
    includeAllVaultFonts: Boolean,
    includeUnreferencedMediaDirs: Boolean,
    collected: MutableMap<String, CollectedMediaSource>,
  ): VaultDatabaseSnapshot {
    val pathToToken = mutableMapOf<String, String>()
    val usedNamesByCat = mutableMapOf<String, MutableSet<String>>()

    fun registerFile(rawPath: String?, preferredCategory: String? = null): String? {
      if (rawPath.isNullOrBlank()) return rawPath
      if (rawPath.startsWith(MEDIA_URI_PREFIX)) return rawPath
      pathToToken[rawPath]?.let { return it }
      val file = File(rawPath)
      if (!file.exists() || !file.isFile) return rawPath

      val category = preferredCategory ?: inferCategoryFromFile(file)
      val usedNames = usedNamesByCat.getOrPut(category) { mutableSetOf() }
      var candidateName = file.name.ifBlank { "asset_${usedNames.size}" }
      if (!usedNames.add(candidateName)) {
        val ext = candidateName.substringAfterLast('.', "")
        val base = candidateName.substringBeforeLast('.', candidateName)
        var counter = 1
        while (true) {
          val attempt = if (ext.isNotEmpty()) "${base}_$counter.$ext" else "${base}_$counter"
          if (usedNames.add(attempt)) {
            candidateName = attempt
            break
          }
          counter++
        }
      }
      val archivePath = "media/$category/$candidateName"
      collected[archivePath] =
        CollectedMediaSource(
          archivePath = archivePath,
          category = category,
          archiveFileName = candidateName,
          sourceFile = file,
        )
      val token = MEDIA_URI_PREFIX + archivePath
      pathToToken[rawPath] = token
      return token
    }

    val updatedCovers =
      snapshot.coverDesigns.map { cover ->
        val thumb = registerFile(cover.thumbnailPath, "covers")
        val decodedDoc = CoverDocumentCodec.decodeOrDefault(cover.layersJson)
        val updatedBg =
          decodedDoc.background.copy(
            imagePath = registerFile(decodedDoc.background.imagePath, "covers")
          )
        val updatedLayers =
          decodedDoc.layers.map { layer ->
            layer.copy(imagePath = registerFile(layer.imagePath, "covers"))
          }
        cover.copy(
          thumbnailPath = thumb,
          layersJson =
            CoverDocumentCodec.encode(
              decodedDoc.copy(background = updatedBg, layers = updatedLayers)
            ),
        )
      }

    val updatedChapters =
      snapshot.chapters.map { ch ->
        ch.copy(contentJson = rewriteTipTapJsonPaths(ch.contentJson) { p -> registerFile(p, "attachments") })
      }
    val updatedDrafts =
      snapshot.editorDrafts.map { draft ->
        draft.copy(contentJson = rewriteTipTapJsonPaths(draft.contentJson) { p -> registerFile(p, "attachments") })
      }
    val updatedSnapshots =
      snapshot.versionSnapshots.map { snap ->
        snap.copy(snapshotJson = rewriteTipTapJsonPaths(snap.snapshotJson) { p -> registerFile(p, "attachments") })
      }
    val updatedCaptures =
      snapshot.captures.map { cap ->
        cap.copy(audioPath = registerFile(cap.audioPath, "audio"))
      }

    if (includeAllVaultFonts) {
      privateStorage.fontsDirectory().listFiles().orEmpty()
        .filter { it.isFile && !it.name.startsWith(".") }
        .forEach { fontFile -> registerFile(fontFile.absolutePath, "fonts") }
    }
    if (includeUnreferencedMediaDirs) {
      listOf(
          "covers" to privateStorage.coversDirectory(),
          "attachments" to privateStorage.attachmentsDirectory(),
          "audio" to privateStorage.audioDirectory(),
        )
        .forEach { (cat, dir) ->
          dir.listFiles().orEmpty()
            .filter { it.isFile && !it.name.startsWith(".") }
            .forEach { mediaFile -> registerFile(mediaFile.absolutePath, cat) }
        }
    }

    return snapshot.copy(
      coverDesigns = updatedCovers,
      chapters = updatedChapters,
      editorDrafts = updatedDrafts,
      versionSnapshots = updatedSnapshots,
      captures = updatedCaptures,
    )
  }

  private fun remapSnapshotMediaPaths(
    snapshot: VaultDatabaseSnapshot,
    tokenToPath: Map<String, String>,
  ): VaultDatabaseSnapshot {
    fun resolve(value: String?): String? {
      if (value == null) return null
      return tokenToPath[value] ?: value
    }

    val covers =
      snapshot.coverDesigns.map { cover ->
        val decodedDoc = CoverDocumentCodec.decodeOrDefault(cover.layersJson)
        val updatedBg = decodedDoc.background.copy(imagePath = resolve(decodedDoc.background.imagePath))
        val updatedLayers =
          decodedDoc.layers.map { layer ->
            layer.copy(imagePath = resolve(layer.imagePath))
          }
        cover.copy(
          thumbnailPath = resolve(cover.thumbnailPath),
          layersJson =
            CoverDocumentCodec.encode(
              decodedDoc.copy(background = updatedBg, layers = updatedLayers)
            ),
        )
      }
    val chapters =
      snapshot.chapters.map { ch ->
        ch.copy(contentJson = rewriteTipTapJsonPaths(ch.contentJson) { tokenToPath[it] ?: it })
      }
    val drafts =
      snapshot.editorDrafts.map { draft ->
        draft.copy(contentJson = rewriteTipTapJsonPaths(draft.contentJson) { tokenToPath[it] ?: it })
      }
    val snapshots =
      snapshot.versionSnapshots.map { snap ->
        snap.copy(snapshotJson = rewriteTipTapJsonPaths(snap.snapshotJson) { tokenToPath[it] ?: it })
      }
    val captures =
      snapshot.captures.map { cap ->
        cap.copy(audioPath = resolve(cap.audioPath))
      }
    return snapshot.copy(
      coverDesigns = covers,
      chapters = chapters,
      editorDrafts = drafts,
      versionSnapshots = snapshots,
      captures = captures,
    )
  }

  private fun computeAllowedMediaArchivePaths(
    snapshot: VaultDatabaseSnapshot,
    allEntries: List<BackupMediaEntry>,
    selectedBookIds: Set<String>?,
  ): Set<String>? {
    if (selectedBookIds == null) return null
    val allowed = mutableSetOf<String>()
    val selectedCoverIds =
      snapshot.books.filter { it.id in selectedBookIds }.mapNotNullTo(mutableSetOf()) { it.coverDesignId }
    snapshot.coverDesigns.filter { it.id in selectedCoverIds }.forEach { cover ->
      cover.thumbnailPath?.removePrefix(MEDIA_URI_PREFIX)?.let { allowed += it }
      val doc = CoverDocumentCodec.decodeOrDefault(cover.layersJson)
      doc.background.imagePath?.removePrefix(MEDIA_URI_PREFIX)?.let { allowed += it }
      doc.layers.forEach { layer -> layer.imagePath?.removePrefix(MEDIA_URI_PREFIX)?.let { allowed += it } }
    }
    snapshot.chapters.filter { it.bookId in selectedBookIds }.forEach { ch ->
      extractTipTapMediaTokens(ch.contentJson).forEach { allowed += it }
    }
    snapshot.editorDrafts.filter { it.bookId in selectedBookIds }.forEach { draft ->
      extractTipTapMediaTokens(draft.contentJson).forEach { allowed += it }
    }
    snapshot.versionSnapshots.filter { it.bookId in selectedBookIds }.forEach { snap ->
      extractTipTapMediaTokens(snap.snapshotJson).forEach { allowed += it }
    }
    snapshot.captures.filter { it.movedToBookId in selectedBookIds }.forEach { cap ->
      cap.audioPath?.removePrefix(MEDIA_URI_PREFIX)?.let { allowed += it }
    }
    allEntries.filter { it.category == "fonts" }.forEach { allowed += it.archivePath }
    return allowed
  }

  private fun extractTipTapMediaTokens(rawJson: String): Set<String> {
    val found = mutableSetOf<String>()
    rewriteTipTapJsonPaths(rawJson) { path ->
      if (path.startsWith(MEDIA_URI_PREFIX)) {
        found += path.removePrefix(MEDIA_URI_PREFIX)
      }
      path
    }
    return found
  }

  private fun rewriteTipTapJsonPaths(
    rawJson: String,
    transform: (String) -> String?,
  ): String {
    if (rawJson.isBlank()) return rawJson
    return runCatching {
        val root = json.parseToJsonElement(rawJson)
        rewriteJsonElement(root, transform).toString()
      }
      .getOrDefault(rawJson)
  }

  private fun rewriteJsonElement(
    element: JsonElement,
    transform: (String) -> String?,
  ): JsonElement =
    when (element) {
      is JsonObject -> {
        val type = element["type"]?.jsonPrimitive?.contentOrNull
        val updated = LinkedHashMap<String, JsonElement>(element.size)
        for ((k, v) in element) {
          if (type == "image" && k == "attrs" && v is JsonObject) {
            val attrs = LinkedHashMap<String, JsonElement>(v.size)
            for ((ak, av) in v) {
              if (ak == "src" && av is JsonPrimitive && av.isString) {
                val mapped = transform(av.content)
                attrs[ak] = if (mapped != null) JsonPrimitive(mapped) else av
              } else {
                attrs[ak] = av
              }
            }
            updated[k] = JsonObject(attrs)
          } else {
            updated[k] = rewriteJsonElement(v, transform)
          }
        }
        JsonObject(updated)
      }
      is JsonArray -> JsonArray(element.map { rewriteJsonElement(it, transform) })
      else -> element
    }

  private fun decryptAndVerifyToStage(
    encryptedStream: InputStream,
    stageDir: File,
    passphrase: CharArray,
  ): StageExtractionResult {
    val tempZip = File(stageDir, "_decrypted.zip")
    try {
      FileOutputStream(tempZip).use { zipOut ->
        BackupArchiveCrypto.decryptStream(encryptedStream, zipOut, passphrase)
      }
    } catch (e: BackupCryptoException.WrongPasswordOrCorrupted) {
      return StageExtractionResult.WrongPasswordOrCorrupted(
        e.message ?: "Incorrect backup passphrase or corrupted archive."
      )
    } catch (e: BackupCryptoException.InvalidFormat) {
      return StageExtractionResult.InvalidArchive(e.message ?: "Invalid archive format.")
    } catch (t: Throwable) {
      return StageExtractionResult.InvalidArchive(t.message ?: "Failed reading backup archive.")
    }

    var totalBytes = 0L
    var entryCount = 0
    val extractRoot = File(stageDir, "content").apply { mkdirs() }
    val extractCanonical = extractRoot.canonicalPath

    try {
      ZipInputStream(BufferedInputStream(FileInputStream(tempZip))).use { zipIn ->
        val buf = ByteArray(16_384)
        while (true) {
          val entry = zipIn.nextEntry ?: break
          entryCount++
          if (entryCount > MAX_ZIP_ENTRIES) {
            return StageExtractionResult.IntegrityFailed("Archive exceeds maximum entry limit.")
          }
          val entryName = entry.name.replace('\\', '/')
          if (
            entryName.isBlank() ||
              entryName.startsWith("/") ||
              entryName.split('/').any { it == ".." }
          ) {
            return StageExtractionResult.IntegrityFailed(
              "Archive rejected due to unsafe entry path: $entryName"
            )
          }
          val destFile = File(extractRoot, entryName)
          val destCanonical = destFile.canonicalPath
          if (!destCanonical.startsWith(extractCanonical + File.separator)) {
            return StageExtractionResult.IntegrityFailed(
              "Archive path traversal check failed for $entryName"
            )
          }
          if (entry.isDirectory) {
            destFile.mkdirs()
          } else {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { out ->
              while (true) {
                val n = zipIn.read(buf)
                if (n <= 0) break
                totalBytes += n
                if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                  return StageExtractionResult.IntegrityFailed(
                    "Archive exceeds maximum uncompressed safety size."
                  )
                }
                out.write(buf, 0, n)
              }
            }
          }
          zipIn.closeEntry()
        }
      }
    } catch (t: Throwable) {
      return StageExtractionResult.IntegrityFailed(
        "Corrupted inner archive stream: ${t.message ?: "invalid ZIP"}"
      )
    } finally {
      SecureFileWiper.wipeFile(tempZip)
    }

    val manifestFile = resolveSafePath(extractRoot, BackupManifest.MANIFEST_ENTRY)
      ?: return StageExtractionResult.IntegrityFailed("Unsafe manifest path.")
    val payloadFile = resolveSafePath(extractRoot, BackupManifest.PAYLOAD_ENTRY)
      ?: return StageExtractionResult.IntegrityFailed("Unsafe payload path.")

    if (!manifestFile.exists() || !payloadFile.exists()) {
      return StageExtractionResult.IntegrityFailed("Backup archive is missing manifest or payload data.")
    }

    val manifest =
      runCatching { json.decodeFromString<BackupManifest>(manifestFile.readText(Charsets.UTF_8)) }
        .getOrElse {
          return StageExtractionResult.IntegrityFailed("Backup manifest JSON is malformed.")
        }
    if (manifest.formatVersion > BackupManifest.CURRENT_FORMAT_VERSION) {
      return StageExtractionResult.InvalidArchive(
        "Backup was created by a newer version of InkVault (v${manifest.formatVersion})."
      )
    }

    val actualPayloadHash = FileInputStream(payloadFile).use { BackupArchiveCrypto.sha256Hex(it) }
    if (!constantTimeEquals(actualPayloadHash, manifest.payloadSha256)) {
      return StageExtractionResult.IntegrityFailed(
        "Vault payload checksum mismatch. Archive data may be corrupted."
      )
    }

    val payload =
      runCatching {
          json.decodeFromString<VaultBackupPayload>(payloadFile.readText(Charsets.UTF_8))
        }
        .getOrElse {
          return StageExtractionResult.IntegrityFailed("Vault payload JSON is malformed.")
        }

    for (mediaEntry in manifest.mediaEntries) {
      val mediaFile = resolveSafePath(extractRoot, mediaEntry.archivePath)
        ?: return StageExtractionResult.IntegrityFailed("Unsafe media entry path: ${mediaEntry.archivePath}")
      if (!mediaFile.exists() || !mediaFile.isFile) {
        return StageExtractionResult.IntegrityFailed("Missing media asset: ${mediaEntry.archivePath}")
      }
      val actualHash = FileInputStream(mediaFile).use { BackupArchiveCrypto.sha256Hex(it) }
      if (!constantTimeEquals(actualHash, mediaEntry.sha256)) {
        return StageExtractionResult.IntegrityFailed(
          "Checksum mismatch for media asset: ${mediaEntry.fileName}"
        )
      }
    }

    return StageExtractionResult.Verified(
      contentDir = extractRoot,
      manifest = manifest,
      payload = payload,
    )
  }

  private fun resolveSafePath(baseDir: File, relativePath: String): File? {
    val clean = relativePath.replace('\\', '/')
    if (clean.isBlank() || clean.startsWith("/") || clean.split('/').any { it == ".." }) {
      return null
    }
    val candidate = File(baseDir, clean)
    val baseCanon = baseDir.canonicalPath
    val candCanon = candidate.canonicalPath
    return if (candCanon.startsWith(baseCanon + File.separator)) candidate else null
  }

  private fun buildPreview(sourceLabel: String, verified: StageExtractionResult.Verified): BackupPreview {
    val m = verified.manifest
    return BackupPreview(
      sourceLabel = sourceLabel,
      formatVersion = m.formatVersion,
      appVersionName = m.appVersionName,
      createdAtMillis = m.createdAtMillis,
      isIncremental = m.isIncremental,
      baseBackupTimestampMillis = m.baseBackupTimestampMillis,
      bookCount = m.bookCount,
      chapterCount = m.chapterCount,
      mediaCount = m.mediaCount,
      totalMediaBytes = m.totalMediaBytes,
      books = m.bookSummaries,
      deletedBookIds = m.deletedBookIds,
      includesPreferences = m.includesPreferences,
    )
  }

  private fun inferCategoryFromFile(file: File): String {
    val parentName = file.parentFile?.name?.lowercase().orEmpty()
    return when (parentName) {
      "covers" -> "covers"
      "attachments" -> "attachments"
      "audio" -> "audio"
      "fonts" -> "fonts"
      else ->
        when (file.extension.lowercase()) {
          "ttf",
          "otf" -> "fonts"
          "m4a",
          "aac",
          "mp3",
          "wav",
          "3gp" -> "audio"
          else -> "attachments"
        }
    }
  }

  private fun directoryForMediaCategory(category: String): File =
    when (category) {
      "covers" -> privateStorage.coversDirectory()
      "audio" -> privateStorage.audioDirectory()
      "fonts" -> privateStorage.fontsDirectory()
      else -> privateStorage.attachmentsDirectory()
    }

  private fun formatSummary(manifest: BackupManifest): String {
    val mode = if (manifest.isIncremental) "Incremental" else "Full"
    return "$mode • ${manifest.bookCount} book(s), ${manifest.chapterCount} ch, ${manifest.mediaCount} media"
  }

  private fun constantTimeEquals(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    var diff = 0
    for (i in a.indices) {
      diff = diff or (a[i].code xor b[i].code)
    }
    return diff == 0
  }

  private data class CollectedMediaSource(
    val archivePath: String,
    val category: String,
    val archiveFileName: String,
    val sourceFile: File,
  )

  private data class BuiltArchiveData(
    val manifest: BackupManifest,
    val newBaseline: BackupBaselineState,
  )

  private sealed class StageExtractionResult {
    data class Verified(
      val contentDir: File,
      val manifest: BackupManifest,
      val payload: VaultBackupPayload,
    ) : StageExtractionResult()

    data class WrongPasswordOrCorrupted(val message: String) : StageExtractionResult()

    data class IntegrityFailed(val message: String) : StageExtractionResult()

    data class InvalidArchive(val message: String) : StageExtractionResult()
  }

  companion object {
    const val AUTO_PREFIX = "inkvault_auto_"
    const val MANUAL_PREFIX = "inkvault_manual_"
    const val SAFETY_PREFIX = "inkvault_safety_pre_restore_"
    private const val MEDIA_URI_PREFIX = "ikv-media://"
    private const val MAX_ZIP_ENTRIES = 50_000
    private const val MAX_UNCOMPRESSED_BYTES = 2L * 1024L * 1024L * 1024L // 2 GiB
  }
}
