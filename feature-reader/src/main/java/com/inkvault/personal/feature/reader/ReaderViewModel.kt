package com.inkvault.personal.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.ReaderThemeChoice
import com.inkvault.personal.core.common.model.ReadingModeLayout
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.pagination.HeuristicTextLayoutMeasurer
import com.inkvault.personal.core.common.pagination.PageMargins
import com.inkvault.personal.core.common.pagination.PageSizePreset
import com.inkvault.personal.core.common.pagination.PaginatedDocument
import com.inkvault.personal.core.common.pagination.PaginationConfig
import com.inkvault.personal.core.common.pagination.PaginationEngine
import com.inkvault.personal.core.common.pagination.TextLayoutMeasurer
import com.inkvault.personal.core.common.pagination.TocEntry
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.BookmarkRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.ReadingProgressRepository
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReadingAnchor(
  val chapterId: String,
  val blockId: String,
  val charOffset: Int,
)

data class ReaderUiState(
  val book: Book? = null,
  val chapters: List<Chapter> = emptyList(),
  val paginatedDocument: PaginatedDocument? = null,
  val bookmarks: List<Bookmark> = emptyList(),
  val currentPageIndex: Int = 0,
  val readingMode: ReadingModeLayout = ReadingModeLayout.HORIZONTAL_PAGE_TURN,
  val readerTheme: ReaderThemeChoice = ReaderThemeChoice.SEPIA,
  val fontScale: Float = 1.0f,
  val lineSpacingMultiplier: Float = 1.65f,
  val marginPt: Float = 40f,
  val fontOverrideId: String? = null,
  val controlsVisible: Boolean = true,
  val totalReadingSeconds: Long = 0L,
  val sessionsCount: Int = 0,
  val lastReadAtMillis: Long = 0L,
  val totalWordCount: Int = 0,
  val isLoading: Boolean = true,
  val isPaginating: Boolean = false,
  val statusMessage: String? = null,
) {
  val totalPages: Int
    get() = paginatedDocument?.totalPages ?: 0

  val currentPageNumber: Int
    get() = if (totalPages == 0) 0 else (currentPageIndex + 1).coerceIn(1, totalPages)

  val currentChapterId: String?
    get() = paginatedDocument?.pages?.getOrNull(currentPageIndex)?.chapterId
      ?: chapters.firstOrNull()?.id

  val currentChapterTitle: String
    get() = paginatedDocument?.pages?.getOrNull(currentPageIndex)?.chapterTitle
      ?: chapters.firstOrNull()?.title.orEmpty()

  val isCurrentPageBookmarked: Boolean
    get() = bookmarks.any { it.pageIndex == currentPageIndex }

  val currentPageBookmark: Bookmark?
    get() = bookmarks.firstOrNull { it.pageIndex == currentPageIndex }

  val progressPercent: Int
    get() =
      if (totalPages <= 1) 100
      else (((currentPageIndex + 1).toFloat() / totalPages.toFloat()) * 100f).toInt().coerceIn(0, 100)

  val tocEntries: List<TocEntry>
    get() = paginatedDocument?.tocEntries.orEmpty()
}

