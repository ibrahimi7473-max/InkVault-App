package com.inkvault.personal.feature.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CloudPostureSection(
  providerName: String,
  isConfigured: Boolean,
  localBackupsCount: Int,
  lastBackupAtMillis: Long,
  onManageBackups: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val lastBackupLabel =
    if (lastBackupAtMillis > 0L) {
      SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(lastBackupAtMillis))
    } else {
      "Not backed up yet"
    }

  InkVaultCard(modifier = modifier.fillMaxWidth().testTag("cloud_posture_section")) {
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
          Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = colors.goldAccent)
          Text(text = "Cloud & Sync Posture", style = MaterialTheme.typography.titleMedium)
        }
        InkVaultBadge(text = if (isConfigured) "CONNECTED" else "AIR-GAPPED")
      }

      Text(
        text = "Gateway: $providerName",
        style = MaterialTheme.typography.labelLarge,
        color = colors.goldAccent,
      )
      Text(
        text =
          "InkVault Personal keeps every manuscript offline on this device. No background telemetry or prose leaves your device unless you manually export a passphrase-encrypted .inkvault archive.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk,
      )
      Text(
        text = "Local Archives: $localBackupsCount • Last Backup: $lastBackupLabel",
        style = MaterialTheme.typography.bodySmall,
      )

      InkVaultOutlinedButton(
        text = "Manage Encrypted Backups",
        icon = Icons.Outlined.FolderZip,
        onClick = onManageBackups,
        modifier = Modifier.fillMaxWidth().testTag("cloud_manage_backups_button"),
      )
    }
  }
}
