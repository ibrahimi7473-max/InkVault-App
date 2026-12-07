package com.inkvault.personal.feature.capture

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.common.result.AppResult
import androidx.compose.runtime.rememberCoroutineScope
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun QuickCaptureComposerDialog(
  initialKind: CaptureKind,
  audioDirectory: File?,
  cloudSpeechConfigured: Boolean = false,
  cloudSpeechProviderLabel: String = "Offline Only (Cloud STT Disabled)",
  onDismiss: () -> Unit,
  onSaveCapture:
    (
      title: String,
      body: String,
      kind: CaptureKind,
      audioPath: String?,
      audioDurationMillis: Long,
    ) -> Unit,
) {
  val context = LocalContext.current
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  var selectedKind by remember(initialKind) { mutableStateOf(initialKind) }
  var titleText by remember { mutableStateOf("") }
  var bodyText by remember { mutableStateOf("") }
  var speechLanguageTag by remember { mutableStateOf("ur-PK") }
  var isListeningSpeech by remember { mutableStateOf(false) }
  var isRecordingAudio by remember { mutableStateOf(false) }
  var recordingElapsedMs by remember { mutableLongStateOf(0L) }
  var recordedAudioPath by remember { mutableStateOf<String?>(null) }
  var recordedDurationMs by remember { mutableLongStateOf(0L) }
  var hardwareMessage by remember { mutableStateOf<String?>(null) }
  var pendingMicAction by remember { mutableStateOf<CaptureKind?>(null) }
  var isPreviewPlaying by remember { mutableStateOf(false) }

  val vaultFileCrypto = LocalVaultFileCrypto.current
  val coroutineScope = rememberCoroutineScope()
  val audioRecorder = remember { LocalAudioRecorder() }
  val previewPlayer = remember { LocalAudioPlayer() }
  val speechController = remember { OfflineSpeechDictationController() }

  DisposableEffect(Unit) {
    onDispose {
      speechController.stop()
      previewPlayer.stop()
      audioRecorder.stopSilently()
    }
  }

  LaunchedEffect(isRecordingAudio) {
    val start = System.currentTimeMillis()
    while (isRecordingAudio) {
      recordingElapsedMs = System.currentTimeMillis() - start
      delay(250L)
    }
  }

  fun startDictationNow() {
    hardwareMessage = null
    isListeningSpeech = true
    speechController.startListening(
      context = context,
      languageTag = speechLanguageTag,
      onPartialText = { partial ->
        if (partial.isNotBlank()) {
          bodyText = partial
        }
      },
      onFinalText = { spoken ->
        isListeningSpeech = false
        bodyText =
          if (bodyText.isBlank()) spoken else "${bodyText.trim()} $spoken"
      },
      onError = { err ->
        isListeningSpeech = false
        hardwareMessage = err
      },
    )
  }

  fun startAudioRecordingNow() {
    val dir = audioDirectory
    if (dir == null) {
      hardwareMessage = "Private audio vault directory unavailable."
      return
    }
    previewPlayer.stop()
    isPreviewPlaying = false
    hardwareMessage = null
    when (val res = audioRecorder.startRecording(context, dir)) {
      is AppResult.Success -> {
        isRecordingAudio = true
        recordingElapsedMs = 0L
      }
      is AppResult.Error -> {
        isRecordingAudio = false
        hardwareMessage = res.message
      }
    }
  }

  val hasRegistryOwner = LocalActivityResultRegistryOwner.current != null
  val permissionLauncher =
    if (hasRegistryOwner) {
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
          when (action) {
            CaptureKind.VOICE_TO_TEXT -> startDictationNow()
            CaptureKind.AUDIO -> startAudioRecordingNow()
            else -> Unit
          }
        } else {
          hardwareMessage =
            "Microphone permission denied. You can still type or paste thoughts offline."
        }
      }
    } else {
      null
    }

  fun requestMicThenRun(action: CaptureKind) {
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) {
      when (action) {
        CaptureKind.VOICE_TO_TEXT -> startDictationNow()
        CaptureKind.AUDIO -> startAudioRecordingNow()
        else -> Unit
      }
    } else if (permissionLauncher != null) {
      pendingMicAction = action
      permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    } else {
      hardwareMessage =
        "Microphone permission required for live capture; type or attach notes below."
    }
  }

  AlertDialog(
    onDismissRequest = {
      speechController.stop()
      audioRecorder.stopSilently()
      onDismiss()
    },
    modifier = Modifier.testTag("quick_capture_dialog"),
    title = { Text("Quick Capture") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
      ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
          item {
            FilterChip(
              selected = selectedKind == CaptureKind.TEXT,
              onClick = { selectedKind = CaptureKind.TEXT },
              label = { Text("Text") },
              leadingIcon = {
                Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
              },
              modifier = Modifier.testTag("capture_mode_TEXT"),
            )
          }
          item {
            FilterChip(
              selected = selectedKind == CaptureKind.CLIPBOARD,
              onClick = { selectedKind = CaptureKind.CLIPBOARD },
              label = { Text("Clipboard") },
              leadingIcon = {
                Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
              },
              modifier = Modifier.testTag("capture_mode_CLIPBOARD"),
            )
          }
          item {
            FilterChip(
              selected = selectedKind == CaptureKind.VOICE_TO_TEXT,
              onClick = { selectedKind = CaptureKind.VOICE_TO_TEXT },
              label = { Text("Voice") },
              leadingIcon = {
                Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
              },
              modifier = Modifier.testTag("capture_mode_VOICE_TO_TEXT"),
            )
          }
          item {
            FilterChip(
              selected = selectedKind == CaptureKind.AUDIO,
              onClick = { selectedKind = CaptureKind.AUDIO },
              label = { Text("Audio") },
              leadingIcon = {
                Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
              },
              modifier = Modifier.testTag("capture_mode_AUDIO"),
            )
          }
        }

        if (selectedKind == CaptureKind.CLIPBOARD) {
          InkVaultOutlinedButton(
            text = "Paste from Clipboard",
            icon = Icons.Outlined.ContentPaste,
            onClick = {
              val clip = clipboardManager.getText()?.text?.trim().orEmpty()
              if (clip.isEmpty()) {
                hardwareMessage = "Clipboard currently has no text."
              } else {
                hardwareMessage = null
                bodyText = if (bodyText.isBlank()) clip else "${bodyText.trim()}\n$clip"
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("capture_paste_clipboard_button"),
          )
        }

        if (selectedKind == CaptureKind.VOICE_TO_TEXT) {
          Surface(
            color = colors.goldSubtle.copy(alpha = 0.45f),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(spacing.sm),
              verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("On-Device Dictation", style = MaterialTheme.typography.labelLarge)
                InkVaultBadge(
                  text = if (cloudSpeechConfigured) cloudSpeechProviderLabel else "Offline STT"
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                FilterChip(
                  selected = speechLanguageTag == "ur-PK",
                  onClick = { speechLanguageTag = "ur-PK" },
                  label = { Text("اردو (ur-PK)") },
                  modifier = Modifier.testTag("capture_speech_lang_ur"),
                )
                FilterChip(
                  selected = speechLanguageTag == "en-US",
                  onClick = { speechLanguageTag = "en-US" },
                  label = { Text("English (en-US)") },
                  modifier = Modifier.testTag("capture_speech_lang_en"),
                )
              }
              if (isListeningSpeech) {
                InkVaultOutlinedButton(
                  text = "Stop Listening",
                  icon = Icons.Outlined.Stop,
                  onClick = {
                    speechController.stop()
                    isListeningSpeech = false
                  },
                  modifier = Modifier.fillMaxWidth().testTag("capture_speech_mic_button"),
                )
              } else {
                InkVaultGoldButton(
                  text = "Start Voice Dictation",
                  icon = Icons.Outlined.Mic,
                  onClick = { requestMicThenRun(CaptureKind.VOICE_TO_TEXT) },
                  modifier = Modifier.fillMaxWidth().testTag("capture_speech_mic_button"),
                )
              }
            }
          }
        }

        if (selectedKind == CaptureKind.AUDIO) {
          Surface(
            color = colors.goldSubtle.copy(alpha = 0.45f),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(spacing.sm),
              verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("Private Vault Audio (.m4a)", style = MaterialTheme.typography.labelLarge)
                InkVaultBadge(
                  text =
                    if (isRecordingAudio) formatDurationSeconds(recordingElapsedMs)
                    else if (recordedAudioPath != null) formatDurationSeconds(recordedDurationMs)
                    else "Ready",
                  modifier = Modifier.testTag("capture_audio_timer"),
                )
              }
              if (isRecordingAudio) {
                InkVaultOutlinedButton(
                  text = "Stop Recording",
                  icon = Icons.Outlined.Stop,
                  onClick = {
                    val (file, dur) = audioRecorder.stopRecording()
                    isRecordingAudio = false
                    if (file != null) {
                      recordedDurationMs = dur
                      val crypto = vaultFileCrypto
                      if (crypto != null) {
                        coroutineScope.launch {
                          crypto.encryptExistingFileInPlace(file)
                          recordedAudioPath = file.absolutePath
                        }
                      } else {
                        recordedAudioPath = file.absolutePath
                      }
                    } else {
                      hardwareMessage = "Recording was empty and discarded."
                    }
                  },
                  modifier = Modifier.fillMaxWidth().testTag("capture_audio_stop_button"),
                )
              } else {
                InkVaultGoldButton(
                  text = if (recordedAudioPath != null) "Re-record Audio" else "Start Recording",
                  icon = Icons.Outlined.GraphicEq,
                  onClick = { requestMicThenRun(CaptureKind.AUDIO) },
                  modifier = Modifier.fillMaxWidth().testTag("capture_audio_record_button"),
                )
              }
              if (recordedAudioPath != null && !isRecordingAudio) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Recorded (${formatDurationSeconds(recordedDurationMs)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.goldAccent,
                  )
                  InkVaultOutlinedButton(
                    text = if (isPreviewPlaying) "Stop" else "Preview",
                    icon = if (isPreviewPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    onClick = {
                      val path = recordedAudioPath ?: return@InkVaultOutlinedButton
                      if (isPreviewPlaying) {
                        previewPlayer.stop()
                        isPreviewPlaying = false
                      } else {
                        isPreviewPlaying = true
                        previewPlayer.play(
                          filePath = path,
                          vaultFileCrypto = vaultFileCrypto,
                          onPrepared = {},
                          onCompleted = { isPreviewPlaying = false },
                          onError = { err ->
                            isPreviewPlaying = false
                            hardwareMessage = err
                          },
                        )
                      }
                    },
                    modifier = Modifier.testTag("capture_audio_preview_play_button"),
                  )
                }
              }
            }
          }
        }

        if (!hardwareMessage.isNullOrBlank()) {
          Text(
            text = hardwareMessage!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }

        OutlinedTextField(
          value = titleText,
          onValueChange = { titleText = it },
          label = { Text("Title (Optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("quick_capture_title_input"),
        )

        OutlinedTextField(
          value = bodyText,
          onValueChange = { bodyText = it },
          label = {
            Text(
              if (selectedKind == CaptureKind.AUDIO) "Optional Memo / Transcript Note"
              else "Thought, Couplet, or Note"
            )
          },
          minLines = 3,
          modifier = Modifier.fillMaxWidth().testTag("quick_capture_input"),
        )
      }
    },
    confirmButton = {
      val canSave = !isRecordingAudio && (bodyText.isNotBlank() || recordedAudioPath != null)
      InkVaultGoldButton(
        text = "Save",
        enabled = canSave,
        modifier = Modifier.testTag("confirm_quick_capture_button"),
        onClick = {
          speechController.stop()
          previewPlayer.stop()
          onSaveCapture(
            titleText,
            bodyText,
            selectedKind,
            recordedAudioPath,
            recordedDurationMs,
          )
          onDismiss()
        },
      )
    },
    dismissButton = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(modifier = Modifier.size(4.dp))
        TextButton(
          onClick = {
            speechController.stop()
            previewPlayer.stop()
            audioRecorder.stopSilently()
            onDismiss()
          },
          modifier = Modifier.testTag("cancel_quick_capture_button"),
        ) {
          Text("Cancel")
        }
      }
    },
  )
}
