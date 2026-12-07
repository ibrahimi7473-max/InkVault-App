package com.inkvault.personal.feature.capture

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultEmptyState
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.components.InkVaultSectionHeader
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@Composable
fun InboxScreen(
  viewModel: CaptureInboxViewModel,
  onOpenMovedChapter: (bookId: String, chapterId: String) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current

  var composerKind by remember { mutableStateOf<CaptureKind?>(null) }
  var playingCaptureId by remember { mutableStateOf<String?>(null) }
  var playbackError by remember { mutableStateOf<String?>(null) }
  val vaultFileCrypto = com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto.current
  val audioPlayer = remember { LocalAudioPlayer() }

  DisposableEffect(Unit) {
    onDispose { audioPlayer.stop() }
  }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.md),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(spacing.sm),
    modifier = modifier.fillMaxSize().testTag("inbox_screen"),
  ) {
    item {
      Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        InkVaultSectionHeader(
          title = "Capture Inbox",
          subtitle = "Offline holding desk for couplets, voice dictation, clipboard clips & audio",
          trailing = { InkVaultBadge(text = "${state.captures.size}") },
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
          item {
            InkVaultGoldButton(
              text = "Quick Text",
              icon = Icons.Outlined.EditNote,
              onClick = { composerKind = CaptureKind.TEXT },
              modifier = Modifier.testTag("inbox_quick_text_button"),
            )
          }
          item {
            InkVaultOutlinedButton(
              text = "Paste Clip",
              icon = Icons.Outlined.ContentPaste,
              onClick = {
                val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                if (clip.isNotEmpty()) {
                  viewModel.addClipboardCapture(clip)
                } else {
                  composerKind = CaptureKind.CLIPBOARD
                }
              },
              modifier = Modifier.testTag("inbox_clipboard_button"),
            )
          }
          item {
            InkVaultOutlinedButton(
              text = "Voice Note",
              icon = Icons.Outlined.Mic,
              onClick = { composerKind = CaptureKind.VOICE_TO_TEXT },
              modifier = Modifier.testTag("inbox_voice_button"),
            )
          }
          item {
            InkVaultOutlinedButton(
              text = "Record Audio",
              icon = Icons.Outlined.GraphicEq,
              onClick = { composerKind = CaptureKind.AUDIO },
              modifier = Modifier.testTag("inbox_audio_button"),
            )
          }
        }

        val bannerText = playbackError ?: state.statusMessage
        if (!bannerText.isNullOrBlank()) {
          Surface(
            color = colors.goldSubtle,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().testTag("inbox_status_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = bannerText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = {
                  playbackError = null
                  viewModel.clearStatusMessage()
                },
                modifier = Modifier.size(32.dp),
              ) {
                Icon(Icons.Outlined.Close, contentDescription = "Dismiss message")
              }
            }
          }
        }
      }
    }

    if (state.captures.isEmpty()) {
      item {
        InkVaultEmptyState(
          icon = Icons.Outlined.Inbox,
          title = "Inbox is Clear",
          description =
            "Capture couplets, paste clipboard quotes, dictate Urdu/English thoughts, or record private audio memos — then move them into any book chapter.",
          actionLabel = "Quick Capture",
          onAction = { composerKind = CaptureKind.TEXT },
          modifier = Modifier.widthIn(max = 760.dp).testTag("inbox_empty_state"),
        )
      }
    } else {
      items(state.captures, key = { it.id }) { capture ->
        CaptureCard(
          capture = capture,
          isPlaying = playingCaptureId == capture.id,
          onToggleAudio = {
            val path = capture.audioPath ?: return@CaptureCard
            if (playingCaptureId == capture.id) {
              audioPlayer.stop()
              playingCaptureId = null
            } else {
              playbackError = null
              playingCaptureId = capture.id
              audioPlayer.play(
                filePath = path,
                vaultFileCrypto = vaultFileCrypto,
                onPrepared = {},
                onCompleted = { playingCaptureId = null },
                onError = { err ->
                  playingCaptureId = null
                  playbackError = err
                },
              )
            }
          },
          onMoveToBook = { viewModel.openMoveToBookDialog(capture) },
          onDelete = {
            if (playingCaptureId == capture.id) {
              audioPlayer.stop()
              playingCaptureId = null
            }
            viewModel.deleteCapture(capture)
          },
        )
      }
    }
  }

  composerKind?.let { kind ->
    QuickCaptureComposerDialog(
      initialKind = kind,
      audioDirectory = viewModel.audioDirectory,
      cloudSpeechConfigured = state.cloudSpeechConfigured,
      cloudSpeechProviderLabel = state.cloudSpeechProviderLabel,
      onDismiss = { composerKind = null },
      onSaveCapture = { title, body, savedKind, audioPath, durationMs ->
        viewModel.addCapture(
          title = title,
          body = body,
          kind = savedKind,
          audioPath = audioPath,
          audioDurationMillis = durationMs,
        )
      },
    )
  }

  state.moveDialogCapture?.let { capture ->
    MoveToBookDialog(
      capture = capture,
      state = state,
      onSelectBook = viewModel::selectTargetBook,
      onSelectChapter = viewModel::selectTargetChapter,
      onNewChapterTitleChange = viewModel::setNewChapterTitle,
      onToggleRemoveAfterMove = viewModel::setRemoveAfterMove,
      onDismiss = viewModel::dismissMoveToBookDialog,
      onConfirm = {
        viewModel.confirmMoveToBook { bookId, chapterId ->
          onOpenMovedChapter(bookId, chapterId)
        }
      },
    )
  }
}

