package com.inkvault.personal.feature.settings

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.model.AutoBackupFrequency
import com.inkvault.personal.core.common.model.BackupArchiveMode
import com.inkvault.personal.core.common.model.LocalBackupRecord
import com.inkvault.personal.core.common.model.RestoreConflictStrategy
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupRecoverySection(
  state: BackupRecoveryUiState,
  onSelectMode: (BackupArchiveMode) -> Unit,
  onOpenLocalBackupDialog: () -> Unit,
  onSafExportPicked: (Uri?) -> Unit,
  onDismissCreateDialog: () -> Unit,
  onSubmitCreateBackup: (passphrase: String, confirmPassphrase: String) -> Unit,
  onSelectAutoBackupFrequency: (AutoBackupFrequency) -> Unit,
  onSelectRetentionCount: (Int) -> Unit,
  onOpenAutoPassphraseDialog: () -> Unit,
  onDismissAutoPassphraseDialog: () -> Unit,
  onSubmitAutoPassphrase: (passphrase: String, confirmPassphrase: String) -> Unit,
  onRunAutoBackupNow: () -> Unit,
  onSafRestorePicked: (Uri?) -> Unit,
  onOpenLocalRestore: (LocalBackupRecord) -> Unit,
  onInspectPendingRestore: (String) -> Unit,
  onSelectRestoreStrategy: (RestoreConflictStrategy) -> Unit,
  onToggleSelectiveBook: (String, List<String>) -> Unit,
  onSetRestorePreferences: (Boolean) -> Unit,
  onExecuteConfirmedRestore: () -> Unit,
  onDismissRestoreDialog: () -> Unit,
  onDeleteLocalBackup: (LocalBackupRecord) -> Unit,
  onClearMessages: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  val hasActivityResultRegistry = LocalActivityResultRegistryOwner.current != null
  val createDocumentLauncher =
    if (hasActivityResultRegistry) {
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
        onResult = onSafExportPicked,
      )
    } else {
      null
    }
  val openDocumentLauncher =
    if (hasActivityResultRegistry) {
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = onSafRestorePicked,
      )
    } else {
      null
    }

  InkVaultCard(
    elevated = true,
    modifier = modifier.fillMaxWidth().testTag("backup_recovery_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(spacing.md),
      verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Outlined.Backup, contentDescription = null, tint = colors.goldAccent)
          Text(text = "Backup & Recovery (.inkvault)", style = MaterialTheme.typography.titleMedium)
        }
        InkVaultBadge(
          text = "PBKDF2 + AES-GCM",
          modifier = Modifier.testTag("backup_crypto_badge"),
        )
      }

      Text(
        text =
          "Create portable encrypted vault archives with SHA-256 integrity checks, cross-device media restoration, and automatic pre-restore safety snapshots.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk,
      )

      if (!state.statusMessage.isNullOrBlank()) {
        Surface(
          color = colors.goldSubtle,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("backup_status_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = state.statusMessage,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClearMessages) { Text("Dismiss") }
          }
        }
      }

      if (!state.errorMessage.isNullOrBlank()) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("backup_error_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = state.errorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClearMessages) { Text("Dismiss") }
          }
        }
      }

      if (state.schedule.lastBackupAtMillis > 0L) {
        Text(
          text =
            "Last backup: ${formatTimestamp(state.schedule.lastBackupAtMillis)} • ${state.schedule.lastBackupSummary}",
          style = MaterialTheme.typography.labelMedium,
          color = colors.goldAccent,
          modifier = Modifier.testTag("backup_last_summary_text"),
        )
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      // Manual Backup Mode & Actions
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(text = "Archive Mode", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
          FilterChip(
            selected = state.selectedMode == BackupArchiveMode.FULL,
            onClick = { onSelectMode(BackupArchiveMode.FULL) },
            label = { Text("Full Archive") },
            colors = selectedChipColors(),
            modifier = Modifier.testTag("backup_mode_FULL"),
          )
          FilterChip(
            selected = state.selectedMode == BackupArchiveMode.INCREMENTAL,
            onClick = { onSelectMode(BackupArchiveMode.INCREMENTAL) },
            label = { Text("Incremental Delta") },
            colors = selectedChipColors(),
            modifier = Modifier.testTag("backup_mode_INCREMENTAL"),
          )
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
          InkVaultGoldButton(
            text = if (state.isBusy) "Working..." else "Save Local Snapshot",
            icon = Icons.Outlined.SaveAlt,
            enabled = !state.isBusy,
            onClick = onOpenLocalBackupDialog,
            modifier = Modifier.testTag("backup_create_local_button"),
          )
          InkVaultOutlinedButton(
            text = "Export .inkvault",
            icon = Icons.Outlined.Backup,
            enabled = !state.isBusy,
            onClick = {
              val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
              createDocumentLauncher?.launch("inkvault_backup_$stamp.inkvault")
            },
            modifier = Modifier.testTag("backup_export_saf_button"),
          )
        }
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      // WorkManager Auto-Backup Schedule & Retention
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.Outlined.Schedule,
            contentDescription = null,
            tint = colors.goldAccent,
            modifier = Modifier.size(18.dp),
          )
          Text(text = "Scheduled Auto-Backups", style = MaterialTheme.typography.titleSmall)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
          for (freq in AutoBackupFrequency.entries) {
            FilterChip(
              selected = state.schedule.frequency == freq,
              onClick = { onSelectAutoBackupFrequency(freq) },
              label = { Text(freq.label) },
              colors = selectedChipColors(),
              modifier = Modifier.testTag("autobackup_freq_${freq.name}"),
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
          Text(
            text = "Retention:",
            style = MaterialTheme.typography.labelLarge,
            color = colors.mutedInk,
          )
          for (count in listOf(3, 5, 10)) {
            FilterChip(
              selected = state.schedule.retentionCount == count,
              onClick = { onSelectRetentionCount(count) },
              label = { Text("Keep $count") },
              colors = selectedChipColors(),
              modifier = Modifier.testTag("autobackup_retention_$count"),
            )
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
          InkVaultOutlinedButton(
            text =
              if (state.schedule.hasAutoBackupPassphrase) "Update Auto Key"
              else "Set Auto Key",
            icon = Icons.Outlined.Key,
            enabled = !state.isBusy,
            onClick = onOpenAutoPassphraseDialog,
            modifier = Modifier.testTag("autobackup_set_passphrase_button"),
          )
          InkVaultOutlinedButton(
            text = "Run Auto-Backup",
            icon = Icons.Outlined.History,
            enabled = !state.isBusy,
            onClick = onRunAutoBackupNow,
            modifier = Modifier.testTag("autobackup_run_now_button"),
          )
        }
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      // Restore & Local Recovery Snapshots
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "Restore & Recovery Snapshots", style = MaterialTheme.typography.titleSmall)
          InkVaultOutlinedButton(
            text = "Restore File",
            icon = Icons.Outlined.FolderOpen,
            enabled = !state.isBusy,
            onClick = { openDocumentLauncher?.launch(arrayOf("*/*")) },
            modifier = Modifier.testTag("backup_open_saf_button"),
          )
        }

        if (state.localBackups.isEmpty()) {
          Text(
            text = "No local archives or pre-restore safety snapshots recorded yet.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            for (record in state.localBackups) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("local_backup_row_${record.fileName}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(spacing.sm),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(
                    modifier = Modifier.weight(1f).padding(end = spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      InkVaultBadge(
                        text =
                          when {
                            record.isSafetySnapshot -> "SAFETY"
                            record.isAutoBackup -> "AUTO"
                            else -> "LOCAL"
                          }
                      )
                      Text(
                        text = formatBytes(record.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedInk,
                      )
                    }
                    Text(
                      text = record.fileName,
                      style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                      text = formatTimestamp(record.createdAtMillis),
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.mutedInk,
                    )
                  }
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    InkVaultOutlinedButton(
                      text = "Restore",
                      icon = Icons.Outlined.Restore,
                      enabled = !state.isBusy,
                      onClick = { onOpenLocalRestore(record) },
                      modifier = Modifier.testTag("backup_restore_${record.fileName}"),
                    )
                    IconButton(
                      onClick = { onDeleteLocalBackup(record) },
                      modifier = Modifier.size(48.dp).testTag("backup_delete_${record.fileName}"),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete backup ${record.fileName}",
                        tint = colors.mutedInk,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (state.createDialogOpen) {
    BackupPassphraseDialog(
      title =
        if (state.pendingSafExportUri != null) "Encrypt & Export Archive"
        else "Create Encrypted Vault Backup",
      subtitle =
        "Choose a strong passphrase. This passphrase is required to unlock and restore this archive on any device.",
      errorMessage = state.createDialogError,
      confirmLabel =
        if (state.selectedMode == BackupArchiveMode.INCREMENTAL) "Create Incremental"
        else "Create Backup",
      onDismiss = onDismissCreateDialog,
      onSubmit = onSubmitCreateBackup,
    )
  }

  if (state.autoPassphraseDialogOpen) {
    BackupPassphraseDialog(
      title = "Set Auto-Backup Passphrase",
      subtitle =
        "Stored encrypted in Android Keystore so WorkManager can generate scheduled backups automatically.",
      errorMessage = state.autoPassphraseError,
      confirmLabel = "Save Passphrase",
      onDismiss = onDismissAutoPassphraseDialog,
      onSubmit = onSubmitAutoPassphrase,
    )
  }

  state.restoreTarget?.let { target ->
    RestorePreviewDialog(
      target = target,
      state = state,
      onInspect = onInspectPendingRestore,
      onSelectStrategy = onSelectRestoreStrategy,
      onToggleBook = onToggleSelectiveBook,
      onSetRestorePreferences = onSetRestorePreferences,
      onConfirmRestore = onExecuteConfirmedRestore,
      onDismiss = onDismissRestoreDialog,
    )
  }
}

@Composable
private fun BackupPassphraseDialog(
  title: String,
  subtitle: String,
  errorMessage: String?,
  confirmLabel: String,
  onDismiss: () -> Unit,
  onSubmit: (passphrase: String, confirmPassphrase: String) -> Unit,
) {
  var pass by remember { mutableStateOf("") }
  var confirm by remember { mutableStateOf("") }
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("backup_passphrase_dialog"),
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
        OutlinedTextField(
          value = pass,
          onValueChange = { pass = it },
          label = { Text("Backup Passphrase (min 6 chars)") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth().testTag("backup_passphrase_input"),
        )
        OutlinedTextField(
          value = confirm,
          onValueChange = { confirm = it },
          label = { Text("Confirm Passphrase") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth().testTag("backup_passphrase_confirm_input"),
        )
        if (!errorMessage.isNullOrBlank()) {
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("backup_passphrase_error"),
          )
        }
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = confirmLabel,
        onClick = { onSubmit(pass, confirm) },
        modifier = Modifier.testTag("backup_passphrase_submit_button"),
      )
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestorePreviewDialog(
  target: RestoreSourceTarget,
  state: BackupRecoveryUiState,
  onInspect: (String) -> Unit,
  onSelectStrategy: (RestoreConflictStrategy) -> Unit,
  onToggleBook: (String, List<String>) -> Unit,
  onSetRestorePreferences: (Boolean) -> Unit,
  onConfirmRestore: () -> Unit,
  onDismiss: () -> Unit,
) {
  var enteredPassphrase by remember { mutableStateOf("") }
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val preview = state.restorePreview
  val targetTitle =
    when (target) {
      is RestoreSourceTarget.LocalRecord -> target.record.fileName
      is RestoreSourceTarget.ExternalUri -> target.displayName
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("restore_preview_dialog"),
    title = {
      Row(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = colors.goldAccent)
        Text(if (preview == null) "Verify & Inspect Archive" else "Restore Preview")
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        Text(
          text = targetTitle,
          style = MaterialTheme.typography.labelLarge,
          color = colors.goldAccent,
        )

        if (preview == null) {
          Text(
            text =
              "Enter the passphrase used to create this archive. InkVault verifies AES-256-GCM authentication and SHA-256 checksums before modifying your vault.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
          )
          OutlinedTextField(
            value = enteredPassphrase,
            onValueChange = { enteredPassphrase = it },
            label = { Text("Archive Passphrase") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().testTag("restore_passphrase_input"),
          )
        } else {
          Surface(
            color = colors.goldSubtle,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().testTag("restore_preview_summary"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(spacing.sm),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text =
                  if (preview.isIncremental) "Incremental Delta Verified (SHA-256 OK)"
                  else "Full Archive Verified (SHA-256 OK)",
                style = MaterialTheme.typography.labelLarge,
                color = colors.goldAccent,
              )
              Text(
                text =
                  "${preview.bookCount} book(s) • ${preview.chapterCount} chapter(s) • ${preview.mediaCount} asset(s) (${formatBytes(preview.totalMediaBytes)})",
                style = MaterialTheme.typography.bodySmall,
              )
              Text(
                text = "Created ${formatTimestamp(preview.createdAtMillis)} (v${preview.appVersionName})",
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedInk,
              )
            }
          }

          Text(text = "Conflict Strategy", style = MaterialTheme.typography.titleSmall)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
          ) {
            for (strategy in RestoreConflictStrategy.entries) {
              FilterChip(
                selected = state.restoreStrategy == strategy,
                onClick = { onSelectStrategy(strategy) },
                label = { Text(strategy.label, style = MaterialTheme.typography.labelSmall) },
                colors = selectedChipColors(),
                modifier = Modifier.testTag("restore_strategy_${strategy.name}"),
              )
            }
          }

          if (preview.books.isNotEmpty()) {
            val allBookIds = preview.books.map { it.id }
            Text(
              text = "Books in Archive (uncheck for partial restore)",
              style = MaterialTheme.typography.titleSmall,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              for (book in preview.books) {
                val checked = state.selectedBookIds == null || book.id in state.selectedBookIds
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggleBook(book.id, allBookIds) },
                    modifier = Modifier.testTag("restore_book_checkbox_${book.id}"),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(text = book.title, style = MaterialTheme.typography.bodySmall)
                    Text(
                      text = "${book.chapterCount} chapter(s)",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.mutedInk,
                    )
                  }
                }
              }
            }
          }

          if (preview.includesPreferences && state.selectedBookIds == null) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Restore theme & language settings",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = state.restorePreferences,
                onCheckedChange = onSetRestorePreferences,
                modifier = Modifier.testTag("restore_prefs_switch"),
              )
            }
          }
        }

        if (!state.restoreDialogError.isNullOrBlank()) {
          Text(
            text = state.restoreDialogError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("restore_dialog_error"),
          )
        }
      }
    },
    confirmButton = {
      if (preview == null) {
        InkVaultGoldButton(
          text = if (state.isBusy) "Verifying..." else "Inspect Archive",
          enabled = !state.isBusy,
          onClick = { onInspect(enteredPassphrase) },
          modifier = Modifier.testTag("restore_inspect_submit_button"),
        )
      } else {
        InkVaultGoldButton(
          text = if (state.isBusy) "Restoring..." else "Confirm Restore",
          enabled = !state.isBusy,
          onClick = onConfirmRestore,
          modifier = Modifier.testTag("restore_confirm_button"),
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun selectedChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
  )

private fun formatTimestamp(millis: Long): String {
  if (millis <= 0L) return "Unknown"
  return SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(millis))
}

private fun formatBytes(bytes: Long): String {
  if (bytes < 1024L) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
  val mb = kb / 1024.0
  return String.format(Locale.US, "%.2f MB", mb)
}
