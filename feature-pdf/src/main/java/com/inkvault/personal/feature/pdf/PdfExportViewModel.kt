package com.inkvault.personal.feature.pdf

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.AuthorProfile
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.pagination.PageMargins
import com.inkvault.personal.core.common.pagination.PageSizePreset
import com.inkvault.personal.core.common.pagination.PaginatedDocument
import com.inkvault.personal.core.common.pagination.PaginationConfig
import com.inkvault.personal.core.common.pagination.PaginationEngine
import com.inkvault.personal.core.common.pdf.PdfExportArtifact
import com.inkvault.personal.core.common.pdf.PdfExportOptions
import com.inkvault.personal.core.common.pdf.PdfPipelineChoice
import com.inkvault.personal.core.common.pdf.PdfPrototypeBenchmark
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.CoverDesignRepository
import com.inkvault.personal.core.common.result.AppResult
import com.inkvault.personal.core.designsystem.pagination.AndroidStaticLayoutTextMeasurer
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PdfExportUiState(
  val book: Book? = null,
  val chapters: List<Chapter> = emptyList(),
  val coverDesign: CoverDesign? = null,
  val options: PdfExportOptions = PdfExportOptions(),
  val artifact: PdfExportArtifact? = null,
  val previewPaginatedDocument: PaginatedDocument? = null,
  val previewPageIndex: Int = 0,
  val previewBitmap: Bitmap? = null,
  val pdfRendererVerifiedPages: Int? = null,
  val prototypeBenchmarks: List<PdfPrototypeBenchmark> = emptyList(),
  val isLoading: Boolean = true,
  val isExporting: Boolean = false,
  val isRunningPrototypes: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
) {
  val totalPreviewPages: Int
    get() =
      artifact?.totalPdfPages
        ?: pdfRendererVerifiedPages
        ?: ((previewPaginatedDocument?.totalPages ?: 0) + if (options.includeCoverPage) 1 else 0)
}

