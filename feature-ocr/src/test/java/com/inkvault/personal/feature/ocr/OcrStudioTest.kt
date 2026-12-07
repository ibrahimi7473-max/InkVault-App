package com.inkvault.personal.feature.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.ports.InMemoryDiagnosticsSink
import com.inkvault.personal.core.common.ports.OcrEnginePort
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.result.AppResult
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OcrStudioTest {

  private fun samplePngBytes(): ByteArray {
    val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(Color.WHITE)
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    bmp.recycle()
    return out.toByteArray()
  }

  @Test
  fun `preprocessor rotates scales and detects scripts accurately`() {
    val raw = samplePngBytes()
    val rotatedContrast = OcrImagePreprocessor.preprocessForOcr(raw, rotationDegrees = 90, highContrast = true)
    assertTrue(rotatedContrast.isNotEmpty())
    assertEquals(ScriptDirection.URDU_RTL, OcrImagePreprocessor.detectScript("خودی کو کر بلند اتنا"))
    assertEquals(ScriptDirection.ENGLISH_LTR, OcrImagePreprocessor.detectScript("Chapter One: The Dawn"))
  }

  @Test
  fun `ocr viewmodel extracts queued pages and saves to new book or inbox`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val booksFlow = MutableStateFlow<List<Book>>(emptyList())
    val chaptersFlow = MutableStateFlow<List<Chapter>>(emptyList())
    val capturesFlow = MutableStateFlow<List<CaptureItem>>(emptyList())
    val sink = InMemoryDiagnosticsSink()

    val bookRepo =
      object : BookRepository {
        override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> = booksFlow
        override fun observeBookById(bookId: String): Flow<Book?> =
          booksFlow.map { list -> list.firstOrNull { it.id == bookId } }
        override suspend fun upsertBook(book: Book) {
          booksFlow.value = booksFlow.value.filterNot { it.id == book.id } + book
        }
        override suspend fun updateStatus(bookId: String, status: BookStatus, deletedAtMillis: Long?) = Unit
        override suspend fun updateSortOrders(orderedIds: List<String>) = Unit
        override suspend fun duplicateBook(bookId: String, newBookId: String, copyTitleSuffix: String) = Unit
        override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) = Unit
        override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) = Unit
        override suspend fun deleteBookPermanently(bookId: String) = Unit
      }

    val chapterRepo =
      object : ChapterRepository {
        override fun observeChaptersForBook(bookId: String): Flow<List<Chapter>> =
          chaptersFlow.map { it.filter { ch -> ch.bookId == bookId } }
        override suspend fun getChapterById(chapterId: String): Chapter? =
          chaptersFlow.value.firstOrNull { it.id == chapterId }
        override suspend fun upsertChapter(chapter: Chapter) {
          chaptersFlow.value = chaptersFlow.value.filterNot { it.id == chapter.id } + chapter
        }
        override suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>) = Unit
        override suspend fun deleteChapter(chapterId: String) = Unit
      }

    val captureRepo =
      object : CaptureRepository {
        override fun observeCaptures(): Flow<List<CaptureItem>> = capturesFlow
        override suspend fun getCaptureById(captureId: String): CaptureItem? =
          capturesFlow.value.firstOrNull { it.id == captureId }
        override suspend fun upsertCapture(item: CaptureItem) {
          capturesFlow.value = capturesFlow.value.filterNot { it.id == item.id } + item
        }
        override suspend fun markMovedToChapter(captureId: String, bookId: String, chapterId: String) = Unit
        override suspend fun deleteCapture(captureId: String) = Unit
      }

    val fakeEngine =
      object : OcrEnginePort {
        override val engineName: String = "Test OCR"
        override val isOfflineCapable: Boolean = true
        override suspend fun extractText(imageBytes: ByteArray, languageHint: String): AppResult<String> =
          AppResult.Success("Digitized prose line one.\n\nDigitized prose line two.")
      }

    val vm =
      OcrViewModel(
        appContext = context,
        ocrEnginePort = fakeEngine,
        bookRepository = bookRepo,
        chapterRepository = chapterRepo,
        captureRepository = captureRepo,
        diagnosticsSink = sink,
        defaultAuthorName = "Allama Iqbal",
      )

    vm.addRawScanPage("Scan 1", samplePngBytes())
    vm.rotateSelectedPageClockwise()
    vm.runOcrOnSelectedPage()

    val deadline = System.currentTimeMillis() + 5_000
    while (
      (!vm.uiState.value.combinedEditorText.contains("Digitized prose") || vm.uiState.value.isRunningOcr) &&
        System.currentTimeMillis() < deadline
    ) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      kotlinx.coroutines.delay(25)
    }

    assertTrue(vm.uiState.value.combinedEditorText.contains("Digitized prose line one"))
    assertEquals(90, vm.uiState.value.selectedPage?.rotationDegrees)

    vm.updateBookTitle("Digitized Diwan")
    vm.saveExtractedText()

    val saveDeadline = System.currentTimeMillis() + 5_000
    while (
      (booksFlow.value.isEmpty() || chaptersFlow.value.isEmpty() || vm.uiState.value.isSaving) &&
        System.currentTimeMillis() < saveDeadline
    ) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      kotlinx.coroutines.delay(25)
    }
    org.robolectric.shadows.ShadowLooper.idleMainLooper()

    assertEquals(1, booksFlow.value.size)
    assertEquals("Digitized Diwan", booksFlow.value.first().title)
    assertEquals("Allama Iqbal", booksFlow.value.first().author)
    assertEquals(1, chaptersFlow.value.size)
    assertTrue(sink.recentEventsSnapshot().any { it.category == "OCR" })
  }
}
