package com.inkvault.personal.feature.importdoc

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportScreen(
  viewModel: ImportViewModel,
  onBack: () -> Unit,
  onOpenBookInEditor: (bookId: String, chapterId: String) -> Unit,
  onSendPdfToOcr: (Uri) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  val hasRegistry = LocalActivityResultRegistryOwner.current != null
  val safPicker =
    if (hasRegistry) {
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = viewModel::onDocumentUriPicked,
      )
    } else {
      null
    }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("import_screen"),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(text = "Import Manuscript", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "TXT, Markdown, Word (.docx) & PDF",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("import_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("import_list"),
      contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      item {
        InkVaultCard(elevated = true, modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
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
                Icon(Icons.Outlined.Description, contentDescription = null, tint = colors.goldAccent)
                Text(text = "Source Document", style = MaterialTheme.typography.titleMedium)
              }
              InkVaultBadge(text = "ZERO-PERMISSION SAF")
            }

            Text(
              text =
                "Choose a TXT, Markdown, DOCX, or PDF document from your device, or paste formatted prose & poetry directly into InkVault.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(spacing.xs),
              verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
              InkVaultGoldButton(
                text = if (state.isLoading) "Parsing..." else "Pick Document",
                icon = Icons.Outlined.FileOpen,
                enabled = !state.isLoading && !state.isSaving,
                onClick = {
                  safPicker?.launch(
                    arrayOf(
                      "text/plain",
                      "text/markdown",
                      "application/pdf",
                      "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                      "*/*",
                    )
                  )
                },
                modifier = Modifier.testTag("import_pick_document_button"),
              )
              InkVaultOutlinedButton(
                text = "Paste Text / Markdown",
                icon = Icons.Outlined.EditNote,
                enabled = !state.isLoading && !state.isSaving,
                onClick = viewModel::openPasteDialog,
                modifier = Modifier.testTag("import_paste_text_button"),
              )
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

            Text(text = "Chapter Splitting", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
              for (mode in ChapterSplitMode.entries) {
                FilterChip(
                  selected = state.splitMode == mode,
                  onClick = { viewModel.selectSplitMode(mode) },
                  label = { Text(mode.label) },
                  colors = chipColors(),
                  modifier = Modifier.testTag("import_split_${mode.name}"),
                )
              }
            }
          }
        }
      }

      if (!state.statusMessage.isNullOrBlank()) {
        item {
          Surface(
            color = colors.goldSubtle,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("import_status_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(spacing.sm),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = state.statusMessage!!,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              val bId = state.completedBookId
              val cId = state.completedChapterId
              if (bId != null && cId != null) {
                TextButton(
                  onClick = { onOpenBookInEditor(bId, cId) },
                  modifier = Modifier.testTag("import_open_editor_button"),
                ) {
                  Text("Open Editor")
                }
              }
            }
          }
        }
      }

      if (!state.errorMessage.isNullOrBlank()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("import_error_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(spacing.sm),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = state.errorMessage!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = viewModel::clearMessages) { Text("Dismiss") }
            }
          }
        }
      }

      state.preview?.let { preview ->
        item {
          InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("import_preview_card")) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(spacing.md),
              verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = preview.sourceName,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                InkVaultBadge(text = preview.sourceFormat.name)
              }

              Text(
                text =
                  "${preview.chapters.size} chapter(s) • ${preview.totalWordCount} words • Script: ${preview.suggestedScript.name}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.goldAccent,
                modifier = Modifier.testTag("import_preview_stats"),
              )

              for (warn in preview.warnings) {
                Surface(
                  color = colors.elevatedCard,
                  shape = MaterialTheme.shapes.small,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.goldAccent)
                    Text(
                      text = warn,
                      style = MaterialTheme.typography.bodySmall,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }

              if (preview.requiresOcrFallback && preview.pdfSourceUriString != null) {
                InkVaultGoldButton(
                  text = "Send Scanned PDF to Page OCR Studio",
                  icon = Icons.Outlined.DocumentScanner,
                  onClick = { onSendPdfToOcr(Uri.parse(preview.pdfSourceUriString)) },
                  modifier = Modifier.testTag("import_send_to_ocr_button"),
                )
              }

              HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

              Text(text = "Destination", style = MaterialTheme.typography.titleSmall)
              FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                for (dest in ImportDestinationMode.entries) {
                  val enabled =
                    dest == ImportDestinationMode.NEW_BOOK || state.availableBooks.isNotEmpty()
                  FilterChip(
                    selected = state.destinationMode == dest,
                    enabled = enabled,
                    onClick = { viewModel.selectDestinationMode(dest) },
                    label = { Text(dest.label) },
                    colors = chipColors(),
                    modifier = Modifier.testTag("import_dest_${dest.name}"),
                  )
                }
              }

              if (state.destinationMode == ImportDestinationMode.NEW_BOOK) {
                OutlinedTextField(
                  value = state.bookTitleInput,
                  onValueChange = viewModel::updateBookTitle,
                  label = { Text("Book Title") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("import_book_title_input"),
                )
                OutlinedTextField(
                  value = state.bookAuthorInput,
                  onValueChange = viewModel::updateBookAuthor,
                  label = { Text("Author Name") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("import_book_author_input"),
                )
              } else if (state.availableBooks.isNotEmpty()) {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                  verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                  for (book in state.availableBooks) {
                    FilterChip(
                      selected = state.targetBookId == book.id,
                      onClick = { viewModel.selectTargetBook(book.id) },
                      label = { Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                      colors = chipColors(),
                      modifier = Modifier.testTag("import_target_book_${book.id}"),
                    )
                  }
                }
              }

              InkVaultGoldButton(
                text = if (state.isSaving) "Saving..." else "Import into Vault",
                icon = Icons.Outlined.LibraryAdd,
                enabled = !state.isSaving && !preview.requiresOcrFallback,
                onClick = { viewModel.confirmImport() },
                modifier = Modifier.fillMaxWidth().testTag("import_confirm_button"),
              )
            }
          }
        }

        itemsIndexed(preview.chapters, key = { _, ch -> ch.id }) { idx, chapter ->
          InkVaultCard(
            modifier =
              Modifier.fillMaxWidth()
                .widthIn(max = 720.dp)
                .testTag("import_chapter_preview_$idx")
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(spacing.md),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${idx + 1}. ${chapter.title}",
                  style = MaterialTheme.typography.titleSmall,
                  modifier = Modifier.weight(1f),
                )
                InkVaultBadge(text = "${chapter.wordCount} words")
              }
              Text(
                text = chapter.previewText.ifBlank { "(Empty chapter body)" },
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }

  if (state.pasteDialogOpen) {
    PasteImportDialog(
      onDismiss = viewModel::dismissPasteDialog,
      onImport = { title, body, asMd -> viewModel.importRawText(title, body, asMd) },
    )
  }
}

@Composable
private fun PasteImportDialog(
  onDismiss: () -> Unit,
  onImport: (title: String, body: String, asMarkdown: Boolean) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var body by remember { mutableStateOf("") }
  var asMarkdown by remember { mutableStateOf(true) }
  val spacing = InkVaultThemeTokens.spacing

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("import_paste_dialog"),
    title = { Text("Paste Text or Markdown") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Manuscript Title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("import_paste_title_input"),
        )
        OutlinedTextField(
          value = body,
          onValueChange = { body = it },
          label = { Text("Content (use # Headings for chapters)") },
          minLines = 5,
          maxLines = 9,
          modifier = Modifier.fillMaxWidth().testTag("import_paste_body_input"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Parse Markdown headings & quotes", style = MaterialTheme.typography.bodySmall)
          Switch(checked = asMarkdown, onCheckedChange = { asMarkdown = it })
        }
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Parse Preview",
        onClick = { onImport(title, body, asMarkdown) },
        modifier = Modifier.testTag("import_paste_submit_button"),
      )
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun chipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
  )
