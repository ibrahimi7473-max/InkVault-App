package com.inkvault.personal.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.DocumentPreferences
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.TextAlignment
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.cover.parseCoverHexColor
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import kotlin.math.roundToInt

private val TEXT_COLOR_SWATCHES =
  listOf(null to "Default", "#F2EFE9" to "Ivory", "#C8A252" to "Gold", "#CF6679" to "Crimson", "#7FA886" to "Sage", "#1A1917" to "Ink")

private val HIGHLIGHT_SWATCHES =
  listOf(null to "None", "#332812" to "Gold Tint", "#3F2933" to "Rose Tint", "#233628" to "Sage Tint", "#F7E7A9" to "Cream Gold")

@Composable
fun WritingFormattingToolbar(
  selectedBlock: DocumentBlockNode?,
  canUndo: Boolean,
  canRedo: Boolean,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onSetBlockType: (DocumentBlockType, Int) -> Unit,
  onToggleBold: () -> Unit,
  onToggleItalic: () -> Unit,
  onToggleUnderline: () -> Unit,
  onSetDirection: (ParagraphDirection) -> Unit,
  onSetAlignment: (TextAlignment) -> Unit,
  onSetTextColor: (String?) -> Unit,
  onSetHighlight: (String?) -> Unit,
  onOpenLinkDialog: () -> Unit,
  onPickImage: () -> Unit,
  onInsertPageBreak: () -> Unit,
  onOpenPreferences: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  var showColorMenu by remember { mutableStateOf(false) }
  var showHighlightMenu by remember { mutableStateOf(false) }
  var showAlignMenu by remember { mutableStateOf(false) }
  var showHeadingMenu by remember { mutableStateOf(false) }

  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column {
      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
      LazyRow(
        contentPadding = PaddingValues(horizontal = spacing.sm, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("editor_formatting_toolbar_row"),
      ) {
        item {
          ToolbarIconAction(
            icon = Icons.AutoMirrored.Filled.Undo,
            contentDescription = "Undo",
            enabled = canUndo,
            testTag = "editor_undo_button",
            onClick = onUndo,
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.AutoMirrored.Filled.Redo,
            contentDescription = "Redo",
            enabled = canRedo,
            testTag = "editor_redo_button",
            onClick = onRedo,
          )
        }
        item {
          Box {
            val isHeading = selectedBlock?.type == DocumentBlockType.HEADING
            FilterChip(
              selected = isHeading,
              onClick = { showHeadingMenu = true },
              label = { Text(if (isHeading) "H${selectedBlock?.headingLevel ?: 1}" else "Heading") },
              colors = toolbarChipColors(),
              modifier = Modifier.testTag("editor_heading_menu_button"),
            )
            DropdownMenu(expanded = showHeadingMenu, onDismissRequest = { showHeadingMenu = false }) {
              DropdownMenuItem(
                text = { Text("Paragraph") },
                modifier = Modifier.testTag("editor_block_paragraph"),
                onClick = {
                  showHeadingMenu = false
                  onSetBlockType(DocumentBlockType.PARAGRAPH, 1)
                },
              )
              (1..4).forEach { level ->
                DropdownMenuItem(
                  text = { Text("Heading $level") },
                  modifier = Modifier.testTag("editor_block_heading_$level"),
                  onClick = {
                    showHeadingMenu = false
                    onSetBlockType(DocumentBlockType.HEADING, level)
                  },
                )
              }
            }
          }
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.FormatBold,
            contentDescription = "Bold",
            selected = selectedBlock?.formatting?.bold == true,
            testTag = "editor_bold_button",
            onClick = onToggleBold,
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.FormatItalic,
            contentDescription = "Italic",
            selected = selectedBlock?.formatting?.italic == true,
            testTag = "editor_italic_button",
            onClick = onToggleItalic,
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.FormatUnderlined,
            contentDescription = "Underline",
            selected = selectedBlock?.formatting?.underline == true,
            testTag = "editor_underline_button",
            onClick = onToggleUnderline,
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
            contentDescription = "Bullet list",
            selected = selectedBlock?.type == DocumentBlockType.BULLET_LIST_ITEM,
            testTag = "editor_block_bullet",
            onClick = {
              val next =
                if (selectedBlock?.type == DocumentBlockType.BULLET_LIST_ITEM)
                  DocumentBlockType.PARAGRAPH
                else DocumentBlockType.BULLET_LIST_ITEM
              onSetBlockType(next, 1)
            },
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.FormatListNumbered,
            contentDescription = "Numbered list",
            selected = selectedBlock?.type == DocumentBlockType.ORDERED_LIST_ITEM,
            testTag = "editor_block_ordered",
            onClick = {
              val next =
                if (selectedBlock?.type == DocumentBlockType.ORDERED_LIST_ITEM)
                  DocumentBlockType.PARAGRAPH
                else DocumentBlockType.ORDERED_LIST_ITEM
              onSetBlockType(next, 1)
            },
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.FormatQuote,
            contentDescription = "Quote block",
            selected = selectedBlock?.type == DocumentBlockType.BLOCKQUOTE,
            testTag = "editor_block_blockquote",
            onClick = {
              val next =
                if (selectedBlock?.type == DocumentBlockType.BLOCKQUOTE)
                  DocumentBlockType.PARAGRAPH
                else DocumentBlockType.BLOCKQUOTE
              onSetBlockType(next, 1)
            },
          )
        }
        item {
          FilterChip(
            selected = selectedBlock?.direction == ParagraphDirection.RTL,
            onClick = {
              val next =
                when (selectedBlock?.direction) {
                  ParagraphDirection.AUTO -> ParagraphDirection.RTL
                  ParagraphDirection.RTL -> ParagraphDirection.LTR
                  else -> ParagraphDirection.AUTO
                }
              onSetDirection(next)
            },
            label = {
              Text(
                when (selectedBlock?.direction) {
                  ParagraphDirection.RTL -> "RTL"
                  ParagraphDirection.LTR -> "LTR"
                  else -> "Auto"
                }
              )
            },
            colors = toolbarChipColors(),
            modifier = Modifier.testTag("editor_direction_cycle_button"),
          )
        }
        item {
          Box {
            val alignIcon =
              when (selectedBlock?.alignment) {
                TextAlignment.CENTER -> Icons.Filled.FormatAlignCenter
                TextAlignment.END -> Icons.AutoMirrored.Filled.FormatAlignRight
                TextAlignment.JUSTIFY -> Icons.Filled.FormatAlignJustify
                else -> Icons.AutoMirrored.Filled.FormatAlignLeft
              }
            ToolbarIconAction(
              icon = alignIcon,
              contentDescription = "Alignment",
              testTag = "editor_align_button",
              onClick = { showAlignMenu = true },
            )
            DropdownMenu(expanded = showAlignMenu, onDismissRequest = { showAlignMenu = false }) {
              TextAlignment.entries.forEach { align ->
                DropdownMenuItem(
                  text = { Text(align.name.lowercase().replaceFirstChar { it.uppercase() }) },
                  onClick = {
                    showAlignMenu = false
                    onSetAlignment(align)
                  },
                )
              }
            }
          }
        }
        item {
          Box {
            ToolbarIconAction(
              icon = Icons.Filled.FormatColorText,
              contentDescription = "Text color",
              selected = !selectedBlock?.formatting?.textColorHex.isNullOrBlank(),
              testTag = "editor_text_color_button",
              onClick = { showColorMenu = true },
            )
            DropdownMenu(expanded = showColorMenu, onDismissRequest = { showColorMenu = false }) {
              TEXT_COLOR_SWATCHES.forEach { (hex, label) ->
                DropdownMenuItem(
                  text = {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Box(
                        modifier =
                          Modifier.size(16.dp)
                            .clip(CircleShape)
                            .background(hex?.let { parseCoverHexColor(it) } ?: MaterialTheme.colorScheme.onSurface)
                            .border(0.5.dp, colors.hairlineDivider, CircleShape)
                      )
                      Text(label)
                    }
                  },
                  onClick = {
                    showColorMenu = false
                    onSetTextColor(hex)
                  },
                )
              }
            }
          }
        }
        item {
          Box {
            ToolbarIconAction(
              icon = Icons.Filled.FormatColorFill,
              contentDescription = "Highlight color",
              selected = !selectedBlock?.formatting?.highlightHex.isNullOrBlank(),
              testTag = "editor_highlight_button",
              onClick = { showHighlightMenu = true },
            )
            DropdownMenu(
              expanded = showHighlightMenu,
              onDismissRequest = { showHighlightMenu = false },
            ) {
              HIGHLIGHT_SWATCHES.forEach { (hex, label) ->
                DropdownMenuItem(
                  text = {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Box(
                        modifier =
                          Modifier.size(16.dp)
                            .clip(CircleShape)
                            .background(hex?.let { parseCoverHexColor(it) } ?: Color.Transparent)
                            .border(0.5.dp, colors.hairlineDivider, CircleShape)
                      )
                      Text(label)
                    }
                  },
                  onClick = {
                    showHighlightMenu = false
                    onSetHighlight(hex)
                  },
                )
              }
            }
          }
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.Link,
            contentDescription = "Hyperlink",
            selected = !selectedBlock?.formatting?.linkUrl.isNullOrBlank(),
            testTag = "editor_link_button",
            onClick = onOpenLinkDialog,
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.Image,
            contentDescription = "Insert image",
            testTag = "editor_image_button",
            onClick = onPickImage,
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.HorizontalRule,
            contentDescription = "Insert page break",
            testTag = "editor_page_break_button",
            onClick = onInsertPageBreak,
          )
        }
        item {
          ToolbarIconAction(
            icon = Icons.Filled.Tune,
            contentDescription = "Typography & margins",
            testTag = "editor_prefs_button",
            onClick = onOpenPreferences,
          )
        }
      }
      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
    }
  }
}

