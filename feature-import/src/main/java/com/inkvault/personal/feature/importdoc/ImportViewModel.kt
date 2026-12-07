package com.inkvault.personal.feature.importdoc

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentPreferences
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.ports.DiagnosticsSink
import com.inkvault.personal.core.common.ports.NoOpDiagnosticsSink
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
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

data class ImportUiState(
  val availableBooks: List<Book> = emptyList(),
  val defaultAuthorName: String = "",
  val preview: ImportedDocumentPreview? = null,
  val splitMode: ChapterSplitMode = ChapterSplitMode.BY_HEADINGS,
  val destinationMode: ImportDestinationMode = ImportDestinationMode.NEW_BOOK,
  val targetBookId: String? = null,
  val bookTitleInput: String = "",
  val bookAuthorInput: String = "",
  val pasteDialogOpen: Boolean = false,
  val isLoading: Boolean = false,
  val isSaving: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val lastPickedUri: Uri? = null,
  val lastRawTitle: String? = null,
  val lastRawText: String? = null,
  val lastRawFormat: ImportFormat? = null,
  val completedBookId: String? = null,
  val completedChapterId: String? = null,
)

class ImportViewModel(
  private val appContext: Context,
  private val bookRepository: BookRepository,
  private val chapterRepository: ChapterRepository,
  private val diagnosticsSink: DiagnosticsSink = NoOpDiagnosticsSink(),
  defaultAuthorName: String = "",
) : ViewModel() {

  private val _uiState = MutableStateFlow(ImportUiState(defaultAuthorName = defaultAuthorName, bookAuthorInput = defaultAuthorName))
  val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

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
    _uiState.update { state ->
      state.copy(
        defaultAuthorName = author,
        bookAuthorInput = state.bookAuthorInput.ifBlank { author },
      )
    }
  }

  fun onDocumentUriPicked(uri: Uri?) {
    if (uri == null) return
    val split = _uiState.value.splitMode
    _uiState.update {
      it.copy(
        isLoading = true,
        errorMessage = null,
        statusMessage = null,
        lastPickedUri = uri,
        lastRawText = null,
        completedBookId = null,
        completedChapterId = null,
      )
    }
    viewModelScope.launch {
      val started = System.currentTimeMillis()
      val outcome =
        runCatching {
          withContext(Dispatchers.IO) { DocumentImportParser.parseFromUri(appContext, uri, split) }
        }
      outcome.fold(
        onSuccess = { preview ->
          val duration = System.currentTimeMillis() - started
          diagnosticsSink.recordEvent(
            category = "IMPORT",
            summary = "Parsed ${preview.sourceFormat.name} (${preview.chapters.size} ch, ${preview.totalWordCount} words)",
            durationMs = duration,
          )
          _uiState.update { state ->
            state.copy(
              isLoading = false,
              preview = preview,
              bookTitleInput = preview.suggestedTitle,
              bookAuthorInput = state.bookAuthorInput.ifBlank { state.defaultAuthorName },
              errorMessage = null,
            )
          }
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(
              isLoading = false,
              errorMessage = t.message ?: "Unable to parse selected document.",
            )
          }
        },
      )
    }
  }

  fun openPasteDialog() {
    _uiState.update { it.copy(pasteDialogOpen = true, errorMessage = null) }
  }

  fun dismissPasteDialog() {
    _uiState.update { it.copy(pasteDialogOpen = false) }
  }

  fun importRawText(title: String, rawText: String, asMarkdown: Boolean = true) {
    if (rawText.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Enter or paste text to import.") }
      return
    }
    val split = _uiState.value.splitMode
    val fmt = if (asMarkdown) ImportFormat.MARKDOWN else ImportFormat.RAW_TEXT
    val preview =
      DocumentImportParser.parseTextOrMarkdown(
        titleHint = title.ifBlank { "Imported Manuscript" },
        sourceName = if (asMarkdown) "${title.ifBlank { "manuscript" }}.md" else "pasted.txt",
        rawText = rawText,
        format = fmt,
        splitMode = split,
      )
    diagnosticsSink.recordEvent(
      category = "IMPORT",
      summary = "Parsed ${fmt.name} (${preview.chapters.size} ch, ${preview.totalWordCount} words)",
    )
    _uiState.update { state ->
      state.copy(
        pasteDialogOpen = false,
        preview = preview,
        bookTitleInput = preview.suggestedTitle,
        bookAuthorInput = state.bookAuthorInput.ifBlank { state.defaultAuthorName },
        lastPickedUri = null,
        lastRawTitle = title,
        lastRawText = rawText,
        lastRawFormat = fmt,
        errorMessage = null,
        statusMessage = null,
        completedBookId = null,
        completedChapterId = null,
      )
    }
  }

  fun selectSplitMode(mode: ChapterSplitMode) {
    val current = _uiState.value
    if (current.splitMode == mode) return
    _uiState.update { it.copy(splitMode = mode) }
    val uri = current.lastPickedUri
    val rawText = current.lastRawText
    if (uri != null) {
      onDocumentUriPicked(uri)
    } else if (rawText != null) {
      val fmt = current.lastRawFormat ?: ImportFormat.MARKDOWN
      val preview =
        DocumentImportParser.parseTextOrMarkdown(
          titleHint = current.lastRawTitle ?: current.bookTitleInput,
          sourceName = current.preview?.sourceName ?: "manuscript",
          rawText = rawText,
          format = fmt,
          splitMode = mode,
        )
      _uiState.update { it.copy(preview = preview) }
    }
  }

  fun selectDestinationMode(mode: ImportDestinationMode) {
    _uiState.update { it.copy(destinationMode = mode) }
  }

  fun selectTargetBook(bookId: String) {
    _uiState.update { it.copy(targetBookId = bookId) }
  }

  fun updateBookTitle(title: String) {
    _uiState.update { it.copy(bookTitleInput = title) }
  }

  fun updateBookAuthor(author: String) {
    _uiState.update { it.copy(bookAuthorInput = author) }
  }

  fun confirmImport(onCompleted: (bookId: String, firstChapterId: String) -> Unit = { _, _ -> }) {
    val state = _uiState.value
    val preview = state.preview ?: return
    if (state.destinationMode == ImportDestinationMode.NEW_BOOK && state.bookTitleInput.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Enter a book title for the imported manuscript.") }
      return
    }
    if (state.destinationMode == ImportDestinationMode.APPEND_TO_BOOK && state.targetBookId == null) {
      _uiState.update { it.copy(errorMessage = "Select a target book or create a new book.") }
      return
    }

    _uiState.update { it.copy(isSaving = true, errorMessage = null) }
    viewModelScope.launch {
      val started = System.currentTimeMillis()
      val res =
        runCatching {
          withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val targetBook: Book
            val existingChaptersCount: Int

            if (state.destinationMode == ImportDestinationMode.NEW_BOOK) {
              val fontId =
                if (preview.suggestedScript == ScriptDirection.URDU_RTL || preview.suggestedScript == ScriptDirection.MIXED)
                  "noto_nastaliq_urdu"
                else "inter"
              val newBookId = UUID.randomUUID().toString()
              val totalPages = maxOf(1, ceil(preview.totalWordCount / 220.0).toInt())
              targetBook =
                Book(
                  id = newBookId,
                  title = state.bookTitleInput.trim(),
                  subtitle = "Imported from ${preview.sourceFormat.label}",
                  author = state.bookAuthorInput.trim(),
                  primaryScript = preview.suggestedScript,
                  defaultFontId = fontId,
                  pageCountEstimate = totalPages,
                  createdAtMillis = now,
                  updatedAtMillis = now,
                )
              bookRepository.upsertBook(targetBook)
              existingChaptersCount = 0
            } else {
              val existing =
                bookRepository.observeBookById(state.targetBookId!!).first()
                  ?: error("Selected destination book no longer exists.")
              val currentChapters = chapterRepository.observeChaptersForBook(existing.id).first()
              existingChaptersCount = currentChapters.size
              targetBook = existing
            }

            var firstSavedChapterId = ""
            preview.chapters.forEachIndexed { idx, draft ->
              val chapterId = UUID.randomUUID().toString()
              if (firstSavedChapterId.isEmpty()) firstSavedChapterId = chapterId
              val defaultFont =
                if (draft.scriptDirection == ScriptDirection.URDU_RTL || draft.scriptDirection == ScriptDirection.MIXED)
                  "noto_nastaliq_urdu"
                else "inter"
              val docDir =
                when (draft.scriptDirection) {
                  ScriptDirection.URDU_RTL -> ParagraphDirection.RTL
                  ScriptDirection.ENGLISH_LTR,
                  ScriptDirection.ROMAN_URDU_LTR -> ParagraphDirection.LTR
                  ScriptDirection.MIXED -> ParagraphDirection.AUTO
                }
              val doc =
                RichDocument(
                  preferences =
                    DocumentPreferences(
                      fontId = defaultFont,
                      fontSizeSp = if (defaultFont == "noto_nastaliq_urdu") 20f else 17f,
                      lineSpacingMultiplier = if (defaultFont == "noto_nastaliq_urdu") 1.85f else 1.55f,
                      defaultDirection = docDir,
                    ),
                  blocks = draft.blocks,
                )
              val contentJson = RichDocumentCodec.encodeToTipTapJson(doc)
              val previewText =
                RichDocumentCodec.extractPlainTextPreview(doc).ifBlank { draft.previewText }
              chapterRepository.upsertChapter(
                Chapter(
                  id = chapterId,
                  bookId = targetBook.id,
                  title = draft.title,
                  orderIndex = existingChaptersCount + idx,
                  contentJson = contentJson,
                  plainTextPreview = previewText,
                  wordCount = draft.wordCount,
                  scriptDirection = draft.scriptDirection,
                  createdAtMillis = now + idx,
                  updatedAtMillis = now + idx,
                )
              )
            }

            if (state.destinationMode == ImportDestinationMode.APPEND_TO_BOOK) {
              val allChapters = chapterRepository.observeChaptersForBook(targetBook.id).first()
              val totalWords = allChapters.sumOf { it.wordCount }
              bookRepository.updatePageCountEstimate(
                targetBook.id,
                maxOf(1, ceil(totalWords / 220.0).toInt()),
              )
            }

            targetBook.id to firstSavedChapterId
          }
        }

      res.fold(
        onSuccess = { (bookId, firstChId) ->
          val elapsed = System.currentTimeMillis() - started
          diagnosticsSink.recordEvent(
            category = "IMPORT",
            summary = "Saved ${preview.chapters.size} imported chapter(s) (${preview.sourceFormat.name})",
            durationMs = elapsed,
          )
          _uiState.update {
            it.copy(
              isSaving = false,
              statusMessage =
                "Imported ${preview.chapters.size} chapter(s) (${preview.totalWordCount} words) into vault.",
              completedBookId = bookId,
              completedChapterId = firstChId,
            )
          }
          onCompleted(bookId, firstChId)
        },
        onFailure = { t ->
          _uiState.update {
            it.copy(
              isSaving = false,
              errorMessage = t.message ?: "Failed saving imported chapters.",
            )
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
      bookRepository: BookRepository,
      chapterRepository: ChapterRepository,
      diagnosticsSink: DiagnosticsSink = NoOpDiagnosticsSink(),
      defaultAuthorName: String = "",
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return ImportViewModel(
            appContext = context.applicationContext,
            bookRepository = bookRepository,
            chapterRepository = chapterRepository,
            diagnosticsSink = diagnosticsSink,
            defaultAuthorName = defaultAuthorName,
          )
            as T
        }
      }
  }
}
