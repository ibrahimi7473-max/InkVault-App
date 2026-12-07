package com.inkvault.personal.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.AutoLockTimeout
import com.inkvault.personal.core.common.model.PinSetupResult
import com.inkvault.personal.core.common.model.PinVerifyResult
import com.inkvault.personal.core.common.model.SecurityVaultState
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PinDialogMode {
  SETUP,
  CHANGE,
  REMOVE,
}

data class SecurityUiState(
  val vault: SecurityVaultState = SecurityVaultState(),
  val enteredUnlockPin: String = "",
  val unlockError: String? = null,
  val cooldownRemainingSeconds: Int = 0,
  val activePinDialog: PinDialogMode? = null,
  val pinDialogError: String? = null,
  val statusMessage: String? = null,
  val isWipingOrMigrating: Boolean = false,
)

class SecuritySettingsViewModel(
  private val securityVault: SecurityVaultCoordinator,
  private val databaseName: String,
  private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SecurityUiState(vault = securityVault.securityState.value))
  val uiState: StateFlow<SecurityUiState> = _uiState.asStateFlow()

  init {
    securityVault.refreshDatabaseAndTempStatus(databaseName)
    viewModelScope.launch {
      securityVault.securityState.collectLatest { vaultState ->
        syncVaultSnapshot(vaultState)
        if (vaultState.lockoutUntilMillis > clock()) {
          while (true) {
            val lockoutUntil = _uiState.value.vault.lockoutUntilMillis
            val remaining = remainingSeconds(lockoutUntil)
            if (_uiState.value.cooldownRemainingSeconds != remaining) {
              _uiState.update { current ->
                current.copy(
                  cooldownRemainingSeconds = remaining,
                  unlockError =
                    if (remaining == 0 && current.unlockError?.startsWith("Too many attempts") == true) {
                      null
                    } else {
                      current.unlockError
                    },
                )
              }
            }
            if (remaining <= 0) break
            delay(500L)
          }
        }
      }
    }
  }

  private fun syncVaultSnapshot(vaultState: SecurityVaultState = securityVault.securityState.value) {
    val cooldownSec = remainingSeconds(vaultState.lockoutUntilMillis)
    _uiState.update {
      it.copy(
        vault = vaultState,
        cooldownRemainingSeconds = cooldownSec,
        enteredUnlockPin = if (!vaultState.isLocked) "" else it.enteredUnlockPin,
        unlockError = if (!vaultState.isLocked) null else it.unlockError,
      )
    }
  }

  fun appendUnlockDigit(digit: Char) {
    if (!digit.isDigit()) return
    _uiState.update { current ->
      if (current.enteredUnlockPin.length >= 12) current
      else current.copy(enteredUnlockPin = current.enteredUnlockPin + digit, unlockError = null)
    }
  }

  fun backspaceUnlockDigit() {
    _uiState.update { current ->
      if (current.enteredUnlockPin.isEmpty()) current
      else current.copy(enteredUnlockPin = current.enteredUnlockPin.dropLast(1), unlockError = null)
    }
  }

  fun clearUnlockPin() {
    _uiState.update { it.copy(enteredUnlockPin = "", unlockError = null) }
  }

  fun submitUnlockPin() {
    val candidate = _uiState.value.enteredUnlockPin
    if (candidate.length < 4) {
      _uiState.update { it.copy(unlockError = "Enter at least 4 digits.") }
      return
    }
    when (val res = securityVault.verifyPinAndUnlock(candidate)) {
      is PinVerifyResult.Success -> {
        _uiState.update {
          it.copy(enteredUnlockPin = "", unlockError = null, cooldownRemainingSeconds = 0)
        }
        syncVaultSnapshot()
      }
      is PinVerifyResult.InvalidPin -> {
        val hint =
          if (res.remainingBeforeCooldown > 0) {
            "Incorrect PIN (${res.remainingBeforeCooldown} attempt(s) left before cooldown)."
          } else {
            "Incorrect PIN."
          }
        _uiState.update { it.copy(enteredUnlockPin = "", unlockError = hint) }
        syncVaultSnapshot()
      }
      is PinVerifyResult.RateLimited -> {
        val sec = ((res.remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
        _uiState.update {
          it.copy(
            enteredUnlockPin = "",
            cooldownRemainingSeconds = sec,
            unlockError = "Too many attempts. Wait ${sec}s before retrying.",
          )
        }
        syncVaultSnapshot()
      }
      is PinVerifyResult.NotConfigured -> {
        securityVault.unlockForSession()
        _uiState.update { it.copy(enteredUnlockPin = "", unlockError = null) }
        syncVaultSnapshot()
      }
    }
  }

  fun onBiometricUnlockSucceeded() {
    securityVault.unlockWithBiometricSuccess()
    _uiState.update { it.copy(enteredUnlockPin = "", unlockError = null) }
    syncVaultSnapshot()
  }

  fun onBiometricPromptError(message: String) {
    _uiState.update { it.copy(unlockError = message) }
  }

  fun openPinDialog(mode: PinDialogMode) {
    _uiState.update { it.copy(activePinDialog = mode, pinDialogError = null) }
  }

  fun dismissPinDialog() {
    _uiState.update { it.copy(activePinDialog = null, pinDialogError = null) }
  }

  fun submitPinDialog(currentPin: String, newPin: String, confirmPin: String) {
    val mode = _uiState.value.activePinDialog ?: return
    when (mode) {
      PinDialogMode.SETUP -> {
        if (newPin != confirmPin) {
          _uiState.update { it.copy(pinDialogError = "PIN entries do not match.") }
          return
        }
        when (val res = securityVault.setPin(newPin = newPin, currentPin = null)) {
          is PinSetupResult.Success -> {
            _uiState.update {
              it.copy(
                activePinDialog = null,
                pinDialogError = null,
                statusMessage = "Vault PIN enabled and hardware-wrapped.",
              )
            }
            syncVaultSnapshot()
          }
          is PinSetupResult.ValidationError ->
            _uiState.update { it.copy(pinDialogError = res.message) }
          else ->
            _uiState.update { it.copy(pinDialogError = "Unable to save PIN.") }
        }
      }
      PinDialogMode.CHANGE -> {
        if (newPin != confirmPin) {
          _uiState.update { it.copy(pinDialogError = "New PIN entries do not match.") }
          return
        }
        when (val res = securityVault.setPin(newPin = newPin, currentPin = currentPin)) {
          is PinSetupResult.Success -> {
            _uiState.update {
              it.copy(
                activePinDialog = null,
                pinDialogError = null,
                statusMessage = "Vault PIN updated successfully.",
              )
            }
            syncVaultSnapshot()
          }
          is PinSetupResult.WrongCurrentPin ->
            _uiState.update { it.copy(pinDialogError = "Current PIN is incorrect.") }
          is PinSetupResult.RateLimited -> {
            val sec = ((res.remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
            _uiState.update { it.copy(pinDialogError = "Rate-limited. Try again in ${sec}s.") }
          }
          is PinSetupResult.ValidationError ->
            _uiState.update { it.copy(pinDialogError = res.message) }
        }
      }
      PinDialogMode.REMOVE -> {
        when (val res = securityVault.removePin(currentPin = currentPin)) {
          is PinSetupResult.Success -> {
            _uiState.update {
              it.copy(
                activePinDialog = null,
                pinDialogError = null,
                statusMessage = "Vault PIN lock removed. Storage remains encrypted.",
              )
            }
            syncVaultSnapshot()
          }
          is PinSetupResult.WrongCurrentPin ->
            _uiState.update { it.copy(pinDialogError = "Current PIN is incorrect.") }
          is PinSetupResult.RateLimited -> {
            val sec = ((res.remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
            _uiState.update { it.copy(pinDialogError = "Rate-limited. Try again in ${sec}s.") }
          }
          is PinSetupResult.ValidationError ->
            _uiState.update { it.copy(pinDialogError = res.message) }
        }
      }
    }
  }

  fun setBiometricEnabled(enabled: Boolean) {
    val applied = securityVault.setBiometricEnabled(enabled)
    syncVaultSnapshot()
    _uiState.update {
      it.copy(
        statusMessage =
          if (applied) {
            if (enabled) "Biometric unlock enabled." else "Biometric unlock disabled."
          } else {
            "Configure a Vault PIN and enroll device biometrics first."
          }
      )
    }
  }

  fun setAutoLockTimeout(timeout: AutoLockTimeout) {
    securityVault.setAutoLockTimeout(timeout)
    syncVaultSnapshot()
    _uiState.update { it.copy(statusMessage = "Auto-lock set: ${timeout.label}.") }
  }

  fun setScreenShieldEnabled(enabled: Boolean) {
    securityVault.setScreenShieldEnabled(enabled)
    syncVaultSnapshot()
    _uiState.update {
      it.copy(
        statusMessage =
          if (enabled) "App-switcher privacy shield enabled." else "Screen privacy shield disabled."
      )
    }
  }

  fun lockVaultNow() {
    if (!securityVault.securityState.value.isPinConfigured) {
      _uiState.update { it.copy(statusMessage = "Set a Vault PIN first before locking.") }
      return
    }
    securityVault.lock()
    syncVaultSnapshot()
  }

  fun wipeTempAndEncryptLegacyMedia() {
    if (_uiState.value.isWipingOrMigrating) return
    _uiState.update { it.copy(isWipingOrMigrating = true) }
    viewModelScope.launch {
      val encryptedCount = securityVault.secureWipeTempAndLegacyMedia()
      securityVault.refreshDatabaseAndTempStatus(databaseName)
      _uiState.update {
        it.copy(
          isWipingOrMigrating = false,
          statusMessage =
            if (encryptedCount > 0) {
              "Wiped temp files and encrypted $encryptedCount media file(s)."
            } else {
              "Temporary files securely wiped. All vault media verified encrypted."
            },
        )
      }
    }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  private fun remainingSeconds(lockoutUntilMillis: Long): Int {
    val diff = lockoutUntilMillis - clock()
    return if (diff > 0L) ((diff + 999L) / 1000L).toInt() else 0
  }

  companion object {
    fun factory(
      securityVault: SecurityVaultCoordinator,
      databaseName: String,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return SecuritySettingsViewModel(
            securityVault = securityVault,
            databaseName = databaseName,
          )
            as T
        }
      }
  }
}
