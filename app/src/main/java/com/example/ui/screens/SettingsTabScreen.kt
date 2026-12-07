package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.InkVaultShellUiState
import com.example.R
import com.inkvault.personal.core.common.model.AppLanguage
import com.inkvault.personal.core.common.model.AppThemeMode
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.components.InkVaultSectionHeader
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import com.inkvault.personal.core.designsystem.theme.UrduNaskhBodyStyle
import com.inkvault.personal.core.designsystem.theme.UrduNastaliqBodyStyle
import com.inkvault.personal.feature.settings.BackupRecoverySection
import com.inkvault.personal.feature.settings.BackupRecoveryViewModel
import com.inkvault.personal.feature.settings.SecuritySettingsSection
import com.inkvault.personal.feature.settings.SecuritySettingsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTabScreen(
  state: InkVaultShellUiState,
  onSelectTheme: (AppThemeMode) -> Unit,
  onSelectLanguage: (AppLanguage) -> Unit,
  securityViewModel: SecuritySettingsViewModel? = null,
  backupViewModel: BackupRecoveryViewModel? = null,
  onOpenDiagnostics: (() -> Unit)? = null,
  onOpenPublishInsights: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  var showStudioGuide by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.md),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(spacing.md),
    modifier = modifier.fillMaxSize().testTag("settings_screen"),
  ) {
    item {
      InkVaultSectionHeader(
        title = stringResource(id = R.string.settings_title),
        subtitle = stringResource(id = R.string.settings_subtitle),
        modifier = Modifier.widthIn(max = 720.dp),
      )
    }

    item {
      InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(spacing.md),
          verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Outlined.Palette, contentDescription = null, tint = colors.goldAccent)
            Text(
              text = stringResource(id = R.string.settings_theme_section),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
          ) {
            SettingsChoiceChip(
              label = stringResource(id = R.string.settings_theme_dark),
              selected = state.themeMode == AppThemeMode.DARK_CHARCOAL_GOLD,
              testTag = "theme_dark_chip",
              onClick = { onSelectTheme(AppThemeMode.DARK_CHARCOAL_GOLD) },
            )
            SettingsChoiceChip(
              label = stringResource(id = R.string.settings_theme_light),
              selected = state.themeMode == AppThemeMode.LIGHT_IVORY_GOLD,
              testTag = "theme_light_chip",
              onClick = { onSelectTheme(AppThemeMode.LIGHT_IVORY_GOLD) },
            )
            SettingsChoiceChip(
              label = stringResource(id = R.string.settings_theme_sepia),
              selected = state.themeMode == AppThemeMode.SEPIA,
              testTag = "theme_sepia_chip",
              onClick = { onSelectTheme(AppThemeMode.SEPIA) },
            )
          }
        }
      }
    }

    item {
      InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(spacing.md),
          verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Outlined.Translate, contentDescription = null, tint = colors.goldAccent)
            Text(
              text = stringResource(id = R.string.settings_language_section),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            SettingsChoiceChip(
              label = stringResource(id = R.string.settings_language_en),
              selected = state.appLanguage == AppLanguage.ENGLISH,
              testTag = "lang_english_chip",
              onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
            )
            SettingsChoiceChip(
              label = stringResource(id = R.string.settings_language_ur),
              selected = state.appLanguage == AppLanguage.URDU,
              testTag = "lang_urdu_chip",
              onClick = { onSelectLanguage(AppLanguage.URDU) },
            )
          }
        }
      }
    }

    if (securityViewModel != null) {
      item {
        val secState by securityViewModel.uiState.collectAsStateWithLifecycle()
        SecuritySettingsSection(
          state = secState,
          onOpenPinDialog = securityViewModel::openPinDialog,
          onDismissPinDialog = securityViewModel::dismissPinDialog,
          onSubmitPinDialog = securityViewModel::submitPinDialog,
          onToggleBiometric = securityViewModel::setBiometricEnabled,
          onSelectAutoLockTimeout = securityViewModel::setAutoLockTimeout,
          onToggleScreenShield = securityViewModel::setScreenShieldEnabled,
          onLockVaultNow = securityViewModel::lockVaultNow,
          onWipeTempAndEncryptMedia = securityViewModel::wipeTempAndEncryptLegacyMedia,
          onDismissStatus = securityViewModel::clearStatusMessage,
          modifier = Modifier.widthIn(max = 720.dp),
        )
      }
    }

    if (backupViewModel != null) {
      item {
        val backupState by backupViewModel.uiState.collectAsStateWithLifecycle()
        BackupRecoverySection(
          state = backupState,
          onSelectMode = backupViewModel::selectBackupMode,
          onOpenLocalBackupDialog = backupViewModel::openLocalBackupPassphraseDialog,
          onSafExportPicked = backupViewModel::onSafExportDestinationPicked,
          onDismissCreateDialog = backupViewModel::dismissCreateDialog,
          onSubmitCreateBackup = backupViewModel::submitCreateBackup,
          onSelectAutoBackupFrequency = backupViewModel::selectAutoBackupFrequency,
          onSelectRetentionCount = backupViewModel::selectRetentionCount,
          onOpenAutoPassphraseDialog = backupViewModel::openAutoPassphraseDialog,
          onDismissAutoPassphraseDialog = backupViewModel::dismissAutoPassphraseDialog,
          onSubmitAutoPassphrase = backupViewModel::submitAutoPassphrase,
          onRunAutoBackupNow = backupViewModel::runAutoBackupNow,
          onSafRestorePicked = backupViewModel::onSafRestoreArchivePicked,
          onOpenLocalRestore = backupViewModel::openLocalRestore,
          onInspectPendingRestore = backupViewModel::inspectPendingRestore,
          onSelectRestoreStrategy = backupViewModel::selectRestoreStrategy,
          onToggleSelectiveBook = backupViewModel::toggleSelectiveBook,
          onSetRestorePreferences = backupViewModel::setRestorePreferences,
          onExecuteConfirmedRestore = backupViewModel::executeConfirmedRestore,
          onDismissRestoreDialog = backupViewModel::dismissRestoreDialog,
          onDeleteLocalBackup = backupViewModel::deleteLocalBackup,
          onClearMessages = backupViewModel::clearMessages,
          modifier = Modifier.widthIn(max = 720.dp),
        )
      }
    }

    if (onOpenDiagnostics != null) {
      item {
        InkVaultCard(
          elevated = true,
          modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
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
                Icon(
                  Icons.Outlined.MonitorHeart,
                  contentDescription = null,
                  tint = colors.goldAccent,
                )
                Text(
                  text = stringResource(id = R.string.settings_diagnostics_title),
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              InkVaultBadge(text = "AUDIT")
            }
            Text(
              text = stringResource(id = R.string.settings_diagnostics_desc),
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )
            if (state.authorProfile.authorName.isNotBlank()) {
              Text(
                text = "Author: ${state.authorProfile.authorName}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.goldAccent,
              )
            }
            InkVaultGoldButton(
              text = stringResource(id = R.string.settings_diagnostics_cta),
              icon = Icons.Outlined.MonitorHeart,
              onClick = onOpenDiagnostics,
              modifier = Modifier.fillMaxWidth().testTag("settings_open_diagnostics_button"),
            )
          }
        }
      }
    }

    if (onOpenPublishInsights != null) {
      item {
        InkVaultCard(
          elevated = true,
          modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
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
                Icon(
                  Icons.Outlined.AutoGraph,
                  contentDescription = null,
                  tint = colors.goldAccent,
                )
                Text(
                  text = stringResource(id = R.string.settings_publish_title),
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              InkVaultBadge(text = "PUBLISH")
            }
            Text(
              text = stringResource(id = R.string.settings_publish_desc),
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )
            InkVaultOutlinedButton(
              text = stringResource(id = R.string.settings_publish_cta),
              icon = Icons.Outlined.AutoGraph,
              onClick = onOpenPublishInsights,
              modifier = Modifier.fillMaxWidth().testTag("settings_open_publish_button"),
            )
          }
        }
      }
    }

    item {
      InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(spacing.md),
          verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, tint = colors.goldAccent)
            Text(
              text = stringResource(id = R.string.settings_studio_guide_title),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Text(
            text = stringResource(id = R.string.settings_studio_guide_desc),
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedInk,
          )
          InkVaultOutlinedButton(
            text = stringResource(id = R.string.settings_studio_guide_cta),
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            onClick = { showStudioGuide = true },
            modifier = Modifier.fillMaxWidth().testTag("settings_studio_guide_button"),
          )
        }
      }
    }

    item {
      InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(spacing.md),
          verticalArrangement = Arrangement.spacedBy(spacing.xs),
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
              Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.goldAccent)
              Text(
                text = stringResource(id = R.string.settings_vault_section),
                style = MaterialTheme.typography.titleMedium,
              )
            }
            InkVaultBadge(text = "OFFLINE")
          }
          Text(
            text = stringResource(id = R.string.settings_vault_offline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.settings_sync_disabled),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mutedInk,
          )
        }
      }
    }

    item {
      InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(spacing.md),
          verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
          Text(
            text = stringResource(id = R.string.settings_typography_section),
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = "ستاروں سے آگے جہاں اور بھی ہیں — ابھی عشق کے امتحاں اور بھی ہیں",
            style = UrduNastaliqBodyStyle.copy(textDirection = TextDirection.Rtl),
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            text = "Noto Naskh Arabic • Playfair Display • Inter (SIL OFL 1.1)",
            style = UrduNaskhBodyStyle.copy(textDirection = TextDirection.Ltr, fontSize = MaterialTheme.typography.bodyMedium.fontSize, lineHeight = MaterialTheme.typography.bodyMedium.lineHeight),
            color = colors.mutedInk,
          )
        }
      }
    }

    item {
      InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(spacing.md),
          horizontalArrangement = Arrangement.spacedBy(spacing.sm),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.goldAccent)
          Column {
            Text(
              text = stringResource(id = R.string.settings_about_section),
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "${stringResource(id = R.string.app_name)} — ${stringResource(id = R.string.app_edition)}",
              style = MaterialTheme.typography.bodyMedium,
              color = colors.mutedInk,
            )
          }
        }
      }
    }
  }

  if (showStudioGuide) {
    AlertDialog(
      onDismissRequest = { showStudioGuide = false },
      modifier = Modifier.testTag("studio_guide_dialog"),
      title = {
        Text(
          text = stringResource(id = R.string.studio_guide_dialog_title),
          style = MaterialTheme.typography.titleLarge,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
          Text(
            text = stringResource(id = R.string.studio_guide_section_bilingual),
            style = MaterialTheme.typography.labelLarge,
            color = colors.goldAccent,
          )
          Text(
            text = stringResource(id = R.string.studio_guide_section_bilingual_body),
            style = MaterialTheme.typography.bodySmall,
          )
          HorizontalDivider(color = colors.hairlineDivider)
          Text(
            text = stringResource(id = R.string.studio_guide_section_security),
            style = MaterialTheme.typography.labelLarge,
            color = colors.goldAccent,
          )
          Text(
            text = stringResource(id = R.string.studio_guide_section_security_body),
            style = MaterialTheme.typography.bodySmall,
          )
          HorizontalDivider(color = colors.hairlineDivider)
          Text(
            text = stringResource(id = R.string.studio_guide_section_publish),
            style = MaterialTheme.typography.labelLarge,
            color = colors.goldAccent,
          )
          Text(
            text = stringResource(id = R.string.studio_guide_section_publish_body),
            style = MaterialTheme.typography.bodySmall,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = { showStudioGuide = false },
          modifier = Modifier.testTag("studio_guide_close_button"),
        ) {
          Text(stringResource(id = R.string.action_close))
        }
      },
    )
  }
}

@Composable
private fun SettingsChoiceChip(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(text = label, style = MaterialTheme.typography.labelLarge) },
    colors =
      FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      ),
    modifier = Modifier.testTag(testTag),
  )
}
