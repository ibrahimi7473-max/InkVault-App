package com.inkvault.personal.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WritingFindReplaceDialog(
  state: WritingStudioUiState,
  onExecuteReplace: (query: String, replacement: String, matchCase: Boolean, allChapters: Boolean) -> Unit,
  onJumpToChapter: (chapterId: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing

  var query by remember { mutableStateOf("") }
  var replacement by remember { mutableStateOf("") }
  var matchCase by remember { mutableStateOf(false) }
  var scopeAllChapters by remember { mutableStateOf(false) }

  val summary =
    remember(query, matchCase, state.chapters, state.activeChapter?.id, state.document) {
      FindAndReplaceEngine.analyzeChapters(
        chapters = state.chapters,
        activeChapterId = state.activeChapter?.id,
        activeDocument = state.document,
        query = query,
        matchCase = matchCase,
        fallbackScript = state.book?.primaryScript
          ?: com.inkvault.personal.core.common.model.ScriptDirection.MIXED,
        fallbackFontId = state.book?.defaultFontId ?: "noto_nastaliq_urdu",
      )
    }

  val targetCount = if (scopeAllChapters) summary.totalBookMatches else summary.activeChapterMatches

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("editor_find_replace_dialog"),
    icon = {
      Icon(
        imageVector = Icons.Outlined.FindReplace,
        contentDescription = null,
        tint = colors.goldAccent,
      )
    },
    title = {
      Text(
        text = "Find & Replace",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("Find text (Urdu, Roman, English)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("find_query_input"),
        )
        OutlinedTextField(
          value = replacement,
          onValueChange = { replacement = it },
          label = { Text("Replace with") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("replace_value_input"),
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
          FilterChip(
            selected = !scopeAllChapters,
            onClick = { scopeAllChapters = false },
            label = { Text("This Chapter (${summary.activeChapterMatches})") },
            colors = findChipColors(),
            modifier = Modifier.testTag("find_scope_chapter_chip"),
          )
          FilterChip(
            selected = scopeAllChapters,
            onClick = { scopeAllChapters = true },
            label = { Text("All Chapters (${summary.totalBookMatches})") },
            colors = findChipColors(),
            modifier = Modifier.testTag("find_scope_book_chip"),
          )
          FilterChip(
            selected = matchCase,
            onClick = { matchCase = !matchCase },
            label = { Text("Match Case") },
            colors = findChipColors(),
            modifier = Modifier.testTag("find_match_case_chip"),
          )
        }

        Surface(
          color = colors.goldSubtle,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("find_match_summary"),
        ) {
          Text(
            text =
              when {
                query.isEmpty() -> "Enter text to inspect matches. A safety Version Snapshot is created automatically before replacing."
                targetCount == 0 -> "No matches found in selected scope."
                else -> "$targetCount match(es) ready to replace (${summary.chapterHits.size} chapter(s) across manuscript)."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(spacing.sm),
          )
        }

        if (summary.chapterHits.isNotEmpty()) {
          HorizontalDivider(color = colors.hairlineDivider)
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            items(summary.chapterHits, key = { it.chapterId }) { hit ->
              Surface(
                onClick = {
                  onJumpToChapter(hit.chapterId)
                  onDismiss()
                },
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("find_hit_${hit.chapterId}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = 6.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = hit.chapterTitle,
                      style = MaterialTheme.typography.labelMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (hit.sampleSnippet.isNotBlank()) {
                      Text(
                        text = hit.sampleSnippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                  InkVaultBadge(text = "${hit.matchCount}")
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Replace All ($targetCount)",
        enabled = query.isNotEmpty() && targetCount > 0,
        onClick = {
          onExecuteReplace(query, replacement, matchCase, scopeAllChapters)
          onDismiss()
        },
        modifier = Modifier.testTag("replace_execute_button"),
      )
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("find_replace_close_button"),
      ) {
        Text("Close")
      }
    },
  )
}

@Composable
private fun findChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
  )