@Composable
private fun ToolbarIconAction(
  icon: ImageVector,
  contentDescription: String,
  testTag: String,
  enabled: Boolean = true,
  selected: Boolean = false,
  onClick: () -> Unit,
) {
  val colors = InkVaultThemeTokens.colors
  IconButton(
    onClick = onClick,
    enabled = enabled,
    modifier =
      Modifier.size(44.dp)
        .clip(MaterialTheme.shapes.small)
        .background(if (selected) colors.goldSubtle else Color.Transparent)
        .testTag(testTag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint =
        when {
          !enabled -> colors.mutedInk.copy(alpha = 0.35f)
          selected -> colors.goldAccent
          else -> MaterialTheme.colorScheme.onSurface
        },
    )
  }
}

@Composable
private fun toolbarChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = InkVaultThemeTokens.colors.goldSubtle,
    selectedLabelColor = InkVaultThemeTokens.colors.goldAccent,
  )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WritingPreferencesDialog(
  preferences: DocumentPreferences,
  onDismiss: () -> Unit,
  onSave: (DocumentPreferences) -> Unit,
) {
  var fontId by remember(preferences) { mutableStateOf(preferences.fontId) }
  var fontSizeSp by remember(preferences) { mutableFloatStateOf(preferences.fontSizeSp) }
  var lineSpacing by remember(preferences) { mutableFloatStateOf(preferences.lineSpacingMultiplier) }
  var paraSpacing by remember(preferences) { mutableFloatStateOf(preferences.paragraphSpacingDp) }
  var marginDp by remember(preferences) { mutableFloatStateOf(preferences.horizontalMarginDp) }
  var defaultDir by remember(preferences) { mutableStateOf(preferences.defaultDirection) }
  val spacing = InkVaultThemeTokens.spacing

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Typography & Page Margins") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        Text("Manuscript Font", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(
            "noto_nastaliq_urdu" to "Nastaliq Urdu",
            "noto_naskh_arabic" to "Naskh Arabic",
            "playfair_display" to "Playfair Serif",
            "inter" to "Inter Sans",
          ).forEach { (id, label) ->
            FilterChip(selected = fontId == id, onClick = { fontId = id }, label = { Text(label) })
          }
        }
        Text("Default Direction", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ParagraphDirection.entries.forEach { dir ->
            FilterChip(
              selected = defaultDir == dir,
              onClick = { defaultDir = dir },
              label = { Text(dir.name) },
            )
          }
        }
        Text("Font Size: ${fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.labelLarge)
        Slider(value = fontSizeSp, onValueChange = { fontSizeSp = it }, valueRange = 14f..30f)

        Text(
          "Line Spacing: ${"%.2f".format(lineSpacing)}x",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(value = lineSpacing, onValueChange = { lineSpacing = it }, valueRange = 1.2f..2.4f)

        Text(
          "Paragraph Spacing: ${paraSpacing.roundToInt()} dp",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(value = paraSpacing, onValueChange = { paraSpacing = it }, valueRange = 4f..28f)

        Text(
          "Horizontal Margins: ${marginDp.roundToInt()} dp",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(value = marginDp, onValueChange = { marginDp = it }, valueRange = 8f..40f)
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Apply",
        modifier = Modifier.testTag("editor_prefs_apply_button"),
        onClick = {
          onSave(
            DocumentPreferences(
              fontId = fontId,
              fontSizeSp = fontSizeSp,
              lineSpacingMultiplier = lineSpacing,
              paragraphSpacingDp = paraSpacing,
              horizontalMarginDp = marginDp,
              defaultDirection = defaultDir,
            )
          )
          onDismiss()
        },
      )
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun InsertLinkDialog(
  initialUrl: String,
  onDismiss: () -> Unit,
  onConfirm: (String?) -> Unit,
) {
  var url by remember(initialUrl) { mutableStateOf(initialUrl) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Block Hyperlink") },
    text = {
      OutlinedTextField(
        value = url,
        onValueChange = { url = it },
        label = { Text("URL (e.g. https://...)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("editor_link_input"),
      )
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Save Link",
        modifier = Modifier.testTag("editor_link_save_button"),
        onClick = {
          onConfirm(url.trim().takeIf { it.isNotEmpty() })
          onDismiss()
        },
      )
    },
    dismissButton = {
      Row {
        if (initialUrl.isNotBlank()) {
          TextButton(
            onClick = {
              onConfirm(null)
              onDismiss()
            }
          ) {
            Text("Remove")
          }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )
}
