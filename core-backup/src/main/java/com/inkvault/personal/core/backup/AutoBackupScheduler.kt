package com.inkvault.personal.core.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.inkvault.personal.core.common.model.AutoBackupFrequency
import java.util.concurrent.TimeUnit

class AutoBackupScheduler(
  private val context: Context,
) {
  fun applySchedule(frequency: AutoBackupFrequency) {
    val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
    when (frequency) {
      AutoBackupFrequency.OFF -> {
        workManager.cancelUniqueWork(UNIQUE_AUTO_BACKUP_WORK)
      }
      AutoBackupFrequency.DAILY,
      AutoBackupFrequency.WEEKLY -> {
        val constraints =
          Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .build()
        val request =
          PeriodicWorkRequestBuilder<AutoBackupWorker>(
              frequency.intervalHours,
              TimeUnit.HOURS,
            )
            .setConstraints(constraints)
            .addTag(UNIQUE_AUTO_BACKUP_WORK)
            .build()
        workManager.enqueueUniquePeriodicWork(
          UNIQUE_AUTO_BACKUP_WORK,
          ExistingPeriodicWorkPolicy.UPDATE,
          request,
        )
      }
    }
  }

  companion object {
    const val UNIQUE_AUTO_BACKUP_WORK = "inkvault_auto_backup_periodic_work"
  }
}
