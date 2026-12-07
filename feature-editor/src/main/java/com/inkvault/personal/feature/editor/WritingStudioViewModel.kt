package com.inkvault.personal.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.DocumentPreferences
import com.inkvault.personal.core.common.model.EditorDraftCheckpoint
import com.inkvault.personal.core.common.model.InlineFormatting
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.TextAlignment
import com.inkvault.personal.core.common.model.VersionSnapshot
import com.inkvault.personal.core.common.model.WritingGoalsConfig
import com.inkvault.personal.core.common.ports.EditorMediaPort
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.EditorDraftRepository
import com.inkvault.personal.core.common.repository.VersionSnapshotRepository
import com.inkvault.personal.core.common.result.AppResult
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EditorSurfaceMode {
  STRUCTURED_CANVAS,
  TIPTAP_WEB,
}

enum class AutosaveStatus {
  IDLE,
  SAVING,
  SAVED,
  RECOVERED_DRAFT,
  ERROR,
}

data class WritingStudioUiState(
  val book: Book? = null,
  val chapters: List<Chapter> = emptyList(),
  val activeChapter: Chapter? = null,
  val document: RichDocument = RichDocumentCodec.createEmpty(),
  val documentJson: String = RichDocumentCodec.encodeToTipTapJson(RichDocumentCodec.createEmpty()),
  val selectedBlockId: String? = null,
  val snapshots: List<VersionSnapshot> = emptyList(),
  val surfaceMode: EditorSurfaceMode = EditorSurfaceMode.STRUCTURED_CANVAS,
  val wordCount: Int = 0,
  val bookWordCount: Int = 0,
  val pageEstimate: Int = 1,
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val autosaveStatus: AutosaveStatus = AutosaveStatus.IDLE,
  val statusMessage: String? = null,
  val recoveredDraftTimestampMillis: Long? = null,
  val isLoading: Boolean = true,
  val dailyWordGoal: Int = 500,
  val todayWordsWritten: Int = 0,
  val focusSprintMinutes: Int = 25,
  val focusRemainingSeconds: Int = 25 * 60,
  val isFocusTimerRunning: Boolean = false,
) {
  val selectedBlock: DocumentBlockNode?
    get() = document.blocks.firstOrNull { it.id == selectedBlockId } ?: document.blocks.firstOrNull()
}

