package com.inkvault.personal.feature.diagnostics

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.VaultIntegrityReport
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import com.inkvault.personal.feature.account.AuthorProfileSection
import com.inkvault.personal.feature.account.AuthorProfileViewModel
import com.inkvault.personal.feature.cloud.CloudPostureSection
import com.inkvault.personal.feature.devices.DeviceTransferSection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
  viewModel: DiagnosticsViewModel,
  authorProfileViewModel: AuthorProfileViewModel,
  onBack: () -> Unit,
  onOpenBackupSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  val hasRegistry = LocalActivityResultRegistryOwner.current != null
  val exportJsonLauncher =
    if (hasRegistry) {
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = viewModel::exportReportToUri,
      )
    } else null

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("diagnostics_screen"),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(text = "Vault Diagnostics", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "Integrity Audit, Profile & Posture",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("diagnostics_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(
            onClick = viewModel::refreshAudit,
            enabled = !state.isAuditing,
            modifier = Modifier.testTag("diagnostics_refresh_button"),
          ) {
            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh integrity audit")
          }
          IconButton(
            onClick = { exportJsonLauncher?.launch("inkvault_diagnostics_${System.currentTimeMillis()}.json") },
            enabled = state.report != null && !state.isExporting,
            modifier = Modifier.testTag("diagnostics_export_json_button"),
          ) {
            Icon(Icons.Outlined.Download, contentDescription = "Export diagnostic JSON")
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("diagnostics_list"),
      contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      if (!state.statusMessage.isNullOrBlank()) {
        item {
          Surface(
            color = colors.goldSubtle,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("diagnostics_status_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(spacing.sm),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = state.statusMessage!!,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = viewModel::clearMessages) { Text("OK") }
            }
          }
        }
      }

      if (!state.errorMessage.isNullOrBlank()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("diagnostics_error_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(spacing.sm),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = state.errorMessage!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = viewModel::clearMessages) { Text("Dismiss") }
            }
          }
        }
      }

      val report = state.report
      if (report != null) {
        item {
          SecurityIntegrityCard(
            report = report,
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
          )
        }

        item {
          FtsHealthCard(
            report = report,
            isRebuilding = state.isRebuildingFts,
            onRebuildFts = viewModel::rebuildFtsIndex,
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
          )
        }

        item {
          StorageAuditCard(
            report = report,
            isWipingTemp = state.isWipingTemp,
            onWipeTemp = viewModel::wipeTempCache,
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
          )
        }
      }

      item {
        AuthorProfileSection(
          viewModel = authorProfileViewModel,
          modifier = Modifier.widthIn(max = 720.dp),
        )
      }

      item {
        CloudPostureSection(
          providerName = state.cloudProviderName,
          isConfigured = state.cloudConfigured,
          localBackupsCount = report?.localBackupsCount ?: 0,
          lastBackupAtMillis = report?.lastBackupAtMillis ?: 0L,
          onManageBackups = onOpenBackupSettings,
          modifier = Modifier.widthIn(max = 720.dp),
        )
      }

      item {
        DeviceTransferSection(
          deviceLabel = report?.deviceLabel ?: "Android Device",
          androidRelease = report?.androidRelease ?: "",
          keystoreHardwareBacked = report?.keystoreHardwareBacked ?: false,
          sqlCipherActive = report?.sqlCipherActive ?: false,
          onOpenTransferBackups = onOpenBackupSettings,
          modifier = Modifier.widthIn(max = 720.dp),
        )
      }

      item {
        InkVaultCard(
          modifier =
            Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("diagnostics_telemetry_card")
        ) {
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
                Icon(Icons.Outlined.Terminal, contentDescription = null, tint = colors.goldAccent)
                Text(text = "Sanitized Activity Telemetry", style = MaterialTheme.typography.titleMedium)
              }
              TextButton(
                onClick = viewModel::clearTelemetry,
                modifier = Modifier.testTag("diagnostics_clear_telemetry_button"),
              ) {
                Text("Clear")
              }
            }
            Text(
              text =
                "Privacy-safe in-memory ring buffer logging durations and structural operations only—never manuscript prose or titles.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )
            if (state.events.isEmpty()) {
              Text(
                text = "No events recorded in this session yet.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
                modifier = Modifier.padding(vertical = spacing.xs),
              )
            }
          }
        }
      }

      if (state.events.isNotEmpty()) {
        items(state.events.take(25), key = { it.id }) { evt ->
          val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(evt.timestampMillis))
          Surface(
            color = colors.elevatedCard,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "[${evt.category}] ${evt.summary}",
                  style = MaterialTheme.typography.bodySmall,
                )
                Text(
                  text =
                    if (evt.durationMs != null) "$time • ${evt.durationMs} ms" else time,
                  style = MaterialTheme.typography.labelSmall,
                  color = colors.mutedInk,
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecurityIntegrityCard(report: VaultIntegrityReport, modifier: Modifier = Modifier) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  InkVaultCard(elevated = true, modifier = modifier.testTag("diagnostics_security_card")) {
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
          Icon(Icons.Outlined.Shield, contentDescription = null, tint = colors.goldAccent)
          Text(text = "Cryptographic Vault Audit", style = MaterialTheme.typography.titleMedium)
        }
        InkVaultBadge(text = if (report.sqlCipherActive) "SQLCIPHER AES-256" else "PROTECTED")
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        InkVaultBadge(text = if (report.keystoreHardwareBacked) "KEYSTORE OK" else "SW KEYSTORE")
        InkVaultBadge(text = if (report.pinConfigured) "PIN ARMED" else "PIN UNSET")
        InkVaultBadge(text = if (report.screenShieldEnabled) "FLAG_SECURE ON" else "SCREEN SHIELD OFF")
      }
      Text(
        text =
          "Books: ${report.totalActiveBooks} active (${report.totalBooks} total) • Chapters: ${report.totalChapters} • Words: ${report.totalWords} • Bookmarks: ${report.totalBookmarks} • Captures: ${report.totalCaptures}",
        style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

@Composable
private fun FtsHealthCard(
  report: VaultIntegrityReport,
  isRebuilding: Boolean,
  onRebuildFts: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  InkVaultCard(modifier = modifier.testTag("diagnostics_fts_card")) {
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
          Icon(Icons.AutoMirrored.Outlined.ManageSearch, contentDescription = null, tint = colors.goldAccent)
          Text(text = "Full-Text Search Index", style = MaterialTheme.typography.titleMedium)
        }
        InkVaultBadge(
          text =
            "${report.ftsHealth.engineVersion} • " +
              if (report.ftsHealth.isHealthy) "SYNCED" else "NEEDS REBUILD"
        )
      }
      Text(
        text =
          "${report.ftsHealth.indexedChaptersCount} of ${report.ftsHealth.activeChaptersCount} active chapters indexed for instant Urdu, Roman Urdu, and English search.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk,
      )
      InkVaultGoldButton(
        text = if (isRebuilding) "Rebuilding Index..." else "Rebuild Search Index",
        icon = Icons.Outlined.Refresh,
        enabled = !isRebuilding,
        onClick = onRebuildFts,
        modifier = Modifier.fillMaxWidth().testTag("diagnostics_rebuild_fts_button"),
      )
    }
  }
}