/**
 * Read-only Reading Mode ViewModel. Strictly has zero manuscript/chapter mutation dependencies;
 * only reads Books & Chapters and writes Bookmarks & ReadingProgress.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModel(
  private val bookRepository: BookRepository,
  private val chapterRepository: ChapterRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val readingProgressRepository: ReadingProgressRepository,
  private val measurer: TextLayoutMeasurer = HeuristicTextLayoutMeasurer(),
  private val paginationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

  private data class ReaderSessionTarget(val bookId: String, val sessionNonce: Long)

  private val paginationEngine = PaginationEngine(measurer = measurer, dispatcher = paginationDispatcher)
  private val activeSession = MutableStateFlow<ReaderSessionTarget?>(null)
  private val _uiState = MutableStateFlow(ReaderUiState())
  val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

  private var sessionCounter = 0L
  private var pendingInitialPageIndex: Int? = null
  private var pendingInitialChapterId: String? = null
  private var initialRestorePending = false
  private var currentAnchor: ReadingAnchor? = null
  private var lastPaginatedSourceKey: Any? = null
  private var repaginateJob: Job? = null
  private var sessionStartEpochSeconds: Long = 0L

  init {
    viewModelScope.launch {
      activeSession
        .flatMapLatest { target ->
          if (target == null) {
            flowOf(null)
          } else {
            combine(
              bookRepository.observeBookById(target.bookId),
              chapterRepository.observeChaptersForBook(target.bookId),
              bookmarkRepository.observeBookmarksForBook(target.bookId),
            ) { book, chapters, bookmarks ->
              ReaderDataBundle(target.sessionNonce, book, chapters, bookmarks)
            }
          }
        }
        .collect { bundle ->
          if (bundle == null) return@collect
          val sortedChapters = bundle.chapters.sortedBy { it.orderIndex }
          val totalWords = sortedChapters.sumOf { it.wordCount }
          val sourceKey =
            Triple(
              bundle.sessionNonce,
              bundle.book?.let { it.id to it.defaultFontId },
              sortedChapters.map { Triple(it.id, it.orderIndex, it.contentJson) },
            )

          _uiState.update { prev ->
            prev.copy(
              book = bundle.book,
              chapters = sortedChapters,
              bookmarks = bundle.bookmarks,
              totalWordCount = totalWords,
              isLoading = bundle.book == null,
            )
          }

          if (bundle.book != null && sourceKey != lastPaginatedSourceKey) {
            lastPaginatedSourceKey = sourceKey
            triggerRepagination()
          }
        }
    }
  }

  fun openBook(
    bookId: String,
    initialPageIndex: Int? = null,
    initialChapterId: String? = null,
  ) {
    pendingInitialPageIndex = initialPageIndex
    pendingInitialChapterId = initialChapterId
    initialRestorePending = true
    currentAnchor = null
    lastPaginatedSourceKey = null
    sessionStartEpochSeconds = System.currentTimeMillis() / 1000L
    val nonce = ++sessionCounter

    _uiState.update {
      ReaderUiState(
        isLoading = true,
        isPaginating = true,
        controlsVisible = true,
      )
    }

    viewModelScope.launch {
      val saved = readingProgressRepository.getProgressForBook(bookId)
      if (saved != null) {
        _uiState.update { state ->
          state.copy(
            readingMode = saved.readingMode,
            readerTheme = saved.readerTheme,
            fontScale = saved.fontScale.coerceIn(0.75f, 1.6f),
            lineSpacingMultiplier = saved.lineSpacingMultiplier.coerceIn(1.2f, 2.5f),
            marginPt = saved.marginPt.coerceIn(20f, 64f),
            fontOverrideId = saved.fontOverrideId,
            totalReadingSeconds = saved.totalReadingSeconds,
            sessionsCount = saved.sessionsCount + 1,
            lastReadAtMillis = System.currentTimeMillis(),
          )
        }
        if (pendingInitialPageIndex == null && pendingInitialChapterId == null) {
          pendingInitialPageIndex = saved.lastPageIndex
        }
      } else {
        _uiState.update { it.copy(sessionsCount = 1, lastReadAtMillis = System.currentTimeMillis()) }
      }
      activeSession.value = ReaderSessionTarget(bookId = bookId, sessionNonce = nonce)
    }
  }

  fun toggleControls() {
    _uiState.update { it.copy(controlsVisible = !it.controlsVisible) }
  }

  fun setCurrentPage(pageIndex: Int, persist: Boolean = true) {
    val total = _uiState.value.totalPages
    if (total == 0) return
    val clamped = pageIndex.coerceIn(0, total - 1)
    if (clamped == _uiState.value.currentPageIndex && !persist) return

    val page = _uiState.value.paginatedDocument?.pages?.getOrNull(clamped)
    val firstSlice = page?.slices?.firstOrNull()
    if (firstSlice != null) {
      currentAnchor =
        ReadingAnchor(
          chapterId = firstSlice.chapterId,
          blockId = firstSlice.blockId,
          charOffset = firstSlice.charStartIndex,
        )
    }
    _uiState.update { it.copy(currentPageIndex = clamped) }
    if (persist) {
      persistProgressSnapshot()
    }
  }

  fun jumpToTocEntry(entry: TocEntry) {
    setCurrentPage(entry.pageIndex, persist = true)
  }

  fun setReadingMode(mode: ReadingModeLayout) {
    _uiState.update { it.copy(readingMode = mode) }
    persistProgressSnapshot()
  }

  fun setReaderTheme(theme: ReaderThemeChoice) {
    _uiState.update { it.copy(readerTheme = theme) }
    persistProgressSnapshot()
  }

  fun setFontScale(scale: Float) {
    captureAnchorIfUnset()
    val clamped = scale.coerceIn(0.75f, 1.6f)
    _uiState.update { it.copy(fontScale = clamped) }
    triggerRepagination()
    persistProgressSnapshot()
  }

  fun setLineSpacing(multiplier: Float) {
    captureAnchorIfUnset()
    val clamped = multiplier.coerceIn(1.2f, 2.5f)
    _uiState.update { it.copy(lineSpacingMultiplier = clamped) }
    triggerRepagination()
    persistProgressSnapshot()
  }

  fun setMarginPt(marginPt: Float) {
    captureAnchorIfUnset()
    val clamped = marginPt.coerceIn(20f, 64f)
    _uiState.update { it.copy(marginPt = clamped) }
    triggerRepagination()
    persistProgressSnapshot()
  }

  fun setFontOverride(fontId: String?) {
    captureAnchorIfUnset()
    _uiState.update { it.copy(fontOverrideId = fontId) }
    triggerRepagination()
    persistProgressSnapshot()
  }

  fun toggleBookmarkCurrentPage(note: String = "") {
    val state = _uiState.value
    val existing = state.currentPageBookmark
    if (existing != null) {
      viewModelScope.launch {
        bookmarkRepository.deleteBookmark(existing.id)
        _uiState.update { it.copy(statusMessage = "Bookmark removed") }
      }
    } else {
      saveBookmarkAtCurrentPage(note)
    }
  }

  fun saveBookmarkAtCurrentPage(note: String) {
    val state = _uiState.value
    val book = state.book ?: return
    val page = state.paginatedDocument?.pages?.getOrNull(state.currentPageIndex)
    val firstSlice = page?.slices?.firstOrNull()
    val existing = state.currentPageBookmark
    val bookmark =
      Bookmark(
        id = existing?.id ?: UUID.randomUUID().toString(),
        bookId = book.id,
        chapterId = page?.chapterId ?: state.chapters.firstOrNull()?.id.orEmpty(),
        pageIndex = state.currentPageIndex,
        note = note.trim(),
        createdAtMillis = System.currentTimeMillis(),
        chapterTitle = page?.chapterTitle ?: state.currentChapterTitle,
        blockId = firstSlice?.blockId.orEmpty(),
        charOffset = firstSlice?.charStartIndex ?: 0,
      )
    viewModelScope.launch {
      bookmarkRepository.upsertBookmark(bookmark)
      _uiState.update {
        it.copy(statusMessage = "Bookmarked Page ${state.currentPageIndex + 1}")
      }
    }
  }

  fun deleteBookmark(bookmarkId: String) {
    viewModelScope.launch {
      bookmarkRepository.deleteBookmark(bookmarkId)
    }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun flushReadingSession(extraSeconds: Long? = null) {
    val nowSec = System.currentTimeMillis() / 1000L
    val delta =
      extraSeconds
        ?: if (sessionStartEpochSeconds > 0L) (nowSec - sessionStartEpochSeconds).coerceAtLeast(0L)
        else 0L
    sessionStartEpochSeconds = nowSec
    if (delta > 0L) {
      _uiState.update { it.copy(totalReadingSeconds = it.totalReadingSeconds + delta) }
    }
    persistProgressSnapshot()
  }

  private fun captureAnchorIfUnset() {
    if (currentAnchor != null) return
    val state = _uiState.value
    val page = state.paginatedDocument?.pages?.getOrNull(state.currentPageIndex) ?: return
    val slice = page.slices.firstOrNull()
    currentAnchor =
      ReadingAnchor(
        chapterId = slice?.chapterId ?: page.chapterId,
        blockId = slice?.blockId.orEmpty(),
        charOffset = slice?.charStartIndex ?: 0,
      )
  }

  private fun triggerRepagination() {
    val state = _uiState.value
    val book = state.book ?: return
    val chapters = state.chapters
    repaginateJob?.cancel()
    _uiState.update { it.copy(isPaginating = true) }

    val config =
      PaginationConfig(
        pageSizePreset = PageSizePreset.READER_STANDARD,
        margins =
          PageMargins(
            topPt = state.marginPt,
            bottomPt = state.marginPt,
            startPt = state.marginPt,
            endPt = state.marginPt,
          ),
        startEachChapterOnNewPage = true,
        showPageNumbers = true,
        showRunningHeader = true,
        fontScaleOverride = state.fontScale,
        lineSpacingOverride = state.lineSpacingMultiplier,
        fontIdOverride = state.fontOverrideId,
      )

    repaginateJob =
      viewModelScope.launch {
        val paginated =
          paginationEngine.paginateBook(
            book = book,
            chapters = chapters,
            config = config,
          )
        val resolvedPage = resolveTargetPageIndex(paginated)
        _uiState.update { current ->
          current.copy(
            paginatedDocument = paginated,
            currentPageIndex = resolvedPage,
            isLoading = false,
            isPaginating = false,
          )
        }
        if (currentAnchor == null) {
          val page = paginated.pages.getOrNull(resolvedPage)
          val slice = page?.slices?.firstOrNull()
          if (slice != null) {
            currentAnchor =
              ReadingAnchor(
                chapterId = slice.chapterId,
                blockId = slice.blockId,
                charOffset = slice.charStartIndex,
              )
          }
        }
        if (initialRestorePending) {
          initialRestorePending = false
          persistProgressSnapshot()
        }
      }
  }

  private fun resolveTargetPageIndex(paginated: PaginatedDocument): Int {
    val lastIdx = paginated.pages.lastIndex
    if (lastIdx < 0) return 0

    if (initialRestorePending) {
      pendingInitialPageIndex?.let { explicitPage ->
        pendingInitialPageIndex = null
        pendingInitialChapterId = null
        return explicitPage.coerceIn(0, lastIdx)
      }
      pendingInitialChapterId?.let { chId ->
        pendingInitialChapterId = null
        val matchIdx = paginated.pages.indexOfFirst { it.chapterId == chId }
        if (matchIdx >= 0) return matchIdx
      }
    }

    val anchor = currentAnchor
    if (anchor != null) {
      if (anchor.blockId.isNotBlank()) {
        val exactSlicePage =
          paginated.pages.indexOfFirst { page ->
            page.slices.any { slice ->
              val offsetMatches =
                if (slice.charEndIndex > slice.charStartIndex) {
                  anchor.charOffset in slice.charStartIndex until slice.charEndIndex
                } else {
                  anchor.charOffset == slice.charStartIndex
                }
              slice.chapterId == anchor.chapterId &&
                slice.blockId == anchor.blockId &&
                offsetMatches
            }
          }
        if (exactSlicePage >= 0) return exactSlicePage

        val sameBlockPage =
          paginated.pages.indexOfFirst { page ->
            page.slices.any { it.chapterId == anchor.chapterId && it.blockId == anchor.blockId }
          }
        if (sameBlockPage >= 0) return sameBlockPage
      }

      val sameChapterPage = paginated.pages.indexOfFirst { it.chapterId == anchor.chapterId }
      if (sameChapterPage >= 0) return sameChapterPage
    }

    return _uiState.value.currentPageIndex.coerceIn(0, lastIdx)
  }

  private fun persistProgressSnapshot() {
    val state = _uiState.value
    val book = state.book ?: return
    val page = state.paginatedDocument?.pages?.getOrNull(state.currentPageIndex)
    val chapterId = page?.chapterId ?: state.chapters.firstOrNull()?.id.orEmpty()
    val progress =
      ReadingProgress(
        bookId = book.id,
        lastChapterId = chapterId,
        lastPageIndex = state.currentPageIndex,
        totalPagesSnapshot = state.totalPages.coerceAtLeast(1),
        readingMode = state.readingMode,
        readerTheme = state.readerTheme,
        fontScale = state.fontScale,
        lineSpacingMultiplier = state.lineSpacingMultiplier,
        marginPt = state.marginPt,
        fontOverrideId = state.fontOverrideId,
        totalReadingSeconds = state.totalReadingSeconds,
        sessionsCount = state.sessionsCount.coerceAtLeast(1),
        lastReadAtMillis = System.currentTimeMillis(),
      )
    viewModelScope.launch { readingProgressRepository.upsertProgress(progress) }
  }

  private data class ReaderDataBundle(
    val sessionNonce: Long,
    val book: Book?,
    val chapters: List<Chapter>,
    val bookmarks: List<Bookmark>,
  )

  companion object {
    fun factory(
      bookRepository: BookRepository,
      chapterRepository: ChapterRepository,
      bookmarkRepository: BookmarkRepository,
      readingProgressRepository: ReadingProgressRepository,
      measurer: TextLayoutMeasurer = HeuristicTextLayoutMeasurer(),
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return ReaderViewModel(
            bookRepository = bookRepository,
            chapterRepository = chapterRepository,
            bookmarkRepository = bookmarkRepository,
            readingProgressRepository = readingProgressRepository,
            measurer = measurer,
          ) as T
        }
      }
  }
}
