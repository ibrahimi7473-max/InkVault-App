package com.inkvault.personal.feature.reader

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.ReaderThemeChoice
import com.inkvault.personal.core.common.model.ReadingModeLayout
import com.inkvault.personal.core.common.pagination.PaginatedPage
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultEmptyState
import com.inkvault.personal.core.designsystem.pagination.PaginatedPageCard
import com.inkvault.personal.core.designsystem.theme.DarkExtendedColors
import com.inkvault.personal.core.designsystem.theme.InkVaultDarkColorScheme
import com.inkvault.personal.core.designsystem.theme.InkVaultLightColorScheme
import com.inkvault.personal.core.designsystem.theme.InkVaultShapes
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import com.inkvault.personal.core.designsystem.theme.InkVaultTypography
import com.inkvault.personal.core.designsystem.theme.LightExtendedColors
import com.inkvault.personal.core.designsystem.theme.InkVaultSepiaColorScheme
import com.inkvault.personal.core.designsystem.theme.LocalInkVaultExtendedColors
import com.inkvault.personal.core.designsystem.theme.SepiaExtendedColors
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(
  bookId: String,
  initialPageIndex: Int? = null,
  initialChapterId: String? = null,
  viewModel: ReaderViewModel,
  onOpenEditor: (bookId: String, chapterId: String?) -> Unit,
  onOpenPdfExport: (bookId: String) -> Unit = {},
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var showAppearanceSheet by remember { mutableStateOf(false) }
  var showTocSheet by remember { mutableStateOf(false) }
  var showBookmarkNoteDialog by remember { mutableStateOf(false) }
  var showQuickSearchDialog by remember { mutableStateOf(false) }
  var showAudioProofingSheet by remember { mutableStateOf(false) }
  var isAudioPlaying by remember { mutableStateOf(false) }
  var audioSpeechRate by remember { mutableFloatStateOf(1.0f) }
  var audioLanguagePref by remember { mutableStateOf(AudioLanguagePreference.AUTO_DETECT) }
  var audioAutoAdvance by remember { mutableStateOf(true) }
  var audioStatusNotice by remember { mutableStateOf<String?>(null) }

  val currentStateRef = rememberUpdatedState(state)
  val currentAutoAdvanceRef = rememberUpdatedState(audioAutoAdvance)
  val currentSpeedRef = rememberUpdatedState(audioSpeechRate)
  val currentLangPrefRef = rememberUpdatedState(audioLanguagePref)

  var audioController: ReaderAudioProofingController? = null
  audioController = remember(context) {
    ReaderAudioProofingController(
      context = context,
      onPlaybackStateChanged = { playing -> isAudioPlaying = playing },
      onStatusNotice = { notice -> audioStatusNotice = notice },
      onUtteranceFinished = {
        val latest = currentStateRef.value
        val pages = latest.paginatedDocument?.pages.orEmpty()
        val nextIndex = latest.currentPageIndex + 1
        if (currentAutoAdvanceRef.value && nextIndex in pages.indices) {
          viewModel.setCurrentPage(nextIndex, persist = true)
          val nextText = ReaderAudioScriptUtils.extractPageSpeechText(pages[nextIndex])
          if (nextText.isNotBlank()) {
            val locale = ReaderAudioScriptUtils.resolveLocale(nextText, currentLangPrefRef.value)
            audioController?.speak(nextText, locale, currentSpeedRef.value)
          }
        }
      },
    )
  }

  LaunchedEffect(bookId, initialPageIndex, initialChapterId) {
    viewModel.openBook(
      bookId = bookId,
      initialPageIndex = initialPageIndex,
      initialChapterId = initialChapterId,
    )
  }

  // Track active reading time in 15s increments while Reading Mode is open
  LaunchedEffect(bookId) {
    while (true) {
      delay(15_000L)
      viewModel.flushReadingSession(extraSeconds = 15L)
    }
  }

  DisposableEffect(bookId) {
    onDispose {
      audioController.release()
      viewModel.flushReadingSession()
    }
  }

  LaunchedEffect(state.statusMessage) {
    val msg = state.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearStatusMessage()
  }

  BackHandler {
    when {
      showAudioProofingSheet -> {
        audioController.stop()
        showAudioProofingSheet = false
      }
      showQuickSearchDialog -> showQuickSearchDialog = false
      showBookmarkNoteDialog -> showBookmarkNoteDialog = false
      showAppearanceSheet -> showAppearanceSheet = false
      showTocSheet -> showTocSheet = false
      else -> {
        audioController.stop()
        viewModel.flushReadingSession()
        onBack()
      }
    }
  }

  val readerColorScheme =
    when (state.readerTheme) {
      ReaderThemeChoice.DARK_CHARCOAL_GOLD -> InkVaultDarkColorScheme
      ReaderThemeChoice.LIGHT_IVORY_GOLD -> InkVaultLightColorScheme
      ReaderThemeChoice.SEPIA -> InkVaultSepiaColorScheme
    }
  val readerExtended =
    when (state.readerTheme) {
      ReaderThemeChoice.DARK_CHARCOAL_GOLD -> DarkExtendedColors
      ReaderThemeChoice.LIGHT_IVORY_GOLD -> LightExtendedColors
      ReaderThemeChoice.SEPIA -> SepiaExtendedColors
    }

  CompositionLocalProvider(LocalInkVaultExtendedColors provides readerExtended) {
    MaterialTheme(
      colorScheme = readerColorScheme,
      typography = InkVaultTypography,
      shapes = InkVaultShapes,
    ) {
      val colors = InkVaultThemeTokens.colors
      val spacing = InkVaultThemeTokens.spacing

      Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize().testTag("reader_screen"),
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
              visible = state.controlsVisible,
              enter = fadeIn(),
              exit = fadeOut(),
            ) {
              Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(
                  modifier =
                    Modifier.fillMaxWidth().padding(horizontal = spacing.xs, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  IconButton(
                    onClick = {
                      viewModel.flushReadingSession()
                      onBack()
                    },
                    modifier = Modifier.testTag("reader_back_button"),
                  ) {
                    Icon(
                      Icons.AutoMirrored.Filled.ArrowBack,
                      contentDescription = "Exit Reading Mode",
                      tint = colors.goldAccent,
                    )
                  }

                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = state.book?.title ?: "Reading Studio",
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Read-only protective lock",
                        tint = colors.goldAccent,
                        modifier = Modifier.size(12.dp),
                      )
                      Text(
                        text =
                          if (state.currentChapterTitle.isNotBlank())
                            "Read-Only • ${state.currentChapterTitle}"
                          else "Read-Only Mode",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("reader_lock_subtitle"),
                      )
                    }
                  }

                  IconButton(
                    onClick = { viewModel.toggleBookmarkCurrentPage() },
                    modifier = Modifier.testTag("reader_bookmark_button"),
                  ) {
                    Icon(
                      imageVector =
                        if (state.isCurrentPageBookmarked) Icons.Filled.Bookmark
                        else Icons.Outlined.BookmarkBorder,
                      contentDescription =
                        if (state.isCurrentPageBookmarked) "Remove bookmark"
                        else "Bookmark this page",
                      tint = colors.goldAccent,
                    )
                  }

                  IconButton(
                    onClick = { showTocSheet = true },
                    modifier = Modifier.testTag("reader_toc_button"),
                  ) {
                    Icon(
                      Icons.AutoMirrored.Outlined.MenuBook,
                      contentDescription = "Table of Contents and Bookmarks",
                      tint = colors.goldAccent,
                    )
                  }

                  IconButton(
                    onClick = { showAppearanceSheet = true },
                    modifier = Modifier.testTag("reader_appearance_button"),
                  ) {
                    Icon(
                      Icons.Outlined.Tune,
                      contentDescription = "Reading appearance and font controls",
                      tint = colors.goldAccent,
                    )
                  }

                  TextButton(
                    onClick = {
                      viewModel.flushReadingSession()
                      onOpenEditor(bookId, state.currentChapterId)
                    },
                    modifier = Modifier.testTag("reader_edit_handoff_button"),
                  ) {
                    Icon(
                      Icons.Outlined.Edit,
                      contentDescription = "Edit in Writing Studio",
                      tint = colors.goldAccent,
                      modifier = Modifier.size(16.dp),
                    )
                    Text(" Edit", color = colors.goldAccent)
                  }
                }
              }
            }

            if (state.controlsVisible) {
              HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
            }

            val doc = state.paginatedDocument
            if (state.isLoading || doc == null) {
              Box(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("reader_loading"),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator(color = colors.goldAccent)
              }
            } else if (doc.pages.isEmpty()) {
              Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(spacing.lg),
                contentAlignment = Alignment.Center,
              ) {
                InkVaultEmptyState(
                  icon = Icons.AutoMirrored.Outlined.MenuBook,
                  title = "Nothing Written Yet",
                  description = "Switch to the Writing Studio to draft verses, chapters, or notes.",
                  actionLabel = "Open Writing Studio",
                  onAction = { onOpenEditor(bookId, state.currentChapterId) },
                )
              }
            } else {
              Box(
                modifier =
                  Modifier.weight(1f)
                    .fillMaxWidth()
                    .pointerInput(bookId) {
                      detectTapGestures(onTap = { viewModel.toggleControls() })
                    },
                contentAlignment = Alignment.Center,
              ) {
                when (state.readingMode) {
                  ReadingModeLayout.HORIZONTAL_PAGE_TURN -> {
                    val pagerState =
                      rememberPagerState(
                        initialPage = state.currentPageIndex.coerceIn(0, doc.pages.lastIndex),
                        pageCount = { doc.pages.size },
                      )

                    LaunchedEffect(state.currentPageIndex, doc.pages.size) {
                      val target = state.currentPageIndex.coerceIn(0, doc.pages.lastIndex)
                      if (pagerState.currentPage != target) {
                        pagerState.scrollToPage(target)
                      }
                    }

                    LaunchedEffect(pagerState) {
                      snapshotFlow { pagerState.currentPage }
                        .distinctUntilChanged()
                        .collect { page ->
                          viewModel.setCurrentPage(page, persist = true)
                        }
                    }

                    HorizontalPager(
                      state = pagerState,
                      modifier = Modifier.fillMaxSize().testTag("reader_horizontal_pager"),
                    ) { pageIdx ->
                      val page = doc.pages[pageIdx]
                      Box(
                        modifier =
                          Modifier.fillMaxSize()
                            .padding(horizontal = spacing.sm, vertical = spacing.xs),
                        contentAlignment = Alignment.Center,
                      ) {
                        PaginatedPageCard(
                          page = page,
                          totalPages = doc.totalPages,
                          config = doc.config,
                          bookTitle = doc.bookTitle,
                          paperColor = MaterialTheme.colorScheme.surface,
                          inkColor = MaterialTheme.colorScheme.onSurface,
                          accentColor = colors.goldAccent,
                          mutedColor = colors.mutedInk,
                        )
                      }
                    }
                  }

                  ReadingModeLayout.VERTICAL_CONTINUOUS -> {
                    val listState =
                      rememberLazyListState(
                        initialFirstVisibleItemIndex =
                          state.currentPageIndex.coerceIn(0, doc.pages.lastIndex)
                      )

                    LaunchedEffect(state.currentPageIndex, doc.pages.size) {
                      val target = state.currentPageIndex.coerceIn(0, doc.pages.lastIndex)
                      if (listState.firstVisibleItemIndex != target) {
                        listState.scrollToItem(target)
                      }
                    }

                    LaunchedEffect(listState) {
                      snapshotFlow { listState.firstVisibleItemIndex }
                        .distinctUntilChanged()
                        .collect { visibleIdx ->
                          viewModel.setCurrentPage(visibleIdx, persist = true)
                        }
                    }

                    LazyColumn(
                      state = listState,
                      contentPadding = PaddingValues(horizontal = spacing.sm, vertical = spacing.sm),
                      verticalArrangement = Arrangement.spacedBy(spacing.md),
                      horizontalAlignment = Alignment.CenterHorizontally,
                      modifier = Modifier.fillMaxSize().testTag("reader_vertical_list"),
                    ) {
                      items(doc.pages, key = { "vpage_${it.pageIndex}" }) { page ->
                        PaginatedPageCard(
                          page = page,
                          totalPages = doc.totalPages,
                          config = doc.config,
                          bookTitle = doc.bookTitle,
                          paperColor = MaterialTheme.colorScheme.surface,
                          inkColor = MaterialTheme.colorScheme.onSurface,
                          accentColor = colors.goldAccent,
                          mutedColor = colors.mutedInk,
                          modifier = Modifier.widthIn(max = 680.dp),
                        )
                      }
                    }
                  }
                }
              }

              AnimatedVisibility(
                visible = state.controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
              ) {
                Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                  Column(
                    modifier =
                      Modifier.fillMaxWidth()
                        .padding(horizontal = spacing.md, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    if (doc.totalPages > 1) {
                      Slider(
                        value = state.currentPageIndex.toFloat(),
                        onValueChange = { target ->
                          viewModel.setCurrentPage(target.roundToInt(), persist = true)
                        },
                        valueRange = 0f..(doc.totalPages - 1).toFloat(),
                        modifier = Modifier.fillMaxWidth().testTag("reader_page_slider"),
                      )
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      IconButton(
                        onClick = {
                          viewModel.setCurrentPage(state.currentPageIndex - 1, persist = true)
                        },
                        enabled = state.currentPageIndex > 0,
                        modifier = Modifier.testTag("reader_prev_page_button"),
                      ) {
                        Icon(
                          Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                          contentDescription = "Previous page",
                        )
                      }

                      Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                      ) {
                        Text(
                          text =
                            "Page ${state.currentPageNumber} of ${state.totalPages} • ${state.progressPercent}%",
                          style = MaterialTheme.typography.labelLarge,
                          color = colors.goldAccent,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.testTag("reader_page_indicator"),
                        )
                        Text(
                          text = "${formatReadingDuration(state.totalReadingSeconds)} read • Tap page to focus",
                          style = MaterialTheme.typography.labelSmall,
                          color = colors.mutedInk,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }

                      IconButton(
                        onClick = {
                          viewModel.setCurrentPage(state.currentPageIndex + 1, persist = true)
                        },
                        enabled = state.currentPageIndex < doc.pages.lastIndex,
                        modifier = Modifier.testTag("reader_next_page_button"),
                      ) {
                        Icon(
                          Icons.AutoMirrored.Filled.KeyboardArrowRight,
                          contentDescription = "Next page",
                        )
                      }
                    }

                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceEvenly,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      IconButton(
                        onClick = { showQuickSearchDialog = true },
                        enabled = doc.pages.isNotEmpty(),
                        modifier = Modifier.testTag("reader_quick_search_button"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Search,
                          contentDescription = "Search inside book",
                          tint = colors.goldAccent,
                        )
                      }
                      IconButton(
                        onClick = {
                          val currentPage = doc.pages.getOrNull(state.currentPageIndex)
                          val excerpt =
                            currentPage?.slices
                              ?.mapNotNull { it.text.trim().takeIf { t -> t.isNotEmpty() } }
                              ?.joinToString("\n")
                              .orEmpty()
                          if (excerpt.isNotBlank()) {
                            val title = state.book?.title ?: "InkVault Excerpt"
                            val shareBody = "$excerpt\n\n— $title (Page ${state.currentPageNumber})"
                            runCatching {
                              val sendIntent =
                                Intent(Intent.ACTION_SEND).apply {
                                  type = "text/plain"
                                  putExtra(Intent.EXTRA_SUBJECT, title)
                                  putExtra(Intent.EXTRA_TEXT, shareBody)
                                }
                              context.startActivity(
                                Intent.createChooser(sendIntent, "Share Excerpt")
                              )
                            }
                          }
                        },
                        modifier = Modifier.testTag("reader_share_excerpt_button"),
                      ) {
                        Icon(
                          Icons.Outlined.Share,
                          contentDescription = "Share page excerpt",
                          tint = colors.goldAccent,
                        )
                      }
                      IconButton(
                        onClick = { showAudioProofingSheet = true },
                        enabled = doc.pages.isNotEmpty(),
                        modifier = Modifier.testTag("reader_audio_proof_button"),
                      ) {
                        Icon(
                          Icons.AutoMirrored.Outlined.VolumeUp,
                          contentDescription = "Audio proofing read-aloud",
                          tint = if (isAudioPlaying) MaterialTheme.colorScheme.primary else colors.goldAccent,
                        )
                      }
                      IconButton(
                        onClick = { showBookmarkNoteDialog = true },
                        modifier = Modifier.testTag("reader_add_note_quick_button"),
                      ) {
                        Icon(
                          Icons.Outlined.BookmarkAdd,
                          contentDescription = "Add bookmark with note",
                          tint = colors.goldAccent,
                        )
                      }
                      IconButton(
                        onClick = {
                          viewModel.flushReadingSession()
                          onOpenPdfExport(bookId)
                        },
                        modifier = Modifier.testTag("reader_export_pdf_button"),
                      ) {
                        Icon(
                          Icons.Outlined.PictureAsPdf,
                          contentDescription = "Export PDF",
                          tint = colors.goldAccent,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp),
          )
        }
      }

      if (showAppearanceSheet) {
        ReaderAppearanceSheet(
          state = state,
          onSelectTheme = viewModel::setReaderTheme,
          onSelectMode = viewModel::setReadingMode,
          onFontScaleChange = viewModel::setFontScale,
          onLineSpacingChange = viewModel::setLineSpacing,
          onMarginPtChange = viewModel::setMarginPt,
          onSelectFontOverride = viewModel::setFontOverride,
          onDismiss = { showAppearanceSheet = false },
        )
      }

      if (showTocSheet) {
        ReaderTocAndBookmarksSheet(
          state = state,
          onJumpToToc = { entry -> viewModel.jumpToTocEntry(entry) },
          onJumpToBookmark = { bm -> viewModel.setCurrentPage(bm.pageIndex, persist = true) },
          onDeleteBookmark = viewModel::deleteBookmark,
          onRequestAddNoteBookmark = { showBookmarkNoteDialog = true },
          onDismiss = { showTocSheet = false },
        )
      }

      if (showBookmarkNoteDialog) {
        ReaderBookmarkNoteDialog(
          pageNumber = state.currentPageNumber,
          initialNote = state.currentPageBookmark?.note.orEmpty(),
          onSave = { note -> scope.launch { viewModel.saveBookmarkAtCurrentPage(note) } },
          onDismiss = { showBookmarkNoteDialog = false },
        )
      }

      if (showQuickSearchDialog) {
        val pages = state.paginatedDocument?.pages.orEmpty()
        ReaderQuickSearchDialog(
          pages = pages,
          onSelectPage = { pageIdx ->
            viewModel.setCurrentPage(pageIdx, persist = true)
            showQuickSearchDialog = false
          },
          onDismiss = { showQuickSearchDialog = false },
        )
      }

      if (showAudioProofingSheet) {
        val page = state.paginatedDocument?.pages?.getOrNull(state.currentPageIndex)
        val pageText = remember(page) { ReaderAudioScriptUtils.extractPageSpeechText(page) }
        ReaderAudioProofingSheet(
          pageNumber = state.currentPageNumber,
          totalPages = state.totalPages,
          pageText = pageText,
          isPlaying = isAudioPlaying,
          speechRate = audioSpeechRate,
          languagePreference = audioLanguagePref,
          autoAdvancePages = audioAutoAdvance,
          statusNotice = audioStatusNotice,
          onSelectSpeechRate = { rate ->
            audioSpeechRate = rate
            if (isAudioPlaying && pageText.isNotBlank()) {
              val locale = ReaderAudioScriptUtils.resolveLocale(pageText, audioLanguagePref)
              audioController.speak(pageText, locale, rate)
            }
          },
          onSelectLanguagePreference = { pref ->
            audioLanguagePref = pref
            if (isAudioPlaying && pageText.isNotBlank()) {
              val locale = ReaderAudioScriptUtils.resolveLocale(pageText, pref)
              audioController.speak(pageText, locale, audioSpeechRate)
            }
          },
          onToggleAutoAdvance = { audioAutoAdvance = it },
          onPlayCurrentPage = {
            val locale = ReaderAudioScriptUtils.resolveLocale(pageText, audioLanguagePref)
            audioController.speak(pageText, locale, audioSpeechRate)
          },
          onStopPlayback = { audioController.stop() },
          onDismiss = { showAudioProofingSheet = false },
        )
      }
    }
  }
}

@Composable
private fun ReaderQuickSearchDialog(
  pages: List<PaginatedPage>,
  onSelectPage: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val matches =
    remember(query, pages) {
      val trimmed = query.trim()
      if (trimmed.isBlank()) {
        pages.filter { it.isChapterStart }
      } else {
        pages.filter { page ->
          page.chapterTitle.contains(trimmed, ignoreCase = true) ||
            page.slices.any { it.text.contains(trimmed, ignoreCase = true) }
        }
      }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Quick Search in Book") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("Search word, verse, or chapter") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("reader_quick_search_input"),
        )
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(matches.take(30), key = { it.pageIndex }) { page ->
            val snippet =
              page.slices.firstOrNull { it.text.isNotBlank() }?.text.orEmpty()
            InkVaultCard(
              elevated = true,
              onClick = { onSelectPage(page.pageIndex) },
              modifier = Modifier.fillMaxWidth().testTag("reader_search_hit_${page.pageIndex}"),
            ) {
              Column(modifier = Modifier.padding(spacing.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "Page ${page.pageNumber} • ${page.chapterTitle}",
                  style = MaterialTheme.typography.labelLarge,
                  color = colors.goldAccent,
                )
                if (snippet.isNotBlank()) {
                  Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}