@Composable
private fun StorageAuditCard(
  report: VaultIntegrityReport,
  isWipingTemp: Boolean,
  onWipeTemp: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  InkVaultCard(modifier = modifier.testTag("diagnostics_storage_card")) {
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
          Icon(Icons.Outlined.Folder, contentDescription = null, tint = colors.goldAccent)
          Text(text = "Private Vault Storage", style = MaterialTheme.typography.titleMedium)
        }
        InkVaultBadge(text = "${report.storageStats.sumOf { it.fileCount }} FILES")
      }
      for (stat in report.storageStats) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${stat.label} (${stat.fileCount})",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            text =
              "${formatBytes(stat.totalBytes)}" +
                if (stat.encryptedCount > 0) " • ${stat.encryptedCount} enc" else "",
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedInk,
          )
        }
      }
      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
      InkVaultOutlinedButton(
        text = if (isWipingTemp) "Wiping Temp Cache..." else "Secure Wipe Temp & Scan Cache",
        icon = Icons.Outlined.CleaningServices,
        enabled = !isWipingTemp,
        onClick = onWipeTemp,
        modifier = Modifier.fillMaxWidth().testTag("diagnostics_wipe_temp_button"),
      )
    }
  }
}

private fun formatBytes(bytes: Long): String =
  when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
  }
