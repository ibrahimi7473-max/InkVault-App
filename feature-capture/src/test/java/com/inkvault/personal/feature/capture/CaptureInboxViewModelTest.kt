package com.inkvault.personal.feature.capture

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureInboxViewModelTest {
  private val testDispatcher = StandardTestDispatcher()
  private lateinit var audioDir: File
  private lateinit var outsideDir: File

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    audioDir = Files.createTempDirectory("inkvault_audio_test").toFile()
    outsideDir = Files.createTempDirectory("inkvault_outside_test").toFile()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    audioDir.deleteRecursively()
    outsideDir.deleteRecursively()
  }

  @Test
  fun `clipboard and quick captures persist and move into new or existing book chapters`() =
    runTest(testDispatcher) {
      val now = 1_700_000_000_000L
      val books =
        MutableStateFlow(
          listOf(
            Book(
              id = "book-1",
              title = "Diwan-e-Sakhun",
              author = "Poet",
              primaryScript = ScriptDirection.MIXED,
              createdAtMillis = now,
              updatedAtMillis = now,
            )
          )
        )
      val chapters =
        MutableStateFlow(
          listOf(
            Chapter(
              id = "ch-existing",
              bookId = "book-1",
              title = "Bab-e-Awwal",
              orderIndex = 0,
              contentJson =
                RichDocumentCodec.encodeToTipTapJson(
                  RichDocument(
                    blocks =
                      listOf(
                        DocumentBlockNode(
                          id = "b0",
                          type = DocumentBlockType.PARAGRAPH,
                          text = "Opening verse",
                        )
                      )
                  )
                ),
              wordCount = 2,
              createdAtMillis = now,
              updatedAtMillis = now,
            )
          )
        )
      val captures = MutableStateFlow<List<CaptureItem>>(emptyList())

      val bookRepo = FakeBookRepo(books)
      val chapterRepo = FakeChapterRepo(chapters)
      val captureRepo = FakeCaptureRepo(captures)
      val vm = CaptureInboxViewModel(captureRepo, bookRepo, chapterRepo, audioDir)

      val collectJob = backgroundScope.launch { vm.uiState.collect {} }

      vm.addClipboardCapture("   ")
      advanceUntilIdle()
      assertTrue(captures.value.isEmpty())
      assertEquals("Clipboard is empty.", vm.uiState.value.statusMessage)

      vm.addClipboardCapture("ہزاروں خواہشیں ایسی کہ ہر خواہش پہ دم نکلے")
      vm.addCapture(
        title = "Voice Couplet",
        body = "Spoken ghazal line",
        kind = CaptureKind.VOICE_TO_TEXT,
      )
      advanceUntilIdle()
      assertEquals(2, vm.uiState.value.captures.size)

      // Move clipboard item into a new chapter and remove from Inbox
      val clipItem = vm.uiState.value.captures.first { it.kind == CaptureKind.CLIPBOARD }
      vm.openMoveToBookDialog(clipItem)
      advanceUntilIdle()
      vm.setNewChapterTitle("Captured Ghazals")
      vm.setRemoveAfterMove(true)
      var movedBookId = ""
      var movedChapterId = ""
      vm.confirmMoveToBook { bId, chId ->
        movedBookId = bId
        movedChapterId = chId
      }
      advanceUntilIdle()

      assertEquals("book-1", movedBookId)
      assertTrue(movedChapterId.isNotBlank())
      assertEquals(1, vm.uiState.value.captures.size)
      val createdChapter = chapters.value.first { it.id == movedChapterId }
      assertEquals("Captured Ghazals", createdChapter.title)
      val createdDoc = RichDocumentCodec.decodeFromTipTapJson(createdChapter.contentJson)
      assertTrue(createdDoc.blocks.any { it.text.contains("ہزاروں خواہشیں") })

      // Append voice item to existing chapter while retaining in Inbox
      val voiceItem = vm.uiState.value.captures.first { it.kind == CaptureKind.VOICE_TO_TEXT }
      vm.openMoveToBookDialog(voiceItem)
      advanceUntilIdle()
      vm.selectTargetChapter("ch-existing")
      vm.setRemoveAfterMove(false)
      vm.confirmMoveToBook()
      advanceUntilIdle()

      val updatedExisting = chapters.value.first { it.id == "ch-existing" }
      val updatedDoc = RichDocumentCodec.decodeFromTipTapJson(updatedExisting.contentJson)
      assertEquals("Opening verse", updatedDoc.blocks.first().text)
      assertTrue(updatedDoc.blocks.any { it.text == "Spoken ghazal line" })
      assertEquals("ch-existing", vm.uiState.value.captures.first().movedToChapterId)

      collectJob.cancel()
    }

  @Test
  fun `deleteCapture deletes private audio file inside audioDirectory and protects external files`() =
    runTest(testDispatcher) {
      val privateAudio = File(audioDir, "voice_memo.m4a").apply { writeText("audio-bytes") }
      val externalFile = File(outsideDir, "important.m4a").apply { writeText("keep-me") }
      val captures =
        MutableStateFlow(
          listOf(
            CaptureItem(
              id = "cap-private",
              title = "Private Memo",
              body = "Audio memo",
              kind = CaptureKind.AUDIO,
              audioPath = privateAudio.absolutePath,
              audioDurationMillis = 4_000L,
              createdAtMillis = 1L,
            ),
            CaptureItem(
              id = "cap-external",
              title = "External",
              body = "Path outside audioDirectory",
              kind = CaptureKind.AUDIO,
              audioPath = externalFile.absolutePath,
              audioDurationMillis = 2_000L,
              createdAtMillis = 2L,
            ),
          )
        )
      val vm =
        CaptureInboxViewModel(
          captureRepository = FakeCaptureRepo(captures),
          bookRepository = FakeBookRepo(MutableStateFlow(emptyList())),
          chapterRepository = FakeChapterRepo(MutableStateFlow(emptyList())),
          audioDirectory = audioDir,
        )

      vm.deleteCapture(captures.value.first { it.id == "cap-private" })
      vm.deleteCapture(captures.value.first { it.id == "cap-external" })
      advanceUntilIdle()

      assertFalse(privateAudio.exists())
      assertTrue(externalFile.exists())
      assertNull(captures.value.firstOrNull())
    }

  private class FakeBookRepo(private val flow: MutableStateFlow<List<Book>>) : BookRepository {
    override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> =
      flow.map { list -> if (includeDeleted) list else list.filter { it.status != BookStatus.DELETED } }

    override fun observeBookById(bookId: String): Flow<Book?> =
      flow.map { it.firstOrNull { b -> b.id == bookId } }

    override suspend fun upsertBook(book: Book) {
      flow.value = flow.value.filterNot { it.id == book.id } + book
    }

    override suspend fun updateStatus(bookId: String, status: BookStatus, deletedAtMillis: Long?) = Unit

    override suspend fun updateSortOrders(orderedIds: List<String>) = Unit

    override suspend fun duplicateBook(bookId: String, newBookId: String, copyTitleSuffix: String) = Unit

    override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) = Unit

    override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) {
      flow.value =
        flow.value.map { if (it.id == bookId) it.copy(pageCountEstimate = pageCountEstimate) else it }
    }

    override suspend fun deleteBookPermanently(bookId: String) = Unit
  }

  private class FakeChapterRepo(private val flow: MutableStateFlow<List<Chapter>>) : ChapterRepository {
    override fun observeChaptersForBook(bookId: String): Flow<List<Chapter>> =
      flow.map { it.filter { c -> c.bookId == bookId }.sortedBy { c -> c.orderIndex } }

    override suspend fun getChapterById(chapterId: String): Chapter? =
      flow.value.firstOrNull { it.id == chapterId }

    override suspend fun upsertChapter(chapter: Chapter) {
      flow.value = flow.value.filterNot { it.id == chapter.id } + chapter
    }

    override suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>) = Unit

    override suspend fun deleteChapter(chapterId: String) = Unit
  }

  private class FakeCaptureRepo(private val flow: MutableStateFlow<List<CaptureItem>>) :
    CaptureRepository {
    override fun observeCaptures(): Flow<List<CaptureItem>> = flow

    override suspend fun getCaptureById(captureId: String): CaptureItem? =
      flow.value.firstOrNull { it.id == captureId }

    override suspend fun upsertCapture(item: CaptureItem) {
      flow.value = listOf(item) + flow.value.filterNot { it.id == item.id }
    }

    override suspend fun markMovedToChapter(captureId: String, bookId: String, chapterId: String) {
      flow.value =
        flow.value.map {
          if (it.id == captureId) it.copy(movedToBookId = bookId, movedToChapterId = chapterId)
          else it
        }
    }

    override suspend fun deleteCapture(captureId: String) {
      flow.value = flow.value.filterNot { it.id == captureId }
    }
  }
}
