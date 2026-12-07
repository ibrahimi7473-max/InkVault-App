package com.inkvault.personal.feature.publish

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.AuthorProfile
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.ManuscriptExportArtifact
import com.inkvault.personal.core.common.model.ManuscriptExportFormat
import com.inkvault.personal.core.common.model.ManuscriptExportOptions
import com.inkvault.personal.core.common.model.VaultPortfolioSummary
import com.inkvault.personal.core.common.model.WritingGoalsConfig
import com.inkvault.personal.core.common.ports.DiagnosticsSink
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.BookmarkRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.ReadingProgressRepository
import com.inkvault.personal.core.storage.AppPreferencesStore
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PublishInsightsUiState(
  val books: List<Book> = emptyList(),
  val selectedBookId: String? = null,
  val selectedBookChapters: List<Chapter> = emptyList(),
  val authorProfile: AuthorProfile = AuthorProfile(),
  val writingGoals: WritingGoalsConfig = WritingGoalsConfig(),
  val portfolioSummary: VaultPortfolioSummary = VaultPortfolioSummary(),
  val options: ManuscriptExportOptions = ManuscriptExportOptions(),
  val previewSnippet: String = "",
  val artifact: ManuscriptExportArtifact? = null,
  val isGenerating: Boolean = false,
  val isSavingSaf: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
) {
  val selectedBook: Book?
    get() = books.firstOrNull { it.id == selectedBookId } ?: books.firstOrNull()
}

