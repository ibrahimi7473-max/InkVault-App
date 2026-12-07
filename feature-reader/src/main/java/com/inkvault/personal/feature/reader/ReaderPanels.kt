package com.inkvault.personal.feature.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.ReaderThemeChoice
import com.inkvault.personal.core.common.model.ReadingModeLayout
import com.inkvault.personal.core.common.pagination.TocEntry
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.theme.AgedVellumBg
import com.inkvault.personal.core.designsystem.theme.EspressoInk
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import com.inkvault.personal.core.designsystem.theme.ObsidianBg
import com.inkvault.personal.core.designsystem.theme.WarmIvoryBg
import com.inkvault.personal.core.designsystem.theme.WarmParchmentInk
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderAppearanceSheet(
  state: ReaderUiState,
  onSelectTheme: (ReaderThemeChoice) -> Unit,
  onSelectMode: (ReadingModeLayout) -> Unit,
  onFontScaleChange: (Float) -> Unit,
  onLineSpacingChange: (Float) -> Unit,
  onMarginPtChange: (Float) -> Unit,
  onSelectFontOverride: (String?) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = spacing.md, vertical = spacing.sm)
          .testTag("reader_appearance_sheet"),
      verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Reading Studio Appearance", style = MaterialTheme.typography.titleLarge)
        InkVaultBadge(text = "Live Anchor Sync")
      }

      Text("Paper Theme", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        ReaderThemeCard(
          label = "Charcoal",
          swatchBg = ObsidianBg,
          swatchFg = WarmParchmentInk,
          selected = state.readerTheme == ReaderThemeChoice.DARK_CHARCOAL_GOLD,
          testTag = "reader_theme_DARK_CHARCOAL_GOLD",
          onClick = { onSelectTheme(ReaderThemeChoice.DARK_CHARCOAL_GOLD) },
          modifier = Modifier.weight(1f),
        )
        ReaderThemeCard(
          label = "Ivory",
          swatchBg = WarmIvoryBg,
          swatchFg = Color(0xFF1A1917),
          selected = state.readerTheme == ReaderThemeChoice.LIGHT_IVORY_GOLD,
          testTag = "reader_theme_LIGHT_IVORY_GOLD",
          onClick = { onSelectTheme(ReaderThemeChoice.LIGHT_IVORY_GOLD) },
          modifier = Modifier.weight(1f),
        )
        ReaderThemeCard(
          label = "Sepia",
          swatchBg = AgedVellumBg,
          swatchFg = EspressoInk,
          selected = state.readerTheme == ReaderThemeChoice.SEPIA,
          testTag = "reader_theme_SEPIA",
          onClick = { onSelectTheme(ReaderThemeChoice.SEPIA) },
          modifier = Modifier.weight(1f),
        )
      }

      Text("Navigation Mode", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        FilterChip(
          selected = state.readingMode == ReadingModeLayout.HORIZONTAL_PAGE_TURN,
          onClick = { onSelectMode(ReadingModeLayout.HORIZONTAL_PAGE_TURN) },
          leadingIcon = { Icon(Icons.Outlined.ViewCarousel, contentDescription = null) },
          label = { Text("Page Turn") },
          modifier = Modifier.weight(1f).testTag("reader_mode_horizontal"),
        )
        FilterChip(
          selected = state.readingMode == ReadingModeLayout.VERTICAL_CONTINUOUS,
          onClick = { onSelectMode(ReadingModeLayout.VERTICAL_CONTINUOUS) },
          leadingIcon = { Icon(Icons.Outlined.SwapVert, contentDescription = null) },
          label = { Text("Vertical Scroll") },
          modifier = Modifier.weight(1f).testTag("reader_mode_vertical"),
        )
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Font Scale", style = MaterialTheme.typography.labelLarge)
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = { onFontScaleChange(state.fontScale - 0.1f) },
            modifier = Modifier.testTag("reader_font_smaller_button"),
          ) {
            Text("A-")
          }
          Text(
            text = "${(state.fontScale * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            color = colors.goldAccent,
          )
          TextButton(
            onClick = { onFontScaleChange(state.fontScale + 0.1f) },
            modifier = Modifier.testTag("reader_font_larger_button"),
          ) {
            Text("A+")
          }
        }
      }
      Slider(
        value = state.fontScale,
        onValueChange = onFontScaleChange,
        valueRange = 0.75f..1.6f,
      )

      Text(
        text = "Line Spacing: ${"%.2f".format(state.lineSpacingMultiplier)}x",
        style = MaterialTheme.typography.labelLarge,
      )
      Slider(
        value = state.lineSpacingMultiplier,
        onValueChange = onLineSpacingChange,
        valueRange = 1.25f..2.4f,
      )

      Text(
        text = "Page Margins: ${state.marginPt.roundToInt()}pt",
        style = MaterialTheme.typography.labelLarge,
      )
      Slider(
        value = state.marginPt,
        onValueChange = onMarginPtChange,
        valueRange = 20f..64f,
      )

      Text("Manuscript Font Override", style = MaterialTheme.typography.labelLarge)
      val fontChoices =
        listOf(
          null to "Manuscript Default",
          "noto_nastaliq_urdu" to "Nastaliq Urdu",
          "noto_naskh_arabic" to "Naskh Arabic",
          "playfair_display" to "Playfair Serif",
          "inter" to "Inter Sans",
        )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        fontChoices.forEach { (fontId, label) ->
          FilterChip(
            selected = state.fontOverrideId == fontId,
            onClick = { onSelectFontOverride(fontId) },
            label = { Text(label) },
            modifier = Modifier.testTag("reader_font_chip_${fontId ?: "default"}"),
          )
        }
      }

      Spacer(modifier = Modifier.height(spacing.md))
    }
  }
}

