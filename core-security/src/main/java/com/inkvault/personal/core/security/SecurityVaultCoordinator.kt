package com.inkvault.personal.core.security

import android.content.Context
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.inkvault.personal.core.common.model.AutoLockTimeout
import com.inkvault.personal.core.common.model.PinSetupResult
import com.inkvault.personal.core.common.model.PinVerifyResult
import com.inkvault.personal.core.common.model.SecurityVaultState
import com.inkvault.personal.core.common.ports.SecurityVaultPort
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class PersistedSecurityPrefs(
  val biometricEnabled: Boolean = false,
  val autoLockTimeoutName: String = AutoLockTimeout.MINUTE_1.name,
  val screenShieldEnabled: Boolean = true,
)

class SecurityVaultCoordinator(
  private val context: Context,
  masterKeyWrapperOverride: MasterKeyWrapper? = null,
  private val clock: () -> Long = System::currentTimeMillis,
) : SecurityVaultPort {
  private val json = Json { ignoreUnknownKeys = true }
  private val keysDir: File = File(privateVaultRoot(), "keys").apply { mkdirs() }
  private val prefsFile: File = File(keysDir, "security_prefs.enc")
  private val autoBackupPassFile: File = File(keysDir, "auto_backup_pass.enc")
  private val safetyBackupKeyFile: File = File(keysDir, "safety_backup_key.enc")

  private val masterKeyWrapper: MasterKeyWrapper =
    masterKeyWrapperOverride ?: MasterKeyWrapperFactory.create(context, keysDir)
  private val keyStore: VaultKeyStore = VaultKeyStore(keysDir, masterKeyWrapper)
  val fileCrypto: TinkVaultFileCrypto = TinkVaultFileCrypto(keyStore)
  private val pinManager: PinCredentialManager =
    PinCredentialManager(File(keysDir, "pin_state.enc"), masterKeyWrapper, clock)

  @Volatile private var backgroundedAtMillis: Long? = null
  @Volatile private var databaseEncryptedFlag: Boolean = false
  @Volatile private var tempBytesSnapshot: Long = 0L

  private val _lockedState = MutableStateFlow(pinManager.isPinConfigured())
  val lockedState: StateFlow<Boolean> = _lockedState.asStateFlow()

  private val _securityState = MutableStateFlow(buildStateSnapshot())
  val securityState: StateFlow<SecurityVaultState> = _securityState.asStateFlow()

  override val isLocked: Boolean
    get() = _lockedState.value

  val isKeystoreBacked: Boolean
    get() = keyStore.isKeystoreBacked

  fun createDatabaseOpenHelperFactory(dbName: String): SupportSQLiteOpenHelper.Factory? {
    val passphrase = keyStore.getOrCreateDatabasePassphraseBytes()
    return try {
      val factory = SqlCipherVaultOpener.prepareOpenHelperFactory(context, dbName, passphrase)
      databaseEncryptedFlag = factory != null || SqlCipherVaultOpener.isDatabaseEncryptedOnDisk(context, dbName)
      refreshState()
      factory
    } finally {
      passphrase.fill(0)
    }
  }

  fun refreshDatabaseAndTempStatus(dbName: String) {
    databaseEncryptedFlag = SqlCipherVaultOpener.isDatabaseEncryptedOnDisk(context, dbName)
    tempBytesSnapshot = SecureFileWiper.calculateDirectoryBytes(File(privateVaultRoot(), "temp"))
    refreshState()
  }

  override fun lock() {
    if (!pinManager.isPinConfigured()) return
    _lockedState.value = true
    backgroundedAtMillis = null
    refreshState()
  }

  fun unlockForSession() {
    _lockedState.value = false
    backgroundedAtMillis = null
    refreshState()
  }

  fun onAppBackgrounded(now: Long = clock()) {
    if (!pinManager.isPinConfigured() || _lockedState.value) return
    val prefs = loadSecurityPrefs()
    val timeout =
      AutoLockTimeout.entries.firstOrNull { it.name == prefs.autoLockTimeoutName }
        ?: AutoLockTimeout.MINUTE_1
    if (timeout == AutoLockTimeout.IMMEDIATE) {
      lock()
    } else if (timeout != AutoLockTimeout.NEVER) {
      backgroundedAtMillis = now
    }
  }

  fun onAppForegrounded(now: Long = clock()) {
    if (!pinManager.isPinConfigured()) {
      _lockedState.value = false
      refreshState()
      return
    }
    if (_lockedState.value) {
      refreshState()
      return
    }
    val prefs = loadSecurityPrefs()
    val timeout =
      AutoLockTimeout.entries.firstOrNull { it.name == prefs.autoLockTimeoutName }
        ?: AutoLockTimeout.MINUTE_1
    val bgAt = backgroundedAtMillis
    if (bgAt != null && timeout.timeoutMillis >= 0L && (now - bgAt) >= timeout.timeoutMillis) {
      lock()
    } else {
      backgroundedAtMillis = null
      refreshState()
    }
  }

  fun setPin(newPin: String, currentPin: String? = null): PinSetupResult {
    val result = pinManager.setOrChangePin(newPin = newPin, currentPin = currentPin)
    if (result is PinSetupResult.Success) {
      _lockedState.value = false
    }
    refreshState()
    return result
  }

  fun removePin(currentPin: String): PinSetupResult {
    val result = pinManager.removePin(currentPin)
    if (result is PinSetupResult.Success) {
      val prefs = loadSecurityPrefs()
      saveSecurityPrefs(prefs.copy(biometricEnabled = false))
      _lockedState.value = false
      backgroundedAtMillis = null
    }
    refreshState()
    return result
  }

  fun verifyPinAndUnlock(candidatePin: String): PinVerifyResult {
    val result = pinManager.verifyPin(candidatePin)
    if (result is PinVerifyResult.Success) {
      _lockedState.value = false
      backgroundedAtMillis = null
    }
    refreshState()
    return result
  }

  fun unlockWithBiometricSuccess() {
    pinManager.resetFailuresOnBiometricSuccess()
    _lockedState.value = false
    backgroundedAtMillis = null
    refreshState()
  }

  fun setBiometricEnabled(enabled: Boolean): Boolean {
    if (enabled && (!pinManager.isPinConfigured() || !BiometricPromptHelper.isBiometricAvailable(context))) {
      return false
    }
    val prefs = loadSecurityPrefs()
    saveSecurityPrefs(prefs.copy(biometricEnabled = enabled))
    refreshState()
    return true
  }

  fun setAutoLockTimeout(timeout: AutoLockTimeout) {
    val prefs = loadSecurityPrefs()
    saveSecurityPrefs(prefs.copy(autoLockTimeoutName = timeout.name))
    refreshState()
  }

  fun setScreenShieldEnabled(enabled: Boolean) {
    val prefs = loadSecurityPrefs()
    saveSecurityPrefs(prefs.copy(screenShieldEnabled = enabled))
    refreshState()
  }

  suspend fun secureWipeTempAndLegacyMedia(): Int {
    val tempDir = File(privateVaultRoot(), "temp")
    fileCrypto.secureWipeDirectoryContents(tempDir)
    var migrated = 0
    for (folder in listOf("covers", "attachments", "audio", "fonts")) {
      migrated += fileCrypto.migrateDirectoryToEncrypted(File(privateVaultRoot(), folder))
    }
    tempBytesSnapshot = SecureFileWiper.calculateDirectoryBytes(tempDir)
    refreshState()
    return migrated
  }

  fun privateVaultRoot(): File {
    val dir = File(context.filesDir, "inkvault_vault")
    if (!dir.exists()) {
      dir.mkdirs()
    }
    return dir
  }

  fun hasAutoBackupPassphrase(): Boolean =
    autoBackupPassFile.exists() && autoBackupPassFile.length() > 0L

  fun setAutoBackupPassphrase(passphrase: String): Boolean {
    if (passphrase.length < 6) return false
    keysDir.mkdirs()
    val plain = passphrase.toByteArray(Charsets.UTF_8)
    val encrypted =
      try {
        masterKeyWrapper.encrypt(plain, BACKUP_PASS_AAD)
      } finally {
        plain.fill(0)
      }
    writeProtectedKeyFile(autoBackupPassFile, encrypted)
    return true
  }

  fun getAutoBackupPassphrase(): CharArray? {
    if (!hasAutoBackupPassphrase()) return null
    return runCatching {
        val plain = masterKeyWrapper.decrypt(autoBackupPassFile.readBytes(), BACKUP_PASS_AAD)
        try {
          String(plain, Charsets.UTF_8).toCharArray()
        } finally {
          plain.fill(0)
        }
      }
      .getOrNull()
  }

  fun clearAutoBackupPassphrase() {
    if (autoBackupPassFile.exists()) {
      SecureFileWiper.wipeFile(autoBackupPassFile)
    }
  }

  @Synchronized
  fun getOrCreateSafetyBackupPassphrase(): CharArray {
    if (safetyBackupKeyFile.exists() && safetyBackupKeyFile.length() > 0L) {
      val decrypted =
        runCatching {
          val plain = masterKeyWrapper.decrypt(safetyBackupKeyFile.readBytes(), SAFETY_KEY_AAD)
          try {
            String(plain, Charsets.UTF_8).toCharArray()
          } finally {
            plain.fill(0)
          }
        }
      if (decrypted.isSuccess) return decrypted.getOrThrow()
    }
    keysDir.mkdirs()
    val randomBytes = ByteArray(24)
    java.security.SecureRandom().nextBytes(randomBytes)
    val generated = "safety_" + randomBytes.joinToString("") { "%02x".format(it) }
    randomBytes.fill(0)
    val plain = generated.toByteArray(Charsets.UTF_8)
    val encrypted =
      try {
        masterKeyWrapper.encrypt(plain, SAFETY_KEY_AAD)
      } finally {
        plain.fill(0)
      }
    writeProtectedKeyFile(safetyBackupKeyFile, encrypted)
    return generated.toCharArray()
  }

  private fun writeProtectedKeyFile(target: File, encrypted: ByteArray) {
    val tmp = File(keysDir, "${target.name}.tmp")
    tmp.writeBytes(encrypted)
    if (target.exists()) {
      SecureFileWiper.wipeFile(target)
    }
    if (!tmp.renameTo(target)) {
      target.writeBytes(encrypted)
      SecureFileWiper.wipeFile(tmp)
    }
  }

  private fun refreshState() {
    _securityState.value = buildStateSnapshot()
  }

  private fun buildStateSnapshot(): SecurityVaultState {
    val prefs = loadSecurityPrefs()
    val pinState = pinManager.currentState()
    val timeout =
      AutoLockTimeout.entries.firstOrNull { it.name == prefs.autoLockTimeoutName }
        ?: AutoLockTimeout.MINUTE_1
    val bioAvail = BiometricPromptHelper.isBiometricAvailable(context)
    return SecurityVaultState(
      isPinConfigured = pinState.isConfigured,
      isBiometricEnabled = prefs.biometricEnabled && pinState.isConfigured && bioAvail,
      isBiometricHardwareAvailable = bioAvail,
      autoLockTimeout = timeout,
      isScreenShieldEnabled = prefs.screenShieldEnabled,
      isLocked = _lockedState.value && pinState.isConfigured,
      failedAttempts = pinState.failedAttempts,
      lockoutUntilMillis = pinState.lockoutUntilMillis,
      isDatabaseEncrypted = databaseEncryptedFlag,
      isAttachmentEncryptionEnabled = fileCrypto.isEncryptionActive,
      isKeystoreBacked = keyStore.isKeystoreBacked,
      tempFilesBytes = tempBytesSnapshot,
    )
  }

  private fun loadSecurityPrefs(): PersistedSecurityPrefs {
    if (!prefsFile.exists() || prefsFile.length() == 0L) return PersistedSecurityPrefs()
    return runCatching {
        val plain = masterKeyWrapper.decrypt(prefsFile.readBytes(), PREFS_AAD)
        try {
          json.decodeFromString<PersistedSecurityPrefs>(plain.toString(Charsets.UTF_8))
        } finally {
          plain.fill(0)
        }
      }
      .getOrDefault(PersistedSecurityPrefs())
  }

  private fun saveSecurityPrefs(prefs: PersistedSecurityPrefs) {
    keysDir.mkdirs()
    val plain = json.encodeToString(prefs).toByteArray(Charsets.UTF_8)
    val encrypted =
      try {
        masterKeyWrapper.encrypt(plain, PREFS_AAD)
      } finally {
        plain.fill(0)
      }
    val tmp = File(keysDir, "${prefsFile.name}.tmp")
    tmp.writeBytes(encrypted)
    if (prefsFile.exists()) {
      SecureFileWiper.wipeFile(prefsFile)
    }
    if (!tmp.renameTo(prefsFile)) {
      prefsFile.writeBytes(encrypted)
      SecureFileWiper.wipeFile(tmp)
    }
  }

  companion object {
    private val PREFS_AAD = "inkvault_security_prefs_v1".toByteArray(Charsets.UTF_8)
    private val BACKUP_PASS_AAD = "inkvault_auto_backup_pass_v1".toByteArray(Charsets.UTF_8)
    private val SAFETY_KEY_AAD = "inkvault_safety_backup_key_v1".toByteArray(Charsets.UTF_8)
  }
}
