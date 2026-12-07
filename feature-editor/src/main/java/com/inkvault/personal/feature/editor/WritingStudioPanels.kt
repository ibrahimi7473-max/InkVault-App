package com.inkvault.personal.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.TextAlignment
import com.inkvault.personal.core.common.model.VersionSnapshot
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.cover.coverFontFamilyForId
import com.inkvault.personal.core.designsystem.cover.parseCoverHexColor
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun StructuredDocumentCanvas(
  document: RichDocument,
  selectedBlockId: String?,
  onSelectBlock: (String) -> Unit,
  onUpdateBlockText: (String, String) -> Unit,
  onUpdateImageCaption: (String, String) -> Unit,
  onAddParagraphAfter: (String) -> Unit,
  onMoveBlock: (String, Int) -> Unit,
  onDeleteBlock: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val prefs = document.preferences
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("structured_document_canvas"),
    contentPadding =
      PaddingValues(
        start = prefs.horizontalMarginDp.dp,
        end = prefs.horizontalMarginDp.dp,
        top = spacing.md,
        bottom = 96.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(prefs.paragraphSpacingDp.dp),
  ) {
    itemsIndexed(document.blocks, key = { _, block -> block.id }) { index, block ->
      val isSelected = block.id == selectedBlockId
      DocumentBlockCard(
        index = index,
        block = block,
        document = document,
        isSelected = isSelected,
        canMoveUp = index > 0,
        canMoveDown = index < document.blocks.lastIndex,
        onSelect = { onSelectBlock(block.id) },
        onTextChange = { onUpdateBlockText(block.id, it) },
        onCaptionChange = { onUpdateImageCaption(block.id, it) },
        onAddParagraphAfter = { onAddParagraphAfter(block.id) },
        onMoveUp = { onMoveBlock(block.id, -1) },
        onMoveDown = { onMoveBlock(block.id, 1) },
        onDelete = { onDeleteBlock(block.id) },
      )
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = spacing.sm),
        horizontalArrangement = Arrangement.Center,
      ) {
        TextButton(
          onClick = { onAddParagraphAfter(document.blocks.lastOrNull()?.id.orEmpty()) },
          modifier = Modifier.testTag("editor_append_paragraph_button"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.goldAccent)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add Paragraph", color = colors.goldAccent)
        }
      }
    }
  }
}

