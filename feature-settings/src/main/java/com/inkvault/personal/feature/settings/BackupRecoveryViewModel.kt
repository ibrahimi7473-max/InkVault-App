package com.inkvault.personal.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.backup.AutoBackupCoordinator
import com.inkvault.personal.core.backup.AutoBackupDependencies
import com.inkvault.personal.core.backup.AutoBackupScheduler
import com.inkvault.personal.core.backup.InkVaultBackupEngine
import com.inkvault.personal.core.common.model.AutoBackupFrequency
import com.inkvault.personal.core.common.model.BackupArchiveMode
import com.inkvault.personal.core.common.model.BackupInspectOutcome
import com.inkvault.personal.core.common.model.BackupPreview
import com.inkvault.personal.core.common.model.BackupRestoreOutcome
import com.inkvault.personal.core.common.model.BackupScheduleConfig
import com.inkvault.personal.core.common.model.LocalBackupRecord
import com.inkvault.personal.core.common.model.RestoreConflictStrategy
import com.inkvault.personal.core.common.result.AppResult
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import com.inkvault.personal.core.storage.AppPreferencesStore
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class RestoreSourceTarget {
  data class LocalRecord(val record: LocalBackupRecord) : RestoreSourceTarget()

  data class ExternalUri(val uri: Uri, val displayName: String) : RestoreSourceTarget()
}

data class BackupRecoveryUiState(
  val schedule: BackupScheduleConfig = BackupScheduleConfig(),
  val selectedMode: BackupArchiveMode = BackupArchiveMode.FULL,
  val localBackups: List<LocalBackupRecord> = emptyList(),
  val isBusy: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val createDialogOpen: Boolean = false,
  val pendingSafExportUri: Uri? = null,
  val createDialogError: String? = null,
  val autoPassphraseDialogOpen: Boolean = false,
  val autoPassphraseError: String? = null,
  val pendingFrequencyAfterPassphrase: AutoBackupFrequency? = null,
  val restoreTarget: RestoreSourceTarget? = null,
  val restorePreview: BackupPreview? = null,
  val restoreDialogError: String? = null,
  val restoreStrategy: RestoreConflictStrategy = RestoreConflictStrategy.MERGE_UPDATE_EXISTING,
  val selectedBookIds: Set<String>? = null,
  val restorePreferences: Boolean = true,
  val verifiedRestorePassphrase: String = "",
)

