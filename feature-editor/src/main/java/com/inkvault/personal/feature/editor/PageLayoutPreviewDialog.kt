package com.inkvault.personal.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.pagination.PageMargins
import com.inkvault.personal.core.common.pagination.PageSizePreset
import com.inkvault.personal.core.common.pagination.PaginatedDocument
import com.inkvault.personal.core.common.pagination.PaginationConfig
import com.inkvault.personal.core.common.pagination.PaginationEngine
import com.inkvault.personal.core.designsystem.pagination.AndroidStaticLayoutTextMeasurer
import com.inkvault.personal.core.designsystem.pagination.PaginatedPageCard
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageLayoutPreviewDialog(
  book: Book,
  chapters: List<Chapter>,
  onPaginatedTotalPages: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  val scope = rememberCoroutineScope()

  var preset by remember { mutableStateOf(PageSizePreset.A5) }
  var marginPt by remember { mutableFloatStateOf(40f) }
  var showRunningHeader by remember { mutableStateOf(true) }
  var showPageNumbers by remember { mutableStateOf(true) }
  var startChaptersNewPage by remember { mutableStateOf(true) }

  val config =
    remember(preset, marginPt, showRunningHeader, showPageNumbers, startChaptersNewPage) {
      PaginationConfig(
        pageSizePreset = preset,
        margins = PageMargins(topPt = marginPt, bottomPt = marginPt, startPt = marginPt, endPt = marginPt),
        showRunningHeader = showRunningHeader,
        showPageNumbers = showPageNumbers,
        startEachChapterOnNewPage = startChaptersNewPage,
      )
    }

  val engine =
    remember(context) {
      PaginationEngine(measurer = AndroidStaticLayoutTextMeasurer(context))
    }

  var paginated by remember { mutableStateOf<PaginatedDocument?>(null) }

  LaunchedEffect(book.id, chapters, config) {
    val result = engine.paginateBook(book = book, chapters = chapters, config = config)
    paginated = result
    onPaginatedTotalPages(result.totalPages)
  }

  var showLayoutOptions by remember { mutableStateOf(false) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.background,
      modifier = Modifier.fillMaxSize().testTag("page_layout_preview_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.testTag("page_preview_close_button"),
            ) {
              Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Close page preview",
                tint = colors.goldAccent,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text("Page Layout & Print Preview", style = MaterialTheme.typography.titleMedium)
              Text(
                text =
                  paginated?.let { "${it.totalPages} pages • ${it.elapsedMillis} ms" }
                    ?: "Measuring layout…",
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedInk,
                modifier = Modifier.testTag("page_preview_metrics_label"),
              )
            }
            FilterChip(
              selected = showLayoutOptions,
              onClick = { showLayoutOptions = !showLayoutOptions },
              label = { Text("Margins & Options") },
              modifier = Modifier.testTag("page_preview_options_toggle"),
            )
          }
        }

        // Page Layout Controls
        Surface(color = MaterialTheme.colorScheme.surface) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.md, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(PageSizePreset.entries) { candidate ->
                FilterChip(
                  selected = preset == candidate,
                  onClick = { preset = candidate },
                  label = { Text(candidate.label) },
                  modifier = Modifier.testTag("page_size_chip_${candidate.name}"),
                )
              }
            }

            if (showLayoutOptions) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "Margins: ${marginPt.roundToInt()}pt",
                  style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                  value = marginPt,
                  onValueChange = { marginPt = it },
                  valueRange = 20f..68f,
                  modifier = Modifier.weight(1f),
                )
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.Center,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("Header ", style = MaterialTheme.typography.labelSmall)
                  Switch(checked = showRunningHeader, onCheckedChange = { showRunningHeader = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("Numbers ", style = MaterialTheme.typography.labelSmall)
                  Switch(checked = showPageNumbers, onCheckedChange = { showPageNumbers = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("New Chapter Page ", style = MaterialTheme.typography.labelSmall)
                  Switch(
                    checked = startChaptersNewPage,
                    onCheckedChange = { startChaptersNewPage = it },
                  )
                }
              }
            }
          }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

        val doc = paginated
        if (doc == null) {
          Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.goldAccent)
          }
        } else {
          val pagerState = rememberPagerState(pageCount = { doc.pages.size.coerceAtLeast(1) })

          if (doc.tocEntries.isNotEmpty()) {
            LazyRow(
              contentPadding = PaddingValues(horizontal = spacing.md, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(doc.tocEntries, key = { it.id }) { toc ->
                FilterChip(
                  selected = pagerState.currentPage == toc.pageIndex,
                  onClick = { scope.launch { pagerState.animateScrollToPage(toc.pageIndex) } },
                  label = { Text("${toc.title} (p.${toc.pageIndex + 1})") },
                )
              }
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = spacing.md)) {
            HorizontalPager(
              state = pagerState,
              modifier = Modifier.fillMaxSize().testTag("page_preview_pager"),
            ) { pageIdx ->
              val page = doc.pages[pageIdx]
              Box(modifier = Modifier.fillMaxSize().padding(vertical = spacing.sm), contentAlignment = Alignment.Center) {
                PaginatedPageCard(
                  page = page,
                  totalPages = doc.totalPages,
                  config = doc.config,
                  bookTitle = doc.bookTitle,
                )
              }
            }
          }

          Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.md, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = {
                  if (pagerState.currentPage > 0) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                  }
                },
                enabled = pagerState.currentPage > 0,
              ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
              }
              Text(
                text = "Page ${pagerState.currentPage + 1} of ${doc.totalPages}",
                style = MaterialTheme.typography.titleMedium,
                color = colors.goldAccent,
              )
              IconButton(
                onClick = {
                  if (pagerState.currentPage < doc.pages.lastIndex) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                  }
                },
                enabled = pagerState.currentPage < doc.pages.lastIndex,
              ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
              }
            }
          }
        }
      }
    }
  }
}
