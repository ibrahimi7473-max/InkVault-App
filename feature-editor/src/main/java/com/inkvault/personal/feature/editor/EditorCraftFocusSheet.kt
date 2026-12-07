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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorCraftFocusSheet(
  state: WritingStudioUiState,
  onSelectSprintMinutes: (Int) -> Unit,
  onStartSprint: () -> Unit,
  onPauseSprint: () -> Unit,
  onResetSprint: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val analysis = remember(state.document) { PoetryCraftAnalyzer.analyze(state.document) }

  val mins = state.focusRemainingSeconds / 60
  val secs = state.focusRemainingSeconds % 60
  val timerClock = String.format(Locale.US, "%02d:%02d", mins, secs)
  val goalFraction =
    if (state.dailyWordGoal <= 0) 0f
    else (state.todayWordsWritten.toFloat() / state.dailyWordGoal.toFloat()).coerceIn(0f, 1f)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    LazyColumn(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(max = 560.dp)
          .padding(horizontal = spacing.md, vertical = spacing.sm)
          .testTag("editor_craft_focus_sheet"),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      item {
        InkVaultCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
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
                Icon(Icons.Outlined.Timer, contentDescription = null, tint = colors.goldAccent)
                Text(text = "Writing Focus Sprint", style = MaterialTheme.typography.titleMedium)
              }
              InkVaultBadge(text = timerClock)
            }

            LinearProgressIndicator(
              progress = { goalFraction },
              color = colors.goldAccent,
              trackColor = colors.hairlineDivider,
              modifier = Modifier.fillMaxWidth(),
            )
            Text(
              text =
                "Daily Word Goal: ${state.todayWordsWritten} / ${state.dailyWordGoal} w • Chapter: ${state.wordCount} w",
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
              listOf(15, 25, 45).forEach { target ->
                FilterChip(
                  selected = state.focusSprintMinutes == target,
                  onClick = { onSelectSprintMinutes(target) },
                  label = { Text("${target}m") },
                  modifier = Modifier.testTag("sprint_preset_$target"),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
              InkVaultGoldButton(
                text = if (state.isFocusTimerRunning) "Pause" else "Start Sprint",
                icon =
                  if (state.isFocusTimerRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                onClick = if (state.isFocusTimerRunning) onPauseSprint else onStartSprint,
                modifier = Modifier.weight(1f).testTag("sprint_toggle_button"),
              )
              InkVaultOutlinedButton(
                text = "Reset",
                icon = Icons.Outlined.RestartAlt,
                onClick = onResetSprint,
                modifier = Modifier.testTag("sprint_reset_button"),
              )
            }
          }
        }
      }

      item {
        InkVaultCard(modifier = Modifier.fillMaxWidth().testTag("craft_analyzer_card")) {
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
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = colors.goldAccent)
                Text(text = "Bilingual Craft & Prosody", style = MaterialTheme.typography.titleMedium)
              }
              InkVaultBadge(text = "${analysis.lineStats.size} LINES")
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(spacing.xs),
              verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
              InkVaultBadge(text = "${analysis.stanzaCount} Stanzas / Blocks")
              InkVaultBadge(text = "~${analysis.averageWordsPerLine} Words / Line")
            }

            if (analysis.rhymeClusters.isNotEmpty()) {
              Text(text = "Repeated Endings (Radif / Refrain)", style = MaterialTheme.typography.labelLarge)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
              ) {
                for (cluster in analysis.rhymeClusters) {
                  InkVaultBadge(
                    text = "“${cluster.ending}” (L${cluster.lineNumbers.joinToString(",")})"
                  )
                }
              }
            }
          }
        }
      }

      if (analysis.lineStats.isNotEmpty()) {
        items(analysis.lineStats.take(24), key = { it.lineNumber }) { line ->
          Surface(
            color = colors.elevatedCard,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "L${line.lineNumber}: ${line.text}",
                  style = MaterialTheme.typography.bodySmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              val unitLabel = if (line.isUrduScript) "letters" else "syl"
              Text(
                text = "${line.wordCount}w • ${line.measureUnits} $unitLabel",
                style = MaterialTheme.typography.labelSmall,
                color = colors.goldAccent,
                modifier = Modifier.padding(start = spacing.xs),
              )
            }
          }
        }
      }
      item { HorizontalDivider(thickness = 0.dp, color = MaterialTheme.colorScheme.surface) }
    }
  }
}
