package com.inkvault.personal.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.model.AutoLockTimeout
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsSection(
  state: SecurityUiState,
  onOpenPinDialog: (PinDialogMode) -> Unit,
  onDismissPinDialog: () -> Unit,
  onSubmitPinDialog: (currentPin: String, newPin: String, confirmPin: String) -> Unit,
  onToggleBiometric: (Boolean) -> Unit,
  onSelectAutoLockTimeout: (AutoLockTimeout) -> Unit,
  onToggleScreenShield: (Boolean) -> Unit,
  onLockVaultNow: () -> Unit,
  onWipeTempAndEncryptMedia: () -> Unit,
  onDismissStatus: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val vault = state.vault

  InkVaultCard(
    elevated = true,
    modifier = modifier.fillMaxWidth().testTag("security_settings_card"),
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
          Icon(Icons.Outlined.Shield, contentDescription = null, tint = colors.goldAccent)
          Text(
            text = "Local Security & Encryption",
            style = MaterialTheme.typography.titleMedium,
          )
        }
        InkVaultBadge(
          text = if (vault.isPinConfigured) "PIN ACTIVE" else "OPEN VAULT",
          modifier = Modifier.testTag("security_pin_status_badge"),
        )
      }

      // Live cryptographic posture badges
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        InkVaultBadge(
          text = if (vault.isDatabaseEncrypted) "SQLCipher AES-256" else "DB Key Ready",
          modifier = Modifier.testTag("security_db_encryption_badge"),
        )
        InkVaultBadge(
          text = if (vault.isAttachmentEncryptionEnabled) "Tink Streaming AEAD" else "Media Plain",
          modifier = Modifier.testTag("security_tink_badge"),
        )
        InkVaultBadge(
          text = if (vault.isKeystoreBacked) "Android Keystore" else "Local Keystore",
          modifier = Modifier.testTag("security_keystore_badge"),
        )
      }

      if (!state.statusMessage.isNullOrBlank()) {
        Surface(
          color = colors.goldSubtle,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("security_status_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = state.statusMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismissStatus) {
              Text("Dismiss")
            }
          }
        }
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      // PIN Configuration Row
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Outlined.Key, contentDescription = null, tint = colors.goldAccent, modifier = Modifier.size(18.dp))
          Text(
            text = "Vault Passcode (4–12 Digits)",
            style = MaterialTheme.typography.titleSmall,
          )
        }
        Text(
          text =
            if (vault.isPinConfigured) {
              "PBKDF2-SHA256 protected with progressive rate limiting after 3 failed attempts."
            } else {
              "Protect access to your books, reader, and audio inbox with an offline PIN."
            },
          style = MaterialTheme.typography.bodySmall,
          color = colors.mutedInk,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
          InkVaultGoldButton(
            text = if (vault.isPinConfigured) "Change PIN" else "Set Vault PIN",
            onClick = {
              onOpenPinDialog(if (vault.isPinConfigured) PinDialogMode.CHANGE else PinDialogMode.SETUP)
            },
            modifier = Modifier.testTag("security_configure_pin_button"),
          )
          if (vault.isPinConfigured) {
            InkVaultOutlinedButton(
              text = "Remove PIN",
              onClick = { onOpenPinDialog(PinDialogMode.REMOVE) },
              modifier = Modifier.testTag("security_remove_pin_button"),
            )
          }
        }
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      // Biometric Toggle
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = spacing.sm),
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = colors.goldAccent)
          Column {
            Text(text = "Biometric Unlock", style = MaterialTheme.typography.titleSmall)
            Text(
              text =
                when {
                  !vault.isBiometricHardwareAvailable ->
                    "No enrolled biometric hardware detected on this device."
                  !vault.isPinConfigured -> "Set a Vault PIN first to enable biometric unlock."
                  else -> "Unlock quickly using fingerprint or face authentication."
                },
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )
          }
        }
        Switch(
          checked = vault.isBiometricEnabled,
          enabled = vault.isPinConfigured && vault.isBiometricHardwareAvailable,
          onCheckedChange = onToggleBiometric,
          modifier = Modifier.testTag("security_biometric_switch"),
        )
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      // Auto-Lock Timer
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Outlined.Timer, contentDescription = null, tint = colors.goldAccent, modifier = Modifier.size(18.dp))
          Text(text = "Background Auto-Lock Timer", style = MaterialTheme.typography.titleSmall)
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
          for (option in AutoLockTimeout.entries) {
            FilterChip(
              selected = vault.autoLockTimeout == option,
              onClick = { onSelectAutoLockTimeout(option) },
              label = { Text(option.label, style = MaterialTheme.typography.labelMedium) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
              modifier = Modifier.testTag("autolock_chip_${option.name}"),
            )
          }
        }
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      // Screen Privacy Shield
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = spacing.sm)) {
          Text(text = "App-Switcher Privacy Shield", style = MaterialTheme.typography.titleSmall)
          Text(
            text = "Prevents screenshots and hides manuscript thumbnails in Android Recents when PIN lock is active.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
          )
        }
        Switch(
          checked = vault.isScreenShieldEnabled,
          onCheckedChange = onToggleScreenShield,
          modifier = Modifier.testTag("security_screen_shield_switch"),
        )
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      // Immediate Lock + Secure Wipe Temp
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        InkVaultOutlinedButton(
          text = "Lock Vault Now",
          icon = Icons.Outlined.Lock,
          enabled = vault.isPinConfigured,
          onClick = onLockVaultNow,
          modifier = Modifier.testTag("security_lock_now_button"),
        )
        val tempKb = (vault.tempFilesBytes / 1024L).coerceAtLeast(0L)
        InkVaultOutlinedButton(
          text =
            if (state.isWipingOrMigrating) "Securing..."
            else "Wipe Temp ($tempKb KB)",
          icon = Icons.Outlined.CleaningServices,
          enabled = !state.isWipingOrMigrating,
          onClick = onWipeTempAndEncryptMedia,
          modifier = Modifier.testTag("security_wipe_temp_button"),
        )
      }
    }
  }

  state.activePinDialog?.let { mode ->
    PinManagementDialog(
      mode = mode,
      errorMessage = state.pinDialogError,
      onDismiss = onDismissPinDialog,
      onConfirm = onSubmitPinDialog,
    )
  }
}

