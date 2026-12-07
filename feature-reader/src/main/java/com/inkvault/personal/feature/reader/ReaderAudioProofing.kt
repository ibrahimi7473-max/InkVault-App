package com.inkvault.personal.feature.reader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.pagination.PaginatedPage
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.util.Locale

enum class AudioLanguagePreference(val label: String) {
  AUTO_DETECT("Auto Script"),
  URDU("Urdu"),
  ENGLISH("English"),
}

object ReaderAudioScriptUtils {
  fun extractPageSpeechText(page: PaginatedPage?): String {
    if (page == null) return ""
    return page.slices
      .asSequence()
      .map { it.text.trim() }
      .filter { it.isNotEmpty() }
      .joinToString("\n")
  }

  fun detectSpeechLocaleTag(text: String): String {
    if (text.isBlank()) return "en-US"
    var arabicLetters = 0
    var latinLetters = 0
    for (ch in text) {
      val code = ch.code
      when {
        code in 0x0600..0x06FF || code in 0x0750..0x077F || code in 0xFB50..0xFDFF || code in 0xFE70..0xFEFF ->
          arabicLetters++
        ch in 'A'..'Z' || ch in 'a'..'z' -> latinLetters++
      }
    }
    val total = arabicLetters + latinLetters
    if (total == 0) return "en-US"
    return if (arabicLetters * 4 >= total) "ur-PK" else "en-US"
  }

  fun resolveLocale(text: String, preference: AudioLanguagePreference): Locale =
    when (preference) {
      AudioLanguagePreference.URDU -> Locale.forLanguageTag("ur-PK")
      AudioLanguagePreference.ENGLISH -> Locale.US
      AudioLanguagePreference.AUTO_DETECT -> Locale.forLanguageTag(detectSpeechLocaleTag(text))
    }
}

