package com.inkvault.personal.feature.ocr

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RotateRight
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
fun OcrScreen(
  viewModel: OcrViewModel,
  initialPdfUriString: String? = null,
  onBack: () -> Unit,
  onOpenBookInEditor: (bookId: String, chapterId: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  LaunchedEffect(initialPdfUriString) {
    viewModel.consumeInitialPdfUri(initialPdfUriString)
  }

  val hasRegistry = LocalActivityResultRegistryOwner.current != null
  val photoPickerLauncher =
    if (hasRegistry) {
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12),
        onResult = viewModel::onGalleryImagesSelected,
      )
    } else null

  val cameraLauncher =
    if (hasRegistry) {
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = viewModel::onCameraCaptureCompleted,
      )
    } else null

  val pdfPickerLauncher =
    if (hasRegistry) {
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = viewModel::onPdfUriSelected,
      )
    } else null

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("ocr_screen"),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(text = "Page OCR Studio", style = MaterialTheme.typography.titleLarge)
            Text(
              text = state.engineName,
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("ocr_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("ocr_list"),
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
                Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = colors.goldAccent)
                Text(text = "Scan Queue", style = MaterialTheme.typography.titleMedium)
              }
              InkVaultBadge(text = if (state.isOfflineCapable) "ON-DEVICE" else "CLOUD")
            }

            Text(
              text =
                "Capture book pages with the camera, pick images via Photo Picker, or import scanned PDF pages for offline text extraction.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(spacing.xs),
              verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
              InkVaultGoldButton(
                text = "Camera Scan",
                icon = Icons.Outlined.CameraAlt,
                enabled = !state.isLoadingSource && !state.isRunningOcr,
                onClick = {
                  val uri = viewModel.prepareCameraCaptureUri()
                  cameraLauncher?.launch(uri)
                },
                modifier = Modifier.testTag("ocr_camera_button"),
              )
              InkVaultOutlinedButton(
                text = "Photo Picker",
                icon = Icons.Outlined.PhotoLibrary,
                enabled = !state.isLoadingSource && !state.isRunningOcr,
                onClick = {
                  photoPickerLauncher?.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                modifier = Modifier.testTag("ocr_photo_picker_button"),
              )
              InkVaultOutlinedButton(
                text = "PDF Pages",
                icon = Icons.Outlined.PictureAsPdf,
                enabled = !state.isLoadingSource && !state.isRunningOcr,
                onClick = { pdfPickerLauncher?.launch(arrayOf("application/pdf")) },
                modifier = Modifier.testTag("ocr_pdf_picker_button"),
              )
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

            Text(text = "Script Hint", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
              for (hint in OcrScriptHint.entries) {
                FilterChip(
                  selected = state.scriptHint == hint,
                  onClick = { viewModel.selectScriptHint(hint) },
                  label = { Text(hint.label) },
                  colors = ocrChipColors(),
                  modifier = Modifier.testTag("ocr_hint_${hint.name}"),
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
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("ocr_status_banner"),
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
                  modifier = Modifier.testTag("ocr_open_editor_button"),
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
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("ocr_error_banner"),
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

      if (state.pages.isNotEmpty()) {
        item {
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
          ) {
            Text(
              text = "Queued Pages (${state.pages.size})",
              style = MaterialTheme.typography.titleSmall,
              modifier = Modifier.testTag("ocr_queue_count"),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
              itemsIndexed(state.pages, key = { _, page -> page.id }) { idx, page ->
                val selected = idx == state.selectedPageIndex
                Surface(
                  color =
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else colors.elevatedCard,
                  shape = MaterialTheme.shapes.small,
                  modifier =
                    Modifier.clickable { viewModel.selectPage(idx) }
                      .testTag("ocr_page_chip_$idx"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = page.label,
                      style = MaterialTheme.typography.labelMedium,
                      color =
                        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    if (page.isRecognized) {
                      InkVaultBadge(text = "DONE")
                    }
                  }
                }
              }
            }
          }
        }

        state.selectedPage?.let { selected ->
          item {
            val previewBitmap =
              remember(selected.id, selected.rotationDegrees, selected.highContrast) {
                OcrImagePreprocessor.decodePreviewBitmap(selected)
              }
            InkVaultCard(
              modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).testTag("ocr_selected_page_card")
            ) {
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
                    text = "${selected.label} (${selected.sourceType})",
                    style = MaterialTheme.typography.titleSmall,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                      onClick = viewModel::rotateSelectedPageClockwise,
                      modifier = Modifier.testTag("ocr_rotate_button"),
                    ) {
                      Icon(Icons.AutoMirrored.Outlined.RotateRight, contentDescription = "Rotate 90 degrees")
                    }
                    IconButton(
                      onClick = viewModel::toggleHighContrastForSelectedPage,
                      modifier = Modifier.testTag("ocr_contrast_button"),
                    ) {
                      Icon(
                        Icons.Outlined.Contrast,
                        contentDescription = "Toggle high contrast",
                        tint = if (selected.highContrast) colors.goldAccent else colors.mutedInk,
                      )
                    }
                    IconButton(
                      onClick = viewModel::removeSelectedPage,
                      modifier = Modifier.testTag("ocr_remove_page_button"),
                    ) {
                      Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove page")
                    }
                  }
                }

                Box(
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(180.dp)
                      .background(colors.elevatedCard, MaterialTheme.shapes.small),
                  contentAlignment = Alignment.Center,
                ) {
                  if (previewBitmap != null) {
                    Image(
                      bitmap = previewBitmap.asImageBitmap(),
                      contentDescription = selected.label,
                      contentScale = ContentScale.Fit,
                      modifier = Modifier.fillMaxSize().padding(spacing.xs),
                    )
                  } else {
                    Text(
                      text = "Scan frame (${selected.rotationDegrees}°${if (selected.highContrast) ", High Contrast" else ""})",
                      style = MaterialTheme.typography.bodySmall,
                      color = colors.mutedInk,
                    )
                  }
                }

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                  verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                  InkVaultGoldButton(
                    text = if (state.isRunningOcr) "Extracting..." else "Extract Page",
                    icon = Icons.Outlined.AutoFixHigh,
                    enabled = !state.isRunningOcr,
                    onClick = viewModel::runOcrOnSelectedPage,
                    modifier = Modifier.testTag("ocr_extract_page_button"),
                  )
                  if (state.pages.size > 1) {
                    InkVaultOutlinedButton(
                      text = "Extract All (${state.pages.size})",
                      icon = Icons.Outlined.DocumentScanner,
                      enabled = !state.isRunningOcr,
                      onClick = viewModel::runOcrOnAllPages,
                      modifier = Modifier.testTag("ocr_extract_all_button"),
                    )
                  }
                }
              }
            }
          }
        }
      }

      item {
        InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
          ) {
            Text(text = "Recognized Text (Editable)", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
              value = state.combinedEditorText,
              onValueChange = viewModel::updateCombinedEditorText,
              label = { Text("OCR Text Output") },
              minLines = 6,
              maxLines = 12,
              modifier = Modifier.fillMaxWidth().testTag("ocr_output_text_field"),
            )

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

            Text(text = "Save Destination", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
              for (dest in OcrExportDestination.entries) {
                val enabled =
                  dest != OcrExportDestination.APPEND_TO_BOOK || state.availableBooks.isNotEmpty()
                FilterChip(
                  selected = state.destination == dest,
                  enabled = enabled,
                  onClick = { viewModel.selectDestination(dest) },
                  label = { Text(dest.label) },
                  colors = ocrChipColors(),
                  modifier = Modifier.testTag("ocr_dest_${dest.name}"),
                )
              }
            }

            if (state.destination == OcrExportDestination.NEW_BOOK) {
              OutlinedTextField(
                value = state.bookTitleInput,
                onValueChange = viewModel::updateBookTitle,
                label = { Text("Book Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("ocr_book_title_input"),
              )
            }

            if (state.destination == OcrExportDestination.APPEND_TO_BOOK && state.availableBooks.isNotEmpty()) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
              ) {
                for (book in state.availableBooks) {
                  FilterChip(
                    selected = state.targetBookId == book.id,
                    onClick = { viewModel.selectTargetBook(book.id) },
                    label = { Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = ocrChipColors(),
                    modifier = Modifier.testTag("ocr_target_book_${book.id}"),
                  )
                }
              }
            }

            if (state.destination != OcrExportDestination.CAPTURE_INBOX) {
              OutlinedTextField(
                value = state.chapterTitleInput,
                onValueChange = viewModel::updateChapterTitle,
                label = { Text("Chapter Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("ocr_chapter_title_input"),
              )
            }

            InkVaultGoldButton(
              text = if (state.isSaving) "Saving..." else "Save Extracted Text",
              icon = Icons.Outlined.LibraryAdd,
              enabled = !state.isSaving && state.combinedEditorText.isNotBlank(),
              onClick = { viewModel.saveExtractedText() },
              modifier = Modifier.fillMaxWidth().testTag("ocr_save_button"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ocrChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
  )