@Composable
private fun CaptureCard(
  capture: CaptureItem,
  isPlaying: Boolean,
  onToggleAudio: () -> Unit,
  onMoveToBook: () -> Unit,
  onDelete: () -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val defaultLabel =
    when (capture.kind) {
      CaptureKind.CLIPBOARD -> "Clipboard Clip"
      CaptureKind.VOICE_TO_TEXT -> "Voice Dictation"
      CaptureKind.AUDIO -> "Private Audio"
      CaptureKind.TEXT -> "Quick Note"
    }

  InkVaultCard(
    elevated = true,
    modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("capture_card_${capture.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(spacing.md),
      verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = capture.title.ifBlank { defaultLabel },
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
          InkVaultBadge(text = capture.kind.name)
          if (capture.movedToBookId != null) {
            InkVaultBadge(text = "Moved")
          }
        }
      }

      Text(
        text = capture.body,
        style = MaterialTheme.typography.bodyLarge,
        color = colors.mutedInk,
      )

      if (!capture.audioPath.isNullOrBlank()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          InkVaultOutlinedButton(
            text =
              if (isPlaying) "Stop"
              else "Play (${formatDurationSeconds(capture.audioDurationMillis)})",
            icon = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
            onClick = onToggleAudio,
            modifier = Modifier.testTag("capture_play_${capture.id}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Spacer(modifier = Modifier.weight(1f))
        IconButton(
          onClick = onDelete,
          modifier = Modifier.testTag("capture_delete_${capture.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = "Delete capture",
            tint = MaterialTheme.colorScheme.error,
          )
        }
        InkVaultGoldButton(
          text = "Move to Book",
          icon = Icons.AutoMirrored.Outlined.DriveFileMove,
          onClick = onMoveToBook,
          modifier = Modifier.testTag("capture_move_${capture.id}"),
        )
      }
    }
  }
}

@Composable
private fun MoveToBookDialog(
  capture: CaptureItem,
  state: CaptureInboxUiState,
  onSelectBook: (String) -> Unit,
  onSelectChapter: (String?) -> Unit,
  onNewChapterTitleChange: (String) -> Unit,
  onToggleRemoveAfterMove: (Boolean) -> Unit,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("move_to_book_dialog"),
    title = { Text("Move Capture to Book") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
      ) {
        if (state.activeBooks.isEmpty()) {
          Text(
            text = "Create a book in your Library first before moving captures into chapters.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mutedInk,
          )
        } else {
          Text("Target Volume", style = MaterialTheme.typography.labelLarge)
          Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            state.activeBooks.forEach { book ->
              val selected = book.id == state.selectedTargetBookId
              InkVaultCard(
                elevated = selected,
                onClick = { onSelectBook(book.id) },
                modifier = Modifier.fillMaxWidth().testTag("move_book_${book.id}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                  RadioButton(selected = selected, onClick = { onSelectBook(book.id) })
                  Column(modifier = Modifier.weight(1f)) {
                    Text(book.title, style = MaterialTheme.typography.titleSmall)
                    if (book.author.isNotBlank()) {
                      Text(book.author, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
                    }
                  }
                }
              }
            }
          }

          HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
          Text("Destination Chapter", style = MaterialTheme.typography.labelLarge)

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onSelectChapter(null) }
                .testTag("move_chapter_new"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = state.selectedTargetChapterId == null,
              onClick = { onSelectChapter(null) },
            )
            Text("Create New Chapter", style = MaterialTheme.typography.bodyLarge)
          }

          if (state.selectedTargetChapterId == null) {
            OutlinedTextField(
              value = state.newChapterTitle,
              onValueChange = onNewChapterTitleChange,
              label = { Text("New Chapter Title") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("move_new_chapter_title"),
            )
          }

          state.targetChapters.forEach { chapter ->
            val selected = state.selectedTargetChapterId == chapter.id
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { onSelectChapter(chapter.id) }
                  .testTag("move_chapter_${chapter.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = selected, onClick = { onSelectChapter(chapter.id) })
              Text(
                text = "Append to: ${chapter.title}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onToggleRemoveAfterMove(!state.removeFromInboxAfterMove) }
                .testTag("move_remove_toggle"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = state.removeFromInboxAfterMove,
              onCheckedChange = onToggleRemoveAfterMove,
            )
            Text("Remove from Inbox after moving", style = MaterialTheme.typography.bodyMedium)
          }

          if (capture.title.isNotBlank()) {
            Text(
              text = "Moving \"${capture.title}\"",
              style = MaterialTheme.typography.labelSmall,
              color = colors.goldAccent,
            )
          }
        }
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Move",
        enabled = state.activeBooks.isNotEmpty() && state.selectedTargetBookId != null,
        modifier = Modifier.testTag("confirm_move_to_book_button"),
        onClick = onConfirm,
      )
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
