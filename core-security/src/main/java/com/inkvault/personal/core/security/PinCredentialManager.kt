package com.inkvault.personal.core.security

import com.inkvault.personal.core.common.model.PinSetupResult
import com.inkvault.personal.core.common.model.PinVerifyResult
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PinCredentialState(
  val saltBase64: String? = null,
  val hashBase64: String? = null,
  val iterations: Int = PBKDF2_ITERATIONS,
  val failedAttempts: Int = 0,
  val lockoutUntilMillis: Long = 0L,
) {
  val isConfigured: Boolean
    get() = !saltBase64.isNullOrBlank() && !hashBase64.isNullOrBlank()

  companion object {
    const val PBKDF2_ITERATIONS = 120_000
  }
}

class PinCredentialManager(
  private val stateFile: File,
  private val masterKeyWrapper: MasterKeyWrapper,
  private val clock: () -> Long = System::currentTimeMillis,
) {
  private val json = Json { ignoreUnknownKeys = true }
  private val random = SecureRandom()

  @Synchronized
  fun currentState(): PinCredentialState = loadState()

  @Synchronized
  fun isPinConfigured(): Boolean = loadState().isConfigured

  @Synchronized
  fun setOrChangePin(newPin: String, currentPin: String? = null): PinSetupResult {
    if (!PIN_FORMAT_REGEX.matches(newPin)) {
      return PinSetupResult.ValidationError("PIN must be 4 to 12 digits.")
    }
    val state = loadState()
    if (state.isConfigured) {
      val now = clock()
      if (now < state.lockoutUntilMillis) {
        return PinSetupResult.RateLimited(state.lockoutUntilMillis - now)
      }
      if (currentPin.isNullOrBlank() || !matchesStoredPin(currentPin, state)) {
        recordFailureLocked(state, now)
        return PinSetupResult.WrongCurrentPin
      }
    }

    val salt = ByteArray(16).also { random.nextBytes(it) }
    val hash = derivePinHash(newPin, salt, PinCredentialState.PBKDF2_ITERATIONS)
    val updated =
      PinCredentialState(
        saltBase64 = Base64.getEncoder().encodeToString(salt),
        hashBase64 = Base64.getEncoder().encodeToString(hash),
        iterations = PinCredentialState.PBKDF2_ITERATIONS,
        failedAttempts = 0,
        lockoutUntilMillis = 0L,
      )
    salt.fill(0)
    hash.fill(0)
    saveState(updated)
    return PinSetupResult.Success
  }

  @Synchronized
  fun removePin(currentPin: String): PinSetupResult {
    val state = loadState()
    if (!state.isConfigured) return PinSetupResult.Success
    val now = clock()
    if (now < state.lockoutUntilMillis) {
      return PinSetupResult.RateLimited(state.lockoutUntilMillis - now)
    }
    if (!matchesStoredPin(currentPin, state)) {
      recordFailureLocked(state, now)
      return PinSetupResult.WrongCurrentPin
    }
    saveState(PinCredentialState())
    return PinSetupResult.Success
  }

  @Synchronized
  fun verifyPin(candidatePin: String): PinVerifyResult {
    val state = loadState()
    if (!state.isConfigured) return PinVerifyResult.NotConfigured

    val now = clock()
    if (now < state.lockoutUntilMillis) {
      return PinVerifyResult.RateLimited(
        remainingMillis = state.lockoutUntilMillis - now,
        failedAttempts = state.failedAttempts,
      )
    }

    if (matchesStoredPin(candidatePin, state)) {
      if (state.failedAttempts != 0 || state.lockoutUntilMillis != 0L) {
        saveState(state.copy(failedAttempts = 0, lockoutUntilMillis = 0L))
      }
      return PinVerifyResult.Success
    }

    val updated = recordFailureLocked(state, now)
    return if (updated.lockoutUntilMillis > now) {
      PinVerifyResult.RateLimited(
        remainingMillis = updated.lockoutUntilMillis - now,
        failedAttempts = updated.failedAttempts,
      )
    } else {
      PinVerifyResult.InvalidPin(
        failedAttempts = updated.failedAttempts,
        remainingBeforeCooldown = (MAX_UNTHROTTLED_ATTEMPTS - updated.failedAttempts).coerceAtLeast(0),
      )
    }
  }

  @Synchronized
  fun resetFailuresOnBiometricSuccess() {
    val state = loadState()
    if (state.failedAttempts != 0 || state.lockoutUntilMillis != 0L) {
      saveState(state.copy(failedAttempts = 0, lockoutUntilMillis = 0L))
    }
  }

  private fun recordFailureLocked(state: PinCredentialState, now: Long): PinCredentialState {
    val nextAttempts = state.failedAttempts + 1
    val cooldownMs =
      when {
        nextAttempts < MAX_UNTHROTTLED_ATTEMPTS -> 0L
        nextAttempts == MAX_UNTHROTTLED_ATTEMPTS -> 15_000L
        nextAttempts <= 5 -> 60_000L
        else -> 300_000L
      }
    val nextLockoutUntil = if (cooldownMs > 0L) now + cooldownMs else 0L
    val updated = state.copy(failedAttempts = nextAttempts, lockoutUntilMillis = nextLockoutUntil)
    saveState(updated)
    return updated
  }

  private fun matchesStoredPin(candidatePin: String, state: PinCredentialState): Boolean {
    if (!PIN_FORMAT_REGEX.matches(candidatePin)) return false
    val saltB64 = state.saltBase64 ?: return false
    val hashB64 = state.hashBase64 ?: return false
    val salt = Base64.getDecoder().decode(saltB64)
    val expected = Base64.getDecoder().decode(hashB64)
    val actual = derivePinHash(candidatePin, salt, state.iterations)
    return try {
      MessageDigest.isEqual(expected, actual)
    } finally {
      salt.fill(0)
      expected.fill(0)
      actual.fill(0)
    }
  }

  private fun derivePinHash(pin: String, salt: ByteArray, iterations: Int): ByteArray {
    val chars = pin.toCharArray()
    val spec = PBEKeySpec(chars, salt, iterations, 256)
    return try {
      SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
      chars.fill('\u0000')
      spec.clearPassword()
    }
  }

  private fun loadState(): PinCredentialState {
    if (!stateFile.exists() || stateFile.length() == 0L) return PinCredentialState()
    return runCatching {
        val encrypted = stateFile.readBytes()
        val plain = masterKeyWrapper.decrypt(encrypted, STATE_AAD)
        try {
          json.decodeFromString<PinCredentialState>(plain.toString(Charsets.UTF_8))
        } finally {
          plain.fill(0)
        }
      }
      .getOrDefault(PinCredentialState())
  }

  private fun saveState(state: PinCredentialState) {
    stateFile.parentFile?.mkdirs()
    val plain = json.encodeToString(state).toByteArray(Charsets.UTF_8)
    val encrypted =
      try {
        masterKeyWrapper.encrypt(plain, STATE_AAD)
      } finally {
        plain.fill(0)
      }
    val tmp = File(stateFile.parentFile, "${stateFile.name}.tmp")
    tmp.writeBytes(encrypted)
    if (stateFile.exists()) {
      SecureFileWiper.wipeFile(stateFile)
    }
    if (!tmp.renameTo(stateFile)) {
      stateFile.writeBytes(encrypted)
      SecureFileWiper.wipeFile(tmp)
    }
  }

  companion object {
    const val MAX_UNTHROTTLED_ATTEMPTS = 3
    private val PIN_FORMAT_REGEX = Regex("^\\d{4,12}$")
    private val STATE_AAD = "inkvault_pin_state_v1".toByteArray(Charsets.UTF_8)
  }
}