@Composable
private fun DocumentBlockCard(
  index: Int,
  block: DocumentBlockNode,
  document: RichDocument,
  isSelected: Boolean,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onSelect: () -> Unit,
  onTextChange: (String) -> Unit,
  onCaptionChange: (String) -> Unit,
  onAddParagraphAfter: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDelete: () -> Unit,
) {
  val colors = InkVaultThemeTokens.colors
  val prefs = document.preferences
  val borderColor = if (isSelected) colors.goldAccent else Color.Transparent

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .border(if (isSelected) 1.dp else 0.dp, borderColor, MaterialTheme.shapes.small)
        .clickable { onSelect() }
        .padding(horizontal = 8.dp, vertical = 6.dp)
        .testTag("editor_block_$index")
  ) {
    when (block.type) {
      DocumentBlockType.PAGE_BREAK -> {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("editor_page_break_$index"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Canvas(modifier = Modifier.weight(1f).height(2.dp)) {
            drawLine(
              color = colors.goldAccent,
              start = Offset(0f, size.height / 2f),
              end = Offset(size.width, size.height / 2f),
              strokeWidth = 2f,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
            )
          }
          Text(
            text = "PAGE BREAK",
            style = MaterialTheme.typography.labelSmall,
            color = colors.goldAccent,
          )
          Canvas(modifier = Modifier.weight(1f).height(2.dp)) {
            drawLine(
              color = colors.goldAccent,
              start = Offset(0f, size.height / 2f),
              end = Offset(size.width, size.height / 2f),
              strokeWidth = 2f,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
            )
          }
        }
      }

      DocumentBlockType.IMAGE -> {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .background(colors.elevatedCard)
              .border(0.5.dp, colors.hairlineDivider, MaterialTheme.shapes.medium)
              .padding(10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val imgFile = block.imagePath?.let { File(it) }
          val crypto = com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto.current
          val decodedImage =
            remember(block.imagePath, crypto) {
              imgFile?.let { file ->
                com.inkvault.personal.core.designsystem.theme
                  .decodeVaultBitmap(file, crypto)
                  ?.asImageBitmap()
              }
            }
          if (decodedImage != null) {
            androidx.compose.foundation.Image(
              bitmap = decodedImage,
              contentDescription = block.imageCaption.ifBlank { "Manuscript figure" },
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp),
            )
          } else {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(100.dp)
                  .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.small),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = block.imagePath?.substringAfterLast('/') ?: "Image attachment",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedInk,
              )
            }
          }
          OutlinedTextField(
            value = block.imageCaption,
            onValueChange = onCaptionChange,
            placeholder = { Text("Image caption (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("editor_image_caption_$index"),
          )
        }
      }

      else -> {
        val baseSizeSp = block.fontSizeSp ?: prefs.fontSizeSp
        val resolvedSizeSp =
          when (block.type) {
            DocumentBlockType.HEADING ->
              when (block.headingLevel) {
                1 -> baseSizeSp * 1.65f
                2 -> baseSizeSp * 1.4f
                3 -> baseSizeSp * 1.22f
                else -> baseSizeSp * 1.1f
              }
            else -> baseSizeSp
          }
        val textDecoration =
          when {
            block.formatting.underline && !block.formatting.linkUrl.isNullOrBlank() ->
              TextDecoration.Underline
            block.formatting.underline -> TextDecoration.Underline
            !block.formatting.linkUrl.isNullOrBlank() -> TextDecoration.Underline
            else -> TextDecoration.None
          }
        val resolvedColor =
          when {
            !block.formatting.textColorHex.isNullOrBlank() ->
              parseCoverHexColor(block.formatting.textColorHex!!, MaterialTheme.colorScheme.onBackground)
            !block.formatting.linkUrl.isNullOrBlank() -> colors.goldAccent
            block.type == DocumentBlockType.HEADING && block.headingLevel <= 2 -> colors.goldAccent
            else -> MaterialTheme.colorScheme.onBackground
          }
        val textDir =
          when (block.direction) {
            ParagraphDirection.RTL -> TextDirection.Rtl
            ParagraphDirection.LTR -> TextDirection.Ltr
            ParagraphDirection.AUTO -> TextDirection.Content
          }
        val textAlign =
          when (block.alignment) {
            TextAlignment.CENTER -> TextAlign.Center
            TextAlignment.END -> TextAlign.End
            TextAlignment.JUSTIFY -> TextAlign.Justify
            TextAlignment.START -> TextAlign.Start
          }
        val resolvedStyle =
          TextStyle(
            fontFamily = coverFontFamilyForId(block.fontId ?: prefs.fontId),
            fontSize = resolvedSizeSp.sp,
            lineHeight = (resolvedSizeSp * prefs.lineSpacingMultiplier).sp,
            fontWeight =
              when {
                block.formatting.bold -> FontWeight.Bold
                block.type == DocumentBlockType.HEADING -> FontWeight.SemiBold
                else -> FontWeight.Normal
              },
            fontStyle =
              if (block.formatting.italic || block.type == DocumentBlockType.BLOCKQUOTE)
                FontStyle.Italic
              else FontStyle.Normal,
            textDecoration = textDecoration,
            color = resolvedColor,
            textAlign = textAlign,
            textDirection = textDir,
          )
        val highlightBg =
          block.formatting.highlightHex?.let { parseCoverHexColor(it, Color.Transparent) }
            ?: if (block.type == DocumentBlockType.BLOCKQUOTE) colors.goldSubtle.copy(alpha = 0.25f)
            else Color.Transparent

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(highlightBg, MaterialTheme.shapes.small)
              .padding(
                start = if (block.type == DocumentBlockType.BLOCKQUOTE) 10.dp else 0.dp,
                top = 4.dp,
                bottom = 4.dp,
                end = 4.dp,
              ),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (block.type == DocumentBlockType.BLOCKQUOTE) {
            Box(modifier = Modifier.width(3.dp).height(32.dp).background(colors.goldAccent))
          } else if (block.type == DocumentBlockType.BULLET_LIST_ITEM) {
            Text(
              text = "•",
              style = resolvedStyle.copy(color = colors.goldAccent),
              modifier = Modifier.padding(top = 2.dp),
            )
          } else if (block.type == DocumentBlockType.ORDERED_LIST_ITEM) {
            Text(
              text = "${block.orderedNumber}.",
              style = resolvedStyle.copy(color = colors.goldAccent),
              modifier = Modifier.padding(top = 2.dp),
            )
          }

          Box(modifier = Modifier.weight(1f)) {
            if (block.text.isEmpty()) {
              Text(
                text =
                  when (block.type) {
                    DocumentBlockType.HEADING -> "Heading ${block.headingLevel}..."
                    DocumentBlockType.BLOCKQUOTE -> "Quote / Verse..."
                    else -> "Begin writing in Urdu, Roman Urdu, or English..."
                  },
                style = resolvedStyle.copy(color = colors.mutedInk.copy(alpha = 0.6f)),
              )
            }
            BasicTextField(
              value = block.text,
              onValueChange = {
                onSelect()
                onTextChange(it)
              },
              textStyle = resolvedStyle,
              cursorBrush = SolidColor(colors.goldAccent),
              modifier = Modifier.fillMaxWidth().testTag("editor_block_input_$index"),
            )
          }
        }

        if (!block.formatting.linkUrl.isNullOrBlank()) {
          Text(
            text = "Link: ${block.formatting.linkUrl}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.goldAccent,
          )
        }
      }
    }

    if (isSelected) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onAddParagraphAfter, modifier = Modifier.size(36.dp)) {
          Icon(
            Icons.Outlined.Add,
            contentDescription = "Insert block below",
            tint = colors.goldAccent,
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(36.dp)) {
          Icon(
            Icons.Outlined.ArrowUpward,
            contentDescription = "Move block up",
            tint = if (canMoveUp) colors.mutedInk else colors.mutedInk.copy(alpha = 0.3f),
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(36.dp)) {
          Icon(
            Icons.Outlined.ArrowDownward,
            contentDescription = "Move block down",
            tint = if (canMoveDown) colors.mutedInk else colors.mutedInk.copy(alpha = 0.3f),
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
          Icon(
            Icons.Outlined.DeleteOutline,
            contentDescription = "Delete block",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
fun ChaptersOutlineContent(
  chapters: List<Chapter>,
  activeChapterId: String?,
  onSelectChapter: (String) -> Unit,
  onCreateChapter: (String) -> Unit,
  onRenameChapter: (String, String) -> Unit,
  onMoveChapter: (String, Int) -> Unit,
  onDeleteChapter: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var newChapterTitle by remember { mutableStateOf("") }
  var renamingChapter by remember { mutableStateOf<Chapter?>(null) }
  var renameText by remember { mutableStateOf("") }
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  Column(
    modifier = modifier.fillMaxWidth().padding(spacing.md),
    verticalArrangement = Arrangement.spacedBy(spacing.xs),
  ) {
    Text("Chapters & Sections", style = MaterialTheme.typography.headlineMedium)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(spacing.xs),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = newChapterTitle,
        onValueChange = { newChapterTitle = it },
        placeholder = { Text("New chapter title...") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("editor_new_chapter_input"),
      )
      InkVaultGoldButton(
        text = "Add",
        modifier = Modifier.testTag("editor_add_chapter_button"),
        onClick = {
          onCreateChapter(newChapterTitle)
          newChapterTitle = ""
        },
      )
    }
    HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
    LazyColumn(
      modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
      verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
      itemsIndexed(chapters, key = { _, ch -> ch.id }) { idx, chapter ->
        val active = chapter.id == activeChapterId
        InkVaultCard(
          elevated = true,
          onClick = { onSelectChapter(chapter.id) },
          modifier =
            Modifier.fillMaxWidth()
              .border(
                width = if (active) 1.dp else 0.dp,
                color = if (active) colors.goldAccent else Color.Transparent,
                shape = MaterialTheme.shapes.medium,
              )
              .testTag("editor_chapter_item_$idx"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = chapter.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (active) colors.goldAccent else MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${chapter.wordCount} words",
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedInk,
              )
            }
            IconButton(
              onClick = {
                renamingChapter = chapter
                renameText = chapter.title
              }
            ) {
              Icon(Icons.Outlined.Edit, contentDescription = "Rename chapter", tint = colors.goldAccent)
            }
            IconButton(onClick = { onMoveChapter(chapter.id, -1) }, enabled = idx > 0) {
              Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up")
            }
            IconButton(
              onClick = { onMoveChapter(chapter.id, 1) },
              enabled = idx < chapters.lastIndex,
            ) {
              Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down")
            }
            if (chapters.size > 1) {
              IconButton(onClick = { onDeleteChapter(chapter.id) }) {
                Icon(
                  Icons.Outlined.DeleteOutline,
                  contentDescription = "Delete chapter",
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }
    }
  }

  renamingChapter?.let { ch ->
    AlertDialog(
      onDismissRequest = { renamingChapter = null },
      title = { Text("Rename Chapter") },
      text = {
        OutlinedTextField(
          value = renameText,
          onValueChange = { renameText = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        InkVaultGoldButton(
          text = "Save",
          enabled = renameText.isNotBlank(),
          onClick = {
            onRenameChapter(ch.id, renameText)
            renamingChapter = null
          },
        )
      },
      dismissButton = { TextButton(onClick = { renamingChapter = null }) { Text("Cancel") } },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionHistorySheet(
  snapshots: List<VersionSnapshot>,
  onDismiss: () -> Unit,
  onCreateSnapshot: (String) -> Unit,
  onRestoreSnapshot: (String) -> Unit,
  onDeleteSnapshot: (String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var label by remember { mutableStateOf("") }
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(spacing.md),
      verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Outlined.History, contentDescription = null, tint = colors.goldAccent)
        Text("Version History", style = MaterialTheme.typography.headlineMedium)
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = label,
          onValueChange = { label = it },
          placeholder = { Text("Checkpoint label (e.g. Before Ghazal edit)") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("create_snapshot_input"),
        )
        InkVaultGoldButton(
          text = "Save",
          icon = Icons.Outlined.BookmarkAdded,
          modifier = Modifier.testTag("save_snapshot_button"),
          onClick = {
            onCreateSnapshot(label)
            label = ""
          },
        )
      }
      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
      if (snapshots.isEmpty()) {
        Text(
          text = "No snapshots yet. Autosave checkpoints and manual saves will appear here.",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.mutedInk,
          modifier = Modifier.padding(vertical = spacing.md),
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
          items(snapshots, key = { it.id }) { snap ->
            InkVaultCard(
              elevated = true,
              modifier = Modifier.fillMaxWidth().testTag("snapshot_row_${snap.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(snap.label, style = MaterialTheme.typography.titleMedium)
                    InkVaultBadge(text = if (snap.isAutoSnapshot) "AUTO" else "MANUAL")
                  }
                  Text(
                    text = formatter.format(Date(snap.createdAtMillis)),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedInk,
                  )
                }
                IconButton(
                  onClick = {
                    onRestoreSnapshot(snap.id)
                    onDismiss()
                  },
                  modifier = Modifier.testTag("restore_snapshot_${snap.id}"),
                ) {
                  Icon(
                    Icons.Outlined.Restore,
                    contentDescription = "Restore version",
                    tint = colors.goldAccent,
                  )
                }
                IconButton(onClick = { onDeleteSnapshot(snap.id) }) {
                  Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete snapshot",
                    tint = MaterialTheme.colorScheme.error,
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