@Composable
private fun ReaderThemeCard(
  label: String,
  swatchBg: Color,
  swatchFg: Color,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = InkVaultThemeTokens.colors
  Surface(
    onClick = onClick,
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = MaterialTheme.shapes.medium,
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 0.75.dp,
        color = if (selected) colors.goldAccent else colors.hairlineDivider,
      ),
    modifier = modifier.testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier.size(30.dp)
            .clip(CircleShape)
            .background(swatchBg)
            .padding(2.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text("Aa", style = MaterialTheme.typography.labelSmall, color = swatchFg)
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) colors.goldAccent else MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderTocAndBookmarksSheet(
  state: ReaderUiState,
  onJumpToToc: (TocEntry) -> Unit,
  onJumpToBookmark: (Bookmark) -> Unit,
  onDeleteBookmark: (String) -> Unit,
  onRequestAddNoteBookmark: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  var selectedTab by remember { mutableIntStateOf(0) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 320.dp, max = 560.dp)
          .padding(horizontal = spacing.md)
          .testTag("reader_toc_sheet"),
      verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
      // Reading Stats Header Card
      InkVaultCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(spacing.sm),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = colors.goldAccent)
              Text("Reading Progress", style = MaterialTheme.typography.titleMedium)
            }
            InkVaultBadge(text = "${state.progressPercent}%")
          }
          LinearProgressIndicator(
            progress = { state.progressPercent / 100f },
            color = colors.goldAccent,
            trackColor = colors.hairlineDivider,
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            text =
              "Page ${state.currentPageNumber} of ${state.totalPages} • ${state.totalWordCount} words • ${formatReadingDuration(state.totalReadingSeconds)} read (${state.sessionsCount.coerceAtLeast(1)} sessions)",
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedInk,
            modifier = Modifier.testTag("reader_stats_summary"),
          )
        }
      }

      TabRow(selectedTabIndex = selectedTab) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("Contents (${state.tocEntries.size})") },
          modifier = Modifier.testTag("reader_tab_toc"),
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("Bookmarks (${state.bookmarks.size})") },
          modifier = Modifier.testTag("reader_tab_bookmarks"),
        )
      }

      if (selectedTab == 0) {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(state.tocEntries, key = { it.id }) { entry ->
            val indentDp = (entry.level * 12).dp
            InkVaultCard(
              elevated = false,
              onClick = {
                onJumpToToc(entry)
                onDismiss()
              },
              modifier = Modifier.fillMaxWidth().testTag("reader_toc_item_${entry.id}"),
            ) {
              Row(
                modifier =
                  Modifier.fillMaxWidth().padding(start = 12.dp + indentDp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  modifier = Modifier.weight(1f),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    tint = colors.goldAccent,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = entry.title.ifBlank { "Untitled Section" },
                    style =
                      if (entry.level == 0) MaterialTheme.typography.titleMedium
                      else MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                InkVaultBadge(text = "p.${entry.pageIndex + 1}")
              }
            }
          }
        }
      } else {
        InkVaultGoldButton(
          text = "Bookmark Current Page with Note",
          icon = Icons.Outlined.BookmarkAdd,
          onClick = onRequestAddNoteBookmark,
          modifier = Modifier.fillMaxWidth().testTag("reader_add_bookmark_note_button"),
        )
        val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (state.bookmarks.isEmpty()) {
            item {
              Text(
                text = "No bookmarks yet for this book. Tap the bookmark icon on any page to save your spot.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedInk,
                modifier = Modifier.padding(vertical = spacing.md),
              )
            }
          } else {
            items(state.bookmarks, key = { it.id }) { bm ->
              InkVaultCard(
                elevated = false,
                onClick = {
                  onJumpToBookmark(bm)
                  onDismiss()
                },
                modifier = Modifier.fillMaxWidth().testTag("reader_bookmark_item_${bm.id}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Filled.Bookmark, contentDescription = null, tint = colors.goldAccent)
                    Column {
                      Text(
                        text = "Page ${bm.pageIndex + 1} • ${bm.chapterTitle.ifBlank { "Manuscript" }}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      if (bm.note.isNotBlank()) {
                        Text(
                          text = bm.note,
                          style = MaterialTheme.typography.bodySmall,
                          color = colors.mutedInk,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      Text(
                        text = formatter.format(Date(bm.createdAtMillis)),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedInk,
                      )
                    }
                  }
                  IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                    Icon(
                      Icons.Outlined.DeleteOutline,
                      contentDescription = "Delete bookmark",
                      tint = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(spacing.sm))
    }
  }
}

@Composable
fun ReaderBookmarkNoteDialog(
  pageNumber: Int,
  initialNote: String,
  onSave: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var note by remember(initialNote) { mutableStateOf(initialNote) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Bookmark Page $pageNumber") },
    text = {
      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Margin Note (Optional)") },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth().testTag("reader_bookmark_note_input"),
      )
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Save Bookmark",
        onClick = {
          onSave(note)
          onDismiss()
        },
        modifier = Modifier.testTag("reader_save_bookmark_note_button"),
      )
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

fun formatReadingDuration(totalSeconds: Long): String {
  if (totalSeconds < 60L) return "${totalSeconds}s"
  val mins = totalSeconds / 60L
  val hrs = mins / 60L
  return if (hrs > 0L) "${hrs}h ${mins % 60L}m" else "${mins}m"
}