@OptIn(ExperimentalCoroutinesApi::class)
class PublishInsightsViewModel(
  private val bookRepository: BookRepository,
  private val chapterRepository: ChapterRepository,
  private val readingProgressRepository: ReadingProgressRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val captureRepository: CaptureRepository,
  private val preferencesStore: AppPreferencesStore,
  private val exportsDirectory: File,
  private val diagnosticsSink: DiagnosticsSink,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

  private val selectedBookIdFlow = MutableStateFlow<String?>(null)
  private val optionsFlow = MutableStateFlow(ManuscriptExportOptions())
  private val _uiState = MutableStateFlow(PublishInsightsUiState())
  val uiState: StateFlow<PublishInsightsUiState> = _uiState.asStateFlow()

  private val vaultFeedsFlow =
    combine(
      bookRepository.observeBooks(includeDeleted = true),
      readingProgressRepository.observeAllProgress(),
      bookmarkRepository.observeAllBookmarks(),
      captureRepository.observeCaptures(),
    ) { books, progress, bookmarks, captures ->
      VaultFeeds(books, progress, bookmarks, captures)
    }

  private val selectedChaptersFlow =
    combine(vaultFeedsFlow, selectedBookIdFlow) { feeds, chosenId ->
      val activeBooks = feeds.books.filter { it.status != BookStatus.DELETED }
      val target = activeBooks.firstOrNull { it.id == chosenId } ?: activeBooks.firstOrNull()
      target?.id
    }.flatMapLatest { targetId ->
      if (targetId == null) flowOf(emptyList())
      else chapterRepository.observeChaptersForBook(targetId)
    }

  init {
    viewModelScope.launch {
      combine(
        vaultFeedsFlow,
        selectedChaptersFlow,
        preferencesStore.writingGoalsConfig,
        preferencesStore.authorProfile,
        optionsFlow,
      ) { feeds, selectedChapters, goals, profile, options ->
        val activeBooks = feeds.books.filter { it.status != BookStatus.DELETED }
        val chosenBook =
          activeBooks.firstOrNull { it.id == selectedBookIdFlow.value } ?: activeBooks.firstOrNull()
        val allChapters =
          withContext(ioDispatcher) {
            activeBooks.flatMap { b ->
              runCatching { chapterRepository.observeChaptersForBook(b.id).first() }
                .getOrDefault(emptyList())
            }
          }
        val summary =
          VaultInsightsCalculator.computeSummary(
            books = feeds.books,
            chapters = allChapters,
            readingProgressList = feeds.progress,
            bookmarks = feeds.bookmarks,
            captures = feeds.captures,
          )
        val preview =
          if (chosenBook != null) {
            ManuscriptExportEngine.buildPreviewSnippet(
              book = chosenBook,
              chapters = selectedChapters,
              authorProfile = profile,
              options = options,
            )
          } else {
            ""
          }
        StateSnapshot(
          books = activeBooks,
          selectedBookId = chosenBook?.id,
          selectedChapters = selectedChapters.sortedBy { it.orderIndex },
          authorProfile = profile,
          writingGoals = goals,
          portfolioSummary = summary,
          options = options,
          previewSnippet = preview,
        )
      }.collect { snap ->
        _uiState.update { prev ->
          val artifactStillValid =
            prev.artifact != null &&
              prev.artifact.bookId == snap.selectedBookId &&
              prev.artifact.format == snap.options.format
          prev.copy(
            books = snap.books,
            selectedBookId = snap.selectedBookId,
            selectedBookChapters = snap.selectedChapters,
            authorProfile = snap.authorProfile,
            writingGoals = snap.writingGoals,
            portfolioSummary = snap.portfolioSummary,
            options = snap.options,
            previewSnippet = snap.previewSnippet,
            artifact = if (artifactStillValid) prev.artifact else null,
          )
        }
      }
    }
  }

  fun setInitialBookId(bookId: String?) {
    if (!bookId.isNullOrBlank()) {
      selectedBookIdFlow.value = bookId
    }
  }

  fun selectBook(bookId: String) {
    selectedBookIdFlow.value = bookId
    _uiState.update { it.copy(artifact = null, statusMessage = null, errorMessage = null) }
  }

  fun selectFormat(format: ManuscriptExportFormat) {
    optionsFlow.update { it.copy(format = format) }
  }

  fun setIncludeTableOfContents(include: Boolean) {
    optionsFlow.update { it.copy(includeTableOfContents = include) }
  }

  fun setIncludeAuthorColophon(include: Boolean) {
    optionsFlow.update { it.copy(includeAuthorColophon = include) }
  }

  fun setIncludeChapterDividers(include: Boolean) {
    optionsFlow.update { it.copy(includeChapterDividers = include) }
  }

  fun setDailyWordGoal(goalWords: Int) {
    viewModelScope.launch {
      preferencesStore.updateDailyWordGoal(goalWords)
      diagnosticsSink.recordEvent("GOALS", "Updated daily word target to $goalWords words")
      _uiState.update { it.copy(statusMessage = "Daily writing target set to $goalWords words.") }
    }
  }

  fun generateExport() {
    val state = _uiState.value
    val book = state.selectedBook
    if (book == null) {
      _uiState.update { it.copy(errorMessage = "Select or create a manuscript first.") }
      return
    }
    _uiState.update { it.copy(isGenerating = true, errorMessage = null, statusMessage = null) }
    viewModelScope.launch {
      val startedAt = System.currentTimeMillis()
      val result =
        withContext(ioDispatcher) {
          runCatching {
            val freshChapters =
              runCatching { chapterRepository.observeChaptersForBook(book.id).first() }
                .getOrDefault(state.selectedBookChapters)
            ManuscriptExportEngine.exportManuscript(
              book = book,
              chapters = freshChapters,
              authorProfile = state.authorProfile,
              options = state.options,
              exportsDirectory = exportsDirectory,
            )
          }
        }
      val elapsed = System.currentTimeMillis() - startedAt
      result.fold(
        onSuccess = { artifact ->
          diagnosticsSink.recordEvent(
            category = "PUBLISH",
            summary = "Exported ${artifact.format.extension.uppercase()} manuscript (${artifact.chapterCount} ch, ${artifact.wordCount} w)",
            durationMs = elapsed,
          )
          _uiState.update {
            it.copy(
              isGenerating = false,
              artifact = artifact,
              statusMessage =
                "Generated ${artifact.fileName} (${artifact.wordCount} words • SHA-256 ${artifact.sha256Checksum.take(10)}…)",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isGenerating = false,
              errorMessage = err.message ?: "Failed exporting manuscript.",
            )
          }
        },
      )
    }
  }

  fun saveArtifactToSafUri(contentResolver: ContentResolver, destinationUri: Uri?) {
    if (destinationUri == null) return
    val artifact = _uiState.value.artifact
    if (artifact == null) {
      _uiState.update { it.copy(errorMessage = "Generate an export file first.") }
      return
    }
    _uiState.update { it.copy(isSavingSaf = true, errorMessage = null) }
    viewModelScope.launch {
      val res =
        withContext(ioDispatcher) {
          runCatching {
            ManuscriptExportEngine.copyExportToSafUri(
              contentResolver = contentResolver,
              sourceFile = File(artifact.filePath),
              destinationUri = destinationUri,
            )
          }
        }
      res.fold(
        onSuccess = {
          _uiState.update {
            it.copy(
              isSavingSaf = false,
              statusMessage = "Saved ${artifact.fileName} to selected device folder.",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isSavingSaf = false,
              errorMessage = err.message ?: "Unable to save exported file.",
            )
          }
        },
      )
    }
  }

  fun getShareableArtifactFile(): File? {
    val path = _uiState.value.artifact?.filePath ?: return null
    val file = File(path)
    return if (file.exists() && file.length() > 0L) file else null
  }

  fun notifyStatus(message: String) {
    _uiState.update { it.copy(statusMessage = message) }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  private data class VaultFeeds(
    val books: List<Book>,
    val progress: List<com.inkvault.personal.core.common.model.ReadingProgress>,
    val bookmarks: List<com.inkvault.personal.core.common.model.Bookmark>,
    val captures: List<com.inkvault.personal.core.common.model.CaptureItem>,
  )

  private data class StateSnapshot(
    val books: List<Book>,
    val selectedBookId: String?,
    val selectedChapters: List<Chapter>,
    val authorProfile: AuthorProfile,
    val writingGoals: WritingGoalsConfig,
    val portfolioSummary: VaultPortfolioSummary,
    val options: ManuscriptExportOptions,
    val previewSnippet: String,
  )

  companion object {
    fun factory(
      bookRepository: BookRepository,
      chapterRepository: ChapterRepository,
      readingProgressRepository: ReadingProgressRepository,
      bookmarkRepository: BookmarkRepository,
      captureRepository: CaptureRepository,
      preferencesStore: AppPreferencesStore,
      exportsDirectory: File,
      diagnosticsSink: DiagnosticsSink,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return PublishInsightsViewModel(
            bookRepository = bookRepository,
            chapterRepository = chapterRepository,
            readingProgressRepository = readingProgressRepository,
            bookmarkRepository = bookmarkRepository,
            captureRepository = captureRepository,
            preferencesStore = preferencesStore,
            exportsDirectory = exportsDirectory,
            diagnosticsSink = diagnosticsSink,
          ) as T
        }
      }
  }
}
