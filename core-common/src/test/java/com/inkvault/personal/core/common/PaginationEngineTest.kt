package com.inkvault.personal.core.common

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.DocumentPreferences
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.pagination.PageMargins
import com.inkvault.personal.core.common.pagination.PageSizePreset
import com.inkvault.personal.core.common.pagination.PaginationConfig
import com.inkvault.personal.core.common.pagination.PaginationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaginationEngineTest {

  private fun engine() = PaginationEngine(dispatcher = Dispatchers.Unconfined)

  @Test
  fun `long mixed Urdu and English paragraph splits across pages with zero text loss`() = runTest {
    val repeatedUrdu =
      "دلِ ناداں تجھے ہوا کیا ہے آخر اس درد کی دوا کیا ہے — Love and longing fill the ink of memory. "
    val hugeParagraph = repeatedUrdu.repeat(32).trim()
    val doc =
      RichDocument(
        preferences = DocumentPreferences(fontId = "noto_nastaliq_urdu", fontSizeSp = 19f, lineSpacingMultiplier = 1.7f),
        blocks =
          listOf(
            DocumentBlockNode(
              id = "p-long",
              type = DocumentBlockType.PARAGRAPH,
              text = hugeParagraph,
              direction = ParagraphDirection.AUTO,
            )
          ),
      )

    val result =
      engine().paginateSingleDocument(
        bookId = "b1",
        bookTitle = "Diwan",
        chapterId = "c1",
        chapterTitle = "Chapter 1",
        document = doc,
        config = PaginationConfig(pageSizePreset = PageSizePreset.A5),
      )

    assertTrue("Expected multi-page split, got ${result.totalPages}", result.totalPages >= 3)
    val reassembled = result.pages.flatMap { it.slices }.joinToString("") { it.text }
    assertEquals(hugeParagraph, reassembled)
    assertFalse(result.pages.first().slices.first().isContinuation)
    assertTrue(result.pages[1].slices.first().isContinuation)
  }

  @Test
  fun `manual page break keep with next heading and atomic image caption placement work deterministically`() =
    runTest {
      val filler = "یہ ایک طویل پیراگراف ہے جو صفحہ بھرنے کے لیے لکھا گیا ہے۔ ".repeat(14).trim()
      val doc =
        RichDocument(
          preferences = DocumentPreferences(fontSizeSp = 18f, lineSpacingMultiplier = 1.6f),
          blocks =
            listOf(
              DocumentBlockNode(id = "fill-1", type = DocumentBlockType.PARAGRAPH, text = filler),
              DocumentBlockNode(
                id = "h-keep",
                type = DocumentBlockType.HEADING,
                headingLevel = 2,
                text = "بابِ دوم — Keep With Next Heading",
              ),
              DocumentBlockNode(
                id = "after-h",
                type = DocumentBlockType.PARAGRAPH,
                text = "Opening lines that must stay bound with the heading above them.",
              ),
              DocumentBlockNode(id = "pb-1", type = DocumentBlockType.PAGE_BREAK),
              DocumentBlockNode(
                id = "img-1",
                type = DocumentBlockType.IMAGE,
                imagePath = "/tmp/folio.jpg",
                imageCaption = "Folio plate stays attached to image",
              ),
            ),
        )

      val config =
        PaginationConfig(
          pageSizePreset = PageSizePreset.A5,
          margins = PageMargins(topPt = 48f, bottomPt = 48f, startPt = 40f, endPt = 40f),
        )
      val firstRun = engine().paginateSingleDocument("b1", "Book", "c1", "Ch1", doc, config)
      val secondRun = engine().paginateSingleDocument("b1", "Book", "c1", "Ch1", doc, config)

      assertEquals(firstRun.pages, secondRun.pages)

      // Heading and its following paragraph must appear on the SAME page (or start together)
      val headingPageIdx =
        firstRun.pages.indexOfFirst { p -> p.slices.any { it.blockId == "h-keep" } }
      val followPageIdx =
        firstRun.pages.indexOfFirst { p -> p.slices.any { it.blockId == "after-h" } }
      assertEquals(headingPageIdx, followPageIdx)

      // Manual page break must force image onto a subsequent page
      val imagePageIdx =
        firstRun.pages.indexOfFirst { p -> p.slices.any { it.blockId == "img-1" } }
      assertTrue(imagePageIdx > followPageIdx)
      assertTrue(firstRun.pages[imagePageIdx - 1].endedWithManualBreak)

      // Verify TOC entry recorded exact pageIndex for the heading
      val toc = firstRun.tocEntries.firstOrNull { it.id.contains("h-keep") }
      assertEquals(headingPageIdx, toc?.pageIndex)
    }

  @Test
  fun `page size and margins change total pages predictably across A4 and A5`() = runTest {
    val body = "Poetry and prose lines test A4 vs A5 layout wrapping behavior. ".repeat(45).trim()
    val doc =
      RichDocument(
        blocks = listOf(DocumentBlockNode(id = "p1", text = body))
      )

    val a5 =
      engine().paginateSingleDocument(
        "b1",
        "Book",
        "c1",
        "Ch1",
        doc,
        PaginationConfig(pageSizePreset = PageSizePreset.A5),
      )
    val a4 =
      engine().paginateSingleDocument(
        "b1",
        "Book",
        "c1",
        "Ch1",
        doc,
        PaginationConfig(pageSizePreset = PageSizePreset.A4),
      )

    assertTrue(
      "A5 (${a5.totalPages}) should require more pages than A4 (${a4.totalPages})",
      a5.totalPages > a4.totalPages,
    )
  }

  @Test
  fun `benchmark 2000 plus page mixed Urdu English manuscript paginates under 3s without OOM`() =
    runTest {
      val now = 1_700_000_000_000L
      val book =
        Book(
          id = "bench-book",
          title = "کلیاتِ عظیم — 2000 Page Corpus",
          primaryScript = ScriptDirection.MIXED,
          defaultFontId = "noto_nastaliq_urdu",
          createdAtMillis = now,
          updatedAtMillis = now,
        )

      val denseChapterDoc =
        RichDocument(
          preferences = DocumentPreferences(fontId = "noto_nastaliq_urdu", fontSizeSp = 19f, lineSpacingMultiplier = 1.7f),
          blocks =
            buildList {
              add(
                DocumentBlockNode(
                  id = "h",
                  type = DocumentBlockType.HEADING,
                  headingLevel = 1,
                  text = "فصلِ سخن — Literary Discourse",
                )
              )
              repeat(12) { idx ->
                add(
                  DocumentBlockNode(
                    id = "p-$idx",
                    type = DocumentBlockType.PARAGRAPH,
                    text =
                      "شاعری، افسانہ اور تہذیبی شعور کی یہ تحریر اردو اور انگریزی امتزاج کا نمونہ ہے۔ "
                        .repeat(8) +
                        "Mixed-script pagination benchmark verification paragraph number $idx across multi-thousand-page vaults.",
                  )
                )
              }
            },
        )
      val chapterJson = RichDocumentCodec.encodeToTipTapJson(denseChapterDoc)

      // 250 chapters * ~9 A5 pages/chapter >= 2,250 pages
      val chapters =
        List(250) { idx ->
          Chapter(
            id = "ch-$idx",
            bookId = book.id,
            title = "Chapter ${idx + 1}",
            orderIndex = idx,
            contentJson = chapterJson,
            createdAtMillis = now,
            updatedAtMillis = now,
          )
        }

      val result =
        engine().paginateBook(
          book = book,
          chapters = chapters,
          config = PaginationConfig(pageSizePreset = PageSizePreset.A5),
        )

      assertTrue("Expected >= 2000 pages, got ${result.totalPages}", result.totalPages >= 2000)
      assertTrue(
        "Expected pagination under 3000ms, took ${result.elapsedMillis}ms",
        result.elapsedMillis < 3000L,
      )
      assertEquals(1, result.pages.first().pageNumber)
      assertEquals(result.totalPages, result.pages.last().pageNumber)
    }
}
