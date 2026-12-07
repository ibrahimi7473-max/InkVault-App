package com.inkvault.personal.feature.editor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.io.File

@Composable
private fun rememberEditorPhotoPickerAction(onPicked: (Uri) -> Unit): () -> Unit {
  val owner = LocalActivityResultRegistryOwner.current
  return if (owner != null) {
    val launcher =
      rememberLauncherForActivityResult(contract = ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(uri)
      }
    val action: () -> Unit = {
      launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    action
  } else {
    val noop: () -> Unit = {}
    noop
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WritingStudioScreen(
  bookId: String,
  chapterId: String?,
  viewModel: WritingStudioViewModel,
  attachmentsDirectory: File?,
  onOpenPdfExport: (String) -> Unit = {},
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler {
    viewModel.saveNow()
    onBack()
  }

  LaunchedEffect(bookId, chapterId) {
    viewModel.loadBook(bookId = bookId, initialChapterId = chapterId)
  }

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing

  var showChaptersSheet by remember { mutableStateOf(false) }
  var showHistorySheet by remember { mutableStateOf(false) }
  var showPreferencesDialog by remember { mutableStateOf(false) }
  var showLinkDialog by remember { mutableStateOf(false) }
  var showPagePreview by remember { mutableStateOf(false) }
  var showCraftFocusSheet by remember { mutableStateOf(false) }
  var showFindReplaceDialog by remember { mutableStateOf(false) }

  val launchPhotoPicker =
    rememberEditorPhotoPickerAction { uri ->
      viewModel.insertPickedImage(uriString = uri.toString())
    }

  BoxWithConstraints(modifier = modifier.fillMaxSize().testTag("writing_studio_screen")) {
    val showSideChaptersPane = maxWidth >= 840.dp

    Column(modifier = Modifier.fillMaxSize()) {
      // Studio Top Header
      Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = 6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            IconButton(
              onClick = {
                viewModel.saveNow()
                onBack()
              },
              modifier = Modifier.testTag("editor_back_button"),
            ) {
              Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to library",
                tint = colors.goldAccent,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = state.book?.title ?: "Writing Studio",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  buildString {
                    append(state.activeChapter?.title ?: "Chapter 1")
                    append(" • ${state.wordCount} w • ~${state.pageEstimate} pp")
                  },
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("editor_stats_label"),
              )
            }
            InkVaultBadge(
              text =
                when (state.autosaveStatus) {
                  AutosaveStatus.SAVING -> "Saving…"
                  AutosaveStatus.SAVED -> "Saved"
                  AutosaveStatus.RECOVERED_DRAFT -> "Recovered"
                  AutosaveStatus.ERROR -> "Error"
                  AutosaveStatus.IDLE -> "Ready"
                },
              modifier = Modifier.testTag("editor_autosave_badge"),
            )
            if (!showSideChaptersPane) {
              IconButton(
                onClick = { showChaptersSheet = true },
                modifier = Modifier.testTag("editor_chapters_button"),
              ) {
                Icon(
                  Icons.AutoMirrored.Outlined.MenuBook,
                  contentDescription = "Chapters",
                  tint = colors.goldAccent,
                )
              }
            }
            IconButton(
              onClick = {
                viewModel.saveNow()
                showPagePreview = true
              },
              modifier = Modifier.testTag("editor_page_preview_button"),
            ) {
              Icon(
                Icons.Outlined.AutoStories,
                contentDescription = "Page preview",
                tint = colors.goldAccent,
              )
            }
            IconButton(
              onClick = { showHistorySheet = true },
              modifier = Modifier.testTag("editor_history_button"),
            ) {
              Icon(
                Icons.Outlined.History,
                contentDescription = "Version history",
                tint = colors.goldAccent,
              )
            }
            IconButton(
              onClick = viewModel::saveNow,
              modifier = Modifier.testTag("editor_save_now_button"),
            ) {
              Icon(
                Icons.Outlined.Save,
                contentDescription = "Save now",
                tint = colors.goldAccent,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (!state.statusMessage.isNullOrBlank()) {
              Text(
                text = state.statusMessage!!,
                style = MaterialTheme.typography.labelSmall,
                color = colors.goldAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).testTag("editor_status_message"),
              )
            } else {
              Box(modifier = Modifier.weight(1f))
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              IconButton(
                onClick = { showFindReplaceDialog = true },
                modifier = Modifier.testTag("editor_find_replace_button"),
              ) {
                Icon(
                  Icons.Outlined.FindReplace,
                  contentDescription = "Find and Replace",
                  tint = colors.goldAccent,
                )
              }
              IconButton(
                onClick = { showCraftFocusSheet = true },
                modifier = Modifier.testTag("editor_craft_focus_button"),
              ) {
                Icon(
                  Icons.Outlined.AutoAwesome,
                  contentDescription = "Craft & Focus",
                  tint = colors.goldAccent,
                )
              }
              IconButton(
                onClick = {
                  viewModel.saveNow()
                  onOpenPdfExport(bookId)
                },
                modifier = Modifier.testTag("editor_export_pdf_button"),
              ) {
                Icon(
                  Icons.Outlined.PictureAsPdf,
                  contentDescription = "Export PDF",
                  tint = colors.goldAccent,
                )
              }
              FilterChip(
                selected = state.surfaceMode == EditorSurfaceMode.TIPTAP_WEB,
                onClick = {
                  val next =
                    if (state.surfaceMode == EditorSurfaceMode.STRUCTURED_CANVAS)
                      EditorSurfaceMode.TIPTAP_WEB
                    else EditorSurfaceMode.STRUCTURED_CANVAS
                  viewModel.setSurfaceMode(next)
                },
                leadingIcon = {
                  Icon(
                    imageVector =
                      if (state.surfaceMode == EditorSurfaceMode.TIPTAP_WEB) Icons.Outlined.Language
                      else Icons.Outlined.ViewAgenda,
                    contentDescription = null,
                  )
                },
                label = {
                  Text(
                    if (state.surfaceMode == EditorSurfaceMode.TIPTAP_WEB) "TipTap Web"
                    else "Structured"
                  )
                },
                modifier = Modifier.testTag("editor_surface_toggle"),
              )
            }
          }
        }
      }

      WritingFormattingToolbar(
        selectedBlock = state.selectedBlock,
        canUndo = state.canUndo,
        canRedo = state.canRedo,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onSetBlockType = { type, level ->
          viewModel.setBlockType(state.selectedBlock?.id, type, level)
        },
        onToggleBold = { viewModel.toggleBold(state.selectedBlock?.id) },
        onToggleItalic = { viewModel.toggleItalic(state.selectedBlock?.id) },
        onToggleUnderline = { viewModel.toggleUnderline(state.selectedBlock?.id) },
        onSetDirection = { dir -> viewModel.setBlockDirection(state.selectedBlock?.id, dir) },
        onSetAlignment = { align -> viewModel.setBlockAlignment(state.selectedBlock?.id, align) },
        onSetTextColor = { hex -> viewModel.setTextColor(state.selectedBlock?.id, hex) },
        onSetHighlight = { hex -> viewModel.setHighlightColor(state.selectedBlock?.id, hex) },
        onOpenLinkDialog = { showLinkDialog = true },
        onPickImage = launchPhotoPicker,
        onInsertPageBreak = { viewModel.insertPageBreak(state.selectedBlock?.id) },
        onOpenPreferences = { showPreferencesDialog = true },
      )

      Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          when (state.surfaceMode) {
            EditorSurfaceMode.STRUCTURED_CANVAS -> {
              StructuredDocumentCanvas(
                document = state.document,
                selectedBlockId = state.selectedBlock?.id,
                onSelectBlock = viewModel::selectBlock,
                onUpdateBlockText = viewModel::updateBlockText,
                onUpdateImageCaption = viewModel::updateImageCaption,
                onAddParagraphAfter = { anchorId -> viewModel.insertBlockAfter(afterBlockId = anchorId) },
                onMoveBlock = viewModel::moveBlock,
                onDeleteBlock = viewModel::deleteBlock,
              )
            }
            EditorSurfaceMode.TIPTAP_WEB -> {
              TipTapWebViewEditor(
                documentJson = state.documentJson,
                attachmentsDirectory = attachmentsDirectory,
                onDocumentJsonChanged = viewModel::onExternalTipTapJsonChanged,
                onRendererUnavailableOrCrashed = viewModel::onWebViewRendererFallback,
              )
            }
          }
        }

        if (showSideChaptersPane) {
          VerticalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
          Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.width(290.dp).fillMaxHeight().testTag("editor_chapters_side_pane"),
          ) {
            ChaptersOutlineContent(
              chapters = state.chapters,
              activeChapterId = state.activeChapter?.id,
              onSelectChapter = viewModel::switchChapter,
              onCreateChapter = viewModel::createChapter,
              onRenameChapter = viewModel::renameChapter,
              onMoveChapter = viewModel::moveChapter,
              onDeleteChapter = viewModel::deleteChapter,
            )
          }
        }
      }
    }
  }

  if (showChaptersSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showChaptersSheet = false },
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      ChaptersOutlineContent(
        chapters = state.chapters,
        activeChapterId = state.activeChapter?.id,
        onSelectChapter = {
          viewModel.switchChapter(it)
          showChaptersSheet = false
        },
        onCreateChapter = viewModel::createChapter,
        onRenameChapter = viewModel::renameChapter,
        onMoveChapter = viewModel::moveChapter,
        onDeleteChapter = viewModel::deleteChapter,
      )
    }
  }

  if (showHistorySheet) {
    VersionHistorySheet(
      snapshots = state.snapshots,
      onDismiss = { showHistorySheet = false },
      onCreateSnapshot = viewModel::createManualSnapshot,
      onRestoreSnapshot = viewModel::restoreSnapshot,
      onDeleteSnapshot = viewModel::deleteSnapshot,
    )
  }

  if (showPreferencesDialog) {
    WritingPreferencesDialog(
      preferences = state.document.preferences,
      onDismiss = { showPreferencesDialog = false },
      onSave = viewModel::updateDocumentPreferences,
    )
  }

  if (showLinkDialog) {
    InsertLinkDialog(
      initialUrl = state.selectedBlock?.formatting?.linkUrl.orEmpty(),
      onDismiss = { showLinkDialog = false },
      onConfirm = { url -> viewModel.setLink(state.selectedBlock?.id, url) },
    )
  }

  if (showPagePreview) {
    val activeBook = state.book
    if (activeBook != null && state.chapters.isNotEmpty()) {
      PageLayoutPreviewDialog(
        book = activeBook,
        chapters = state.chapters,
        onPaginatedTotalPages = viewModel::updateExactPageCount,
        onDismiss = { showPagePreview = false },
      )
    }
  }

  if (showCraftFocusSheet) {
    EditorCraftFocusSheet(
      state = state,
      onSelectSprintMinutes = viewModel::selectFocusSprintMinutes,
      onStartSprint = viewModel::startFocusSprint,
      onPauseSprint = viewModel::pauseFocusSprint,
      onResetSprint = viewModel::resetFocusSprint,
      onDismiss = { showCraftFocusSheet = false },
    )
  }

  if (showFindReplaceDialog) {
    WritingFindReplaceDialog(
      state = state,
      onExecuteReplace = viewModel::replaceMatches,
      onJumpToChapter = viewModel::switchChapter,
      onDismiss = { showFindReplaceDialog = false },
    )
  }
}
