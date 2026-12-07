package com.inkvault.personal.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.AuthorProfile
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.ports.DiagnosticsSink
import com.inkvault.personal.core.common.ports.NoOpDiagnosticsSink
import com.inkvault.personal.core.storage.AppPreferencesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthorProfileUiState(
  val authorName: String = "",
  val penName: String = "",
  val vaultSignature: String = "InkVault Personal Edition",
  val preferredScript: ScriptDirection = ScriptDirection.MIXED,
  val isSaving: Boolean = false,
  val statusMessage: String? = null,
)

class AuthorProfileViewModel(
  private val preferencesStore: AppPreferencesStore,
  private val diagnosticsSink: DiagnosticsSink = NoOpDiagnosticsSink(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(AuthorProfileUiState())
  val uiState: StateFlow<AuthorProfileUiState> = _uiState.asStateFlow()

  private var initializedFromStore = false

  init {
    viewModelScope.launch {
      preferencesStore.authorProfile.collectLatest { saved ->
        if (!initializedFromStore) {
          initializedFromStore = true
          _uiState.update {
            it.copy(
              authorName = saved.authorName,
              penName = saved.penName,
              vaultSignature = saved.vaultSignature,
              preferredScript = saved.preferredScript,
            )
          }
        }
      }
    }
  }

  fun updateAuthorName(value: String) {
    _uiState.update { it.copy(authorName = value, statusMessage = null) }
  }

  fun updatePenName(value: String) {
    _uiState.update { it.copy(penName = value, statusMessage = null) }
  }

  fun updateVaultSignature(value: String) {
    _uiState.update { it.copy(vaultSignature = value, statusMessage = null) }
  }

  fun selectPreferredScript(script: ScriptDirection) {
    _uiState.update { it.copy(preferredScript = script, statusMessage = null) }
  }

  fun saveProfile() {
    val current = _uiState.value
    _uiState.update { it.copy(isSaving = true, statusMessage = null) }
    viewModelScope.launch {
      preferencesStore.saveAuthorProfile(
        AuthorProfile(
          authorName = current.authorName.trim(),
          penName = current.penName.trim(),
          vaultSignature = current.vaultSignature.trim().ifBlank { "InkVault Personal Edition" },
          preferredScript = current.preferredScript,
        )
      )
      diagnosticsSink.recordEvent(
        category = "PROFILE",
        summary = "Updated local author identity & default script (${current.preferredScript.name})",
      )
      _uiState.update {
        it.copy(
          isSaving = false,
          statusMessage = "Author profile saved locally for new manuscripts and PDFs.",
        )
      }
    }
  }

  companion object {
    fun factory(
      preferencesStore: AppPreferencesStore,
      diagnosticsSink: DiagnosticsSink = NoOpDiagnosticsSink(),
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return AuthorProfileViewModel(
            preferencesStore = preferencesStore,
            diagnosticsSink = diagnosticsSink,
          )
            as T
        }
      }
  }
}