class ReaderAudioProofingController(
  context: Context,
  private val onPlaybackStateChanged: (Boolean) -> Unit,
  private val onStatusNotice: (String?) -> Unit,
  private val onUtteranceFinished: () -> Unit,
) {
  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private var tts: TextToSpeech? = null
  private var isReady = false
  private var pendingText: String? = null
  private var pendingLocale: Locale = Locale.US
  private var pendingSpeed: Float = 1.0f

  fun speak(text: String, locale: Locale, speechRate: Float) {
    val clean = text.trim()
    if (clean.isEmpty()) {
      onStatusNotice("Current page has no readable text.")
      onPlaybackStateChanged(false)
      return
    }
    pendingText = clean
    pendingLocale = locale
    pendingSpeed = speechRate.coerceIn(0.6f, 1.6f)
    onStatusNotice(null)

    val currentTts = tts
    if (currentTts == null) {
      runCatching {
        tts =
          TextToSpeech(appContext) { status ->
            mainHandler.post {
              if (status == TextToSpeech.SUCCESS) {
                isReady = true
                attachProgressListener()
                val textToSpeak = pendingText
                if (!textToSpeak.isNullOrBlank()) {
                  startSpeakingInternal(textToSpeak, pendingLocale, pendingSpeed)
                }
              } else {
                isReady = false
                onPlaybackStateChanged(false)
                onStatusNotice("On-device text-to-speech engine is unavailable on this device.")
              }
            }
          }
      }.onFailure {
        onPlaybackStateChanged(false)
        onStatusNotice("Unable to start text-to-speech engine.")
      }
      return
    }

    if (isReady) {
      startSpeakingInternal(clean, locale, pendingSpeed)
    }
  }

  fun stop() {
    pendingText = null
    runCatching { tts?.stop() }
    onPlaybackStateChanged(false)
  }

  fun release() {
    pendingText = null
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
    isReady = false
    onPlaybackStateChanged(false)
  }

  private fun attachProgressListener() {
    tts?.setOnUtteranceProgressListener(
      object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
          mainHandler.post { onPlaybackStateChanged(true) }
        }

        override fun onDone(utteranceId: String?) {
          mainHandler.post {
            onPlaybackStateChanged(false)
            onUtteranceFinished()
          }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
          mainHandler.post {
            onPlaybackStateChanged(false)
            onStatusNotice("Audio proofing interrupted for this page.")
          }
        }
      }
    )
  }

  private fun startSpeakingInternal(text: String, locale: Locale, speed: Float) {
    val engine = tts ?: return
    val langResult = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
    if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
      runCatching { engine.setLanguage(Locale.US) }
      if (locale.language == "ur") {
        onStatusNotice("Urdu TTS voice pack not installed; falling back to default system voice.")
      }
    }
    engine.setSpeechRate(speed)
    val utteranceId = "inkvault_page_${System.currentTimeMillis()}"
    val code = runCatching { engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId) }
      .getOrDefault(TextToSpeech.ERROR)
    if (code == TextToSpeech.SUCCESS) {
      onPlaybackStateChanged(true)
    } else {
      onPlaybackStateChanged(false)
      onStatusNotice("Could not queue page audio.")
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderAudioProofingSheet(
  pageNumber: Int,
  totalPages: Int,
  pageText: String,
  isPlaying: Boolean,
  speechRate: Float,
  languagePreference: AudioLanguagePreference,
  autoAdvancePages: Boolean,
  statusNotice: String?,
  onSelectSpeechRate: (Float) -> Unit,
  onSelectLanguagePreference: (AudioLanguagePreference) -> Unit,
  onToggleAutoAdvance: (Boolean) -> Unit,
  onPlayCurrentPage: () -> Unit,
  onStopPlayback: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  val detectedScript =
    if (ReaderAudioScriptUtils.detectSpeechLocaleTag(pageText) == "ur-PK") "Urdu Script" else "English / Latin"

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = spacing.md, vertical = spacing.xs)
          .testTag("reader_audio_proofing_sheet"),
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
          Icon(
            Icons.AutoMirrored.Outlined.VolumeUp,
            contentDescription = null,
            tint = colors.goldAccent,
          )
          Text(text = "Offline Audio Proofing", style = MaterialTheme.typography.titleMedium)
        }
        InkVaultBadge(text = if (isPlaying) "SPEAKING" else "P. $pageNumber/$totalPages")
      }

      Text(
        text = "Offline speech synthesis ($detectedScript) for cadence and punctuation.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk,
      )

      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = "Voice Language", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
          AudioLanguagePreference.entries.forEach { pref ->
            FilterChip(
              selected = languagePreference == pref,
              onClick = { onSelectLanguagePreference(pref) },
              label = { Text(pref.label) },
              colors = audioChipColors(),
              modifier = Modifier.testTag("audio_lang_${pref.name}"),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = "Reading Speed", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
          listOf(0.75f to "0.75x", 1.0f to "1.0x", 1.25f to "1.25x").forEach { (rate, label) ->
            FilterChip(
              selected = kotlin.math.abs(speechRate - rate) < 0.05f,
              onClick = { onSelectSpeechRate(rate) },
              label = { Text(label) },
              colors = audioChipColors(),
              modifier = Modifier.testTag("audio_rate_$label"),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Auto-turn to next page on finish",
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.weight(1f),
        )
        Switch(
          checked = autoAdvancePages,
          onCheckedChange = onToggleAutoAdvance,
          modifier = Modifier.testTag("audio_auto_advance_switch"),
        )
      }

      if (!statusNotice.isNullOrBlank()) {
        Surface(
          color = colors.goldSubtle,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("audio_status_notice"),
        ) {
          Text(
            text = statusNotice,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(spacing.xs),
          )
        }
      }

      Text(
        text = pageText.ifBlank { "No text available on this page." },
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        if (isPlaying) {
          InkVaultOutlinedButton(
            text = "Stop Reading",
            icon = Icons.Outlined.Stop,
            onClick = onStopPlayback,
            modifier = Modifier.weight(1f).testTag("reader_audio_stop_button"),
          )
        } else {
          InkVaultGoldButton(
            text = "Read Page Aloud",
            icon = Icons.Outlined.PlayArrow,
            enabled = pageText.isNotBlank(),
            onClick = onPlayCurrentPage,
            modifier = Modifier.weight(1f).testTag("reader_audio_play_button"),
          )
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("reader_audio_close_button"),
        ) {
          Text("Close")
        }
      }
    }
  }
}

@Composable
private fun audioChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
  )
