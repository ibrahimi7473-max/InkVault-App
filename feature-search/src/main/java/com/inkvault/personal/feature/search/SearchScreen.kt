package com.inkvault.personal.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.SearchHit
import com.inkvault.personal.core.common.model.TextSpanRange
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultEmptyState
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  onOpenReaderAtPage: (bookId: String, pageIndex: Int, chapterId: String) -> Unit,
  onOpenEditorAtChapter: (bookId: String, chapterId: String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  LaunchedEffect(Unit) { viewModel.refreshIndexStats() }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("search_screen"),
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      Column {
        TopAppBar(
          title = {
            Column {
              Text(
                text = "Deep Manuscript Search",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "Offline Urdu · Roman Urdu · English (${state.indexedChapters} chapters)",
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          },
          navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to Library",
              )
            }
          },
          actions = {
            IconButton(
              onClick = viewModel::rebuildIndex,
              modifier = Modifier.testTag("search_rebuild_index_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "Rebuild Search Index",
                tint = colors.goldAccent,
              )
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        )
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
      }
    },
  ) { innerPadding ->
    LazyColumn(
      contentPadding =
        PaddingValues(
          start = spacing.md,
          end = spacing.md,
          top = spacing.md,
          bottom = spacing.xl,
        ),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(spacing.sm),
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      item {
        Column(
          modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp),
          verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = state.query,
              onValueChange = viewModel::setQuery,
              placeholder = { Text("Search Urdu, Roman Urdu (shayari/khuda), English...") },
              leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
              trailingIcon = {
                if (state.query.isNotEmpty()) {
                  IconButton(
                    onClick = { viewModel.setQuery("") },
                    modifier = Modifier.testTag("search_clear_button"),
                  ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                  }
                }
              },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
              modifier = Modifier.weight(1f).testTag("search_query_input"),
            )
            InkVaultGoldButton(
              text = "Search",
              onClick = viewModel::submitSearch,
              enabled = state.query.isNotBlank(),
              modifier = Modifier.testTag("search_submit_button"),
            )
          }

          // Search Mode & Script Filter Strip
          LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            item {
              FilterChip(
                selected = state.includeRomanAliases,
                onClick = viewModel::toggleRomanAliases,
                label = { Text("Roman-Urdu Aliases") },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                },
                modifier = Modifier.testTag("search_alias_chip"),
              )
            }
            item {
              FilterChip(
                selected = state.includeFuzzyFallback,
                onClick = viewModel::toggleFuzzyFallback,
                label = { Text("Fuzzy Typos") },
                modifier = Modifier.testTag("search_fuzzy_chip"),
              )
            }
            item {
              FilterChip(
                selected = state.scriptFilter == null,
                onClick = { viewModel.setScriptFilter(null) },
                label = { Text("All Scripts") },
                modifier = Modifier.testTag("search_script_all"),
              )
            }
            item {
              FilterChip(
                selected = state.scriptFilter == ScriptDirection.URDU_RTL,
                onClick = { viewModel.setScriptFilter(ScriptDirection.URDU_RTL) },
                label = { Text("اردو") },
                modifier = Modifier.testTag("search_script_urdu"),
              )
            }
            item {
              FilterChip(
                selected = state.scriptFilter == ScriptDirection.ROMAN_URDU_LTR,
                onClick = { viewModel.setScriptFilter(ScriptDirection.ROMAN_URDU_LTR) },
                label = { Text("Roman Urdu") },
                modifier = Modifier.testTag("search_script_roman"),
              )
            }
            item {
              FilterChip(
                selected = state.scriptFilter == ScriptDirection.ENGLISH_LTR,
                onClick = { viewModel.setScriptFilter(ScriptDirection.ENGLISH_LTR) },
                label = { Text("English") },
                modifier = Modifier.testTag("search_script_english"),
              )
            }
          }
        }
      }

      if (state.history.isNotEmpty()) {
        item {
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("search_history_section"),
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Outlined.History,
                  contentDescription = null,
                  tint = colors.mutedInk,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Recent Searches",
                  style = MaterialTheme.typography.labelLarge,
                  color = colors.mutedInk,
                )
              }
              TextButton(
                onClick = viewModel::clearHistory,
                modifier = Modifier.testTag("search_clear_history_button"),
              ) {
                Text("Clear")
              }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
              items(state.history, key = { it.id }) { entry ->
                InputChip(
                  selected = false,
                  onClick = { viewModel.applyHistoryEntry(entry) },
                  label = { Text("${entry.query} (${entry.resultCount})") },
                  trailingIcon = {
                    IconButton(
                      onClick = { viewModel.deleteHistoryEntry(entry.id) },
                      modifier = Modifier.size(20.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Remove search history",
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  },
                  modifier = Modifier.testTag("search_history_chip_${entry.id}"),
                )
              }
            }
          }
        }
      }

      if (state.hasSearched) {
        item {
          Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("search_telemetry_row"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${state.results.size} matching chapter(s)",
              style = MaterialTheme.typography.labelLarge,
              color = colors.mutedInk,
            )
            InkVaultBadge(text = "FTS · ${state.lastQueryMs} ms")
          }
        }
      }

      if (!state.hasSearched) {
        item {
          InkVaultEmptyState(
            icon = Icons.Outlined.Search,
            title = "Search Across Every Volume",
            description =
              "Find exact Urdu verses ignoring diacritics, Roman-Urdu variants (like shayari/shairi or khuda/khoda), and English passages — 100% offline.",
            modifier = Modifier.widthIn(max = 760.dp).testTag("search_prompt_state"),
          )
        }
      } else if (state.results.isEmpty() && !state.isSearching) {
        item {
          InkVaultEmptyState(
            icon = Icons.Outlined.Search,
            title = "No Matches Found",
            description =
              "Try enabling Roman-Urdu Aliases or Fuzzy Typos above to widen phonetic and spelling tolerance.",
            actionLabel = if (!state.includeFuzzyFallback) "Enable Fuzzy Match" else null,
            onAction = if (!state.includeFuzzyFallback) viewModel::toggleFuzzyFallback else null,
            modifier = Modifier.widthIn(max = 760.dp).testTag("search_empty_results"),
          )
        }
      } else {
        items(state.results, key = { it.chapterId }) { hit ->
          SearchResultCard(
            hit = hit,
            onOpenReader = {
              onOpenReaderAtPage(hit.bookId, hit.estimatedPageIndex, hit.chapterId)
            },
            onOpenEditor = { onOpenEditorAtChapter(hit.bookId, hit.chapterId) },
          )
        }
      }
    }
  }
}

