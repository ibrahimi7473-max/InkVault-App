package com.inkvault.personal.feature.editor

import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FindAndReplaceEngineTest {

  @Test
  fun `case insensitive and match case counts and replaces accurately in bilingual blocks`() {
    val doc =
      RichDocument(
        blocks =
          listOf(
            DocumentBlockNode(
              id = "b1",
              type = DocumentBlockType.PARAGRAPH,
              text = "Dawn broke over Dawn Valley; dawn light shone.",
            ),
            DocumentBlockNode(
              id = "b2",
              type = DocumentBlockType.BLOCKQUOTE,
              text = "دلِ ناداں تجھے ہوا کیا ہے — دل کی بات",
            ),
            DocumentBlockNode(
              id = "b3",
              type = DocumentBlockType.PAGE_BREAK,
            ),
            DocumentBlockNode(
              id = "b4",
              type = DocumentBlockType.IMAGE,
              imagePath = "/tmp/dawn.png",
              imageCaption = "Morning dawn sketch",
            ),
          )
      )

    assertEquals(4, FindAndReplaceEngine.countMatchesInDocument(doc, "dawn", matchCase = false))
    assertEquals(2, FindAndReplaceEngine.countMatchesInDocument(doc, "Dawn", matchCase = true))
    assertEquals(2, FindAndReplaceEngine.countMatchesInDocument(doc, "دل", matchCase = false))

    val (replacedDoc, count) =
      FindAndReplaceEngine.replaceInDocument(
        document = doc,
        query = "Dawn",
        replacement = "Twilight",
        matchCase = true,
      )
    assertEquals(2, count)
    assertEquals(
      "Twilight broke over Twilight Valley; dawn light shone.",
      replacedDoc.blocks[0].text,
    )
    assertEquals("Morning dawn sketch", replacedDoc.blocks[3].imageCaption)

    val (urduReplaced, urduCount) =
      FindAndReplaceEngine.replaceInDocument(
        document = replacedDoc,
        query = "دل",
        replacement = "قلب",
        matchCase = false,
      )
    assertEquals(2, urduCount)
    assertTrue(urduReplaced.blocks[1].text.contains("قلبِ ناداں"))
    assertTrue(urduReplaced.blocks[1].text.contains("قلب کی بات"))
  }

  @Test
  fun `analyzeChapters combines unsaved active document with persisted chapters`() {
    val ch1SavedDoc =
      RichDocument(
        blocks = listOf(DocumentBlockNode(id = "c1", text = "Old chapter draft without target"))
      )
    val ch1ActiveUnsavedDoc =
      RichDocument(
        blocks = listOf(DocumentBlockNode(id = "c1", text = "Shayari shines in fresh draft"))
      )
    val ch2Doc =
      RichDocument(
        blocks = listOf(DocumentBlockNode(id = "c2", text = "Another shayari and shayari verse"))
      )

    val chapters =
      listOf(
        Chapter(
          id = "ch-1",
          bookId = "bk-1",
          title = "Bab 1",
          orderIndex = 0,
          contentJson = RichDocumentCodec.encodeToTipTapJson(ch1SavedDoc),
          createdAtMillis = 1L,
          updatedAtMillis = 1L,
        ),
        Chapter(
          id = "ch-2",
          bookId = "bk-1",
          title = "Bab 2",
          orderIndex = 1,
          contentJson = RichDocumentCodec.encodeToTipTapJson(ch2Doc),
          createdAtMillis = 1L,
          updatedAtMillis = 1L,
        ),
      )

    val summary =
      FindAndReplaceEngine.analyzeChapters(
        chapters = chapters,
        activeChapterId = "ch-1",
        activeDocument = ch1ActiveUnsavedDoc,
        query = "shayari",
        matchCase = false,
      )

    assertEquals(1, summary.activeChapterMatches)
    assertEquals(3, summary.totalBookMatches)
    assertEquals(2, summary.chapterHits.size)
    assertEquals("Bab 1", summary.chapterHits[0].chapterTitle)
    assertEquals(1, summary.chapterHits[0].matchCount)
    assertEquals("Bab 2", summary.chapterHits[1].chapterTitle)
    assertEquals(2, summary.chapterHits[1].matchCount)
  }
}
