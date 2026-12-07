package com.inkvault.personal.core.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.inkvault.personal.core.common.model.AutoBackupFrequency
import com.inkvault.personal.core.common.model.BackupArchiveMode
import com.inkvault.personal.core.common.model.BackupCreationResult
import com.inkvault.personal.core.common.result.AppResult
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import com.inkvault.personal.core.storage.AppPreferencesStore
import kotlinx.coroutines.flow.first

interface AutoBackupDependencies {
  val backupEngine: InkVaultBackupEngine
  val securityVault: SecurityVaultCoordinator
  val preferencesStore: AppPreferencesStore
}

object InkVaultBackupRuntime {
  @Volatile var provider: ((Context) -> AutoBackupDependencies)? = null
}

object AutoBackupCoordinator {
  suspend fun runAutoBackupOnce(deps: AutoBackupDependencies): AppResult<BackupCreationResult> {
    val freq = deps.preferencesStore.autoBackupFrequency.first()
    if (freq == AutoBackupFrequency.OFF) {
      return AppResult.Error("Scheduled auto-backup is currently disabled.")
    }
    val passphrase = deps.securityVault.getAutoBackupPassphrase()
      ?: return AppResult.Error(
        "Auto-backup passphrase is not configured. Set an auto-backup passphrase in Settings."
      )
    return try {
      val mode =
        if (deps.preferencesStore.getLastBackupBaselineJson() != null) {
          BackupArchiveMode.INCREMENTAL
        } else {
          BackupArchiveMode.FULL
        }
      val creationResult =
        deps.backupEngine.createLocalBackup(
          passphrase = passphrase,
          mode = mode,
          isAutoBackup = true,
          isSafetySnapshot = false,
        )
      if (creationResult is AppResult.Success) {
        val retention = deps.preferencesStore.autoBackupRetentionCount.first()
        deps.backupEngine.enforceRetentionPolicy(retention)
      }
      creationResult
    } finally {
      passphrase.fill('\u0000')
    }
  }
}

class AutoBackupWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val deps =
      InkVaultBackupRuntime.provider?.invoke(applicationContext)
        ?: return Result.retry()

    return when (AutoBackupCoordinator.runAutoBackupOnce(deps)) {
      is AppResult.Success -> Result.success()
      is AppResult.Error -> {
        if (deps.preferencesStore.autoBackupFrequency.first() == AutoBackupFrequency.OFF) {
          Result.success()
        } else {
          Result.retry()
        }
      }
    }
  }
}