class BackupRecoveryViewModel(
  private val backupEngine: InkVaultBackupEngine,
  private val autoBackupScheduler: AutoBackupScheduler,
  private val preferencesStore: AppPreferencesStore,
  private val securityVault: SecurityVaultCoordinator,
) : ViewModel() {

  private val _uiState = MutableStateFlow(BackupRecoveryUiState())
  val uiState: StateFlow<BackupRecoveryUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      preferencesStore.backupScheduleState.collectLatest { config ->
        _uiState.update {
          it.copy(
            schedule =
              config.copy(hasAutoBackupPassphrase = securityVault.hasAutoBackupPassphrase())
          )
        }
      }
    }
    refreshLocalBackups()
  }

  fun refreshLocalBackups() {
    viewModelScope.launch {
      val list = backupEngine.listLocalBackups()
      _uiState.update {
        it.copy(
          localBackups = list,
          schedule =
            it.schedule.copy(hasAutoBackupPassphrase = securityVault.hasAutoBackupPassphrase()),
        )
      }
    }
  }

  fun selectBackupMode(mode: BackupArchiveMode) {
    _uiState.update { it.copy(selectedMode = mode) }
  }

  fun openLocalBackupPassphraseDialog() {
    _uiState.update {
      it.copy(createDialogOpen = true, pendingSafExportUri = null, createDialogError = null)
    }
  }

  fun onSafExportDestinationPicked(uri: Uri?) {
    if (uri == null) return
    _uiState.update {
      it.copy(createDialogOpen = true, pendingSafExportUri = uri, createDialogError = null)
    }
  }

  fun dismissCreateDialog() {
    _uiState.update {
      it.copy(createDialogOpen = false, pendingSafExportUri = null, createDialogError = null)
    }
  }

  fun submitCreateBackup(passphrase: String, confirmPassphrase: String) {
    if (passphrase.length < 6) {
      _uiState.update {
        it.copy(createDialogError = "Use a passphrase of at least 6 characters for backup security.")
      }
      return
    }
    if (passphrase != confirmPassphrase) {
      _uiState.update { it.copy(createDialogError = "Passphrase entries do not match.") }
      return
    }
    val mode = _uiState.value.selectedMode
    val safUri = _uiState.value.pendingSafExportUri
    _uiState.update {
      it.copy(
        isBusy = true,
        createDialogOpen = false,
        pendingSafExportUri = null,
        createDialogError = null,
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      val chars = passphrase.toCharArray()
      try {
        val result =
          if (safUri != null) {
            backupEngine.createBackupToUri(safUri, chars, mode)
          } else {
            backupEngine.createLocalBackup(chars, mode, isAutoBackup = false, isSafetySnapshot = false)
          }
        when (result) {
          is AppResult.Success -> {
            val r = result.data
            val modeText = if (r.isIncremental) "Incremental" else "Full"
            _uiState.update {
              it.copy(
                isBusy = false,
                statusMessage =
                  "$modeText encrypted archive saved (${r.bookCount} book(s), ${r.mediaCount} asset(s)).",
              )
            }
            refreshLocalBackups()
          }
          is AppResult.Error -> {
            _uiState.update {
              it.copy(isBusy = false, errorMessage = result.message)
            }
          }
        }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            isBusy = false,
            errorMessage = t.message ?: "${t::class.java.simpleName} while creating backup.",
          )
        }
      } finally {
        chars.fill('\u0000')
      }
    }
  }

  fun selectAutoBackupFrequency(frequency: AutoBackupFrequency) {
    if (frequency != AutoBackupFrequency.OFF && !securityVault.hasAutoBackupPassphrase()) {
      _uiState.update {
        it.copy(
          autoPassphraseDialogOpen = true,
          autoPassphraseError = null,
          pendingFrequencyAfterPassphrase = frequency,
        )
      }
      return
    }
    viewModelScope.launch {
      preferencesStore.setAutoBackupFrequency(frequency)
      autoBackupScheduler.applySchedule(frequency)
      _uiState.update {
        it.copy(statusMessage = "Auto-backup schedule updated: ${frequency.label}.")
      }
    }
  }

  fun selectRetentionCount(count: Int) {
    viewModelScope.launch {
      preferencesStore.setAutoBackupRetentionCount(count)
      backupEngine.enforceRetentionPolicy(count)
      refreshLocalBackups()
      _uiState.update { it.copy(statusMessage = "Auto-backup retention set to keep last $count.") }
    }
  }

  fun openAutoPassphraseDialog() {
    _uiState.update {
      it.copy(
        autoPassphraseDialogOpen = true,
        autoPassphraseError = null,
        pendingFrequencyAfterPassphrase = null,
      )
    }
  }

  fun dismissAutoPassphraseDialog() {
    _uiState.update {
      it.copy(
        autoPassphraseDialogOpen = false,
        autoPassphraseError = null,
        pendingFrequencyAfterPassphrase = null,
      )
    }
  }

  fun submitAutoPassphrase(passphrase: String, confirmPassphrase: String) {
    if (passphrase.length < 6) {
      _uiState.update {
        it.copy(autoPassphraseError = "Auto-backup passphrase must be at least 6 characters.")
      }
      return
    }
    if (passphrase != confirmPassphrase) {
      _uiState.update { it.copy(autoPassphraseError = "Passphrase entries do not match.") }
      return
    }
    if (!securityVault.setAutoBackupPassphrase(passphrase)) {
      _uiState.update { it.copy(autoPassphraseError = "Failed saving passphrase.") }
      return
    }
    val pendingFreq = _uiState.value.pendingFrequencyAfterPassphrase
    _uiState.update {
      it.copy(
        autoPassphraseDialogOpen = false,
        autoPassphraseError = null,
        pendingFrequencyAfterPassphrase = null,
        schedule = it.schedule.copy(hasAutoBackupPassphrase = true),
      )
    }
    viewModelScope.launch {
      if (pendingFreq != null) {
        preferencesStore.setAutoBackupFrequency(pendingFreq)
        autoBackupScheduler.applySchedule(pendingFreq)
        _uiState.update {
          it.copy(
            statusMessage =
              "Auto-backup passphrase saved and ${pendingFreq.label.lowercase()} backups scheduled."
          )
        }
      } else {
        _uiState.update { it.copy(statusMessage = "Auto-backup passphrase stored in Keystore.") }
      }
    }
  }

  fun runAutoBackupNow() {
    if (!securityVault.hasAutoBackupPassphrase()) {
      openAutoPassphraseDialog()
      return
    }
    _uiState.update { it.copy(isBusy = true, errorMessage = null) }
    viewModelScope.launch {
      val deps =
        object : AutoBackupDependencies {
          override val backupEngine: InkVaultBackupEngine = this@BackupRecoveryViewModel.backupEngine
          override val securityVault: SecurityVaultCoordinator =
            this@BackupRecoveryViewModel.securityVault
          override val preferencesStore: AppPreferencesStore =
            this@BackupRecoveryViewModel.preferencesStore
        }
      val pass = securityVault.getAutoBackupPassphrase()
      if (pass == null) {
        _uiState.update {
          it.copy(isBusy = false, errorMessage = "Auto-backup passphrase unavailable.")
        }
        return@launch
      }
      val res =
        try {
          val mode =
            if (preferencesStore.getLastBackupBaselineJson() != null) {
              BackupArchiveMode.INCREMENTAL
            } else {
              BackupArchiveMode.FULL
            }
          val creation =
            backupEngine.createLocalBackup(
              passphrase = pass,
              mode = mode,
              isAutoBackup = true,
              isSafetySnapshot = false,
            )
          if (creation is AppResult.Success) {
            backupEngine.enforceRetentionPolicy(_uiState.value.schedule.retentionCount)
          }
          creation
        } catch (t: Throwable) {
          AppResult.Error(t.message ?: "${t::class.java.simpleName} during auto-backup.", t)
        } finally {
          pass.fill('\u0000')
        }
      when (res) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(
              isBusy = false,
              statusMessage =
                "Local backup snapshot created (${res.data.bookCount} book(s), ${res.data.mediaCount} asset(s)).",
            )
          }
          refreshLocalBackups()
        }
        is AppResult.Error -> {
          _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
        }
      }
    }
  }

  fun onSafRestoreArchivePicked(uri: Uri?) {
    if (uri == null) return
    _uiState.update {
      it.copy(
        restoreTarget =
          RestoreSourceTarget.ExternalUri(uri, uri.lastPathSegment ?: "Selected Archive"),
        restorePreview = null,
        restoreDialogError = null,
        verifiedRestorePassphrase = "",
        selectedBookIds = null,
      )
    }
  }

  fun openLocalRestore(record: LocalBackupRecord) {
    _uiState.update {
      it.copy(
        restoreTarget = RestoreSourceTarget.LocalRecord(record),
        restorePreview = null,
        restoreDialogError = null,
        verifiedRestorePassphrase = "",
        selectedBookIds = null,
        restoreStrategy =
          if (record.isSafetySnapshot) RestoreConflictStrategy.REPLACE_ALL
          else RestoreConflictStrategy.MERGE_UPDATE_EXISTING,
      )
    }
    if (record.isSafetySnapshot) {
      inspectSafetySnapshot(File(record.filePath))
    }
  }

  private fun inspectSafetySnapshot(file: File) {
    _uiState.update { it.copy(isBusy = true, restoreDialogError = null) }
    viewModelScope.launch {
      when (val outcome = backupEngine.inspectLocalSafetySnapshot(file)) {
        is BackupInspectOutcome.Success ->
          _uiState.update {
            it.copy(
              isBusy = false,
              restorePreview = outcome.preview,
              restoreDialogError = null,
            )
          }
        is BackupInspectOutcome.WrongPasswordOrCorrupted ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
        is BackupInspectOutcome.IntegrityFailed ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
        is BackupInspectOutcome.InvalidArchive ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
      }
    }
  }

  fun inspectPendingRestore(passphrase: String) {
    val target = _uiState.value.restoreTarget ?: return
    if (passphrase.isEmpty()) {
      _uiState.update { it.copy(restoreDialogError = "Enter the backup archive passphrase.") }
      return
    }
    _uiState.update { it.copy(isBusy = true, restoreDialogError = null) }
    viewModelScope.launch {
      val chars = passphrase.toCharArray()
      val outcome =
        try {
          when (target) {
            is RestoreSourceTarget.LocalRecord ->
              backupEngine.inspectArchiveFile(File(target.record.filePath), chars)
            is RestoreSourceTarget.ExternalUri ->
              backupEngine.inspectArchiveUri(target.uri, chars)
          }
        } catch (t: Throwable) {
          BackupInspectOutcome.InvalidArchive(t.message ?: "${t::class.java.simpleName} inspecting archive.")
        } finally {
          chars.fill('\u0000')
        }
      when (outcome) {
        is BackupInspectOutcome.Success -> {
          _uiState.update {
            it.copy(
              isBusy = false,
              restorePreview = outcome.preview,
              verifiedRestorePassphrase = passphrase,
              restoreDialogError = null,
              selectedBookIds = null,
              restoreStrategy =
                if (outcome.preview.isIncremental) RestoreConflictStrategy.MERGE_UPDATE_EXISTING
                else it.restoreStrategy,
            )
          }
        }
        is BackupInspectOutcome.WrongPasswordOrCorrupted ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
        is BackupInspectOutcome.IntegrityFailed ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
        is BackupInspectOutcome.InvalidArchive ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
      }
    }
  }

  fun selectRestoreStrategy(strategy: RestoreConflictStrategy) {
    _uiState.update { it.copy(restoreStrategy = strategy) }
  }

  fun toggleSelectiveBook(bookId: String, allBookIds: List<String>) {
    _uiState.update { current ->
      val activeSet = (current.selectedBookIds ?: allBookIds.toSet()).toMutableSet()
      if (bookId in activeSet) activeSet.remove(bookId) else activeSet.add(bookId)
      val normalized = if (activeSet.size == allBookIds.size) null else activeSet
      current.copy(selectedBookIds = normalized)
    }
  }

  fun setRestorePreferences(enabled: Boolean) {
    _uiState.update { it.copy(restorePreferences = enabled) }
  }

  fun executeConfirmedRestore() {
    val state = _uiState.value
    val target = state.restoreTarget ?: return
    val preview = state.restorePreview ?: return
    if (state.selectedBookIds != null && state.selectedBookIds.isEmpty()) {
      _uiState.update {
        it.copy(restoreDialogError = "Select at least one book to restore.")
      }
      return
    }
    _uiState.update { it.copy(isBusy = true, restoreDialogError = null) }
    viewModelScope.launch {
      val passChars = state.verifiedRestorePassphrase.toCharArray()
      val outcome =
        try {
          when {
            target is RestoreSourceTarget.LocalRecord && target.record.isSafetySnapshot -> {
              backupEngine.restoreLocalSafetySnapshot(
                file = File(target.record.filePath),
                strategy = state.restoreStrategy,
                selectedBookIds = state.selectedBookIds,
              )
            }
            target is RestoreSourceTarget.LocalRecord -> {
              backupEngine.restoreFromArchiveFile(
                file = File(target.record.filePath),
                passphrase = passChars,
                strategy = state.restoreStrategy,
                selectedBookIds = state.selectedBookIds,
                restorePreferences = state.restorePreferences,
                createPreRestoreSafetyBackup = true,
              )
            }
            target is RestoreSourceTarget.ExternalUri -> {
              backupEngine.restoreFromArchiveUri(
                uri = target.uri,
                passphrase = passChars,
                strategy = state.restoreStrategy,
                selectedBookIds = state.selectedBookIds,
                restorePreferences = state.restorePreferences,
                createPreRestoreSafetyBackup = true,
              )
            }
            else -> BackupRestoreOutcome.Failed("Unsupported restore source.")
          }
        } catch (t: Throwable) {
          BackupRestoreOutcome.Failed(t.message ?: "${t::class.java.simpleName} during restore.")
        } finally {
          passChars.fill('\u0000')
        }

      when (outcome) {
        is BackupRestoreOutcome.Success -> {
          val r = outcome.result
          _uiState.update {
            it.copy(
              isBusy = false,
              restoreTarget = null,
              restorePreview = null,
              restoreDialogError = null,
              verifiedRestorePassphrase = "",
              statusMessage =
                "Restored ${r.restoredBooksCount} book(s), ${r.restoredChaptersCount} chapter(s), ${r.restoredMediaCount} asset(s) from ${preview.sourceLabel}.",
            )
          }
          refreshLocalBackups()
        }
        is BackupRestoreOutcome.WrongPasswordOrCorrupted ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
        is BackupRestoreOutcome.IntegrityFailed ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
        is BackupRestoreOutcome.InvalidArchive ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
        is BackupRestoreOutcome.Failed ->
          _uiState.update { it.copy(isBusy = false, restoreDialogError = outcome.message) }
      }
    }
  }

  fun dismissRestoreDialog() {
    _uiState.update {
      it.copy(
        restoreTarget = null,
        restorePreview = null,
        restoreDialogError = null,
        verifiedRestorePassphrase = "",
        selectedBookIds = null,
      )
    }
  }

  fun deleteLocalBackup(record: LocalBackupRecord) {
    viewModelScope.launch {
      if (backupEngine.deleteLocalBackup(record.filePath)) {
        refreshLocalBackups()
        _uiState.update { it.copy(statusMessage = "Securely wiped ${record.fileName}.") }
      }
    }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  companion object {
    fun factory(
      backupEngine: InkVaultBackupEngine,
      autoBackupScheduler: AutoBackupScheduler,
      preferencesStore: AppPreferencesStore,
      securityVault: SecurityVaultCoordinator,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return BackupRecoveryViewModel(
            backupEngine = backupEngine,
            autoBackupScheduler = autoBackupScheduler,
            preferencesStore = preferencesStore,
            securityVault = securityVault,
          )
            as T
        }
      }
  }
}
