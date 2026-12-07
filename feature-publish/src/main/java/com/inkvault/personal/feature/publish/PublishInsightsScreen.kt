package com.inkvault.personal.feature.publish

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Publish
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.ManuscriptExportFormat
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultEmptyState
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PublishInsightsScreen(
  viewModel: PublishInsightsViewModel,
  initialBookId: String? = null,
  onBack: () -> Unit,
  onOpenPdfStudio: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  LaunchedEffect(initialBookId) {
    if (!initialBookId.isNullOrBlank()) {
      viewModel.setInitialBookId(initialBookId)
    }
  }

  val hasRegistry = LocalActivityResultRegistryOwner.current != null
  val saveSafLauncher =
    if (hasRegistry) {
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
        onResult = { uri -> viewModel.saveArtifactToSafUri(context.contentResolver, uri) },
      )
    } else null

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("publish_insights_screen"),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(text = "Publish & Writing Insights", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "Multi-format Export (.docx / .md / .html / .txt) & Goals",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("publish_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("publish_insights_list"),
      contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      if (!state.statusMessage.isNullOrBlank()) {
        item {
          Surface(
            color = colors.goldSubtle,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("publish_status_banner"),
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
              TextButton(onClick = viewModel::clearMessages) { Text("OK") }
            }
          }
        }
      }

      if (!state.errorMessage.isNullOrBlank()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("publish_error_banner"),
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

      // 1. Daily Writing Goal & Focus Stats Card
      item {
        InkVaultCard(
          elevated = true,
          modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("publish_goals_card"),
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
              Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = colors.goldAccent)
                Text(text = "Daily Writing Goal & Focus", style = MaterialTheme.typography.titleMedium)
              }
              InkVaultBadge(
                text = "${state.writingGoals.todayWordsWritten} / ${state.writingGoals.dailyWordGoal} w"
              )
            }

            LinearProgressIndicator(
              progress = { state.writingGoals.goalProgressFraction },
              color = colors.goldAccent,
              trackColor = colors.hairlineDivider,
              modifier = Modifier.fillMaxWidth().testTag("publish_goal_progress_bar"),
            )

            Text(
              text =
                "Today's progress: ${state.writingGoals.goalPercent}% • Completed focus sprints: ${state.writingGoals.totalFocusSessionsCompleted} (${state.writingGoals.totalFocusMinutes} min)",
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )

            Text(text = "Daily Target", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
              listOf(250, 500, 1000, 2000).forEach { target ->
                FilterChip(
                  selected = state.writingGoals.dailyWordGoal == target,
                  onClick = { viewModel.setDailyWordGoal(target) },
                  label = { Text("$target w") },
                  colors = publishChipColors(),
                  modifier = Modifier.testTag("goal_preset_$target"),
                )
              }
            }
          }
        }
      }

      // 2. Vault Literary Portfolio Insights Card
      item {
        val summary = state.portfolioSummary
        InkVaultCard(
          modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("publish_portfolio_card")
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
              Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = colors.goldAccent)
                Text(text = "Literary Vault Analytics", style = MaterialTheme.typography.titleMedium)
              }
              InkVaultBadge(text = "${summary.totalWordsCount} WORDS")
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(spacing.xs),
              verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
              InkVaultBadge(text = "${summary.activeBooksCount} Active Books")
              InkVaultBadge(text = "${summary.draftBooksCount} Drafts")
              InkVaultBadge(text = "${summary.completedBooksCount} Completed")
              InkVaultBadge(text = "${summary.totalChaptersCount} Chapters")
              InkVaultBadge(text = "${summary.totalBookmarksCount} Bookmarks")
              InkVaultBadge(text = "${formatReadTime(summary.totalReadingSeconds)} Read")
            }

            if (summary.scriptDistribution.isNotEmpty()) {
              HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
              Text(text = "Script Breakdown", style = MaterialTheme.typography.labelLarge)
              for (dist in summary.scriptDistribution) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = "${scriptLabel(dist.script)} (${dist.bookCount} bk)",
                      style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                      text = "${dist.wordCount} w (${dist.sharePercent}%)",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.goldAccent,
                    )
                  }
                  LinearProgressIndicator(
                    progress = { (dist.sharePercent / 100f).coerceIn(0f, 1f) },
                    color = colors.goldAccent,
                    trackColor = colors.hairlineDivider,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              }
            }

            if (summary.topManuscripts.isNotEmpty()) {
              HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
              Text(text = "Top Manuscripts", style = MaterialTheme.typography.labelLarge)
              for (top in summary.topManuscripts) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = top.title,
                      style = MaterialTheme.typography.bodyMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${top.chapterCount} chapters • ${top.status.name.lowercase().replaceFirstChar { it.uppercase() }}",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.mutedInk,
                    )
                  }
                  Text(
                    text = "${top.wordCount} w",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.goldAccent,
                  )
                }
              }
            }
          }
        }
      }

      // 3. Multi-Format Publisher Card
      item {
        val selectedBook = state.selectedBook
        if (selectedBook == null) {
          InkVaultEmptyState(
            icon = Icons.Outlined.Description,
            title = "No Manuscripts Available",
            description = "Create or import a book in your Library first to publish it as DOCX, Markdown, HTML, or Text.",
            modifier = Modifier.widthIn(max = 760.dp),
          )
        } else {
          InkVaultCard(
            elevated = true,
            modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("publish_exporter_card"),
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
                Row(
                  horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(Icons.Outlined.Publish, contentDescription = null, tint = colors.goldAccent)
                  Text(text = "Manuscript Publisher", style = MaterialTheme.typography.titleMedium)
                }
                InkVaultBadge(text = state.options.format.extension.uppercase(Locale.US))
              }

              Text(text = "Select Manuscript", style = MaterialTheme.typography.labelLarge)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                items(state.books, key = { it.id }) { book ->
                  FilterChip(
                    selected = book.id == selectedBook.id,
                    onClick = { viewModel.selectBook(book.id) },
                    label = { Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = publishChipColors(),
                    modifier = Modifier.testTag("publish_book_chip_${book.id}"),
                  )
                }
              }

              Text(text = "Output Format", style = MaterialTheme.typography.labelLarge)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
              ) {
                for (fmt in ManuscriptExportFormat.entries) {
                  FilterChip(
                    selected = state.options.format == fmt,
                    onClick = { viewModel.selectFormat(fmt) },
                    label = { Text(fmt.label) },
                    colors = publishChipColors(),
                    modifier = Modifier.testTag("publish_format_${fmt.name}"),
                  )
                }
              }

              ExportToggleRow(
                label = "Include Table of Contents",
                checked = state.options.includeTableOfContents,
                onCheckedChange = viewModel::setIncludeTableOfContents,
              )
              ExportToggleRow(
                label = "Include Author Colophon",
                checked = state.options.includeAuthorColophon,
                onCheckedChange = viewModel::setIncludeAuthorColophon,
              )
              ExportToggleRow(
                label = "Insert Chapter Dividers / Page Breaks",
                checked = state.options.includeChapterDividers,
                onCheckedChange = viewModel::setIncludeChapterDividers,
              )

              if (state.previewSnippet.isNotBlank()) {
                Surface(
                  color = MaterialTheme.colorScheme.surface,
                  shape = MaterialTheme.shapes.small,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(spacing.sm), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      text = "Compiled Preview (${state.selectedBookChapters.size} chapters)",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.goldAccent,
                    )
                    Text(
                      text = state.previewSnippet,
                      style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                      color = colors.mutedInk,
                      maxLines = 8,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.testTag("publish_preview_text"),
                    )
                  }
                }
              }

              InkVaultGoldButton(
                text =
                  if (state.isGenerating) "Compiling ${state.options.format.extension.uppercase()}..."
                  else "Compile ${state.options.format.label}",
                icon = Icons.Outlined.Publish,
                enabled = !state.isGenerating,
                onClick = viewModel::generateExport,
                modifier = Modifier.fillMaxWidth().testTag("publish_compile_button"),
              )

              val artifact = state.artifact
              if (artifact != null) {
                Surface(
                  color = colors.goldSubtle,
                  shape = MaterialTheme.shapes.small,
                  modifier = Modifier.fillMaxWidth().testTag("publish_artifact_summary"),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "Ready: ${artifact.fileName} (${artifact.byteSize} B)",
                      style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                      text = "SHA-256: ${artifact.sha256Checksum.take(18)}…",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.mutedInk,
                    )
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                  InkVaultOutlinedButton(
                    text = "Save File",
                    icon = Icons.Outlined.Download,
                    enabled = !state.isSavingSaf,
                    onClick = { saveSafLauncher?.launch(artifact.fileName) },
                    modifier = Modifier.weight(1f).testTag("publish_save_saf_button"),
                  )
                  InkVaultOutlinedButton(
                    text = "Share",
                    icon = Icons.Outlined.Share,
                    onClick = {
                      val file = viewModel.getShareableArtifactFile()
                      if (file == null) {
                        viewModel.notifyStatus("Compile an export file first before sharing.")
                      } else {
                        runCatching {
                            val uri =
                              FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file,
                              )
                            val sendIntent =
                              Intent(Intent.ACTION_SEND).apply {
                                type = artifact.format.mimeType
                                putExtra(Intent.EXTRA_STREAM, uri)
                                putExtra(Intent.EXTRA_SUBJECT, artifact.bookTitle)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                              }
                            context.startActivity(Intent.createChooser(sendIntent, "Share ${artifact.fileName}"))
                          }
                          .onFailure { err ->
                            viewModel.notifyStatus(err.message ?: "Unable to share exported file.")
                          }
                      }
                    },
                    modifier = Modifier.weight(1f).testTag("publish_share_button"),
                  )
                }
              }

              InkVaultOutlinedButton(
                text = "Open Print PDF Studio",
                icon = Icons.Outlined.PictureAsPdf,
                onClick = { onOpenPdfStudio(selectedBook.id) },
                modifier = Modifier.fillMaxWidth().testTag("publish_open_pdf_button"),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ExportToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun publishChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
  )

private fun scriptLabel(script: ScriptDirection): String =
  when (script) {
    ScriptDirection.URDU_RTL -> "Urdu (RTL)"
    ScriptDirection.ENGLISH_LTR -> "English (LTR)"
    ScriptDirection.ROMAN_URDU_LTR -> "Roman Urdu"
    ScriptDirection.MIXED -> "Bilingual / Mixed"
  }

private fun formatReadTime(seconds: Long): String {
  if (seconds <= 0L) return "0m"
  val mins = (seconds / 60L).coerceAtLeast(1L)
  val hours = mins / 60L
  return if (hours > 0L) "${hours}h ${mins % 60L}m" else "${mins}m"
}
