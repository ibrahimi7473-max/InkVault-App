package com.inkvault.personal.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class AutoLockTimeout(val label: String, val timeoutMillis: Long) {
  IMMEDIATE("Immediate on background", 0L),
  SECONDS_30("After 30 seconds", 30_000L),
  MINUTE_1("After 1 minute", 60_000L),
  MINUTES_5("After 5 minutes", 300_000L),
  MINUTES_15("After 15 minutes", 900_000L),
  NEVER("Manual lock only", -1L),
}

@Serializable
data class SecurityVaultState(
  val isPinConfigured: Boolean = false,
  val isBiometricEnabled: Boolean = false,
  val isBiometricHardwareAvailable: Boolean = false,
  val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.MINUTE_1,
  val isScreenShieldEnabled: Boolean = true,
  val isLocked: Boolean = false,
  val failedAttempts: Int = 0,
  val lockoutUntilMillis: Long = 0L,
  val isDatabaseEncrypted: Boolean = false,
  val isAttachmentEncryptionEnabled: Boolean = true,
  val isKeystoreBacked: Boolean = false,
  val tempFilesBytes: Long = 0L,
)

sealed interface PinVerifyResult {
  data object Success : PinVerifyResult

  data class InvalidPin(val failedAttempts: Int, val remainingBeforeCooldown: Int) : PinVerifyResult

  data class RateLimited(val remainingMillis: Long, val failedAttempts: Int) : PinVerifyResult

  data object NotConfigured : PinVerifyResult
}

sealed interface PinSetupResult {
  data object Success : PinSetupResult

  data class ValidationError(val message: String) : PinSetupResult

  data object WrongCurrentPin : PinSetupResult

  data class RateLimited(val remainingMillis: Long) : PinSetupResult
}
