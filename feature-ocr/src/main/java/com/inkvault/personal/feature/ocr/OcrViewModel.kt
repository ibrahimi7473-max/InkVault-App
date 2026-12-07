package com.inkvault.personal.feature.ocr

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentPreferences
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.ports.DiagnosticsSink
import com.inkvault.personal.core.common.ports.NoOpDiagnosticsSink
import com.inkvault.personal.core.common.ports.OcrEnginePort
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.result.AppResult
import java.io.File
import java.util.UUID
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OcrUiState(
  val engineName: String = "ML Kit On-Device OCR",
  val isOfflineCapable: Boolean = true,
  val pages: List<OcrPageItem> = emptyList(),
  val selectedPageIndex: Int = 0,
  val scriptHint: OcrScriptHint = OcrScriptHint.AUTO,
  val combinedEditorText: String = "",
  val destination: OcrExportDestination = OcrExportDestination.NEW_BOOK,
  val availableBooks: List<Book> = emptyList(),
  val targetBookId: String? = null,
  val bookTitleInput: String = "Scanned Manuscript",
  val chapterTitleInput: String = "Scanned Chapter",
  val defaultAuthorName: String = "",
  val isLoadingSource: Boolean = false,
  val isRunningOcr: Boolean = false,
  val isSaving: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val completedBookId: String? = null,
  val completedChapterId: String? = null,
) {
  val selectedPage: OcrPageItem?
    get() = pages.getOrNull(selectedPageIndex)
}

