package com.inkvault.personal.feature.diagnostics

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.backup.InkVaultBackupEngine
import com.inkvault.personal.core.common.model.DiagnosticEvent
import com.inkvault.personal.core.common.model.VaultIntegrityReport
import com.inkvault.personal.core.common.ports.CloudSyncGateway
import com.inkvault.personal.core.common.ports.DiagnosticsSink
import com.inkvault.personal.core.common.ports.InMemoryDiagnosticsSink
import com.inkvault.personal.core.database.InkVaultDatabase
import com.inkvault.personal.core.database.repository.RoomVaultSnapshotBridge
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import com.inkvault.personal.core.storage.AppPreferencesStore
import com.inkvault.personal.core.storage.PrivateStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DiagnosticsUiState(
  val report: VaultIntegrityReport? = null,
  val cloudProviderName: String = "Offline Only",
  val cloudConfigured: Boolean = false,
  val isAuditing: Boolean = false,
  val isRebuildingFts: Boolean = false,
  val isWipingTemp: Boolean = false,
  val isExporting: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
) {
  val events: List<DiagnosticEvent>
    get() = report?.recentEvents.orEmpty()
}

class DiagnosticsViewModel(
  private val appContext: Context,
  private val diagnosticsEngine: VaultDiagnosticsEngine,
  private val databaseBridge: RoomVaultSnapshotBridge,
  private val privateStorage: PrivateStorageManager,
  private val securityVault: SecurityVaultCoordinator,
  private val cloudSyncGateway: CloudSyncGateway,
  private val diagnosticsSink: DiagnosticsSink,
) : ViewModel() {

  private val _uiState =
    MutableStateFlow(
      DiagnosticsUiState(
        cloudProviderName = cloudSyncGateway.providerName,
        cloudConfigured = cloudSyncGateway.isConfigured,
        isAuditing = true,
      )
    )
  val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

  init {
    refreshAudit()
  }

  fun refreshAudit() {
    _uiState.update { it.copy(isAuditing = true, errorMessage = null) }
    viewModelScope.launch {
      val started = System.currentTimeMillis()
      val outcome = runCatching { diagnosticsEngine.runFullIntegrityAudit() }
      outcome.fold(
        onSuccess = { report ->
          diagnosticsSink.recordEvent(
            category = "AUDIT",
            summary =
              "Vault integrity audit (${report.ftsHealth.engineVersion}: ${report.ftsHealth.indexedChaptersCount}/${report.ftsHealth.activeChaptersCount} ch)",
            durationMs = System.currentTimeMillis() - started,
          )
          val updatedReport = report.copy(recentEvents = diagnosticsSink.recentEventsSnapshot())
          _uiState.update {
            it.copy(
              report = updatedReport,
              cloudProviderName = cloudSyncGateway.providerName,
              cloudConfigured = cloudSyncGateway.isConfigured,
              isAuditing = false,
            )
          }
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(
              isAuditing = false,
              errorMessage = t.message ?: "Unable to run vault integrity audit.",
            )
          }
        },
      )
    }
  }

  fun rebuildFtsIndex() {
    _uiState.update { it.copy(isRebuildingFts = true, errorMessage = null, statusMessage = null) }
    viewModelScope.launch {
      val started = System.currentTimeMillis()
      val res = runCatching { databaseBridge.rebuildFtsIndex() }
      res.fold(
        onSuccess = { health ->
          diagnosticsSink.recordEvent(
            category = "FTS",
            summary = "Rebuilt ${health.engineVersion} index (${health.indexedChaptersCount} chapters)",
            durationMs = System.currentTimeMillis() - started,
          )
          _uiState.update {
            it.copy(
              isRebuildingFts = false,
              statusMessage =
                "Rebuilt ${health.engineVersion} index (${health.indexedChaptersCount}/${health.activeChaptersCount} active chapters indexed).",
            )
          }
          refreshAudit()
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(
              isRebuildingFts = false,
              errorMessage = t.message ?: "Failed rebuilding FTS index.",
            )
          }
        },
      )
    }
  }

  fun wipeTempCache() {
    _uiState.update { it.copy(isWipingTemp = true, errorMessage = null, statusMessage = null) }
    viewModelScope.launch {
      val res =
        runCatching {
          withContext(Dispatchers.IO) {
            privateStorage.secureWipeTempDirectory()
            val ocrDir = java.io.File(appContext.cacheDir, "ocr_scans")
            if (ocrDir.exists()) {
              ocrDir.listFiles()?.forEach { it.delete() }
            }
            securityVault.refreshDatabaseAndTempStatus(InkVaultDatabase.DATABASE_NAME)
          }
        }
      res.fold(
        onSuccess = {
          diagnosticsSink.recordEvent(
            category = "STORAGE",
            summary = "Securely wiped temporary cache & scan files",
          )
          _uiState.update {
            it.copy(
              isWipingTemp = false,
              statusMessage = "Temporary cache and OCR scan staging files securely wiped.",
            )
          }
          refreshAudit()
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(isWipingTemp = false, errorMessage = t.message ?: "Failed wiping temp cache.")
          }
        },
      )
    }
  }

  fun clearTelemetry() {
    (diagnosticsSink as? InMemoryDiagnosticsSink)?.clear()
    _uiState.update { current ->
      current.copy(
        report = current.report?.copy(recentEvents = emptyList()),
        statusMessage = "Cleared in-memory diagnostic telemetry.",
      )
    }
  }

  fun exportReportToUri(uri: Uri?) {
    if (uri == null) return
    val currentReport = _uiState.value.report ?: return
    _uiState.update { it.copy(isExporting = true, errorMessage = null, statusMessage = null) }
    viewModelScope.launch {
      val res =
        runCatching {
          withContext(Dispatchers.IO) {
            val payload = diagnosticsEngine.serializeSanitizedReport(currentReport)
            val stream =
              appContext.contentResolver.openOutputStream(uri)
                ?: error("Unable to open destination file for diagnostics report.")
            stream.use { out -> out.write(payload.toByteArray(Charsets.UTF_8)) }
          }
        }
      res.fold(
        onSuccess = {
          diagnosticsSink.recordEvent(
            category = "EXPORT",
            summary = "Exported anonymized diagnostic report JSON",
          )
          _uiState.update {
            it.copy(
              isExporting = false,
              statusMessage = "Exported anonymized diagnostic JSON report (zero prose included).",
            )
          }
          refreshAudit()
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(isExporting = false, errorMessage = t.message ?: "Report export failed.")
          }
        },
      )
    }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  companion object {
    fun factory(
      context: Context,
      databaseBridge: RoomVaultSnapshotBridge,
      securityVault: SecurityVaultCoordinator,
      privateStorage: PrivateStorageManager,
      preferencesStore: AppPreferencesStore,
      backupEngine: InkVaultBackupEngine,
      cloudSyncGateway: CloudSyncGateway,
      diagnosticsSink: DiagnosticsSink,
      appVersionName: String = "1.0.0",
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          val engine =
            VaultDiagnosticsEngine(
              context = context.applicationContext,
              databaseBridge = databaseBridge,
              securityVault = securityVault,
              privateStorage = privateStorage,
              preferencesStore = preferencesStore,
              backupEngine = backupEngine,
              cloudSyncGateway = cloudSyncGateway,
              diagnosticsSink = diagnosticsSink,
              appVersionName = appVersionName,
            )
          return DiagnosticsViewModel(
            appContext = context.applicationContext,
            diagnosticsEngine = engine,
            databaseBridge = databaseBridge,
            privateStorage = privateStorage,
            securityVault = securityVault,
            cloudSyncGateway = cloudSyncGateway,
            diagnosticsSink = diagnosticsSink,
          )
            as T
        }
      }
  }
}
