package com.inkvault.personal.feature.pdf

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.pagination.PageSizePreset
import com.inkvault.personal.core.common.pdf.PdfPipelineChoice
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.pagination.PaginatedPageCard
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import kotlin.math.roundToInt

@Composable
fun PdfPreviewViewport(
  state: PdfExportUiState,
  onSelectPage: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  val total = state.totalPreviewPages.coerceAtLeast(1)
  val pageIdx = state.previewPageIndex.coerceIn(0, total - 1)

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(spacing.xs),
  ) {
    // Telemetry Header Strip
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val artifact = state.artifact
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.VerifiedUser,
          contentDescription = null,
          tint = colors.goldAccent,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text =
            when {
              state.pdfRendererVerifiedPages != null ->
                "PdfRenderer Verified (${state.pdfRendererVerifiedPages} pp)"
              artifact != null -> "${artifact.totalPdfPages} PDF pages generated"
              else -> "Preparing PDF preview…"
            },
          style = MaterialTheme.typography.labelLarge,
          color = colors.goldAccent,
          modifier = Modifier.testTag("pdf_renderer_status_label"),
        )
      }
      if (artifact != null) {
        val sizeKb = ((artifact.fileSizeBytes + 512) / 1024L).coerceAtLeast(1L)
        InkVaultBadge(text = "$sizeKb KB • ${artifact.elapsedMillis}ms")
      }
    }

    // Rendered Page Viewport
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
      shape = MaterialTheme.shapes.medium,
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 240.dp, max = 380.dp)
          .border(0.75.dp, colors.hairlineDivider, MaterialTheme.shapes.medium)
          .testTag("pdf_preview_viewport"),
    ) {
      Box(modifier = Modifier.fillMaxSize().padding(spacing.sm), contentAlignment = Alignment.Center) {
        val bitmap = state.previewBitmap
        if (state.isExporting) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(color = colors.goldAccent)
            Text("Typesetting Urdu & English PDF…", style = MaterialTheme.typography.bodySmall)
          }
        } else if (bitmap != null) {
          val imgBitmap = remember(bitmap) { bitmap.asImageBitmap() }
          Image(
            bitmap = imgBitmap,
            contentDescription = "Rendered PDF page ${pageIdx + 1}",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().testTag("pdf_rendered_bitmap_image"),
          )
        } else {
          // Structured fallback sheet if PdfRenderer bitmap is unavailable on headless JVM
          val coverPages = if (state.options.includeCoverPage) 1 else 0
          val frontPages = state.artifact?.frontMatterPages ?: coverPages
          val bodyIdx = pageIdx - frontPages
          val paginated = state.previewPaginatedDocument
          if (state.options.includeCoverPage && pageIdx == 0) {
            Surface(
              color = Color(0xFF14151A),
              shape = MaterialTheme.shapes.small,
              modifier =
                Modifier.fillMaxSize()
                  .border(1.dp, colors.goldAccent, MaterialTheme.shapes.small)
                  .testTag("pdf_fallback_cover_preview"),
            ) {
              Column(
                modifier = Modifier.fillMaxSize().padding(spacing.lg),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = state.book?.title ?: "Cover Page",
                  style = MaterialTheme.typography.headlineMedium,
                  color = Color(0xFFF2EFE9),
                )
                if (!state.book?.author.isNullOrBlank()) {
                  Spacer(Modifier.height(8.dp))
                  Text(
                    text = state.book.author,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.goldAccent,
                  )
                }
                Spacer(Modifier.height(12.dp))
                InkVaultBadge(text = "Front Cover PDF Page")
              }
            }
          } else if (paginated != null && bodyIdx in paginated.pages.indices) {
            PaginatedPageCard(
              page = paginated.pages[bodyIdx],
              totalPages = paginated.totalPages,
              config = paginated.config,
              bookTitle = paginated.bookTitle,
            )
          } else {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Outlined.AutoStories,
                contentDescription = null,
                tint = colors.goldAccent,
                modifier = Modifier.size(32.dp),
              )
              Text(
                text = "Front Matter / Table of Contents (Page ${pageIdx + 1})",
                style = MaterialTheme.typography.titleMedium,
              )
            }
          }
        }
      }
    }

    // Page Navigation Bar
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { onSelectPage(pageIdx - 1) },
        enabled = pageIdx > 0,
        modifier = Modifier.testTag("pdf_prev_page_button"),
      ) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous PDF page")
      }
      Text(
        text = "PDF Page ${pageIdx + 1} of $total",
        style = MaterialTheme.typography.labelLarge,
        color = colors.goldAccent,
        modifier = Modifier.testTag("pdf_page_counter_label"),
      )
      IconButton(
        onClick = { onSelectPage(pageIdx + 1) },
        enabled = pageIdx < total - 1,
        modifier = Modifier.testTag("pdf_next_page_button"),
      ) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next PDF page")
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfLayoutOptionsPanel(
  state: PdfExportUiState,
  onSelectPreset: (PageSizePreset) -> Unit,
  onCustomDimensions: (Float, Float) -> Unit,
  onUniformMargin: (Float) -> Unit,
  onFontScale: (Float) -> Unit,
  onFontOverride: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  val opts = state.options

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(spacing.sm),
  ) {
    Text("Page Dimensions", style = MaterialTheme.typography.titleMedium)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      PageSizePreset.entries.forEach { preset ->
        FilterChip(
          selected = opts.pageSizePreset == preset,
          onClick = { onSelectPreset(preset) },
          label = { Text(preset.label) },
          modifier = Modifier.testTag("pdf_size_${preset.name}"),
        )
      }
    }

    if (opts.pageSizePreset == PageSizePreset.CUSTOM) {
      InkVaultCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Custom Width: ${opts.customWidthPt.roundToInt()} pt",
            style = MaterialTheme.typography.labelLarge,
          )
          Slider(
            value = opts.customWidthPt,
            onValueChange = { onCustomDimensions(it, opts.customHeightPt) },
            valueRange = 280f..840f,
            modifier = Modifier.testTag("pdf_custom_width_slider"),
          )
          Text(
            text = "Custom Height: ${opts.customHeightPt.roundToInt()} pt",
            style = MaterialTheme.typography.labelLarge,
          )
          Slider(
            value = opts.customHeightPt,
            onValueChange = { onCustomDimensions(opts.customWidthPt, it) },
            valueRange = 360f..1100f,
            modifier = Modifier.testTag("pdf_custom_height_slider"),
          )
        }
      }
    }

    InkVaultCard {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Margins: ${opts.margins.topPt.roundToInt()} pt",
          style = MaterialTheme.typography.labelLarge,
          color = colors.goldAccent,
        )
        Slider(
          value = opts.margins.topPt,
          onValueChange = onUniformMargin,
          valueRange = 20f..84f,
          modifier = Modifier.testTag("pdf_margin_slider"),
        )
        Text(
          text = "Typography Scale: ${(opts.fontScale * 100f).roundToInt()}%",
          style = MaterialTheme.typography.labelLarge,
          color = colors.goldAccent,
        )
        Slider(
          value = opts.fontScale,
          onValueChange = onFontScale,
          valueRange = 0.8f..1.4f,
          modifier = Modifier.testTag("pdf_font_scale_slider"),
        )
      }
    }

    Text("Override Export Typeface", style = MaterialTheme.typography.titleMedium)
    val fontChoices =
      listOf(
        null to "Document Default",
        "noto_nastaliq_urdu" to "Nastaliq Urdu",
        "noto_naskh_arabic" to "Naskh Arabic",
        "playfair_display" to "Playfair Serif",
        "inter" to "Inter Sans",
      )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      fontChoices.forEach { (id, label) ->
        FilterChip(
          selected = opts.fontIdOverride == id,
          onClick = { onFontOverride(id) },
          label = { Text(label) },
        )
      }
    }
  }
}