class OcrViewModel(
  private val appContext: Context,
  private val ocrEnginePort: OcrEnginePort,
  private val bookRepository: BookRepository,
  private val chapterRepository: ChapterRepository,
  private val captureRepository: CaptureRepository,
  private val diagnosticsSink: DiagnosticsSink = NoOpDiagnosticsSink(),
  defaultAuthorName: String = "",
) : ViewModel() {

  private val _uiState =
    MutableStateFlow(
      OcrUiState(
        engineName = ocrEnginePort.engineName,
        isOfflineCapable = ocrEnginePort.isOfflineCapable,
        defaultAuthorName = defaultAuthorName,
      )
    )
  val uiState: StateFlow<OcrUiState> = _uiState.asStateFlow()

  private var pendingCameraFile: File? = null
  private var loadedInitialPdfUri: String? = null

  init {
    viewModelScope.launch {
      bookRepository.observeBooks().collectLatest { books ->
        val active = books.filterNot { it.status == BookStatus.DELETED }
        _uiState.update { state ->
          val nextTarget =
            state.targetBookId?.takeIf { id -> active.any { it.id == id } } ?: active.firstOrNull()?.id
          state.copy(availableBooks = active, targetBookId = nextTarget)
        }
      }
    }
  }

  fun updateDefaultAuthor(author: String) {
    _uiState.update { it.copy(defaultAuthorName = author) }
  }

  fun consumeInitialPdfUri(uriString: String?) {
    if (uriString.isNullOrBlank() || uriString == loadedInitialPdfUri) return
    loadedInitialPdfUri = uriString
    onPdfUriSelected(Uri.parse(uriString))
  }

  fun prepareCameraCaptureUri(): Uri {
    val (uri, file) = OcrImagePreprocessor.createTempCameraScanUri(appContext)
    pendingCameraFile = file
    return uri
  }

  fun onCameraCaptureCompleted(success: Boolean) {
    val file = pendingCameraFile
    pendingCameraFile = null
    if (!success || file == null || !file.exists()) {
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingSource = true, errorMessage = null) }
      val result =
        runCatching {
          withContext(Dispatchers.IO) {
            val raw = file.readBytes()
            file.delete()
            OcrImagePreprocessor.downscaleIfNeeded(raw)
          }
        }
      result.fold(
        onSuccess = { bytes ->
          appendPages(
            listOf(
              OcrPageItem(
                label = "Camera Page ${_uiState.value.pages.size + 1}",
                sourceType = "Camera",
                rawImageBytes = bytes,
              )
            )
          )
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(isLoadingSource = false, errorMessage = t.message ?: "Failed reading camera scan.")
          }
        },
      )
    }
  }

  fun onGalleryImagesSelected(uris: List<Uri>) {
    if (uris.isEmpty()) return
    _uiState.update { it.copy(isLoadingSource = true, errorMessage = null, statusMessage = null) }
    viewModelScope.launch {
      val res =
        runCatching {
          withContext(Dispatchers.IO) {
            val baseIndex = _uiState.value.pages.size
            uris.mapIndexed { idx, uri ->
              val bytes = OcrImagePreprocessor.loadImageBytesFromUri(appContext, uri)
              OcrPageItem(
                label = "Page ${baseIndex + idx + 1}",
                sourceType = "Photo",
                rawImageBytes = bytes,
              )
            }
          }
        }
      res.fold(
        onSuccess = { newPages ->
          diagnosticsSink.recordEvent(
            category = "OCR",
            summary = "Loaded ${newPages.size} image page(s) into OCR Studio",
          )
          appendPages(newPages)
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(
              isLoadingSource = false,
              errorMessage = t.message ?: "Unable to load selected images.",
            )
          }
        },
      )
    }
  }

  fun onPdfUriSelected(uri: Uri?) {
    if (uri == null) return
    _uiState.update { it.copy(isLoadingSource = true, errorMessage = null, statusMessage = null) }
    viewModelScope.launch {
      val started = System.currentTimeMillis()
      val res =
        runCatching {
          withContext(Dispatchers.IO) { OcrImagePreprocessor.renderPdfPages(appContext, uri) }
        }
      res.fold(
        onSuccess = { newPages ->
          if (newPages.isEmpty()) {
            _uiState.update {
              it.copy(isLoadingSource = false, errorMessage = "Selected PDF contains no renderable pages.")
            }
          } else {
            diagnosticsSink.recordEvent(
              category = "OCR",
              summary = "Rasterized ${newPages.size} PDF page(s) for OCR",
              durationMs = System.currentTimeMillis() - started,
            )
            appendPages(newPages)
          }
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(
              isLoadingSource = false,
              errorMessage = t.message ?: "Unable to render PDF pages.",
            )
          }
        },
      )
    }
  }

  /**
   * Direct helper useful for automated tests or share intents supplying raw image bytes.
   */
  fun addRawScanPage(label: String, imageBytes: ByteArray, sourceType: String = "Scan") {
    appendPages(
      listOf(
        OcrPageItem(
          label = label,
          sourceType = sourceType,
          rawImageBytes = imageBytes,
        )
      )
    )
  }

  private fun appendPages(newPages: List<OcrPageItem>) {
    _uiState.update { state ->
      val combined = state.pages + newPages
      val nextIdx = if (state.pages.isEmpty()) 0 else state.pages.size
      state.copy(
        pages = combined,
        selectedPageIndex = nextIdx.coerceIn(0, maxOf(0, combined.lastIndex)),
        isLoadingSource = false,
        completedBookId = null,
        completedChapterId = null,
      )
    }
  }

  fun selectPage(index: Int) {
    _uiState.update { state ->
      if (index in state.pages.indices) state.copy(selectedPageIndex = index) else state
    }
  }

  fun removeSelectedPage() {
    _uiState.update { state ->
      if (state.pages.isEmpty()) return@update state
      val mutable = state.pages.toMutableList()
      mutable.removeAt(state.selectedPageIndex)
      val nextIdx = state.selectedPageIndex.coerceIn(0, maxOf(0, mutable.lastIndex))
      state.copy(
        pages = mutable,
        selectedPageIndex = nextIdx,
        combinedEditorText = rebuildCombinedText(mutable),
      )
    }
  }

  fun rotateSelectedPageClockwise() {
    _uiState.update { state ->
      val page = state.selectedPage ?: return@update state
      val updated =
        state.pages.mapIndexed { idx, item ->
          if (idx == state.selectedPageIndex) {
            item.copy(rotationDegrees = (item.rotationDegrees + 90) % 360)
          } else item
        }
      state.copy(pages = updated)
    }
  }

  fun toggleHighContrastForSelectedPage() {
    _uiState.update { state ->
      val updated =
        state.pages.mapIndexed { idx, item ->
          if (idx == state.selectedPageIndex) {
            item.copy(highContrast = !item.highContrast)
          } else item
        }
      state.copy(pages = updated)
    }
  }

  fun selectScriptHint(hint: OcrScriptHint) {
    _uiState.update { it.copy(scriptHint = hint) }
  }

  fun runOcrOnSelectedPage() {
    val idx = _uiState.value.selectedPageIndex
    runOcrForIndices(listOf(idx))
  }

  fun runOcrOnAllPages() {
    val indices = _uiState.value.pages.indices.toList()
    if (indices.isEmpty()) return
    runOcrForIndices(indices)
  }

  private fun runOcrForIndices(indices: List<Int>) {
    val state = _uiState.value
    if (indices.isEmpty() || state.isRunningOcr) return
    val hintTag = state.scriptHint.hintTag

    _uiState.update { current ->
      val marked =
        current.pages.mapIndexed { idx, page ->
          if (idx in indices) page.copy(isProcessing = true, errorMessage = null) else page
        }
      current.copy(pages = marked, isRunningOcr = true, errorMessage = null, statusMessage = null)
    }

    viewModelScope.launch {
      val started = System.currentTimeMillis()
      val updatedPages = _uiState.value.pages.toMutableList()
      var firstError: String? = null

      for (idx in indices) {
        val page = updatedPages.getOrNull(idx) ?: continue
        val processedBytes =
          withContext(Dispatchers.IO) {
            OcrImagePreprocessor.preprocessForOcr(
              rawBytes = page.rawImageBytes,
              rotationDegrees = page.rotationDegrees,
              highContrast = page.highContrast,
            )
          }
        when (val res = ocrEnginePort.extractText(processedBytes, hintTag)) {
          is AppResult.Success -> {
            updatedPages[idx] =
              page.copy(
                extractedText = res.data,
                isProcessing = false,
                isRecognized = true,
                errorMessage = if (res.data.isBlank()) "No readable text detected on ${page.label}." else null,
              )
          }
          is AppResult.Error -> {
            if (firstError == null) firstError = res.message
            updatedPages[idx] =
              page.copy(
                isProcessing = false,
                isRecognized = false,
                errorMessage = res.message,
              )
          }
        }
      }

      val combined = rebuildCombinedText(updatedPages)
      diagnosticsSink.recordEvent(
        category = "OCR",
        summary = "Recognized ${indices.size} page(s) (${combined.length} chars)",
        durationMs = System.currentTimeMillis() - started,
      )
      _uiState.update { current ->
        current.copy(
          pages = updatedPages,
          combinedEditorText = combined,
          isRunningOcr = false,
          errorMessage = firstError,
          statusMessage =
            if (firstError == null && combined.isNotBlank()) {
              "Extracted text from ${indices.size} page(s). Review or edit below before saving."
            } else null,
        )
      }
    }
  }

  private fun rebuildCombinedText(pages: List<OcrPageItem>): String {
    val nonBlank = pages.mapNotNull { page -> page.extractedText.trim().takeIf { it.isNotEmpty() } }
    return nonBlank.joinToString(separator = "\n\n")
  }

  fun updateCombinedEditorText(text: String) {
    _uiState.update { it.copy(combinedEditorText = text) }
  }

  fun selectDestination(destination: OcrExportDestination) {
    _uiState.update { it.copy(destination = destination) }
  }

  fun selectTargetBook(bookId: String) {
    _uiState.update { it.copy(targetBookId = bookId) }
  }

  fun updateBookTitle(title: String) {
    _uiState.update { it.copy(bookTitleInput = title) }
  }

  fun updateChapterTitle(title: String) {
    _uiState.update { it.copy(chapterTitleInput = title) }
  }

  fun saveExtractedText(onCompleted: (bookId: String?, chapterId: String?) -> Unit = { _, _ -> }) {
    val state = _uiState.value
    val bodyText = state.combinedEditorText.trim()
    if (bodyText.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Run OCR or enter text before saving.") }
      return
    }
    if (state.destination == OcrExportDestination.APPEND_TO_BOOK && state.targetBookId == null) {
      _uiState.update { it.copy(errorMessage = "Select a book to append this chapter to.") }
      return
    }

    _uiState.update { it.copy(isSaving = true, errorMessage = null, statusMessage = null) }
    viewModelScope.launch {
      val started = System.currentTimeMillis()
      val outcome =
        runCatching {
          withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val script = OcrImagePreprocessor.detectScript(bodyText)
            val blocks = OcrImagePreprocessor.textToRichBlocks(bodyText, script)
            val wordCount = bodyText.split(Regex("\\s+")).count { it.isNotBlank() }

            when (state.destination) {
              OcrExportDestination.CAPTURE_INBOX -> {
                captureRepository.upsertCapture(
                  CaptureItem(
                    id = UUID.randomUUID().toString(),
                    title = state.chapterTitleInput.ifBlank { "OCR Scan" }.trim(),
                    body = bodyText,
                    kind = CaptureKind.TEXT,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                  )
                )
                null to null
              }

              OcrExportDestination.NEW_BOOK -> {
                val fontId =
                  if (script == ScriptDirection.URDU_RTL || script == ScriptDirection.MIXED)
                    "noto_nastaliq_urdu"
                  else "inter"
                val bookId = UUID.randomUUID().toString()
                val chapterId = UUID.randomUUID().toString()
                val pageEst = maxOf(1, ceil(wordCount / 220.0).toInt())

                bookRepository.upsertBook(
                  Book(
                    id = bookId,
                    title = state.bookTitleInput.ifBlank { "Scanned Manuscript" }.trim(),
                    subtitle = "Digitized via Page OCR Studio",
                    author = state.defaultAuthorName,
                    primaryScript = script,
                    defaultFontId = fontId,
                    pageCountEstimate = pageEst,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                  )
                )
                val doc =
                  RichDocument(
                    preferences =
                      DocumentPreferences(
                        fontId = fontId,
                        defaultDirection =
                          if (script == ScriptDirection.URDU_RTL) ParagraphDirection.RTL
                          else ParagraphDirection.LTR,
                      ),
                    blocks = blocks,
                  )
                val json = RichDocumentCodec.encodeToTipTapJson(doc)
                chapterRepository.upsertChapter(
                  Chapter(
                    id = chapterId,
                    bookId = bookId,
                    title = state.chapterTitleInput.ifBlank { "Chapter 1" }.trim(),
                    orderIndex = 0,
                    contentJson = json,
                    plainTextPreview = RichDocumentCodec.extractPlainTextPreview(doc),
                    wordCount = wordCount,
                    scriptDirection = script,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                  )
                )
                bookId to chapterId
              }

              OcrExportDestination.APPEND_TO_BOOK -> {
                val targetBook =
                  bookRepository.observeBookById(state.targetBookId!!).first()
                    ?: error("Selected book no longer exists.")
                val existing = chapterRepository.observeChaptersForBook(targetBook.id).first()
                val chapterId = UUID.randomUUID().toString()
                val fontId = targetBook.defaultFontId
                val doc =
                  RichDocument(
                    preferences =
                      DocumentPreferences(
                        fontId = fontId,
                        defaultDirection =
                          if (script == ScriptDirection.URDU_RTL) ParagraphDirection.RTL
                          else ParagraphDirection.LTR,
                      ),
                    blocks = blocks,
                  )
                chapterRepository.upsertChapter(
                  Chapter(
                    id = chapterId,
                    bookId = targetBook.id,
                    title = state.chapterTitleInput.ifBlank { "Scanned Chapter ${existing.size + 1}" }.trim(),
                    orderIndex = existing.size,
                    contentJson = RichDocumentCodec.encodeToTipTapJson(doc),
                    plainTextPreview = RichDocumentCodec.extractPlainTextPreview(doc),
                    wordCount = wordCount,
                    scriptDirection = script,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                  )
                )
                val allWords = existing.sumOf { it.wordCount } + wordCount
                bookRepository.updatePageCountEstimate(
                  targetBook.id,
                  maxOf(1, ceil(allWords / 220.0).toInt()),
                )
                targetBook.id to chapterId
              }
            }
          }
        }

      outcome.fold(
        onSuccess = { (bookId, chapterId) ->
          diagnosticsSink.recordEvent(
            category = "OCR",
            summary = "Saved OCR output to ${state.destination.name}",
            durationMs = System.currentTimeMillis() - started,
          )
          _uiState.update {
            it.copy(
              isSaving = false,
              completedBookId = bookId,
              completedChapterId = chapterId,
              statusMessage =
                if (state.destination == OcrExportDestination.CAPTURE_INBOX) {
                  "Saved OCR text into Capture Inbox."
                } else {
                  "Saved OCR chapter into vault."
                },
            )
          }
          onCompleted(bookId, chapterId)
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(isSaving = false, errorMessage = t.message ?: "Failed saving OCR output.")
          }
        },
      )
    }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  companion object {
    fun factory(
      context: Context,
      ocrEnginePort: OcrEnginePort,
      bookRepository: BookRepository,
      chapterRepository: ChapterRepository,
      captureRepository: CaptureRepository,
      diagnosticsSink: DiagnosticsSink = NoOpDiagnosticsSink(),
      defaultAuthorName: String = "",
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return OcrViewModel(
            appContext = context.applicationContext,
            ocrEnginePort = ocrEnginePort,
            bookRepository = bookRepository,
            chapterRepository = chapterRepository,
            captureRepository = captureRepository,
            diagnosticsSink = diagnosticsSink,
            defaultAuthorName = defaultAuthorName,
          )
            as T
        }
      }
  }
}
