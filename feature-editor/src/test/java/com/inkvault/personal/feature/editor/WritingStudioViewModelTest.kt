package com.inkvault.personal.feature.editor

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.DocumentPreferences
import com.inkvault.personal.core.common.model.EditorDraftCheckpoint
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.TextAlignment
import com.inkvault.personal.core.common.model.VersionSnapshot
import com.inkvault.personal.core.common.ports.EditorMediaPort
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.EditorDraftRepository
import com.inkvault.personal.core.common.repository.VersionSnapshotRepository
import com.inkvault.personal.core.common.result.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WritingStudioViewModelTest {

  private val dispatcher = StandardTestDispatcher()
  private var fakeNow = 1_700_000_000_000L

  private lateinit var booksFlow: MutableStateFlow<List<Book>>
  private lateinit var chaptersFlow: MutableStateFlow<List<Chapter>>
  private lateinit var snapshotsFlow: MutableStateFlow<List<VersionSnapshot>>
  private val draftsMap = mutableMapOf<String, EditorDraftCheckpoint>()

  private lateinit var bookRepo: BookRepository
  private lateinit var chapterRepo: ChapterRepository
  private lateinit var snapshotRepo: VersionSnapshotRepository
  private lateinit var draftRepo: EditorDraftRepository
  private lateinit var mediaPort: EditorMediaPort

  @Before
  fun setup() {
    Dispatchers.setMain(dispatcher)
    fakeNow = 1_700_000_000_000L
    draftsMap.clear()

    val book =
      Book(
        id = "book-1",
        title = "کلیاتِ سخن",
        primaryScript = ScriptDirection.MIXED,
        defaultFontId = "noto_nastaliq_urdu",
        createdAtMillis = fakeNow,
        updatedAtMillis = fakeNow,
      )
    val starterDoc = RichDocumentCodec.createEmpty(ScriptDirection.MIXED, "noto_nastaliq_urdu")
    val starterJson = RichDocumentCodec.encodeToTipTapJson(starterDoc)
    val ch1 =
      Chapter(
        id = "ch-1",
        bookId = "book-1",
        title = "باب اول",
        orderIndex = 0,
        contentJson = starterJson,
        plainTextPreview = "",
        wordCount = 0,
        scriptDirection = ScriptDirection.MIXED,
        createdAtMillis = fakeNow,
        updatedAtMillis = fakeNow,
      )

    booksFlow = MutableStateFlow(listOf(book))
    chaptersFlow = MutableStateFlow(listOf(ch1))
    snapshotsFlow = MutableStateFlow(emptyList())

    bookRepo =
      object : BookRepository {
        override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> = booksFlow

        override fun observeBookById(bookId: String): Flow<Book?> =
          booksFlow.map { list -> list.firstOrNull { it.id == bookId } }

        override suspend fun upsertBook(book: Book) {
          booksFlow.value = booksFlow.value.filterNot { it.id == book.id } + book
        }

        override suspend fun updateStatus(
          bookId: String,
          status: BookStatus,
          deletedAtMillis: Long?,
        ) = Unit

        override suspend fun updateSortOrders(orderedIds: List<String>) = Unit

        override suspend fun duplicateBook(
          bookId: String,
          newBookId: String,
          copyTitleSuffix: String,
        ) = Unit

        override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) = Unit

        override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) {
          booksFlow.value =
            booksFlow.value.map {
              if (it.id == bookId) it.copy(pageCountEstimate = pageCountEstimate) else it
            }
        }

        override suspend fun deleteBookPermanently(bookId: String) = Unit
      }

    chapterRepo =
      object : ChapterRepository {
        override fun observeChaptersForBook(bookId: String): Flow<List<Chapter>> =
          chaptersFlow.map { list -> list.filter { it.bookId == bookId }.sortedBy { it.orderIndex } }

        override suspend fun getChapterById(chapterId: String): Chapter? =
          chaptersFlow.value.firstOrNull { it.id == chapterId }

        override suspend fun upsertChapter(chapter: Chapter) {
          chaptersFlow.value = chaptersFlow.value.filterNot { it.id == chapter.id } + chapter
        }

        override suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>) {
          val indexMap = orderedChapterIds.withIndex().associate { it.value to it.index }
          chaptersFlow.value =
            chaptersFlow.value.map { ch -> indexMap[ch.id]?.let { ch.copy(orderIndex = it) } ?: ch }
        }

        override suspend fun deleteChapter(chapterId: String) {
          chaptersFlow.value = chaptersFlow.value.filterNot { it.id == chapterId }
        }
      }

    snapshotRepo =
      object : VersionSnapshotRepository {
        override fun observeSnapshotsForChapter(chapterId: String): Flow<List<VersionSnapshot>> =
          snapshotsFlow.map { list ->
            list.filter { it.chapterId == chapterId }.sortedByDescending { it.createdAtMillis }
          }

        override fun observeSnapshotsForBook(bookId: String): Flow<List<VersionSnapshot>> =
          snapshotsFlow.map { list ->
            list.filter { it.bookId == bookId }.sortedByDescending { it.createdAtMillis }
          }

        override suspend fun createSnapshot(
          snapshot: VersionSnapshot,
          maxAutoPerChapter: Int,
        ) {
          snapshotsFlow.value = snapshotsFlow.value + snapshot
        }

        override suspend fun getSnapshotById(snapshotId: String): VersionSnapshot? =
          snapshotsFlow.value.firstOrNull { it.id == snapshotId }

        override suspend fun deleteSnapshot(snapshotId: String) {
          snapshotsFlow.value = snapshotsFlow.value.filterNot { it.id == snapshotId }
        }
      }

    draftRepo =
      object : EditorDraftRepository {
        override suspend fun saveDraft(draft: EditorDraftCheckpoint) {
          draftsMap[draft.chapterId] = draft
        }

        override suspend fun getDraftForChapter(chapterId: String): EditorDraftCheckpoint? =
          draftsMap[chapterId]

        override suspend fun clearDraftForChapter(chapterId: String) {
          draftsMap.remove(chapterId)
        }
      }

    mediaPort =
      object : EditorMediaPort {
        override suspend fun importAttachmentImage(
          uriString: String,
          targetName: String,
        ): AppResult<String> = AppResult.Success("/vault/attachments/$targetName.jpg")

        override suspend fun deleteAttachmentFile(filePath: String) = Unit
      }
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel() =
    WritingStudioViewModel(
      bookRepository = bookRepo,
      chapterRepository = chapterRepo,
      versionSnapshotRepository = snapshotRepo,
      editorDraftRepository = draftRepo,
      editorMediaPort = mediaPort,
      clock = { fakeNow },
    )

  @Test
  fun `rich formatting undo redo image link and 2s autosave update chapter and book page count`() =
    runTest(dispatcher) {
      val vm = createViewModel()
      vm.loadBook("book-1")
      advanceUntilIdle()

      val firstBlockId = vm.uiState.value.selectedBlock!!.id
      vm.updateBlockText(firstBlockId, "یہ میرا پہلا شعر ہے")
      vm.setBlockType(firstBlockId, DocumentBlockType.HEADING, headingLevel = 2)
      vm.toggleBold(firstBlockId)
      vm.setBlockDirection(firstBlockId, ParagraphDirection.RTL)
      vm.setBlockAlignment(firstBlockId, TextAlignment.END)
      vm.setLink(firstBlockId, "https://inkvault.local/ref")

      // Immediate draft checkpoint stored before 2s autosave fires
      advanceTimeBy(100)
      assertEquals(AutosaveStatus.SAVING, vm.uiState.value.autosaveStatus)
      assertTrue(draftsMap.containsKey("ch-1"))

      // Trigger 2s debounced autosave
      fakeNow += 2_100L
      advanceTimeBy(2_100L)
      advanceUntilIdle()

      assertEquals(AutosaveStatus.SAVED, vm.uiState.value.autosaveStatus)
      assertNull(draftsMap["ch-1"])
      assertEquals(5, chaptersFlow.value.first().wordCount)
      assertTrue(snapshotsFlow.value.any { it.isAutoSnapshot })

      // Insert image + page break -> increases page estimate
      vm.insertPickedImage("content://media/1", caption = "Folio illustration", afterBlockId = firstBlockId)
      advanceUntilIdle()
      vm.insertPageBreak()
      fakeNow += 2_100L
      advanceTimeBy(2_100L)
      advanceUntilIdle()

      assertTrue(vm.uiState.value.document.blocks.any { it.type == DocumentBlockType.IMAGE && it.imageCaption == "Folio illustration" })
      assertTrue(vm.uiState.value.document.blocks.any { it.type == DocumentBlockType.PAGE_BREAK })
      assertTrue(booksFlow.value.first().pageCountEstimate >= 2)

      // Undo removes page break, Redo brings it back
      assertTrue(vm.uiState.value.canUndo)
      vm.undo()
      assertFalse(vm.uiState.value.document.blocks.any { it.type == DocumentBlockType.PAGE_BREAK })
      assertTrue(vm.uiState.value.canRedo)
      vm.redo()
      assertTrue(vm.uiState.value.document.blocks.any { it.type == DocumentBlockType.PAGE_BREAK })
    }

  @Test
  fun `crash draft checkpoint recovers unsaved content on new viewModel load`() =
    runTest(dispatcher) {
      val unsavedDoc =
        RichDocument(
          preferences = DocumentPreferences(fontId = "playfair_display", fontSizeSp = 18f),
          blocks =
            listOf(
              RichDocumentCodec.createEmpty(ScriptDirection.ENGLISH_LTR, "playfair_display")
                .blocks
                .first()
                .copy(text = "Recovered after process death")
            ),
        )
      draftsMap["ch-1"] =
        EditorDraftCheckpoint(
          chapterId = "ch-1",
          bookId = "book-1",
          chapterTitle = "باب اول",
          contentJson = RichDocumentCodec.encodeToTipTapJson(unsavedDoc),
          updatedAtMillis = fakeNow + 5_000L,
        )

      val freshVm = createViewModel()
      freshVm.loadBook("book-1")
      advanceTimeBy(100)

      assertEquals(AutosaveStatus.RECOVERED_DRAFT, freshVm.uiState.value.autosaveStatus)
      assertEquals("Recovered unsaved draft", freshVm.uiState.value.statusMessage)
      assertEquals("Recovered after process death", freshVm.uiState.value.document.blocks.first().text)
    }

  @Test
  fun `manual snapshot restore and multi-chapter workflow preserve exact AST`() =
    runTest(dispatcher) {
      val vm = createViewModel()
      vm.loadBook("book-1")
      advanceUntilIdle()

      val blockId = vm.uiState.value.selectedBlock!!.id
      vm.updateBlockText(blockId, "Original Ghazal Matla")
      fakeNow += 1_000L
      vm.createManualSnapshot("Before revision")
      advanceUntilIdle()

      val snapId = vm.uiState.value.snapshots.first { !it.isAutoSnapshot }.id
      vm.updateBlockText(blockId, "Completely rewritten text")
      fakeNow += 2_100L
      advanceTimeBy(2_100L)
      advanceUntilIdle()
      assertEquals("Completely rewritten text", vm.uiState.value.document.blocks.first().text)

      // Restore exact snapshot AST
      vm.restoreSnapshot(snapId)
      advanceUntilIdle()
      assertEquals("Original Ghazal Matla", vm.uiState.value.document.blocks.first().text)

      // Multi-chapter workflow
      vm.createChapter("باب دوم")
      advanceUntilIdle()
      assertEquals(2, vm.uiState.value.chapters.size)
      assertEquals("باب دوم", vm.uiState.value.activeChapter?.title)

      vm.renameChapter(vm.uiState.value.activeChapter!!.id, "Chapter Two Revised")
      advanceUntilIdle()
      assertEquals("Chapter Two Revised", vm.uiState.value.activeChapter?.title)

      vm.moveChapter(vm.uiState.value.activeChapter!!.id, -1)
      advanceUntilIdle()
      assertEquals("Chapter Two Revised", vm.uiState.value.chapters.first().title)
    }

  @Test
  fun `webview renderer fallback switches safely back to structured canvas without data loss`() =
    runTest(dispatcher) {
      val vm = createViewModel()
      vm.loadBook("book-1")
      advanceUntilIdle()

      val blockId = vm.uiState.value.selectedBlock!!.id
      vm.updateBlockText(blockId, "محفوظ متن")
      vm.setSurfaceMode(EditorSurfaceMode.TIPTAP_WEB)
      assertEquals(EditorSurfaceMode.TIPTAP_WEB, vm.uiState.value.surfaceMode)

      vm.onWebViewRendererFallback()
      assertEquals(EditorSurfaceMode.STRUCTURED_CANVAS, vm.uiState.value.surfaceMode)
      assertEquals("محفوظ متن", vm.uiState.value.document.blocks.first().text)
    }
}