@Composable
fun PdfBookElementsPanel(
  state: PdfExportUiState,
  onToggleCover: (Boolean) -> Unit,
  onToggleToc: (Boolean) -> Unit,
  onToggleHeader: (Boolean) -> Unit,
  onToggleFooter: (Boolean) -> Unit,
  onTogglePageNumbers: (Boolean) -> Unit,
  onToggleChapterNewPage: (Boolean) -> Unit,
  onFooterNoteChange: (String) -> Unit,
  onApplyFooter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val opts = state.options

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(spacing.xs),
  ) {
    PdfToggleRow("Front Cover Page", "Include book cover artwork or typographic cover", opts.includeCoverPage, "pdf_toggle_cover", onToggleCover)
    PdfToggleRow("Table of Contents", "Auto-indexed chapters and headings with PDF page numbers", opts.includeTableOfContents, "pdf_toggle_toc", onToggleToc)
    PdfToggleRow("Running Headers", "Display book & chapter titles along top margin", opts.showRunningHeader, "pdf_toggle_header", onToggleHeader)
    PdfToggleRow("Running Footers", "Show book title or custom footer along bottom edge", opts.showRunningFooter, "pdf_toggle_footer", onToggleFooter)
    PdfToggleRow("Page Numbers", "Centered or corner \"Page X of Y\" numbering", opts.showPageNumbers, "pdf_toggle_page_numbers", onTogglePageNumbers)
    PdfToggleRow("Chapter Page Breaks", "Begin every new chapter on a fresh PDF page", opts.startEachChapterOnNewPage, "pdf_toggle_chapter_page", onToggleChapterNewPage)

    OutlinedTextField(
      value = opts.footerNote,
      onValueChange = onFooterNoteChange,
      label = { Text("Custom Footer Text (Optional)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().padding(top = spacing.xs).testTag("pdf_footer_input"),
    )
    OutlinedButton(
      onClick = onApplyFooter,
      modifier = Modifier.fillMaxWidth().testTag("pdf_apply_footer_button"),
    ) {
      Text("Update Footer in Preview")
    }
  }
}

@Composable
private fun PdfToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  tag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = InkVaultThemeTokens.colors.mutedInk,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(tag),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPrototypeComparisonSheet(
  state: PdfExportUiState,
  onSelectPipeline: (PdfPipelineChoice) -> Unit,
  onRunBenchmarks: () -> Unit,
  onLaunchSystemPrint: () -> Unit,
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
    LazyColumn(
      contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
      verticalArrangement = Arrangement.spacedBy(spacing.sm),
      modifier = Modifier.fillMaxWidth().heightIn(max = 580.dp).testTag("pdf_prototype_sheet"),
    ) {
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Outlined.Science, contentDescription = null, tint = colors.goldAccent)
          Column(modifier = Modifier.weight(1f)) {
            Text("Prototype B — Engine Trade-Offs", style = MaterialTheme.typography.headlineSmall)
            Text(
              "Comparison of Urdu Nastaliq shaping, selectable text & offline stability.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.mutedInk,
            )
          }
          androidx.compose.material3.TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("pdf_prototype_close_button"),
          ) {
            Text("Done")
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onRunBenchmarks,
            enabled = !state.isRunningPrototypes,
            modifier = Modifier.weight(1f).testTag("pdf_run_prototypes_button"),
          ) {
            if (state.isRunningPrototypes) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Text("Run 3-Engine Benchmark")
            }
          }
          OutlinedButton(
            onClick = onLaunchSystemPrint,
            modifier = Modifier.testTag("pdf_system_print_button"),
          ) {
            Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(" Print HTML")
          }
        }
      }

      item {
        Text("Select Export Pipeline", style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          PdfPipelineChoice.entries.forEach { choice ->
            val selected = state.options.pipelineChoice == choice
            Surface(
              onClick = { onSelectPipeline(choice) },
              color =
                if (selected) colors.goldSubtle
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
              shape = MaterialTheme.shapes.small,
              modifier =
                Modifier.fillMaxWidth()
                  .border(
                    width = if (selected) 1.dp else 0.5.dp,
                    color = if (selected) colors.goldAccent else colors.hairlineDivider,
                    shape = MaterialTheme.shapes.small,
                  )
                  .testTag("pdf_pipeline_${choice.name}"),
            ) {
              Row(
                modifier = Modifier.padding(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (selected) {
                  Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = colors.goldAccent)
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(choice.title, style = MaterialTheme.typography.titleSmall)
                  Text(choice.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
                }
              }
            }
          }
        }
      }

      if (state.prototypeBenchmarks.isNotEmpty()) {
        item {
          HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
          Text(
            "Live Benchmark Results",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 6.dp),
          )
        }
        items(state.prototypeBenchmarks, key = { it.pipeline.name }) { bench ->
          InkVaultCard(
            modifier = Modifier.testTag("pdf_benchmark_card_${bench.pipeline.name}")
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(bench.engineLabel, style = MaterialTheme.typography.titleSmall, color = colors.goldAccent)
              Text(
                text =
                  "${bench.elapsedMillis} ms • ${(bench.outputBytes / 1024L).coerceAtLeast(1L)} KB • ${bench.renderedPageCount} pp",
                style = MaterialTheme.typography.labelLarge,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InkVaultBadge(text = if (bench.supportsNastaliqShaping) "Nastaliq OK" else "No Nastaliq")
                InkVaultBadge(text = if (bench.supportsSelectableText) "Selectable" else "Outlines")
                InkVaultBadge(text = if (bench.offlineCapable) "100% Offline" else "Requires Web")
              }
              Text(
                bench.tradeOffSummary,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedInk,
              )
            }
          }
        }
      }

      item { Spacer(Modifier.height(spacing.md)) }
    }
  }
}
