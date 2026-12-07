package com.inkvault.personal.feature.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.InlineFormatting
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.ports.DisabledCloudSpeechTranscriptionPort
import com.inkvault.personal.core.common.ports.SpeechTranscriptionPort
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CaptureInboxUiState(
  val captures: List<CaptureItem> = emptyList(),
  val activeBooks: List<Book> = emptyList(),
  val moveDialogCapture: CaptureItem? = null,
  val selectedTargetBookId: String? = null,
  val targetChapters: List<Chapter> = emptyList(),
  val selectedTargetChapterId: String? = null, // null -> create new chapter
  val newChapterTitle: String = "",
  val removeFromInboxAfterMove: Boolean = true,
  val cloudSpeechConfigured: Boolean = false,
  val cloudSpeechProviderLabel: String = "Offline Only (Cloud STT Disabled)",
  val statusMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureInboxViewModel(
  private val captureRepository: CaptureRepository,
  private val bookRepository: BookRepository,
  private val chapterRepository: ChapterRepository,
  val audioDirectory: File,
  private val cloudSpeechPort: SpeechTranscriptionPort = DisabledCloudSpeechTranscriptionPort(),
  private val vaultFileCrypto: com.inkvault.personal.core.common.ports.VaultFileCryptoPort? = null,
) : ViewModel() {

  private val moveDialogCaptureFlow = MutableStateFlow<CaptureItem?>(null)
  private val selectedTargetBookIdFlow = MutableStateFlow<String?>(null)
  private val selectedTargetChapterIdFlow = MutableStateFlow<String?>(null)
  private val newChapterTitleFlow = MutableStateFlow("")
  private val removeAfterMoveFlow = MutableStateFlow(true)
  private val statusMessageFlow = MutableStateFlow<String?>(null)

  private val activeBooksFlow =
    bookRepository.observeBooks(includeDeleted = false).map { books ->
      books.filter { it.status != BookStatus.DELETED }.sortedByDescending { it.updatedAtMillis }
    }

  private val targetChaptersFlow =
    selectedTargetBookIdFlow.flatMapLatest { bookId ->
      if (bookId.isNullOrBlank()) flowOf(emptyList())
      else chapterRepository.observeChaptersForBook(bookId)
    }

  private val moveModalStateFlow =
    combine(
      moveDialogCaptureFlow,
      selectedTargetBookIdFlow,
      targetChaptersFlow,
      selectedTargetChapterIdFlow,
      newChapterTitleFlow,
    ) { capture, bookId, chapters, chapterId, newTitle ->
      MoveModalState(capture, bookId, chapters, chapterId, newTitle)
    }

  val uiState: StateFlow<CaptureInboxUiState> =
    combine(
        captureRepository.observeCaptures(),
        activeBooksFlow,
        moveModalStateFlow,
        removeAfterMoveFlow,
        statusMessageFlow,
      ) { captures, books, modal, removeAfterMove, status ->
        CaptureInboxUiState(
          captures = captures,
          activeBooks = books,
          moveDialogCapture = modal.capture,
          selectedTargetBookId = modal.bookId,
          targetChapters = modal.chapters,
          selectedTargetChapterId = modal.chapterId,
          newChapterTitle = modal.newChapterTitle,
          removeFromInboxAfterMove = removeAfterMove,
          cloudSpeechConfigured = cloudSpeechPort.isConfigured,
          cloudSpeechProviderLabel = cloudSpeechPort.providerName,
          statusMessage = status,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CaptureInboxUiState(),
      )

  fun addCapture(
    title: String,
    body: String,
    kind: CaptureKind,
    audioPath: String? = null,
    audioDurationMillis: Long = 0L,
    isVoiceTranscribed: Boolean = kind == CaptureKind.VOICE_TO_TEXT,
  ) {
    val cleanBody = body.trim()
    val cleanTitle = title.trim()
    if (cleanBody.isEmpty() && audioPath.isNullOrBlank()) return
    val now = System.currentTimeMillis()
    val resolvedBody =
      if (cleanBody.isNotEmpty()) cleanBody
      else "Private audio memo (${formatDurationSeconds(audioDurationMillis)})"
    viewModelScope.launch {
      captureRepository.upsertCapture(
        CaptureItem(
          id = UUID.randomUUID().toString(),
          title = cleanTitle,
          body = resolvedBody,
          kind = kind,
          audioPath = audioPath,
          audioDurationMillis = audioDurationMillis,
          isVoiceTranscribed = isVoiceTranscribed,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      statusMessageFlow.value =
        when (kind) {
          CaptureKind.CLIPBOARD -> "Saved clipboard note to Inbox."
          CaptureKind.VOICE_TO_TEXT -> "Saved voice note to Inbox."
          CaptureKind.AUDIO -> "Saved private audio recording to Inbox."
          CaptureKind.TEXT -> "Saved quick capture to Inbox."
        }
    }
  }

  fun addClipboardCapture(rawClipboardText: String) {
    val clean = rawClipboardText.trim()
    if (clean.isEmpty()) {
      statusMessageFlow.value = "Clipboard is empty."
      return
    }
    addCapture(
      title = "Clipboard Clip",
      body = clean,
      kind = CaptureKind.CLIPBOARD,
    )
  }

  fun deleteCapture(item: CaptureItem) {
    viewModelScope.launch {
      captureRepository.deleteCapture(item.id)
      val path = item.audioPath
      if (!path.isNullOrBlank()) {
        runCatching {
          val canonicalRoot = audioDirectory.canonicalPath
          val file = File(path)
          if (file.exists() && file.canonicalPath.startsWith(canonicalRoot + File.separator)) {
            if (vaultFileCrypto != null) {
              vaultFileCrypto.secureWipeFile(file)
            } else {
              file.delete()
            }
          }
        }
      }
      statusMessageFlow.value = "Removed capture from Inbox."
    }
  }

  fun openMoveToBookDialog(capture: CaptureItem) {
    moveDialogCaptureFlow.value = capture
    val defaultBookId = uiState.value.activeBooks.firstOrNull()?.id
    selectedTargetBookIdFlow.value = defaultBookId
    selectedTargetChapterIdFlow.value = null
    newChapterTitleFlow.value =
      capture.title.ifBlank { "Captured Note" }
  }

  fun selectTargetBook(bookId: String) {
    selectedTargetBookIdFlow.value = bookId
    selectedTargetChapterIdFlow.value = null
  }

  fun selectTargetChapter(chapterId: String?) {
    selectedTargetChapterIdFlow.value = chapterId
  }

  fun setNewChapterTitle(title: String) {
    newChapterTitleFlow.value = title
  }

  fun setRemoveAfterMove(remove: Boolean) {
    removeAfterMoveFlow.value = remove
  }

  fun dismissMoveToBookDialog() {
    moveDialogCaptureFlow.value = null
  }

  fun confirmMoveToBook(onMovedToChapter: (bookId: String, chapterId: String) -> Unit = { _, _ -> }) {
    val capture = moveDialogCaptureFlow.value ?: return
    val requestedBookId = selectedTargetBookIdFlow.value
    val existingChapterId = selectedTargetChapterIdFlow.value
    val requestedChapterTitle = newChapterTitleFlow.value
    val removeAfterMove = removeAfterMoveFlow.value
    val existingChaptersCount = uiState.value.targetChapters.size

    viewModelScope.launch {
      val cachedBooks = uiState.value.activeBooks.ifEmpty {
        bookRepository.observeBooks(includeDeleted = false).first().filter {
          it.status != BookStatus.DELETED
        }
      }
      val resolvedBookId = requestedBookId ?: cachedBooks.firstOrNull()?.id ?: return@launch
      val targetBook = cachedBooks.firstOrNull { it.id == resolvedBookId } ?: return@launch
      val now = System.currentTimeMillis()
      val newBlocks = buildBlocksForCapture(capture)
      val resolvedChapterId: String

      if (existingChapterId != null) {
        val existing = chapterRepository.getChapterById(existingChapterId)
        if (existing != null) {
          val doc =
            RichDocumentCodec.decodeFromTipTapJson(
              rawJson = existing.contentJson,
              fallbackScript = targetBook.primaryScript,
              fallbackFontId = targetBook.defaultFontId,
            )
          val updatedBlocks =
            if (doc.blocks.size == 1 && doc.blocks.first().text.isBlank()) {
              newBlocks
            } else {
              doc.blocks + newBlocks
            }
          val updatedDoc = doc.copy(blocks = updatedBlocks)
          val encoded = RichDocumentCodec.encodeToTipTapJson(updatedDoc)
          chapterRepository.upsertChapter(
            existing.copy(
              contentJson = encoded,
              plainTextPreview = RichDocumentCodec.extractPlainTextPreview(updatedDoc),
              wordCount = RichDocumentCodec.countWords(updatedDoc),
              updatedAtMillis = now,
            )
          )
          resolvedChapterId = existing.id
        } else {
          resolvedChapterId =
            createChapterFromCapture(
              targetBook = targetBook,
              orderIndex = existingChaptersCount,
              chapterTitle =
                requestedChapterTitle.trim().ifBlank { capture.title.ifBlank { "Captured Note" } },
              blocks = newBlocks,
              nowMillis = now,
            )
        }
      } else {
        resolvedChapterId =
          createChapterFromCapture(
            targetBook = targetBook,
            orderIndex = existingChaptersCount,
            chapterTitle =
              requestedChapterTitle.trim().ifBlank { capture.title.ifBlank { "Captured Note" } },
            blocks = newBlocks,
            nowMillis = now,
          )
      }

      val updatedPageEstimate =
        (targetBook.pageCountEstimate + 1).coerceAtLeast(1)
      bookRepository.updatePageCountEstimate(targetBook.id, updatedPageEstimate)

      if (removeAfterMove) {
        captureRepository.deleteCapture(capture.id)
      } else {
        captureRepository.markMovedToChapter(capture.id, targetBook.id, resolvedChapterId)
      }

      moveDialogCaptureFlow.value = null
      statusMessageFlow.value = "Moved capture into ${targetBook.title}."
      onMovedToChapter(targetBook.id, resolvedChapterId)
    }
  }

  private suspend fun createChapterFromCapture(
    targetBook: Book,
    orderIndex: Int,
    chapterTitle: String,
    blocks: List<DocumentBlockNode>,
    nowMillis: Long,
  ): String {
    val newId = UUID.randomUUID().toString()
    val empty = RichDocumentCodec.createEmpty(targetBook.primaryScript, targetBook.defaultFontId)
    val doc: RichDocument = empty.copy(blocks = blocks)
    val encoded = RichDocumentCodec.encodeToTipTapJson(doc)
    chapterRepository.upsertChapter(
      Chapter(
        id = newId,
        bookId = targetBook.id,
        title = chapterTitle,
        orderIndex = orderIndex,
        contentJson = encoded,
        plainTextPreview = RichDocumentCodec.extractPlainTextPreview(doc),
        wordCount = RichDocumentCodec.countWords(doc),
        scriptDirection = targetBook.primaryScript,
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
      )
    )
    return newId
  }

  private fun buildBlocksForCapture(capture: CaptureItem): List<DocumentBlockNode> {
    val blocks = mutableListOf<DocumentBlockNode>()
    if (capture.title.isNotBlank()) {
      blocks +=
        DocumentBlockNode(
          id = UUID.randomUUID().toString(),
          type = DocumentBlockType.HEADING,
          headingLevel = 3,
          text = capture.title,
          direction = ParagraphDirection.AUTO,
        )
    }
    if (capture.body.isNotBlank()) {
      blocks +=
        DocumentBlockNode(
          id = UUID.randomUUID().toString(),
          type = DocumentBlockType.PARAGRAPH,
          text = capture.body,
          direction = ParagraphDirection.AUTO,
        )
    }
    if (!capture.audioPath.isNullOrBlank()) {
      val fileName = File(capture.audioPath!!).name
      val durationLabel = formatDurationSeconds(capture.audioDurationMillis)
      blocks +=
        DocumentBlockNode(
          id = UUID.randomUUID().toString(),
          type = DocumentBlockType.BLOCKQUOTE,
          text = "Private Audio Attachment: $fileName ($durationLabel)",
          direction = ParagraphDirection.LTR,
          formatting = InlineFormatting(italic = true),
        )
    }
    return blocks
  }

  fun clearStatusMessage() {
    statusMessageFlow.value = null
  }

  private data class MoveModalState(
    val capture: CaptureItem?,
    val bookId: String?,
    val chapters: List<Chapter>,
    val chapterId: String?,
    val newChapterTitle: String,
  )

  companion object {
    fun factory(
      captureRepository: CaptureRepository,
      bookRepository: BookRepository,
      chapterRepository: ChapterRepository,
      audioDirectory: File,
      cloudSpeechPort: SpeechTranscriptionPort = DisabledCloudSpeechTranscriptionPort(),
      vaultFileCrypto: com.inkvault.personal.core.common.ports.VaultFileCryptoPort? = null,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return CaptureInboxViewModel(
            captureRepository = captureRepository,
            bookRepository = bookRepository,
            chapterRepository = chapterRepository,
            audioDirectory = audioDirectory,
            cloudSpeechPort = cloudSpeechPort,
            vaultFileCrypto = vaultFileCrypto,
          )
            as T
        }
      }
  }
}