class WritingStudioViewModel(
  private val bookRepository: BookRepository,
  private val chapterRepository: ChapterRepository,
  private val versionSnapshotRepository: VersionSnapshotRepository,
  private val editorDraftRepository: EditorDraftRepository,
  private val editorMediaPort: EditorMediaPort,
  private val clock: () -> Long = System::currentTimeMillis,
  private val writingGoalsFlow: Flow<WritingGoalsConfig>? = null,
  private val onRecordWordsAdded: (suspend (Int) -> Unit)? = null,
  private val onUpdateSprintMinutes: (suspend (Int) -> Unit)? = null,
  private val onCompletedFocusSprint: (suspend (Int) -> Unit)? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(WritingStudioUiState())
  val uiState: StateFlow<WritingStudioUiState> = _uiState.asStateFlow()

  private val undoStack = ArrayDeque<RichDocument>()
  private val redoStack = ArrayDeque<RichDocument>()

  private var loadedBookId: String? = null
  private var currentActiveChapterId: String? = null
  private var requestedInitialChapterId: String? = null
  private var bookObserverJob: Job? = null
  private var chaptersObserverJob: Job? = null
  private var snapshotsObserverJob: Job? = null
  private var autosaveJob: Job? = null
  private var draftWriteJob: Job? = null
  private var focusTimerJob: Job? = null
  private var creatingDefaultChapter = false
  private var lastAutoSnapshotAtMillis = 0L
  private var lastAutoSnapshotWordCount = 0
  private var lastCommittedChapterWords = 0

  init {
    if (writingGoalsFlow != null) {
      viewModelScope.launch {
        writingGoalsFlow.collect { goals ->
          _uiState.update { state ->
            val updatedRemaining =
              if (!state.isFocusTimerRunning &&
                state.focusRemainingSeconds == state.focusSprintMinutes * 60
              ) {
                goals.focusSprintMinutes * 60
              } else {
                state.focusRemainingSeconds
              }
            state.copy(
              dailyWordGoal = goals.dailyWordGoal,
              todayWordsWritten = goals.todayWordsWritten,
              focusSprintMinutes = goals.focusSprintMinutes,
              focusRemainingSeconds = updatedRemaining,
            )
          }
        }
      }
    }
  }

  fun selectFocusSprintMinutes(minutes: Int) {
    val clean = minutes.coerceIn(5, 120)
    focusTimerJob?.cancel()
    _uiState.update {
      it.copy(
        focusSprintMinutes = clean,
        focusRemainingSeconds = clean * 60,
        isFocusTimerRunning = false,
      )
    }
    if (onUpdateSprintMinutes != null) {
      viewModelScope.launch { onUpdateSprintMinutes.invoke(clean) }
    }
  }

  fun startFocusSprint() {
    if (_uiState.value.isFocusTimerRunning) return
    val startingSeconds =
      if (_uiState.value.focusRemainingSeconds <= 0) _uiState.value.focusSprintMinutes * 60
      else _uiState.value.focusRemainingSeconds
    _uiState.update {
      it.copy(isFocusTimerRunning = true, focusRemainingSeconds = startingSeconds)
    }
    focusTimerJob?.cancel()
    focusTimerJob =
      viewModelScope.launch {
        while (_uiState.value.focusRemainingSeconds > 0 && _uiState.value.isFocusTimerRunning) {
          delay(1_000L)
          val next = (_uiState.value.focusRemainingSeconds - 1).coerceAtLeast(0)
          _uiState.update { it.copy(focusRemainingSeconds = next) }
        }
        if (_uiState.value.isFocusTimerRunning && _uiState.value.focusRemainingSeconds <= 0) {
          val finishedMins = _uiState.value.focusSprintMinutes
          _uiState.update {
            it.copy(
              isFocusTimerRunning = false,
              focusRemainingSeconds = finishedMins * 60,
              statusMessage = "Completed ${finishedMins}m writing focus sprint!",
            )
          }
          onCompletedFocusSprint?.invoke(finishedMins)
        }
      }
  }

  fun pauseFocusSprint() {
    focusTimerJob?.cancel()
    _uiState.update { it.copy(isFocusTimerRunning = false) }
  }

  fun resetFocusSprint() {
    focusTimerJob?.cancel()
    _uiState.update {
      it.copy(
        isFocusTimerRunning = false,
        focusRemainingSeconds = it.focusSprintMinutes * 60,
      )
    }
  }

  fun loadBook(bookId: String, initialChapterId: String? = null) {
    if (loadedBookId == bookId && currentActiveChapterId != null) {
      if (initialChapterId != null && initialChapterId != currentActiveChapterId) {
        switchChapter(initialChapterId)
      }
      return
    }
    loadedBookId = bookId
    currentActiveChapterId = null
    requestedInitialChapterId = initialChapterId
    creatingDefaultChapter = false
    undoStack.clear()
    redoStack.clear()
    autosaveJob?.cancel()
    draftWriteJob?.cancel()
    _uiState.update { WritingStudioUiState(isLoading = true) }

    bookObserverJob?.cancel()
    bookObserverJob =
      viewModelScope.launch {
        bookRepository.observeBookById(bookId).collect { book ->
          _uiState.update { state -> state.copy(book = book) }
        }
      }

    chaptersObserverJob?.cancel()
    chaptersObserverJob =
      viewModelScope.launch {
        chapterRepository.observeChaptersForBook(bookId).collect { rawChapters ->
          val chapters = rawChapters.sortedBy { it.orderIndex }
          if (chapters.isEmpty() && !creatingDefaultChapter) {
            creatingDefaultChapter = true
            val book = _uiState.value.book
            val now = clock()
            val starterDoc =
              RichDocumentCodec.createEmpty(
                defaultScript = book?.primaryScript ?: ScriptDirection.MIXED,
                defaultFontId = book?.defaultFontId ?: "noto_nastaliq_urdu",
              )
            val starterJson = RichDocumentCodec.encodeToTipTapJson(starterDoc)
            val newChapter =
              Chapter(
                id = UUID.randomUUID().toString(),
                bookId = bookId,
                title = "Chapter 1",
                orderIndex = 0,
                contentJson = starterJson,
                plainTextPreview = "",
                wordCount = 0,
                scriptDirection = book?.primaryScript ?: ScriptDirection.MIXED,
                createdAtMillis = now,
                updatedAtMillis = now,
              )
            chapterRepository.upsertChapter(newChapter)
            return@collect
          }
          if (chapters.isEmpty()) return@collect

          val targetChapter =
            when {
              currentActiveChapterId != null ->
                chapters.firstOrNull { it.id == currentActiveChapterId } ?: chapters.first()
              requestedInitialChapterId != null ->
                chapters.firstOrNull { it.id == requestedInitialChapterId } ?: chapters.first()
              else -> chapters.first()
            }

          val switched = currentActiveChapterId != targetChapter.id
          _uiState.update { state ->
            val currentBookWords =
              chapters.sumOf { ch ->
                if (ch.id == currentActiveChapterId) state.wordCount else ch.wordCount
              }
            state.copy(
              chapters = chapters,
              activeChapter = if (switched) targetChapter else state.activeChapter ?: targetChapter,
              bookWordCount = currentBookWords,
              isLoading = false,
            )
          }

          if (switched) {
            requestedInitialChapterId = null
            openChapterInternal(targetChapter)
          }
        }
      }
  }

  private suspend fun openChapterInternal(chapter: Chapter) {
    currentActiveChapterId = chapter.id
    undoStack.clear()
    redoStack.clear()
    autosaveJob?.cancel()
    draftWriteJob?.cancel()

    val book = _uiState.value.book
    val draft = editorDraftRepository.getDraftForChapter(chapter.id)
    val shouldRecoverDraft =
      draft != null &&
        draft.updatedAtMillis >= chapter.updatedAtMillis &&
        draft.contentJson != chapter.contentJson

    val effectiveJson = if (shouldRecoverDraft) draft!!.contentJson else chapter.contentJson
    val doc =
      RichDocumentCodec.decodeFromTipTapJson(
        rawJson = effectiveJson,
        fallbackScript = book?.primaryScript ?: chapter.scriptDirection,
        fallbackFontId = book?.defaultFontId ?: "noto_nastaliq_urdu",
      )
    val canonicalJson = RichDocumentCodec.encodeToTipTapJson(doc)
    val words = RichDocumentCodec.countWords(doc)
    val allChapters = _uiState.value.chapters
    val totalBookWords =
      allChapters.sumOf { if (it.id == chapter.id) words else it.wordCount }
    val pageEst = computeBookPageEstimate(doc, allChapters, chapter.id)
    lastAutoSnapshotAtMillis = chapter.updatedAtMillis
    lastAutoSnapshotWordCount = words
    lastCommittedChapterWords = chapter.wordCount

    _uiState.update { state ->
      state.copy(
        activeChapter = chapter,
        document = doc,
        documentJson = canonicalJson,
        selectedBlockId = doc.blocks.firstOrNull()?.id,
        wordCount = words,
        bookWordCount = totalBookWords,
        pageEstimate = pageEst,
        canUndo = false,
        canRedo = false,
        autosaveStatus =
          if (shouldRecoverDraft) AutosaveStatus.RECOVERED_DRAFT else AutosaveStatus.SAVED,
        statusMessage =
          if (shouldRecoverDraft) "Recovered unsaved draft" else null,
        recoveredDraftTimestampMillis =
          if (shouldRecoverDraft) draft?.updatedAtMillis else null,
        isLoading = false,
      )
    }

    observeSnapshotsForChapter(chapter.id)

    if (shouldRecoverDraft) {
      scheduleAutosave()
    }
  }

  private fun observeSnapshotsForChapter(chapterId: String) {
    snapshotsObserverJob?.cancel()
    snapshotsObserverJob =
      viewModelScope.launch {
        versionSnapshotRepository.observeSnapshotsForChapter(chapterId).collect { list ->
          _uiState.update { it.copy(snapshots = list) }
        }
      }
  }

  fun setSurfaceMode(mode: EditorSurfaceMode) {
    _uiState.update { it.copy(surfaceMode = mode) }
  }

  fun onWebViewRendererFallback() {
    _uiState.update {
      it.copy(
        surfaceMode = EditorSurfaceMode.STRUCTURED_CANVAS,
        statusMessage = "Switched to Structured Canvas after WebView renderer reset",
      )
    }
  }

  fun updateExactPageCount(totalPages: Int) {
    val bookId = _uiState.value.book?.id ?: return
    val normalized = totalPages.coerceAtLeast(1)
    _uiState.update { it.copy(pageEstimate = normalized) }
    viewModelScope.launch {
      bookRepository.updatePageCountEstimate(bookId, normalized)
    }
  }

  fun selectBlock(blockId: String) {
    _uiState.update { it.copy(selectedBlockId = blockId) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun updateBlockText(blockId: String, newText: String) {
    mutateSelectedOrTargetBlock(blockId) { block ->
      if (block.text == newText) block else block.copy(text = newText)
    }
  }

  fun updateImageCaption(blockId: String, caption: String) {
    mutateSelectedOrTargetBlock(blockId) { block ->
      if (block.imageCaption == caption) block else block.copy(imageCaption = caption)
    }
  }

  fun setBlockType(
    blockId: String?,
    type: DocumentBlockType,
    headingLevel: Int = 1,
  ) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(
        type = type,
        headingLevel = if (type == DocumentBlockType.HEADING) headingLevel.coerceIn(1, 4) else block.headingLevel,
      )
    }
  }

  fun toggleBold(blockId: String? = null) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(formatting = block.formatting.copy(bold = !block.formatting.bold))
    }
  }

  fun toggleItalic(blockId: String? = null) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(formatting = block.formatting.copy(italic = !block.formatting.italic))
    }
  }

  fun toggleUnderline(blockId: String? = null) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(formatting = block.formatting.copy(underline = !block.formatting.underline))
    }
  }

  fun setTextColor(blockId: String? = null, colorHex: String?) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(formatting = block.formatting.copy(textColorHex = colorHex))
    }
  }

  fun setHighlightColor(blockId: String? = null, highlightHex: String?) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(formatting = block.formatting.copy(highlightHex = highlightHex))
    }
  }

  fun setLink(blockId: String? = null, url: String?) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(formatting = block.formatting.copy(linkUrl = url?.trim()?.takeIf { it.isNotEmpty() }))
    }
  }

  fun setBlockDirection(blockId: String? = null, direction: ParagraphDirection) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(direction = direction)
    }
  }

  fun setBlockAlignment(blockId: String? = null, alignment: TextAlignment) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(alignment = alignment)
    }
  }

  fun setBlockFont(blockId: String? = null, fontId: String?) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(fontId = fontId)
    }
  }

  fun setBlockFontSize(blockId: String? = null, fontSizeSp: Float?) {
    val targetId = blockId ?: _uiState.value.selectedBlock?.id ?: return
    mutateSelectedOrTargetBlock(targetId) { block ->
      block.copy(fontSizeSp = fontSizeSp)
    }
  }

  fun insertBlockAfter(
    afterBlockId: String? = null,
    type: DocumentBlockType = DocumentBlockType.PARAGRAPH,
    headingLevel: Int = 1,
    initialText: String = "",
  ): String {
    val currentDoc = _uiState.value.document
    val newId = UUID.randomUUID().toString()
    val anchorId = afterBlockId ?: _uiState.value.selectedBlock?.id
    val anchorIdx = currentDoc.blocks.indexOfFirst { it.id == anchorId }
    val newBlock =
      DocumentBlockNode(
        id = newId,
        type = type,
        text = initialText,
        headingLevel = headingLevel.coerceIn(1, 4),
        direction = currentDoc.preferences.defaultDirection,
      )
    val mutable = currentDoc.blocks.toMutableList()
    if (anchorIdx >= 0) {
      mutable.add(anchorIdx + 1, newBlock)
    } else {
      mutable.add(newBlock)
    }
    applyDocumentChange(renumberLists(currentDoc.copy(blocks = mutable)), selectedBlockId = newId)
    return newId
  }

  fun insertPageBreak(afterBlockId: String? = null): String =
    insertBlockAfter(afterBlockId = afterBlockId, type = DocumentBlockType.PAGE_BREAK)

  fun insertPickedImage(
    uriString: String,
    caption: String = "",
    afterBlockId: String? = null,
  ) {
    viewModelScope.launch {
      val name = "att_${clock()}_${UUID.randomUUID().toString().take(6)}"
      when (val result = editorMediaPort.importAttachmentImage(uriString, name)) {
        is AppResult.Success -> {
          val currentDoc = _uiState.value.document
          val newId = UUID.randomUUID().toString()
          val anchorId = afterBlockId ?: _uiState.value.selectedBlock?.id
          val anchorIdx = currentDoc.blocks.indexOfFirst { it.id == anchorId }
          val imageBlock =
            DocumentBlockNode(
              id = newId,
              type = DocumentBlockType.IMAGE,
              imagePath = result.data,
              imageCaption = caption.trim(),
              alignment = TextAlignment.CENTER,
            )
          val mutable = currentDoc.blocks.toMutableList()
          if (anchorIdx >= 0) {
            mutable.add(anchorIdx + 1, imageBlock)
          } else {
            mutable.add(imageBlock)
          }
          // Ensure a writable paragraph follows an image if it was inserted at the end
          if (anchorIdx == currentDoc.blocks.lastIndex || anchorIdx < 0) {
            mutable.add(
              DocumentBlockNode(
                id = UUID.randomUUID().toString(),
                type = DocumentBlockType.PARAGRAPH,
                direction = currentDoc.preferences.defaultDirection,
              )
            )
          }
          applyDocumentChange(renumberLists(currentDoc.copy(blocks = mutable)), selectedBlockId = newId)
        }
        is AppResult.Error -> {
          _uiState.update { it.copy(statusMessage = result.message) }
        }
      }
    }
  }

  fun deleteBlock(blockId: String) {
    val currentDoc = _uiState.value.document
    val idx = currentDoc.blocks.indexOfFirst { it.id == blockId }
    if (idx < 0) return
    val target = currentDoc.blocks[idx]
    val remaining = currentDoc.blocks.filterNot { it.id == blockId }.toMutableList()
    if (remaining.isEmpty()) {
      remaining.add(
        DocumentBlockNode(
          id = UUID.randomUUID().toString(),
          type = DocumentBlockType.PARAGRAPH,
          direction = currentDoc.preferences.defaultDirection,
        )
      )
    }
    val nextSelected = remaining.getOrNull(idx.coerceAtMost(remaining.lastIndex))?.id
    applyDocumentChange(
      renumberLists(currentDoc.copy(blocks = remaining)),
      selectedBlockId = nextSelected,
    )
    if (target.type == DocumentBlockType.IMAGE && !target.imagePath.isNullOrBlank()) {
      viewModelScope.launch { editorMediaPort.deleteAttachmentFile(target.imagePath!!) }
    }
  }

  fun moveBlock(blockId: String, delta: Int) {
    val currentDoc = _uiState.value.document
    val idx = currentDoc.blocks.indexOfFirst { it.id == blockId }
    val targetIdx = idx + delta
    if (idx < 0 || targetIdx !in currentDoc.blocks.indices) return
    val mutable = currentDoc.blocks.toMutableList()
    val moved = mutable.removeAt(idx)
    mutable.add(targetIdx, moved)
    applyDocumentChange(renumberLists(currentDoc.copy(blocks = mutable)), selectedBlockId = blockId)
  }

  fun updateDocumentPreferences(preferences: DocumentPreferences) {
    val currentDoc = _uiState.value.document
    if (currentDoc.preferences == preferences) return
    applyDocumentChange(currentDoc.copy(preferences = preferences))
  }

  fun onExternalTipTapJsonChanged(rawJson: String) {
    val current = _uiState.value
    if (rawJson == current.documentJson) return
    val book = current.book
    val chapter = current.activeChapter
    val decoded =
      RichDocumentCodec.decodeFromTipTapJson(
        rawJson = rawJson,
        fallbackScript = book?.primaryScript ?: chapter?.scriptDirection ?: ScriptDirection.MIXED,
        fallbackFontId = book?.defaultFontId ?: "noto_nastaliq_urdu",
      )
    if (decoded == current.document) return
    applyDocumentChange(renumberLists(decoded), selectedBlockId = current.selectedBlockId ?: decoded.blocks.firstOrNull()?.id)
  }

  fun undo() {
    if (undoStack.isEmpty()) return
    val previous = undoStack.removeLast()
    redoStack.addLast(_uiState.value.document)
    if (redoStack.size > MAX_HISTORY) redoStack.removeFirst()
    applyRestoredHistoryState(previous)
  }

  fun redo() {
    if (redoStack.isEmpty()) return
    val next = redoStack.removeLast()
    undoStack.addLast(_uiState.value.document)
    if (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
    applyRestoredHistoryState(next)
  }

  private fun applyRestoredHistoryState(doc: RichDocument) {
    val state = _uiState.value
    val selected =
      if (doc.blocks.any { it.id == state.selectedBlockId }) state.selectedBlockId
      else doc.blocks.firstOrNull()?.id
    val canonicalJson = RichDocumentCodec.encodeToTipTapJson(doc)
    val words = RichDocumentCodec.countWords(doc)
    val totalBookWords =
      state.chapters.sumOf { if (it.id == state.activeChapter?.id) words else it.wordCount }
    val pageEst = computeBookPageEstimate(doc, state.chapters, state.activeChapter?.id)

    _uiState.update {
      it.copy(
        document = doc,
        documentJson = canonicalJson,
        selectedBlockId = selected,
        wordCount = words,
        bookWordCount = totalBookWords,
        pageEstimate = pageEst,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
        autosaveStatus = AutosaveStatus.SAVING,
      )
    }
    persistDraftImmediately(canonicalJson)
    scheduleAutosave()
  }

  fun saveNow() {
    autosaveJob?.cancel()
    viewModelScope.launch { commitChapterInternal() }
  }

  fun createManualSnapshot(label: String) {
    viewModelScope.launch {
      commitChapterInternal()
      val state = _uiState.value
      val book = state.book ?: return@launch
      val chapter = state.activeChapter ?: return@launch
      val now = clock()
      val cleanLabel = label.trim().ifBlank { "Manual Checkpoint" }
      versionSnapshotRepository.createSnapshot(
        VersionSnapshot(
          id = UUID.randomUUID().toString(),
          bookId = book.id,
          chapterId = chapter.id,
          label = cleanLabel,
          isAutoSnapshot = false,
          snapshotJson = state.documentJson,
          createdAtMillis = now,
        )
      )
      _uiState.update { it.copy(statusMessage = "Saved snapshot: $cleanLabel") }
    }
  }

  fun restoreSnapshot(snapshotId: String) {
    viewModelScope.launch {
      val snapshot = versionSnapshotRepository.getSnapshotById(snapshotId) ?: return@launch
      val state = _uiState.value
      undoStack.addLast(state.document)
      if (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
      redoStack.clear()

      val restoredDoc =
        renumberLists(
          RichDocumentCodec.decodeFromTipTapJson(
            rawJson = snapshot.snapshotJson,
            fallbackScript = state.book?.primaryScript ?: ScriptDirection.MIXED,
            fallbackFontId = state.book?.defaultFontId ?: "noto_nastaliq_urdu",
          )
        )
      val canonicalJson = RichDocumentCodec.encodeToTipTapJson(restoredDoc)
      val words = RichDocumentCodec.countWords(restoredDoc)
      val totalBookWords =
        state.chapters.sumOf { if (it.id == state.activeChapter?.id) words else it.wordCount }
      val pageEst = computeBookPageEstimate(restoredDoc, state.chapters, state.activeChapter?.id)

      _uiState.update {
        it.copy(
          document = restoredDoc,
          documentJson = canonicalJson,
          selectedBlockId = restoredDoc.blocks.firstOrNull()?.id,
          wordCount = words,
          bookWordCount = totalBookWords,
          pageEstimate = pageEst,
          canUndo = undoStack.isNotEmpty(),
          canRedo = false,
          statusMessage = "Restored snapshot: ${snapshot.label}",
        )
      }
      commitChapterInternal()
    }
  }

  fun deleteSnapshot(snapshotId: String) {
    viewModelScope.launch { versionSnapshotRepository.deleteSnapshot(snapshotId) }
  }

  fun replaceMatches(
    query: String,
    replacement: String,
    matchCase: Boolean,
    allChapters: Boolean,
  ) {
    if (query.isEmpty()) return
    viewModelScope.launch {
      val state = _uiState.value
      val book = state.book ?: return@launch
      val activeChapter = state.activeChapter ?: return@launch
      val now = clock()

      if (!allChapters) {
        val (updatedDoc, count) =
          FindAndReplaceEngine.replaceInDocument(state.document, query, replacement, matchCase)
        if (count <= 0) {
          _uiState.update { it.copy(statusMessage = "No matches found for \"$query\"") }
          return@launch
        }
        versionSnapshotRepository.createSnapshot(
          VersionSnapshot(
            id = UUID.randomUUID().toString(),
            bookId = book.id,
            chapterId = activeChapter.id,
            label = "Before Replace: ${query.take(18)}",
            isAutoSnapshot = false,
            snapshotJson = state.documentJson,
            createdAtMillis = now,
          )
        )
        applyDocumentChange(renumberLists(updatedDoc), selectedBlockId = state.selectedBlockId)
        commitChapterInternal()
        _uiState.update {
          it.copy(statusMessage = "Replaced $count occurrence(s) in ${activeChapter.title}")
        }
      } else {
        var totalReplaced = 0
        var updatedChaptersCount = 0
        var activeDocReplacement: RichDocument? = null
        val updatedChapters =
          state.chapters.map { ch ->
            val sourceDoc =
              if (ch.id == activeChapter.id) {
                state.document
              } else {
                RichDocumentCodec.decodeFromTipTapJson(
                  rawJson = ch.contentJson,
                  fallbackScript = book.primaryScript,
                  fallbackFontId = book.defaultFontId,
                )
              }
            val (nextDoc, count) =
              FindAndReplaceEngine.replaceInDocument(sourceDoc, query, replacement, matchCase)
            if (count > 0) {
              totalReplaced += count
              updatedChaptersCount++
              val beforeJson = RichDocumentCodec.encodeToTipTapJson(sourceDoc)
              versionSnapshotRepository.createSnapshot(
                VersionSnapshot(
                  id = UUID.randomUUID().toString(),
                  bookId = book.id,
                  chapterId = ch.id,
                  label = "Before Book Replace: ${query.take(16)}",
                  isAutoSnapshot = false,
                  snapshotJson = beforeJson,
                  createdAtMillis = now,
                )
              )
              if (ch.id == activeChapter.id) {
                activeDocReplacement = nextDoc
              }
              val normalizedNext = renumberLists(nextDoc)
              val nextJson = RichDocumentCodec.encodeToTipTapJson(normalizedNext)
              val updatedCh =
                ch.copy(
                  contentJson = nextJson,
                  plainTextPreview = RichDocumentCodec.extractPlainTextPreview(normalizedNext),
                  wordCount = RichDocumentCodec.countWords(normalizedNext),
                  updatedAtMillis = now,
                )
              chapterRepository.upsertChapter(updatedCh)
              updatedCh
            } else {
              ch
            }
          }

        if (totalReplaced <= 0) {
          _uiState.update { it.copy(statusMessage = "No matches found across manuscript") }
          return@launch
        }

        if (activeDocReplacement != null) {
          applyDocumentChange(
            renumberLists(activeDocReplacement!!),
            selectedBlockId = state.selectedBlockId,
          )
        }
        val currentWords =
          if (activeDocReplacement != null) RichDocumentCodec.countWords(activeDocReplacement!!)
          else state.wordCount
        val totalBookWords =
          updatedChapters.sumOf { if (it.id == activeChapter.id) currentWords else it.wordCount }
        _uiState.update {
          it.copy(
            chapters = updatedChapters,
            bookWordCount = totalBookWords,
            statusMessage =
              "Replaced $totalReplaced occurrence(s) across $updatedChaptersCount chapter(s)",
          )
        }
        commitChapterInternal()
      }
    }
  }

  fun switchChapter(chapterId: String) {
    if (chapterId == currentActiveChapterId) return
    val target = _uiState.value.chapters.firstOrNull { it.id == chapterId } ?: return
    viewModelScope.launch {
      commitChapterInternal()
      openChapterInternal(target)
    }
  }

  fun createChapter(title: String) {
    val book = _uiState.value.book ?: return
    viewModelScope.launch {
      commitChapterInternal()
      val now = clock()
      val existing = _uiState.value.chapters
      val starterDoc =
        RichDocumentCodec.createEmpty(
          defaultScript = book.primaryScript,
          defaultFontId = book.defaultFontId,
        )
      val json = RichDocumentCodec.encodeToTipTapJson(starterDoc)
      val nextIndex = (existing.maxOfOrNull { it.orderIndex } ?: -1) + 1
      val cleanTitle = title.trim().ifBlank { "Chapter ${existing.size + 1}" }
      val newChapter =
        Chapter(
          id = UUID.randomUUID().toString(),
          bookId = book.id,
          title = cleanTitle,
          orderIndex = nextIndex,
          contentJson = json,
          plainTextPreview = "",
          wordCount = 0,
          scriptDirection = book.primaryScript,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      currentActiveChapterId = newChapter.id
      chapterRepository.upsertChapter(newChapter)
      openChapterInternal(newChapter)
    }
  }

  fun renameChapter(chapterId: String, newTitle: String) {
    val trimmed = newTitle.trim()
    if (trimmed.isBlank()) return
    val target = _uiState.value.chapters.firstOrNull { it.id == chapterId } ?: return
    viewModelScope.launch {
      val updated = target.copy(title = trimmed, updatedAtMillis = clock())
      chapterRepository.upsertChapter(updated)
      _uiState.update { state ->
        state.copy(
          activeChapter = if (state.activeChapter?.id == chapterId) updated else state.activeChapter,
          chapters = state.chapters.map { if (it.id == chapterId) updated else it },
        )
      }
    }
  }

  fun moveChapter(chapterId: String, delta: Int) {
    val chapters = _uiState.value.chapters
    val idx = chapters.indexOfFirst { it.id == chapterId }
    val targetIdx = idx + delta
    if (idx < 0 || targetIdx !in chapters.indices) return
    val bookId = _uiState.value.book?.id ?: return
    val mutable = chapters.toMutableList()
    val moved = mutable.removeAt(idx)
    mutable.add(targetIdx, moved)
    viewModelScope.launch {
      chapterRepository.updateChapterOrders(bookId, mutable.map { it.id })
    }
  }

  fun deleteChapter(chapterId: String) {
    val chapters = _uiState.value.chapters
    if (chapters.size <= 1) {
      _uiState.update { it.copy(statusMessage = "A book must contain at least one chapter") }
      return
    }
    val remaining = chapters.filterNot { it.id == chapterId }
    val nextActive = remaining.first()
    viewModelScope.launch {
      editorDraftRepository.clearDraftForChapter(chapterId)
      chapterRepository.deleteChapter(chapterId)
      if (currentActiveChapterId == chapterId) {
        openChapterInternal(nextActive)
      }
    }
  }

  private fun mutateSelectedOrTargetBlock(
    blockId: String,
    transform: (DocumentBlockNode) -> DocumentBlockNode,
  ) {
    val currentDoc = _uiState.value.document
    var changed = false
    val newBlocks =
      currentDoc.blocks.map { block ->
        if (block.id == blockId) {
          val updated = transform(block)
          if (updated != block) changed = true
          updated
        } else {
          block
        }
      }
    if (!changed) return
    applyDocumentChange(renumberLists(currentDoc.copy(blocks = newBlocks)), selectedBlockId = blockId)
  }

  private fun applyDocumentChange(
    newDoc: RichDocument,
    selectedBlockId: String? = _uiState.value.selectedBlockId,
  ) {
    val state = _uiState.value
    if (newDoc == state.document) return
    undoStack.addLast(state.document)
    if (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
    redoStack.clear()

    val canonicalJson = RichDocumentCodec.encodeToTipTapJson(newDoc)
    val words = RichDocumentCodec.countWords(newDoc)
    val totalBookWords =
      state.chapters.sumOf { if (it.id == state.activeChapter?.id) words else it.wordCount }
    val pageEst = computeBookPageEstimate(newDoc, state.chapters, state.activeChapter?.id)

    _uiState.update {
      it.copy(
        document = newDoc,
        documentJson = canonicalJson,
        selectedBlockId = selectedBlockId ?: newDoc.blocks.firstOrNull()?.id,
        wordCount = words,
        bookWordCount = totalBookWords,
        pageEstimate = pageEst,
        canUndo = undoStack.isNotEmpty(),
        canRedo = false,
        autosaveStatus = AutosaveStatus.SAVING,
      )
    }

    persistDraftImmediately(canonicalJson)
    scheduleAutosave()
  }

  private fun persistDraftImmediately(contentJson: String) {
    val chapter = _uiState.value.activeChapter ?: return
    val book = _uiState.value.book ?: return
    draftWriteJob?.cancel()
    draftWriteJob =
      viewModelScope.launch {
        editorDraftRepository.saveDraft(
          EditorDraftCheckpoint(
            chapterId = chapter.id,
            bookId = book.id,
            chapterTitle = chapter.title,
            contentJson = contentJson,
            updatedAtMillis = clock(),
          )
        )
      }
  }

  private fun scheduleAutosave() {
    autosaveJob?.cancel()
    autosaveJob =
      viewModelScope.launch {
        delay(AUTOSAVE_DEBOUNCE_MS)
        commitChapterInternal()
      }
  }

  private suspend fun commitChapterInternal() {
    val state = _uiState.value
    val book = state.book ?: return
    val chapter = state.activeChapter ?: return
    val now = clock()
    val preview = RichDocumentCodec.extractPlainTextPreview(state.document)
    val words = RichDocumentCodec.countWords(state.document)
    val updatedChapter =
      chapter.copy(
        contentJson = state.documentJson,
        plainTextPreview = preview,
        wordCount = words,
        updatedAtMillis = now,
      )
    runCatching {
      chapterRepository.upsertChapter(updatedChapter)
      val totalPages = computeBookPageEstimate(state.document, state.chapters, chapter.id)
      bookRepository.updatePageCountEstimate(book.id, totalPages)
      editorDraftRepository.clearDraftForChapter(chapter.id)

      val timeSinceAuto = now - lastAutoSnapshotAtMillis
      val wordDelta = kotlin.math.abs(words - lastAutoSnapshotWordCount)
      if (state.snapshots.isEmpty() || timeSinceAuto >= AUTO_SNAPSHOT_INTERVAL_MS || wordDelta >= 40) {
        if (words > 0) {
          versionSnapshotRepository.createSnapshot(
            VersionSnapshot(
              id = UUID.randomUUID().toString(),
              bookId = book.id,
              chapterId = chapter.id,
              label = "Autosave ($words words)",
              isAutoSnapshot = true,
              snapshotJson = state.documentJson,
              createdAtMillis = now,
            )
          )
          lastAutoSnapshotAtMillis = now
          lastAutoSnapshotWordCount = words
        }
      }

      val addedWords = (words - lastCommittedChapterWords).coerceAtLeast(0)
      if (addedWords > 0) {
        onRecordWordsAdded?.invoke(addedWords)
      }
      lastCommittedChapterWords = words

      _uiState.update { current ->
        current.copy(
          activeChapter = updatedChapter,
          chapters = current.chapters.map { if (it.id == updatedChapter.id) updatedChapter else it },
          pageEstimate = totalPages,
          autosaveStatus = AutosaveStatus.SAVED,
          recoveredDraftTimestampMillis = null,
        )
      }
    }.onFailure { err ->
      _uiState.update {
        it.copy(
          autosaveStatus = AutosaveStatus.ERROR,
          statusMessage = err.message ?: "Autosave failed",
        )
      }
    }
  }

  private fun computeBookPageEstimate(
    activeDoc: RichDocument,
    chapters: List<Chapter>,
    activeChapterId: String?,
  ): Int {
    val activePages = RichDocumentCodec.estimatePageCount(activeDoc)
    val otherChaptersPages =
      chapters
        .filter { it.id != activeChapterId }
        .sumOf { ch ->
          val chDoc = RichDocumentCodec.decodeFromTipTapJson(ch.contentJson)
          RichDocumentCodec.estimatePageCount(chDoc)
        }
    return maxOf(1, activePages + otherChaptersPages)
  }

  private fun renumberLists(document: RichDocument): RichDocument {
    var counter = 0
    val normalized =
      document.blocks.map { block ->
        if (block.type == DocumentBlockType.ORDERED_LIST_ITEM) {
          counter++
          block.copy(orderedNumber = counter)
        } else {
          counter = 0
          block
        }
      }
    return document.copy(blocks = normalized)
  }

  companion object {
    const val AUTOSAVE_DEBOUNCE_MS = 2_000L
    const val AUTO_SNAPSHOT_INTERVAL_MS = 5 * 60_000L
    private const val MAX_HISTORY = 100

    fun factory(
      bookRepository: BookRepository,
      chapterRepository: ChapterRepository,
      versionSnapshotRepository: VersionSnapshotRepository,
      editorDraftRepository: EditorDraftRepository,
      editorMediaPort: EditorMediaPort,
      writingGoalsFlow: Flow<WritingGoalsConfig>? = null,
      onRecordWordsAdded: (suspend (Int) -> Unit)? = null,
      onUpdateSprintMinutes: (suspend (Int) -> Unit)? = null,
      onCompletedFocusSprint: (suspend (Int) -> Unit)? = null,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          WritingStudioViewModel(
            bookRepository = bookRepository,
            chapterRepository = chapterRepository,
            versionSnapshotRepository = versionSnapshotRepository,
            editorDraftRepository = editorDraftRepository,
            editorMediaPort = editorMediaPort,
            writingGoalsFlow = writingGoalsFlow,
            onRecordWordsAdded = onRecordWordsAdded,
            onUpdateSprintMinutes = onUpdateSprintMinutes,
            onCompletedFocusSprint = onCompletedFocusSprint,
          ) as T
      }
  }
}
