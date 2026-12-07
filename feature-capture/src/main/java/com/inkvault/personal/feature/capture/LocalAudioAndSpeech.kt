package com.inkvault.personal.feature.capture

import android.content.Context
import android.content.Intent
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.inkvault.personal.core.common.ports.VaultFileCryptoPort
import com.inkvault.personal.core.common.result.AppResult
import java.io.File
import java.util.UUID

class LocalAudioRecorder {
  private var recorder: MediaRecorder? = null
  private var currentFile: File? = null
  private var startedAtMillis: Long = 0L

  val isRecording: Boolean
    get() = recorder != null

  fun startRecording(context: Context, audioDirectory: File): AppResult<File> {
    stopSilently()
    if (!audioDirectory.exists()) audioDirectory.mkdirs()
    val targetFile = File(audioDirectory, "voice_${UUID.randomUUID()}.m4a")
    return runCatching {
        val instance =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context.applicationContext)
          } else {
            @Suppress("DEPRECATION") MediaRecorder()
          }
        instance.apply {
          setAudioSource(MediaRecorder.AudioSource.MIC)
          setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
          setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
          setAudioEncodingBitRate(96_000)
          setAudioSamplingRate(44_100)
          setOutputFile(targetFile.absolutePath)
          prepare()
          start()
        }
        recorder = instance
        currentFile = targetFile
        startedAtMillis = System.currentTimeMillis()
        targetFile
      }
      .fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { error ->
          stopSilently()
          if (targetFile.exists()) targetFile.delete()
          AppResult.Error(
            error.message ?: "Microphone recording unavailable on this device.",
            error,
          )
        },
      )
  }

  fun stopRecording(): Pair<File?, Long> {
    val file = currentFile
    val elapsed = if (startedAtMillis > 0L) System.currentTimeMillis() - startedAtMillis else 0L
    val success =
      runCatching {
          recorder?.stop()
          true
        }
        .getOrDefault(false)
    runCatching { recorder?.release() }
    recorder = null
    currentFile = null
    startedAtMillis = 0L
    if (!success && file != null && file.exists() && file.length() == 0L) {
      file.delete()
      return null to 0L
    }
    return file to elapsed.coerceAtLeast(1_000L)
  }

  fun stopSilently() {
    runCatching { recorder?.stop() }
    runCatching { recorder?.release() }
    recorder = null
    currentFile = null
    startedAtMillis = 0L
  }
}

class LocalAudioPlayer {
  private var player: MediaPlayer? = null
  private var activeDataSource: ByteArrayMediaDataSource? = null
  var activePath: String? = null
    private set

  fun play(
    filePath: String,
    vaultFileCrypto: VaultFileCryptoPort? = null,
    onPrepared: (durationMs: Int) -> Unit,
    onCompleted: () -> Unit,
    onError: (String) -> Unit,
  ) {
    stop()
    val file = File(filePath)
    if (!file.exists()) {
      onError("Audio file no longer exists in private vault.")
      return
    }
    runCatching {
        MediaPlayer().apply {
          if (vaultFileCrypto != null && vaultFileCrypto.isEncryptedFile(file)) {
            val decrypted = vaultFileCrypto.openDecryptingInputStream(file).use { it.readBytes() }
            val dataSource = ByteArrayMediaDataSource(decrypted)
            activeDataSource = dataSource
            setDataSource(dataSource)
          } else {
            setDataSource(filePath)
          }
          prepare()
          setOnCompletionListener {
            stop()
            onCompleted()
          }
          start()
          player = this
          activePath = filePath
          onPrepared(duration.coerceAtLeast(0))
        }
      }
      .onFailure { err ->
        stop()
        onError(err.message ?: "Unable to play audio recording.")
      }
  }

  fun currentPositionMs(): Int = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)

  fun stop() {
    runCatching {
      if (player?.isPlaying == true) {
        player?.stop()
      }
    }
    runCatching { player?.release() }
    runCatching { activeDataSource?.close() }
    activeDataSource = null
    player = null
    activePath = null
  }

  private class ByteArrayMediaDataSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
      if (position >= bytes.size) return -1
      val available = (bytes.size - position).toInt()
      val count = minOf(size, available)
      System.arraycopy(bytes, position.toInt(), buffer, offset, count)
      return count
    }

    override fun getSize(): Long = bytes.size.toLong()

    override fun close() {
      bytes.fill(0)
    }
  }
}

class OfflineSpeechDictationController {
  private var recognizer: SpeechRecognizer? = null

  fun isOfflineRecognizerAvailable(context: Context): Boolean =
    runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

  fun startListening(
    context: Context,
    languageTag: String,
    onPartialText: (String) -> Unit,
    onFinalText: (String) -> Unit,
    onError: (String) -> Unit,
  ) {
    stop()
    if (!isOfflineRecognizerAvailable(context)) {
      onError("On-device speech service is unavailable; enter or paste text below.")
      return
    }
    runCatching {
        val sr = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        sr.setRecognitionListener(
          object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
              val msg =
                when (error) {
                  SpeechRecognizer.ERROR_AUDIO -> "Audio input error."
                  SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Microphone permission required for dictation."
                  SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Try speaking closer or type."
                  SpeechRecognizer.ERROR_NETWORK,
                  SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Offline speech pack not installed for this language; type or record audio."
                  else -> "Speech recognizer stopped (code $error)."
                }
              onError(msg)
            }

            override fun onResults(results: Bundle?) {
              val spoken =
                results
                  ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                  ?.firstOrNull()
                  .orEmpty()
              if (spoken.isNotBlank()) onFinalText(spoken) else onError("No speech detected.")
            }

            override fun onPartialResults(partialResults: Bundle?) {
              val partial =
                partialResults
                  ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                  ?.firstOrNull()
                  .orEmpty()
              if (partial.isNotBlank()) onPartialText(partial)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
          }
        )
        val intent =
          Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
              RecognizerIntent.EXTRA_LANGUAGE_MODEL,
              RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
          }
        sr.startListening(intent)
        recognizer = sr
      }
      .onFailure {
        stop()
        onError(it.message ?: "Unable to start on-device speech recognition.")
      }
  }

  fun stop() {
    runCatching { recognizer?.stopListening() }
    runCatching { recognizer?.destroy() }
    recognizer = null
  }
}

fun formatDurationSeconds(durationMillis: Long): String {
  val totalSec = (durationMillis / 1000L).coerceAtLeast(0L)
  val mins = totalSec / 60L
  val secs = totalSec % 60L
  return "%d:%02d".format(mins, secs)
}