@Composable
private fun PinManagementDialog(
  mode: PinDialogMode,
  errorMessage: String?,
  onDismiss: () -> Unit,
  onConfirm: (currentPin: String, newPin: String, confirmPin: String) -> Unit,
) {
  var currentPin by remember { mutableStateOf("") }
  var newPin by remember { mutableStateOf("") }
  var confirmPin by remember { mutableStateOf("") }
  val spacing = InkVaultThemeTokens.spacing

  val title =
    when (mode) {
      PinDialogMode.SETUP -> "Set Vault PIN"
      PinDialogMode.CHANGE -> "Change Vault PIN"
      PinDialogMode.REMOVE -> "Remove Vault PIN"
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("pin_management_dialog"),
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        if (mode == PinDialogMode.CHANGE || mode == PinDialogMode.REMOVE) {
          OutlinedTextField(
            value = currentPin,
            onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) currentPin = it },
            label = { Text("Current PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth().testTag("pin_dialog_current_input"),
          )
        }
        if (mode == PinDialogMode.SETUP || mode == PinDialogMode.CHANGE) {
          OutlinedTextField(
            value = newPin,
            onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) newPin = it },
            label = { Text("New PIN (4–12 digits)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth().testTag("pin_dialog_new_input"),
          )
          OutlinedTextField(
            value = confirmPin,
            onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) confirmPin = it },
            label = { Text("Confirm PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth().testTag("pin_dialog_confirm_input"),
          )
        }
        if (!errorMessage.isNullOrBlank()) {
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("pin_dialog_error"),
          )
        }
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = if (mode == PinDialogMode.REMOVE) "Remove" else "Save PIN",
        onClick = { onConfirm(currentPin, newPin, confirmPin) },
        modifier = Modifier.testTag("pin_dialog_submit_button"),
      )
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}
