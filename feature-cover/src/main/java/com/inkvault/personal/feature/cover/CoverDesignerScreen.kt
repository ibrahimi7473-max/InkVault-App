package com.inkvault.personal.feature.cover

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.CoverLayer
import com.inkvault.personal.core.common.model.CoverOrnamentKind
import com.inkvault.personal.core.common.model.CoverSurface
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.cover.CoverBitmapRenderer
import com.inkvault.personal.core.designsystem.cover.CoverCanvasPreview
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

private enum class ImagePickTarget {
  BACKGROUND,
  LAYER,
}

@Composable
private fun rememberPhotoPickerAction(onPicked: (Uri) -> Unit): () -> Unit {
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

@Composable
fun CoverDesignerScreen(
  bookId: String,
  coverDesignId: String?,
  viewModel: CoverDesignerViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  LaunchedEffect(bookId, coverDesignId) {
    viewModel.loadForBook(bookId = bookId, coverDesignId = coverDesignId)
  }

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val vaultFileCrypto = com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto.current
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  var pendingPickTarget by remember { mutableStateOf(ImagePickTarget.BACKGROUND) }
  val launchPhotoPicker =
    rememberPhotoPickerAction { uri ->
      when (pendingPickTarget) {
        ImagePickTarget.BACKGROUND -> viewModel.importBackgroundImage(uri.toString())
        ImagePickTarget.LAYER -> viewModel.importImageLayer(uri.toString())
      }
    }

  var showMenu by remember { mutableStateOf(false) }
  var showSaveTemplateDialog by remember { mutableStateOf(false) }
  var showCropBgDialog by remember { mutableStateOf(false) }
  var croppingImageLayer by remember { mutableStateOf<CoverLayer?>(null) }

  val renderThumbnail: (com.inkvault.personal.core.common.model.CoverDocument) -> ByteArray? = { doc ->
    runCatching {
      val bmp =
        CoverBitmapRenderer.renderFrontCoverBitmap(
          context = context,
          document = doc,
          widthPx = 480,
          heightPx = 686,
          vaultFileCrypto = vaultFileCrypto,
        )
      CoverBitmapRenderer.encodePng(bmp).also { bmp.recycle() }
    }.getOrNull()
  }

  Column(modifier = modifier.fillMaxSize().testTag("cover_designer_screen")) {
    // Top Studio Header Bar
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("cover_back_button")) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Back",
          tint = colors.goldAccent,
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Cover Studio",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = state.book?.title ?: state.coverName,
          style = MaterialTheme.typography.labelSmall,
          color = colors.mutedInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      InkVaultGoldButton(
        text = if (state.isSaving) "Saving..." else "Save & Apply",
        icon = Icons.Outlined.Save,
        enabled = !state.isSaving,
        onClick = { viewModel.saveAndApplyToBook(renderThumbnail) },
        modifier = Modifier.testTag("cover_save_apply_button"),
      )
      Box {
        IconButton(
          onClick = { showMenu = true },
          modifier = Modifier.testTag("cover_more_menu_button"),
        ) {
          Icon(Icons.Outlined.MoreVert, contentDescription = "More cover options")
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
          DropdownMenuItem(
            text = { Text("Duplicate Cover Design") },
            leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
            onClick = {
              showMenu = false
              viewModel.duplicateCurrentCover()
            },
          )
          DropdownMenuItem(
            text = { Text("Save as Cover Template") },
            leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, contentDescription = null) },
            onClick = {
              showMenu = false
              showSaveTemplateDialog = true
            },
          )
        }
      }
    }

    if (!state.statusMessage.isNullOrBlank()) {
      Surface(color = colors.goldSubtle, modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.md, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = state.statusMessage.orEmpty(),
            style = MaterialTheme.typography.labelLarge,
            color = colors.goldAccent,
          )
          TextButton(onClick = viewModel::clearStatusMessage) { Text("OK") }
        }
      }
    }

    HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
      val isWide = maxWidth >= 600.dp

      val canvasPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Column(
          modifier = paneModifier.padding(spacing.sm),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            CoverSurface.entries.forEach { surface ->
              FilterChip(
                selected = state.surface == surface,
                onClick = { viewModel.selectSurface(surface) },
                label = { Text(surface.name) },
                modifier = Modifier.testTag("cover_surface_${surface.name.lowercase()}"),
              )
            }
          }
          Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            CoverCanvasPreview(
              document = state.document,
              surface = state.surface,
              selectedLayerId = state.selectedLayerId,
              interactive = state.surface == CoverSurface.FRONT,
              onSelectLayer = viewModel::selectLayer,
              onDragLayer = viewModel::moveLayer,
              modifier =
                Modifier.widthIn(max = 260.dp)
                  .fillMaxHeight()
                  .testTag("cover_canvas_preview"),
            )
          }
          state.selectedLayer?.let { layer ->
            InkVaultBadge(text = "Selected: ${layer.name}")
          }
        }
      }

      val inspectorPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Column(modifier = paneModifier) {
          LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          ) {
            items(CoverEditorTool.entries) { tool ->
              FilterChip(
                selected = state.activeTool == tool,
                onClick = { viewModel.selectTool(tool) },
                label = { Text(tool.name.replace("_", " & ")) },
                modifier = Modifier.testTag("cover_tool_${tool.name.lowercase()}"),
              )
            }
          }
          HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
          Column(
            modifier =
              Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
          ) {
            when (state.activeTool) {
              CoverEditorTool.TEMPLATES ->
                TemplatesGalleryPanel(
                  templates = state.coverTemplates,
                  savedCovers = state.savedCovers,
                  onApplyTemplate = { viewModel.applyTemplate(it, keepCurrentText = true) },
                  onLoadSavedCover = viewModel::loadExistingCover,
                  onDeleteSavedCover = viewModel::deleteSavedCover,
                )
              CoverEditorTool.BACKGROUND ->
                BackgroundToolPanel(
                  state = state,
                  onSelectKind = viewModel::updateBackgroundKind,
                  onSelectColors = viewModel::updateBackgroundColors,
                  onUpdateScrim = viewModel::updateBackgroundScrim,
                  onPickBackgroundImage = {
                    pendingPickTarget = ImagePickTarget.BACKGROUND
                    launchPhotoPicker()
                  },
                  onOpenBackgroundCrop = { showCropBgDialog = true },
                )
              CoverEditorTool.LAYERS ->
                LayerStackPanel(
                  layers = state.document.layers,
                  selectedLayerId = state.selectedLayerId,
                  onSelectLayer = { viewModel.selectLayer(it) },
                  onAddTextLayer = { viewModel.addTextLayer() },
                  onPickImageLayer = {
                    pendingPickTarget = ImagePickTarget.LAYER
                    launchPhotoPicker()
                  },
                  onAddOrnament = { viewModel.addOrnamentLayer(CoverOrnamentKind.GOLD_DIVIDER) },
                  onToggleVisibility = viewModel::toggleLayerVisibility,
                  onToggleLock = viewModel::toggleLayerLock,
                  onMoveZOrder = viewModel::moveLayerZOrder,
                  onCropImageLayer = { croppingImageLayer = it },
                  onDeleteLayer = viewModel::deleteLayer,
                )
              CoverEditorTool.TYPOGRAPHY ->
                TypographyToolPanel(
                  state = state,
                  onSelectLayer = { viewModel.selectLayer(it) },
                  onUpdateSelectedLayer = viewModel::updateSelectedLayer,
                  onAlignSelected = viewModel::alignSelectedLayer,
                )
              CoverEditorTool.ORNAMENTS ->
                OrnamentsToolPanel(
                  selectedLayer = state.selectedLayer,
                  onAddOrnament = { viewModel.addOrnamentLayer(it) },
                  onUpdateOrnament = viewModel::updateSelectedLayer,
                )
              CoverEditorTool.SPINE_BACK ->
                SpineAndBackPanel(
                  state = state,
                  onUpdateSpineTitle = { txt -> viewModel.updateSpine { it.copy(titleText = txt) } },
                  onUpdateSpineAuthor = { txt -> viewModel.updateSpine { it.copy(authorText = txt) } },
                  onUpdateBackBlurb = { txt -> viewModel.updateBackCover { it.copy(blurbText = txt) } },
                  onUpdateBackFooter = { txt -> viewModel.updateBackCover { it.copy(footerText = txt) } },
                )
            }
            Spacer(modifier = Modifier.height(spacing.md))
          }
        }
      }

      if (isWide) {
        Row(modifier = Modifier.fillMaxSize()) {
          canvasPane(Modifier.weight(0.45f).fillMaxHeight())
          VerticalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
          inspectorPane(Modifier.weight(0.55f).fillMaxHeight())
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          canvasPane(Modifier.fillMaxWidth().height(290.dp))
          HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
          inspectorPane(Modifier.weight(1f).fillMaxWidth())
        }
      }
    }
  }

  if (showSaveTemplateDialog) {
    var tplName by remember { mutableStateOf("${state.coverName} Preset") }
    AlertDialog(
      onDismissRequest = { showSaveTemplateDialog = false },
      title = { Text("Save as Cover Template") },
      text = {
        OutlinedTextField(
          value = tplName,
          onValueChange = { tplName = it },
          label = { Text("Template Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("save_cover_template_name_input"),
        )
      },
      confirmButton = {
        InkVaultGoldButton(
          text = "Save Template",
          enabled = tplName.isNotBlank(),
          onClick = {
            viewModel.saveAsCustomTemplate(tplName, renderThumbnail)
            showSaveTemplateDialog = false
          },
          modifier = Modifier.testTag("confirm_save_cover_template"),
        )
      },
      dismissButton = {
        TextButton(onClick = { showSaveTemplateDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showCropBgDialog && !state.document.background.imagePath.isNullOrBlank()) {
    ImageCropDialog(
      imagePath = state.document.background.imagePath!!,
      initialCrop = state.document.background.imageCrop,
      onDismiss = { showCropBgDialog = false },
      onApplyCrop = viewModel::updateBackgroundCrop,
    )
  }

  croppingImageLayer?.let { layer ->
    if (!layer.imagePath.isNullOrBlank()) {
      ImageCropDialog(
        imagePath = layer.imagePath!!,
        initialCrop = layer.cropRect,
        onDismiss = { croppingImageLayer = null },
        onApplyCrop = { rect ->
          viewModel.updateLayerById(layer.id) { it.copy(cropRect = rect) }
        },
      )
    }
  }
}
