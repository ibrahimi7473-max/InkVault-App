package com.inkvault.personal.feature.cover

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatAlignLeft
import androidx.compose.material.icons.outlined.FormatAlignRight
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.model.CoverBackgroundKind
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.CoverLayer
import com.inkvault.personal.core.common.model.CoverLayerKind
import com.inkvault.personal.core.common.model.CoverOrnamentKind
import com.inkvault.personal.core.common.model.CoverTextAlignment
import com.inkvault.personal.core.common.model.NormalizedCropRect
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.cover.CoverCanvasPreview
import com.inkvault.personal.core.designsystem.cover.parseCoverHexColor
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.io.File

private val LuxuryBackgroundPalette =
  listOf("#121318", "#0D231C", "#2D1016", "#0F172A", "#FAF6EC", "#EFE2C6")

private val LuxuryAccentPalette =
  listOf("#C8A252", "#E3C888", "#9E7828", "#F2EFE9", "#1A1917", "#D97706")

private val CoverFontChoices =
  listOf(
    "playfair_display" to "Playfair Serif",
    "inter" to "Inter Sans",
    "noto_nastaliq_urdu" to "Nastaliq Urdu",
    "noto_naskh_arabic" to "Naskh Arabic",
  )

@Composable
internal fun TemplatesGalleryPanel(
  templates: List<CoverDesign>,
  savedCovers: List<CoverDesign>,
  onApplyTemplate: (CoverDesign) -> Unit,
  onLoadSavedCover: (CoverDesign) -> Unit,
  onDeleteSavedCover: (String) -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
    Text("Ready-Made & Custom Templates", style = MaterialTheme.typography.titleMedium)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
      items(templates, key = { it.id }) { tpl ->
        val previewDoc = remember(tpl.layersJson) { CoverDocumentCodec.decodeOrDefault(tpl.layersJson) }
        InkVaultCard(
          elevated = true,
          onClick = { onApplyTemplate(tpl) },
          modifier = Modifier.width(124.dp).testTag("cover_template_${tpl.id}"),
        ) {
          Column(
            modifier = Modifier.padding(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            CoverCanvasPreview(document = previewDoc, modifier = Modifier.fillMaxWidth())
            Text(
              text = tpl.name,
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            InkVaultBadge(text = if (tpl.isBuiltIn) "PRESET" else "SAVED")
          }
        }
      }
    }

    if (savedCovers.isNotEmpty()) {
      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
      Text("Saved Covers (Tap to Re-edit)", style = MaterialTheme.typography.titleMedium)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
        items(savedCovers, key = { it.id }) { cover ->
          val previewDoc =
            remember(cover.layersJson) { CoverDocumentCodec.decodeOrDefault(cover.layersJson) }
          InkVaultCard(
            elevated = true,
            onClick = { onLoadSavedCover(cover) },
            modifier = Modifier.width(124.dp).testTag("saved_cover_${cover.id}"),
          ) {
            Column(
              modifier = Modifier.padding(spacing.xs),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              CoverCanvasPreview(document = previewDoc, modifier = Modifier.fillMaxWidth())
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = cover.name,
                  style = MaterialTheme.typography.labelSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = { onDeleteSavedCover(cover.id) },
                  modifier = Modifier.size(28.dp),
                ) {
                  Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete saved cover",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackgroundToolPanel(
  state: CoverDesignerUiState,
  onSelectKind: (CoverBackgroundKind) -> Unit,
  onSelectColors: (String, String) -> Unit,
  onUpdateScrim: (Float) -> Unit,
  onPickBackgroundImage: () -> Unit,
  onOpenBackgroundCrop: () -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val bg = state.document.background

  Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
    Text("Background Style", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
      CoverBackgroundKind.entries.forEach { kind ->
        FilterChip(
          selected = bg.kind == kind,
          onClick = { onSelectKind(kind) },
          label = { Text(kind.name.replace("_", " ")) },
          modifier = Modifier.testTag("bg_kind_${kind.name.lowercase()}"),
        )
      }
    }

    Text("Primary & Secondary Palette", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
      LuxuryBackgroundPalette.forEach { hex ->
        ColorSwatchDot(
          hex = hex,
          selected = bg.primaryHex.equals(hex, ignoreCase = true),
          onClick = { onSelectColors(hex, bg.secondaryHex) },
        )
      }
    }
    if (bg.kind == CoverBackgroundKind.GRADIENT_LINEAR || bg.kind == CoverBackgroundKind.GRADIENT_RADIAL) {
      Text("Secondary Gradient Stop", style = MaterialTheme.typography.labelSmall)
      Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
        LuxuryBackgroundPalette.forEach { hex ->
          ColorSwatchDot(
            hex = hex,
            selected = bg.secondaryHex.equals(hex, ignoreCase = true),
            onClick = { onSelectColors(bg.primaryHex, hex) },
          )
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
      InkVaultOutlinedButton(
        text = if (bg.imagePath == null) "Upload Cover Photo" else "Replace Photo",
        icon = Icons.Outlined.Image,
        onClick = onPickBackgroundImage,
        modifier = Modifier.testTag("pick_bg_image_button"),
      )
      if (!bg.imagePath.isNullOrBlank()) {
        InkVaultOutlinedButton(
          text = "Crop Photo",
          icon = Icons.Outlined.Crop,
          onClick = onOpenBackgroundCrop,
          modifier = Modifier.testTag("crop_bg_image_button"),
        )
      }
    }

    if (bg.kind == CoverBackgroundKind.IMAGE && !bg.imagePath.isNullOrBlank()) {
      Text(
        "Photo Darkening Scrim (${(bg.overlayScrimAlpha * 100).toInt()}%)",
        style = MaterialTheme.typography.labelLarge,
      )
      Slider(
        value = bg.overlayScrimAlpha,
        onValueChange = onUpdateScrim,
        valueRange = 0f..0.85f,
      )
    }
  }
}

@Composable
internal fun LayerStackPanel(
  layers: List<CoverLayer>,
  selectedLayerId: String?,
  onSelectLayer: (String) -> Unit,
  onAddTextLayer: () -> Unit,
  onPickImageLayer: () -> Unit,
  onAddOrnament: () -> Unit,
  onToggleVisibility: (String) -> Unit,
  onToggleLock: (String) -> Unit,
  onMoveZOrder: (String, Int) -> Unit,
  onCropImageLayer: (CoverLayer) -> Unit,
  onDeleteLayer: (String) -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
      InkVaultOutlinedButton(
        text = "+ Text",
        icon = Icons.Outlined.Add,
        onClick = onAddTextLayer,
        modifier = Modifier.testTag("add_text_layer_button"),
      )
      InkVaultOutlinedButton(
        text = "+ Image",
        icon = Icons.Outlined.Image,
        onClick = onPickImageLayer,
        modifier = Modifier.testTag("add_image_layer_button"),
      )
      InkVaultOutlinedButton(
        text = "+ Ornament",
        onClick = onAddOrnament,
        modifier = Modifier.testTag("add_ornament_layer_button"),
      )
    }

    // Show top-most layer first in UI stack
    layers.asReversed().forEach { layer ->
      val isSelected = layer.id == selectedLayerId
      InkVaultCard(
        elevated = isSelected,
        onClick = { onSelectLayer(layer.id) },
        modifier = Modifier.fillMaxWidth().testTag("layer_row_${layer.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = layer.name,
              style = MaterialTheme.typography.titleMedium,
              color = if (isSelected) colors.goldAccent else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = layer.kind.name,
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (layer.kind == CoverLayerKind.IMAGE && !layer.imagePath.isNullOrBlank()) {
              IconButton(onClick = { onCropImageLayer(layer) }) {
                Icon(Icons.Outlined.Crop, contentDescription = "Crop image layer", tint = colors.goldAccent)
              }
            }
            IconButton(onClick = { onMoveZOrder(layer.id, 1) }) {
              Icon(Icons.Outlined.ArrowUpward, contentDescription = "Bring forward")
            }
            IconButton(onClick = { onMoveZOrder(layer.id, -1) }) {
              Icon(Icons.Outlined.ArrowDownward, contentDescription = "Send backward")
            }
            IconButton(onClick = { onToggleVisibility(layer.id) }) {
              Icon(
                imageVector =
                  if (layer.isVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                contentDescription = "Toggle layer visibility",
              )
            }
            IconButton(onClick = { onToggleLock(layer.id) }) {
              Icon(
                imageVector = if (layer.isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                contentDescription = "Toggle layer lock",
                tint = if (layer.isLocked) colors.goldAccent else colors.mutedInk,
              )
            }
            IconButton(onClick = { onDeleteLayer(layer.id) }) {
              Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Delete layer",
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TypographyToolPanel(
  state: CoverDesignerUiState,
  onSelectLayer: (String) -> Unit,
  onUpdateSelectedLayer: ((CoverLayer) -> CoverLayer) -> Unit,
  onAlignSelected: (CoverTextAlignment?, Float?) -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val textLayers = state.document.layers.filter { it.kind == CoverLayerKind.TEXT }
  val activeText =
    state.selectedLayer?.takeIf { it.kind == CoverLayerKind.TEXT } ?: textLayers.firstOrNull()

  Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
    if (textLayers.isNotEmpty()) {
      Text("Select Text Layer", style = MaterialTheme.typography.labelLarge)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
        textLayers.forEach { tl ->
          FilterChip(
            selected = activeText?.id == tl.id,
            onClick = { onSelectLayer(tl.id) },
            label = { Text(tl.name) },
          )
        }
      }
    }

    if (activeText == null) {
      Text(
        "No text layer selected. Add a text layer from the Layers tab.",
        style = MaterialTheme.typography.bodyMedium,
      )
      return
    }

    OutlinedTextField(
      value = activeText.text,
      onValueChange = { txt ->
        onSelectLayer(activeText.id)
        onUpdateSelectedLayer { it.copy(text = txt, isVisible = true) }
      },
      label = { Text("${activeText.name} Content (Urdu / English)") },
      maxLines = 3,
      modifier = Modifier.fillMaxWidth().testTag("cover_text_content_input"),
    )

    Text("Font Family", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
      CoverFontChoices.forEach { (id, label) ->
        FilterChip(
          selected = activeText.fontId == id,
          onClick = {
            onSelectLayer(activeText.id)
            onUpdateSelectedLayer { it.copy(fontId = id) }
          },
          label = { Text(label) },
        )
      }
    }

    Text("Size (${activeText.fontSizeSp.toInt()} sp)", style = MaterialTheme.typography.labelLarge)
    Slider(
      value = activeText.fontSizeSp,
      onValueChange = { size ->
        onSelectLayer(activeText.id)
        onUpdateSelectedLayer { it.copy(fontSizeSp = size) }
      },
      valueRange = 10f..56f,
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
        IconButton(
          onClick = {
            onSelectLayer(activeText.id)
            onAlignSelected(CoverTextAlignment.START, null)
          }
        ) {
          Icon(Icons.Outlined.FormatAlignLeft, contentDescription = "Align left")
        }
        IconButton(
          onClick = {
            onSelectLayer(activeText.id)
            onAlignSelected(CoverTextAlignment.CENTER, null)
          }
        ) {
          Icon(Icons.Outlined.FormatAlignCenter, contentDescription = "Align center")
        }
        IconButton(
          onClick = {
            onSelectLayer(activeText.id)
            onAlignSelected(CoverTextAlignment.END, null)
          }
        ) {
          Icon(Icons.Outlined.FormatAlignRight, contentDescription = "Align right")
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
        FilterChip(
          selected = activeText.isBold,
          onClick = {
            onSelectLayer(activeText.id)
            onUpdateSelectedLayer { it.copy(isBold = !it.isBold) }
          },
          label = { Text("Bold") },
        )
        FilterChip(
          selected = activeText.isItalic,
          onClick = {
            onSelectLayer(activeText.id)
            onUpdateSelectedLayer { it.copy(isItalic = !it.isItalic) }
          },
          label = { Text("Italic") },
        )
      }
    }

    Text("Quick Vertical Position", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
      FilterChip(
        selected = activeText.yFraction < 0.34f,
        onClick = {
          onSelectLayer(activeText.id)
          onAlignSelected(null, 0.24f)
        },
        label = { Text("Top") },
      )
      FilterChip(
        selected = activeText.yFraction in 0.34f..0.66f,
        onClick = {
          onSelectLayer(activeText.id)
          onAlignSelected(null, 0.48f)
        },
        label = { Text("Center") },
      )
      FilterChip(
        selected = activeText.yFraction > 0.66f,
        onClick = {
          onSelectLayer(activeText.id)
          onAlignSelected(null, 0.82f)
        },
        label = { Text("Bottom") },
      )
    }

    Text("Text Ink Color", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
      LuxuryAccentPalette.forEach { hex ->
        ColorSwatchDot(
          hex = hex,
          selected = activeText.colorHex.equals(hex, ignoreCase = true),
          onClick = {
            onSelectLayer(activeText.id)
            onUpdateSelectedLayer { it.copy(colorHex = hex) }
          },
        )
      }
    }

    Text("Fine X / Y Position (or drag on cover)", style = MaterialTheme.typography.labelSmall)
    Slider(
      value = activeText.xFraction,
      onValueChange = { x ->
        onSelectLayer(activeText.id)
        onUpdateSelectedLayer { it.copy(xFraction = x) }
      },
      valueRange = 0.1f..0.9f,
    )
    Slider(
      value = activeText.yFraction,
      onValueChange = { y ->
        onSelectLayer(activeText.id)
        onUpdateSelectedLayer { it.copy(yFraction = y) }
      },
      valueRange = 0.08f..0.92f,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrnamentsToolPanel(
  selectedLayer: CoverLayer?,
  onAddOrnament: (CoverOrnamentKind) -> Unit,
  onUpdateOrnament: ((CoverLayer) -> CoverLayer) -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
    Text("Add Decorative Ornament", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
      CoverOrnamentKind.entries.forEach { kind ->
        FilterChip(
          selected = selectedLayer?.kind == CoverLayerKind.ORNAMENT && selectedLayer.ornamentKind == kind,
          onClick = { onAddOrnament(kind) },
          label = { Text(kind.name.replace("_", " ")) },
          modifier = Modifier.testTag("add_ornament_${kind.name.lowercase()}"),
        )
      }
    }

    if (selectedLayer?.kind == CoverLayerKind.ORNAMENT) {
      Text("Ornament Accent", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
        LuxuryAccentPalette.forEach { hex ->
          ColorSwatchDot(
            hex = hex,
            selected = selectedLayer.accentHex.equals(hex, ignoreCase = true),
            onClick = { onUpdateOrnament { it.copy(accentHex = hex) } },
          )
        }
      }
      Text("Stroke Thickness", style = MaterialTheme.typography.labelLarge)
      Slider(
        value = selectedLayer.strokeWidthDp,
        onValueChange = { w -> onUpdateOrnament { it.copy(strokeWidthDp = w) } },
        valueRange = 1f..6f,
      )
      Text("Opacity (${(selectedLayer.opacity * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge)
      Slider(
        value = selectedLayer.opacity,
        onValueChange = { a -> onUpdateOrnament { it.copy(opacity = a) } },
        valueRange = 0.15f..1f,
      )
    }
  }
}

@Composable
internal fun SpineAndBackPanel(
  state: CoverDesignerUiState,
  onUpdateSpineTitle: (String) -> Unit,
  onUpdateSpineAuthor: (String) -> Unit,
  onUpdateBackBlurb: (String) -> Unit,
  onUpdateBackFooter: (String) -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
    Text("Spine Configuration", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
      value = state.document.spine.titleText,
      onValueChange = onUpdateSpineTitle,
      label = { Text("Spine Title") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("spine_title_input"),
    )
    OutlinedTextField(
      value = state.document.spine.authorText,
      onValueChange = onUpdateSpineAuthor,
      label = { Text("Spine Author") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    Text("Back Cover Blurb", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
      value = state.document.back.blurbText,
      onValueChange = onUpdateBackBlurb,
      label = { Text("Synopsis / Dedication") },
      minLines = 3,
      maxLines = 5,
      modifier = Modifier.fillMaxWidth().testTag("back_blurb_input"),
    )
    OutlinedTextField(
      value = state.document.back.footerText,
      onValueChange = onUpdateBackFooter,
      label = { Text("Colophon / Edition Mark") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
internal fun ImageCropDialog(
  imagePath: String,
  initialCrop: NormalizedCropRect,
  onDismiss: () -> Unit,
  onApplyCrop: (NormalizedCropRect) -> Unit,
) {
  var crop by remember(initialCrop) { mutableStateOf(initialCrop.normalized()) }
  val vaultFileCrypto = com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto.current
  val bitmap =
    remember(imagePath, vaultFileCrypto) {
      val file = File(imagePath)
      com.inkvault.personal.core.designsystem.theme.decodeVaultBitmap(file, vaultFileCrypto)
        ?.asImageBitmap()
    }
  val spacing = InkVaultThemeTokens.spacing

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Crop & Frame Image") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        if (bitmap != null) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black),
          ) {
            Image(
              bitmap = bitmap,
              contentDescription = "Crop preview",
              contentScale = ContentScale.FillBounds,
              modifier = Modifier.fillMaxSize(),
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
              val l = crop.left * size.width
              val t = crop.top * size.height
              val r = crop.right * size.width
              val b = crop.bottom * size.height
              // Dim outside crop rectangle
              drawRect(Color.Black.copy(alpha = 0.55f), Offset.Zero, Size(size.width, t))
              drawRect(Color.Black.copy(alpha = 0.55f), Offset(0f, b), Size(size.width, size.height - b))
              drawRect(Color.Black.copy(alpha = 0.55f), Offset(0f, t), Size(l, b - t))
              drawRect(Color.Black.copy(alpha = 0.55f), Offset(r, t), Size(size.width - r, b - t))
              drawRect(
                color = Color(0xFFE3C888),
                topLeft = Offset(l, t),
                size = Size(r - l, b - t),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f),
              )
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
          FilterChip(
            selected = false,
            onClick = { crop = NormalizedCropRect(0f, 0f, 1f, 1f) },
            label = { Text("Full") },
          )
          FilterChip(
            selected = false,
            onClick = { crop = NormalizedCropRect(0.14f, 0f, 0.86f, 1f) },
            label = { Text("Book 5:7") },
          )
          FilterChip(
            selected = false,
            onClick = { crop = NormalizedCropRect(0.15f, 0.15f, 0.85f, 0.85f) },
            label = { Text("Center Zoom") },
          )
        }

        Text("Left (${(crop.left * 100).toInt()}%) / Right (${(crop.right * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
        Slider(
          value = crop.left,
          onValueChange = { l -> crop = crop.copy(left = l).normalized() },
          valueRange = 0f..0.75f,
        )
        Slider(
          value = crop.right,
          onValueChange = { r -> crop = crop.copy(right = r).normalized() },
          valueRange = 0.25f..1f,
        )
        Text("Top (${(crop.top * 100).toInt()}%) / Bottom (${(crop.bottom * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
        Slider(
          value = crop.top,
          onValueChange = { t -> crop = crop.copy(top = t).normalized() },
          valueRange = 0f..0.75f,
        )
        Slider(
          value = crop.bottom,
          onValueChange = { b -> crop = crop.copy(bottom = b).normalized() },
          valueRange = 0.25f..1f,
        )
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Apply Crop",
        onClick = {
          onApplyCrop(crop.normalized())
          onDismiss()
        },
        modifier = Modifier.testTag("confirm_crop_button"),
      )
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun ColorSwatchDot(hex: String, selected: Boolean, onClick: () -> Unit) {
  val color = parseCoverHexColor(hex, Color.Black)
  Box(
    modifier =
      Modifier.size(34.dp)
        .clip(CircleShape)
        .background(color)
        .border(
          width = if (selected) 2.5.dp else 1.dp,
          color = if (selected) Color(0xFFE3C888) else Color(0x55888888),
          shape = CircleShape,
        )
        .clickable(onClick = onClick),
  )
}