@Composable
private fun SearchResultCard(
  hit: SearchHit,
  onOpenReader: () -> Unit,
  onOpenEditor: () -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val highlightBg = colors.goldSubtle
  val highlightFg = colors.goldAccent

  val annotatedSnippet =
    remember(hit.snippet, hit.matchRanges, highlightBg, highlightFg) {
      buildHighlightedSnippet(hit.snippet, hit.matchRanges, highlightBg, highlightFg)
    }

  InkVaultCard(
    elevated = true,
    onClick = onOpenReader,
    modifier =
      Modifier.fillMaxWidth().widthIn(max = 760.dp).testTag("search_result_card_${hit.chapterId}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(spacing.md),
      verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = hit.bookTitle,
            style = MaterialTheme.typography.labelMedium,
            color = colors.goldAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = hit.chapterTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
          InkVaultBadge(text = "Page ${hit.estimatedPageIndex + 1}")
          if (hit.matchedViaAlias) {
            InkVaultBadge(text = "Alias")
          }
          if (hit.matchedViaFuzzy) {
            InkVaultBadge(text = "Fuzzy")
          }
        }
      }

      Text(
        text = annotatedSnippet,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        InkVaultBadge(text = "${hit.matchCount} match(es)")
        Spacer(modifier = Modifier.weight(1f))
        InkVaultOutlinedButton(
          text = "Edit",
          icon = Icons.Outlined.EditNote,
          onClick = onOpenEditor,
          modifier = Modifier.testTag("search_open_editor_${hit.chapterId}"),
        )
        InkVaultGoldButton(
          text = "Read",
          icon = Icons.AutoMirrored.Outlined.MenuBook,
          onClick = onOpenReader,
          modifier = Modifier.testTag("search_open_reader_${hit.chapterId}"),
        )
      }
    }
  }
}

private fun buildHighlightedSnippet(
  snippet: String,
  ranges: List<TextSpanRange>,
  highlightBg: androidx.compose.ui.graphics.Color,
  highlightFg: androidx.compose.ui.graphics.Color,
): AnnotatedString = buildAnnotatedString {
  append(snippet)
  for (range in ranges) {
    val start = range.start.coerceIn(0, snippet.length)
    val end = range.endExclusive.coerceIn(start, snippet.length)
    if (end > start) {
      addStyle(
        style =
          SpanStyle(
            background = highlightBg,
            color = highlightFg,
            fontWeight = FontWeight.Bold,
          ),
        start = start,
        end = end,
      )
    }
  }
}
