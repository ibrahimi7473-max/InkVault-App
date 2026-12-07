package com.inkvault.personal.feature.pdf

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.InlineFormatting
import com.inkvault.personal.core.common.pagination.PageMargins
import com.inkvault.personal.core.common.pagination.PageSizePreset
import com.inkvault.personal.core.common.pdf.PdfExportOptions
import com.inkvault.personal.core.common.pdf.PdfPipelineChoice
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.CoverDesignRepository
import com.inkvault.personal.core.common.result.AppResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfExportEngineAndViewModelTest {

  private val testDispatcher = StandardTestDispatcher()
  private lateinit var context: Context
  private lateinit var exportsDir: File

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
    exportsDir = File(context.cacheDir, "pdf_unit_exports_${System.nanoTime()}").apply { mkdirs() }
  }

  @After
  fun tearDown() {
    exportsDir.deleteRecursively()
    Dispatchers.resetMain()
  }

  private fun createBilingualSample(): Triple<Book, List<Chapter>, CoverDesign> {
    val now = 1_700_000_000_000L
    val coverDoc =
      CoverDocumentCodec.createStarterDocument(
        title = "دیوانِ سخن — Bilingual Anthology",
        subtitle = "Urdu Nastaliq, Roman Urdu & English",
        author = "Mirza InkVault",
        primaryScript = ScriptDirection.MIXED,
      )
    val cover =
      CoverDesign(
        id = "cov-pdf-1",
        name = "Obsidian Gold Cover",
        backgroundHex = "#14151A",
        accentHex = "#C8A252",
        isTemplate = false,
        isBuiltIn = false,
        layersJson = CoverDocumentCodec.encode(coverDoc),
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    val book =
      Book(
        id = "book-pdf-1",
        title = "دیوانِ سخن — Anthology",
        subtitle = "Multilingual Manuscript",
        author = "Mirza InkVault",
        coverDesignId = cover.id,
        primaryScript = ScriptDirection.MIXED,
        defaultFontId = "noto_nastaliq_urdu",
        createdAtMillis = now,
        updatedAtMillis = now,
      )

    val ch1Json =
      RichDocumentCodec.encodeToTipTapJson(
        RichDocument(
          blocks =
            listOf(
              DocumentBlockNode(
                id = "b1",
                type = DocumentBlockType.HEADING,
                headingLevel = 1,
                text = "غزلِ اول — Opening Verse",
                direction = ParagraphDirection.RTL,
              ),
              DocumentBlockNode(
                id = "b2",
                type = DocumentBlockType.PARAGRAPH,
                text =
                  "ہزاروں خواہشیں ایسی کہ ہر خواہش پہ دم نکلے — بہت نکلے مرے ارمان لیکن پھر بھی کم نکلے۔",
                direction = ParagraphDirection.RTL,
                formatting = InlineFormatting(highlightHex = "#33C8A252"),
              ),
              DocumentBlockNode(
                id = "b3",
                type = DocumentBlockType.BLOCKQUOTE,
                text =
                  "Hazaron khwahishein aisi (Roman Urdu) — mixed script quotation with gold margin rule.",
                direction = ParagraphDirection.LTR,
                formatting = InlineFormatting(italic = true),
              ),
              DocumentBlockNode(
                id = "b4",
                type = DocumentBlockType.BULLET_LIST_ITEM,
                text = "First thematic note in English LTR.",
                direction = ParagraphDirection.LTR,
              ),
              DocumentBlockNode(
                id = "b5",
                type = DocumentBlockType.IMAGE,
                text = "",
                imagePath = "/nonexistent/placeholder_sample.png",
                imageCaption = "Plate I — InkVault Archival Illustration Caption",
                direction = ParagraphDirection.AUTO,
              ),
            )
        )
      )

    val ch2Json =
      RichDocumentCodec.encodeToTipTapJson(
        RichDocument(
          blocks =
            listOf(
              DocumentBlockNode(
                id = "b6",
                type = DocumentBlockType.HEADING,
                headingLevel = 1,
                text = "بابِ دوم — Chapter Two",
                direction = ParagraphDirection.AUTO,
              ),
              DocumentBlockNode(
                id = "b7",
                type = DocumentBlockType.ORDERED_LIST_ITEM,
                orderedNumber = 1,
                text = "Ordered commentary verifying automatic Table of Contents page offset.",
                direction = ParagraphDirection.LTR,
              ),
            )
        )
      )

    val chapters =
      listOf(
        Chapter(
          id = "ch-pdf-1",
          bookId = book.id,
          title = "Bab-e-Awwal",
          orderIndex = 0,
          contentJson = ch1Json,
          wordCount = 54,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        ),
        Chapter(
          id = "ch-pdf-2",
          bookId = book.id,
          title = "Bab-e-Dom",
          orderIndex = 1,
          contentJson = ch2Json,
          wordCount = 16,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        ),
      )
    return Triple(book, chapters, cover)
  }

  @Test
  fun `exports multilingual Urdu and English PDF across A4 A5 and Custom with cover TOC and zero mutation`() =
    runTest {
      val (book, chapters, cover) = createBilingualSample()
      val originalHash = PdfManuscriptEngine.computeManuscriptSha256(book, chapters)
      val engine = PdfManuscriptEngine(context = context, dispatcher = testDispatcher)

      // 1. A4 with Cover + TOC
      val a4File = File(exportsDir, "test_a4.pdf")
      val a4Res =
        engine.exportToPdf(
          book = book,
          chapters = chapters,
          coverDesign = cover,
          options =
            PdfExportOptions(
              pageSizePreset = PageSizePreset.A4,
              includeCoverPage = true,
              includeTableOfContents = true,
              showRunningHeader = true,
              showRunningFooter = true,
              showPageNumbers = true,
              footerNote = "InkVault Collector Edition",
            ),
          outputFile = a4File,
        )
      if (a4Res is AppResult.Error) {
        throw AssertionError("A4 export failed: ${a4Res.message}", a4Res.cause)
      }
      val a4Artifact = (a4Res as AppResult.Success).data
      assertTrue(a4File.exists() && a4File.length() > 0L)
      assertEquals(2, a4Artifact.frontMatterPages) // Cover + TOC
      assertTrue(a4Artifact.bodyPages >= 2)
      assertEquals(a4Artifact.frontMatterPages + a4Artifact.bodyPages, a4Artifact.totalPdfPages)
      assertTrue(a4Artifact.manuscriptUnchanged)
      assertEquals(originalHash, a4Artifact.manuscriptSha256Before)
      assertEquals(originalHash, a4Artifact.manuscriptSha256After)

      // 2. A5 without Cover or TOC (frontMatter = 0)
      val a5File = File(exportsDir, "test_a5.pdf")
      val a5Res =
        engine.exportToPdf(
          book = book,
          chapters = chapters,
          coverDesign = null,
          options =
            PdfExportOptions(
              pageSizePreset = PageSizePreset.A5,
              includeCoverPage = false,
              includeTableOfContents = false,
            ),
          outputFile = a5File,
        )
      assertTrue(a5Res is AppResult.Success)
      val a5Artifact = (a5Res as AppResult.Success).data
      assertEquals(0, a5Artifact.frontMatterPages)
      assertTrue(a5Artifact.manuscriptUnchanged)

      // 3. Custom Size + Custom Margins
      val customFile = File(exportsDir, "test_custom.pdf")
      val customRes =
        engine.exportToPdf(
          book = book,
          chapters = chapters,
          coverDesign = null,
          options =
            PdfExportOptions(
              pageSizePreset = PageSizePreset.CUSTOM,
              customWidthPt = 360f,
              customHeightPt = 540f,
              margins = PageMargins(32f, 32f, 28f, 28f),
              includeCoverPage = true,
              includeTableOfContents = true,
            ),
          outputFile = customFile,
        )
      assertTrue(customRes is AppResult.Success)
      assertEquals(originalHash, PdfManuscriptEngine.computeManuscriptSha256(book, chapters))
    }

  @Test
  fun `prototype B comparator benchmarks all 3 pipelines and raw PDF-1_4 emits valid PDF header`() =
    runTest {
      val (book, chapters, cover) = createBilingualSample()
      val engine = PdfManuscriptEngine(context = context, dispatcher = testDispatcher)
      val comparator = PdfPrototypeComparator(context = context, engine = engine, dispatcher = testDispatcher)

      val benchmarks =
        comparator.runComparison(
          book = book,
          chapters = chapters,
          coverDesign = cover,
          options = PdfExportOptions(),
          scratchDir = File(exportsDir, "proto"),
        )

      assertEquals(3, benchmarks.size)
      assertEquals(PdfPipelineChoice.NATIVE_HARFBUZZ_PDF_DOCUMENT, benchmarks[0].pipeline)
      assertTrue(benchmarks[0].succeeded)
      assertTrue(benchmarks[0].supportsNastaliqShaping)

      assertEquals(PdfPipelineChoice.HTML_WEBVIEW_PRINT, benchmarks[1].pipeline)
      assertTrue(benchmarks[1].succeeded)
      val htmlFile = File(benchmarks[1].sampleOutputPath!!)
      assertTrue(htmlFile.exists())
      assertTrue(htmlFile.readText().contains("@page"))

      assertEquals(PdfPipelineChoice.RAW_VECTOR_PROTOTYPE, benchmarks[2].pipeline)
      assertTrue(benchmarks[2].succeeded)
      val rawFile = File(benchmarks[2].sampleOutputPath!!)
      assertTrue(rawFile.exists())
      val header = rawFile.readBytes().copyOfRange(0, 8).toString(Charsets.US_ASCII)
      assertTrue(header.startsWith("%PDF-1.4"))
    }

  @Test
  fun `viewModel generates PDF updates presets toggles navigates pages and copies via SAF stream`() =
    runTest {
      val (book, chapters, cover) = createBilingualSample()
      val booksFlow = MutableStateFlow(listOf(book))
      val chaptersFlow = MutableStateFlow(chapters)
      val coversFlow = MutableStateFlow(listOf(cover))

      val bookRepo =
        object : BookRepository {
          override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> = booksFlow
          override fun observeBookById(bookId: String): Flow<Book?> =
            booksFlow.map { list -> list.firstOrNull { it.id == bookId } }
          override suspend fun upsertBook(book: Book) {}
          override suspend fun updateStatus(bookId: String, status: BookStatus, deletedAtMillis: Long?) {}
          override suspend fun updateSortOrders(orderedIds: List<String>) {}
          override suspend fun duplicateBook(bookId: String, newBookId: String, copyTitleSuffix: String) {}
          override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) {}
          override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) {}
          override suspend fun deleteBookPermanently(bookId: String) {}
        }
      val chapterRepo =
        object : ChapterRepository {
          override fun observeChaptersForBook(bookId: String): Flow<List<Chapter>> =
            chaptersFlow.map { list -> list.filter { it.bookId == bookId } }
          override suspend fun getChapterById(chapterId: String): Chapter? = null
          override suspend fun upsertChapter(chapter: Chapter) {}
          override suspend fun updateChapterOrders(bookId: String, orderedChapterIds: List<String>) {}
          override suspend fun deleteChapter(chapterId: String) {}
        }
      val coverRepo =
        object : CoverDesignRepository {
          override fun observeCovers(): Flow<List<CoverDesign>> = coversFlow
          override fun observeCoverTemplates(): Flow<List<CoverDesign>> = MutableStateFlow(emptyList())
          override fun observeCoverById(coverId: String): Flow<CoverDesign?> =
            coversFlow.map { list -> list.firstOrNull { it.id == coverId } }
          override suspend fun getCoverById(coverId: String): CoverDesign? = cover
          override suspend fun upsertCover(cover: CoverDesign) {}
          override suspend fun duplicateCover(sourceId: String, newId: String, copyName: String, asTemplate: Boolean): CoverDesign? = null
          override suspend fun deleteCover(coverId: String) {}
        }

      val vm =
        PdfExportViewModel(
          context = context,
          bookRepository = bookRepo,
          chapterRepository = chapterRepo,
          coverDesignRepository = coverRepo,
          exportsDirectory = exportsDir,
          ioDispatcher = testDispatcher,
        )

      vm.loadBook(book.id)
      advanceUntilIdle()

      val firstArtifact = vm.uiState.value.artifact
      assertNotNull(firstArtifact)
      assertTrue(firstArtifact!!.manuscriptUnchanged)
      assertNotNull(vm.getShareablePdfFile())

      val initialPages = firstArtifact.totalPdfPages
      vm.setIncludeTableOfContents(false)
      advanceUntilIdle()
      assertTrue(vm.uiState.value.artifact!!.totalPdfPages < initialPages)

      vm.setPageSizePreset(PageSizePreset.A4)
      advanceUntilIdle()
      assertEquals(PageSizePreset.A4, vm.uiState.value.options.pageSizePreset)

      vm.selectPreviewPage(1)
      advanceUntilIdle()
      assertEquals(1, vm.uiState.value.previewPageIndex)

      val safTarget = File(exportsDir, "saf_downloaded_book.pdf")
      vm.savePdfToSafUri(context.contentResolver, Uri.fromFile(safTarget))
      advanceUntilIdle()
      assertTrue(safTarget.exists())
      assertEquals(vm.getShareablePdfFile()!!.length(), safTarget.length())
    }
}
