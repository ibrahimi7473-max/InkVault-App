package com.inkvault.personal.core.common.ports

import com.inkvault.personal.core.common.result.AppResult

/**
 * Provider-independent contracts keeping optional cloud, OCR, speech, and diagnostics modules
 * completely decoupled from the offline core.
 */
interface CloudSyncGateway {
  val providerName: String
  val isConfigured: Boolean

  suspend fun checkConnection(): AppResult<Boolean>
}

class OfflineOnlyCloudGateway : CloudSyncGateway {
  override val providerName: String = "Offline Only"
  override val isConfigured: Boolean = false

  override suspend fun checkConnection(): AppResult<Boolean> = AppResult.Success(false)
}

interface OcrEnginePort {
  val engineName: String
  val isOfflineCapable: Boolean

  suspend fun extractText(imageBytes: ByteArray, languageHint: String): AppResult<String>
}

interface SpeechTranscriptionPort {
  val providerName: String
  val isOfflineCapable: Boolean
  val isConfigured: Boolean

  fun estimateCostUsd(durationSeconds: Int): Double

  suspend fun transcribeAudio(audioFilePath: String, languageTag: String): AppResult<String>
}

class DisabledCloudSpeechTranscriptionPort : SpeechTranscriptionPort {
  override val providerName: String = "Offline Only (Cloud STT Disabled)"
  override val isOfflineCapable: Boolean = false
  override val isConfigured: Boolean = false

  override fun estimateCostUsd(durationSeconds: Int): Double = 0.0

  override suspend fun transcribeAudio(
    audioFilePath: String,
    languageTag: String,
  ): AppResult<String> =
    AppResult.Error("Optional cloud speech transcription is disabled until configured.")
}

interface DiagnosticsSink {
  val isEnabled: Boolean

  fun recordEvent(category: String, summary: String, durationMs: Long? = null)

  fun recentEventsSnapshot(): List<com.inkvault.personal.core.common.model.DiagnosticEvent> =
    emptyList()
}

class NoOpDiagnosticsSink : DiagnosticsSink {
  override val isEnabled: Boolean = false

  override fun recordEvent(category: String, summary: String, durationMs: Long?) = Unit
}

class InMemoryDiagnosticsSink(
  private val maxEvents: Int = 100,
) : DiagnosticsSink {
  override val isEnabled: Boolean = true

  private val lock = Any()
  private val buffer = ArrayDeque<com.inkvault.personal.core.common.model.DiagnosticEvent>()
  private val _events =
    kotlinx.coroutines.flow.MutableStateFlow<
      List<com.inkvault.personal.core.common.model.DiagnosticEvent>
    >(emptyList())
  val events:
    kotlinx.coroutines.flow.StateFlow<
      List<com.inkvault.personal.core.common.model.DiagnosticEvent>
    > = _events

  override fun recordEvent(category: String, summary: String, durationMs: Long?) {
    val event =
      com.inkvault.personal.core.common.model.DiagnosticEvent(
        id = java.util.UUID.randomUUID().toString(),
        timestampMillis = System.currentTimeMillis(),
        category = category.take(40),
        summary = summary.take(240),
        durationMs = durationMs,
      )
    val snapshot =
      synchronized(lock) {
        buffer.addFirst(event)
        while (buffer.size > maxEvents) {
          buffer.removeLast()
        }
        buffer.toList()
      }
    _events.value = snapshot
  }

  override fun recentEventsSnapshot(): List<com.inkvault.personal.core.common.model.DiagnosticEvent> =
    synchronized(lock) { buffer.toList() }

  fun clear() {
    synchronized(lock) { buffer.clear() }
    _events.value = emptyList()
  }
}

interface SecurityVaultPort {
  val isLocked: Boolean

  fun lock()
}

interface VaultFileCryptoPort {
  val isEncryptionActive: Boolean

  fun isEncryptedFile(file: java.io.File): Boolean

  fun openDecryptingInputStream(file: java.io.File): java.io.InputStream

  fun openEncryptingOutputStream(file: java.io.File): java.io.OutputStream

  suspend fun readDecryptedBytes(file: java.io.File): ByteArray

  suspend fun writeEncryptedBytes(file: java.io.File, plainBytes: ByteArray): AppResult<Unit>

  suspend fun encryptExistingFileInPlace(file: java.io.File): AppResult<Unit>

  suspend fun secureWipeFile(file: java.io.File)

  suspend fun secureWipeDirectoryContents(directory: java.io.File)
}