@OptIn(ExperimentalCoroutinesApi::class)
class PdfExportViewModel(
  private val context: Context,
  private val bookRepository: BookRepository,
  private val chapterRepository: ChapterRepository,
  private val coverDesignRepository: CoverDesignRepository,
  private val exportsDirectory: File,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val vaultFileCrypto: com.inkvault.personal.core.common.ports.VaultFileCryptoPort? = null,
  private val authorProfileFlow: Flow<AuthorProfile>? = null,
) : ViewModel() {

  private data class LoadSession(val bookId: String, val nonce: Long)

  private val manuscriptEngine =
    PdfManuscriptEngine(
      context = context,
      dispatcher = ioDispatcher,
      vaultFileCrypto = vaultFileCrypto,
    )
  private val prototypeComparator =
    PdfPrototypeComparator(context = context, engine = manuscriptEngine, dispatcher = ioDispatcher)
  private val rendererHelper = PdfPageRendererHelper(dispatcher = ioDispatcher)
  private val fallbackPaginationEngine =
    PaginationEngine(
      measurer = AndroidStaticLayoutTextMeasurer(context, vaultFileCrypto),
      dispatcher = ioDispatcher,
    )

  private val activeSession = MutableStateFlow<LoadSession?>(null)
  private val _uiState = MutableStateFlow(PdfExportUiState())
  val uiState: StateFlow<PdfExportUiState> = _uiState.asStateFlow()

  private var sessionNonce = 0L
  private var lastLoadedKey: Any? = null
  private var exportJob: Job? = null
  private var cachedAuthorProfile: AuthorProfile = AuthorProfile()

  init {
    if (authorProfileFlow != null) {
      viewModelScope.launch {
        authorProfileFlow.collect { profile -> cachedAuthorProfile = profile }
      }
    }
    viewModelScope.launch {
      activeSession
        .flatMapLatest { session ->
          if (session == null) {
            flowOf(null)
          } else {
            combine(
              bookRepository.observeBookById(session.bookId),
              chapterRepository.observeChaptersForBook(session.bookId),
              coverDesignRepository.observeCovers(),
            ) { book, chapters, covers ->
              val cover = book?.coverDesignId?.let { id -> covers.firstOrNull { it.id == id } }
              Quad(session.nonce, book, chapters.sortedBy { it.orderIndex }, cover)
            }
          }
        }
        .collect { bundle ->
          if (bundle == null) return@collect
          val (nonce, book, chapters, cover) = bundle
          val key =
            Triple(
              nonce,
              book?.let { Triple(it.id, it.coverDesignId, it.updatedAtMillis) },
              chapters.map { it.id to it.updatedAtMillis },
            )
          _uiState.update { prev ->
            prev.copy(
              book = book,
              chapters = chapters,
              coverDesign = cover,
              isLoading = book == null,
            )
          }
          if (book != null && key != lastLoadedKey) {
            lastLoadedKey = key
            generatePdf()
          }
        }
    }
  }

  fun loadBook(bookId: String) {
    lastLoadedKey = null
    val nonce = ++sessionNonce
    _uiState.update {
      PdfExportUiState(
        options = it.options,
        isLoading = true,
        isExporting = true,
      )
    }
    activeSession.value = LoadSession(bookId = bookId, nonce = nonce)
  }

  fun setPageSizePreset(preset: PageSizePreset) {
    updateOptionsAndRegenerate { it.copy(pageSizePreset = preset) }
  }

  fun setCustomDimensions(widthPt: Float, heightPt: Float) {
    updateOptionsAndRegenerate {
      it.copy(
        pageSizePreset = PageSizePreset.CUSTOM,
        customWidthPt = widthPt.coerceIn(220f, 1200f),
        customHeightPt = heightPt.coerceIn(280f, 1800f),
      )
    }
  }

  fun setUniformMargin(marginPt: Float) {
    val clamped = marginPt.coerceIn(18f, 96f)
    updateOptionsAndRegenerate {
      it.copy(
        margins =
          PageMargins(
            topPt = clamped,
            bottomPt = clamped,
            startPt = clamped,
            endPt = clamped,
          )
      )
    }
  }

  fun setMargins(topPt: Float, bottomPt: Float, startPt: Float, endPt: Float) {
    updateOptionsAndRegenerate {
      it.copy(
        margins =
          PageMargins(
            topPt = topPt.coerceIn(18f, 96f),
            bottomPt = bottomPt.coerceIn(18f, 96f),
            startPt = startPt.coerceIn(18f, 96f),
            endPt = endPt.coerceIn(18f, 96f),
          )
      )
    }
  }

  fun setIncludeCoverPage(include: Boolean) {
    updateOptionsAndRegenerate { it.copy(includeCoverPage = include) }
  }

  fun setIncludeTableOfContents(include: Boolean) {
    updateOptionsAndRegenerate { it.copy(includeTableOfContents = include) }
  }

  fun setShowRunningHeader(show: Boolean) {
    updateOptionsAndRegenerate { it.copy(showRunningHeader = show) }
  }

  fun setShowRunningFooter(show: Boolean) {
    updateOptionsAndRegenerate { it.copy(showRunningFooter = show) }
  }

  fun setShowPageNumbers(show: Boolean) {
    updateOptionsAndRegenerate { it.copy(showPageNumbers = show) }
  }

  fun setStartEachChapterOnNewPage(startNew: Boolean) {
    updateOptionsAndRegenerate { it.copy(startEachChapterOnNewPage = startNew) }
  }

  fun setFontScale(scale: Float) {
    updateOptionsAndRegenerate { it.copy(fontScale = scale.coerceIn(0.75f, 1.5f)) }
  }

  fun setFontOverride(fontId: String?) {
    updateOptionsAndRegenerate { it.copy(fontIdOverride = fontId) }
  }

  fun setFooterNote(note: String) {
    _uiState.update { it.copy(options = it.options.copy(footerNote = note)) }
  }

  fun setPipelineChoice(choice: PdfPipelineChoice) {
    updateOptionsAndRegenerate { it.copy(pipelineChoice = choice) }
  }

  fun generatePdf() {
    val current = _uiState.value
    val rawBook = current.book ?: return
    val book =
      if (rawBook.author.isBlank() && cachedAuthorProfile.authorName.isNotBlank()) {
        rawBook.copy(author = cachedAuthorProfile.authorName)
      } else {
        rawBook
      }
    val chapters = current.chapters
    val cover = current.coverDesign
    val opts =
      if (current.options.footerNote.isBlank() && cachedAuthorProfile.vaultSignature.isNotBlank()) {
        current.options.copy(footerNote = cachedAuthorProfile.vaultSignature)
      } else {
        current.options
      }

    exportJob?.cancel()
    _uiState.update { it.copy(isExporting = true, errorMessage = null) }

    exportJob =
      viewModelScope.launch {
        val safeTitle =
          book.title
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "manuscript" }
            .take(36)
        val outFile = File(exportsDirectory, "${safeTitle}_${book.id.take(8)}.pdf")

        val paginationConfig =
          PaginationConfig(
            pageSizePreset = opts.pageSizePreset,
            customWidthPt = opts.customWidthPt,
            customHeightPt = opts.customHeightPt,
            margins = opts.margins,
            startEachChapterOnNewPage = opts.startEachChapterOnNewPage,
            showPageNumbers = opts.showPageNumbers,
            showRunningHeader = opts.showRunningHeader,
            fontScaleOverride = opts.fontScale,
            fontIdOverride = opts.fontIdOverride,
          )
        val paginatedSnapshot =
          fallbackPaginationEngine.paginateBook(
            book = book,
            chapters = chapters,
            config = paginationConfig,
          )

        when (
          val result =
            manuscriptEngine.exportToPdf(
              book = book,
              chapters = chapters,
              coverDesign = cover,
              options = opts,
              outputFile = outFile,
            )
        ) {
          is AppResult.Success -> {
            val artifact = result.data
            val verifiedPages = rendererHelper.inspectPageCount(outFile)
            val safeIdx = _uiState.value.previewPageIndex.coerceIn(0, (artifact.totalPdfPages - 1).coerceAtLeast(0))
            val preview = rendererHelper.renderPage(outFile, safeIdx)
            _uiState.update { state ->
              state.copy(
                artifact = artifact,
                previewPaginatedDocument = paginatedSnapshot,
                previewPageIndex = safeIdx,
                previewBitmap = preview?.bitmap,
                pdfRendererVerifiedPages = verifiedPages,
                isLoading = false,
                isExporting = false,
              )
            }
          }
          is AppResult.Error -> {
            _uiState.update { state ->
              state.copy(
                previewPaginatedDocument = paginatedSnapshot,
                isLoading = false,
                isExporting = false,
                errorMessage = result.message,
              )
            }
          }
        }
      }
  }

  fun selectPreviewPage(pageIndex: Int) {
    val total = _uiState.value.totalPreviewPages.coerceAtLeast(1)
    val clamped = pageIndex.coerceIn(0, total - 1)
    _uiState.update { it.copy(previewPageIndex = clamped) }

    val filePath = _uiState.value.artifact?.filePath ?: return
    viewModelScope.launch {
      val rendered = rendererHelper.renderPage(File(filePath), clamped)
      if (rendered != null) {
        _uiState.update { it.copy(previewBitmap = rendered.bitmap) }
      }
    }
  }

  fun runPrototypeBenchmark() {
    val state = _uiState.value
    _uiState.update { it.copy(isRunningPrototypes = true) }
    viewModelScope.launch {
      val scratchDir = File(exportsDirectory, "prototypes")
      val benchmarks =
        prototypeComparator.runComparison(
          book = state.book,
          chapters = state.chapters,
          coverDesign = state.coverDesign,
          options = state.options,
          scratchDir = scratchDir,
        )
      _uiState.update {
        it.copy(
          prototypeBenchmarks = benchmarks,
          isRunningPrototypes = false,
          statusMessage = "Prototype B comparison completed (${benchmarks.size} engines)",
        )
      }
    }
  }

  fun savePdfToSafUri(contentResolver: ContentResolver, destinationUri: Uri) {
    val artifact = _uiState.value.artifact
    if (artifact == null) {
      _uiState.update { it.copy(errorMessage = "Generate PDF first before saving") }
      return
    }
    val sourceFile = File(artifact.filePath)
    if (!sourceFile.exists()) {
      _uiState.update { it.copy(errorMessage = "Export file not found; please regenerate") }
      return
    }

    viewModelScope.launch {
      val result =
        withContext(ioDispatcher) {
          runCatching {
            contentResolver.openOutputStream(destinationUri)?.use { out ->
              FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            } ?: error("Unable to open destination URI")
          }
        }
      result.fold(
        onSuccess = {
          _uiState.update {
            it.copy(statusMessage = "Saved ${artifact.fileName} to selected device folder")
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(errorMessage = err.message ?: "Failed saving PDF to selected folder")
          }
        },
      )
    }
  }

  fun getShareablePdfFile(): File? {
    val path = _uiState.value.artifact?.filePath ?: return null
    val file = File(path)
    return if (file.exists() && file.length() > 0L) file else null
  }

  fun notifyStatus(message: String) {
    _uiState.update { it.copy(statusMessage = message) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  private fun updateOptionsAndRegenerate(transform: (PdfExportOptions) -> PdfExportOptions) {
    _uiState.update { it.copy(options = transform(it.options)) }
    if (_uiState.value.book != null) {
      generatePdf()
    }
  }

  private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

  companion object {
    fun factory(
      context: Context,
      bookRepository: BookRepository,
      chapterRepository: ChapterRepository,
      coverDesignRepository: CoverDesignRepository,
      exportsDirectory: File,
      vaultFileCrypto: com.inkvault.personal.core.common.ports.VaultFileCryptoPort? = null,
      authorProfileFlow: Flow<AuthorProfile>? = null,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return PdfExportViewModel(
            context = context,
            bookRepository = bookRepository,
            chapterRepository = chapterRepository,
            coverDesignRepository = coverDesignRepository,
            exportsDirectory = exportsDirectory,
            vaultFileCrypto = vaultFileCrypto,
            authorProfileFlow = authorProfileFlow,
          ) as T
        }
      }
  }
}
