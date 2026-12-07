package com.inkvault.personal.feature.devices

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ImportExport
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

@Composable
fun DeviceTransferSection(
  deviceLabel: String,
  androidRelease: String,
  keystoreHardwareBacked: Boolean,
  sqlCipherActive: Boolean,
  onOpenTransferBackups: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val abiSummary = Build.SUPPORTED_ABIS.firstOrNull() ?: "universal"

  InkVaultCard(modifier = modifier.fillMaxWidth().testTag("device_transfer_section")) {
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
          Icon(Icons.Outlined.Devices, contentDescription = null, tint = colors.goldAccent)
          Text(text = "Device & Transfer Posture", style = MaterialTheme.typography.titleMedium)
        }
        InkVaultBadge(text = if (keystoreHardwareBacked) "HARDWARE KEYSTORE" else "DEVICE BOUND")
      }

      Text(
        text = "Current Device: $deviceLabel • Android $androidRelease ($abiSummary)",
        style = MaterialTheme.typography.labelLarge,
      )
      Text(
        text =
          if (sqlCipherActive) {
            "SQLCipher 256-bit database encryption and per-file Tink AEAD keys are active for this hardware profile. Export a passphrase-protected .inkvault bundle to migrate safely to another phone or tablet."
          } else {
            "This vault is portable via passphrase-encrypted .inkvault archives for offline transfer across Android phones and tablets."
          },
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk,
      )

      InkVaultOutlinedButton(
        text = "Export .inkvault Transfer Bundle",
        icon = Icons.Outlined.ImportExport,
        onClick = onOpenTransferBackups,
        modifier = Modifier.fillMaxWidth().testTag("devices_transfer_backup_button"),
      )
    }
  }
}
