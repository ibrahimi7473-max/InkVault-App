package com.inkvault.personal.feature.publish

import com.inkvault.personal.core.common.model.AuthorProfile
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.InlineFormatting
import com.inkvault.personal.core.common.model.ManuscriptExportFormat
import com.inkvault.personal.core.common.model.ManuscriptExportOptions
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.feature.importdoc.ChapterSplitMode
import com.inkvault.personal.feature.importdoc.DocumentImportParser
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PublishAndInsightsTest {

  private fun sampleBookAndChapters(): Pair<Book, List<Chapter>> {
    val now = 1_700_000_000_000L
    val book =
      Book(
        id = "book-publish-1",
        title = "Diwan-e-Safar",
        subtitle = "Selected Ghazals & Notes",
        author = "",
        description = "Bilingual private collection.",
        status = BookStatus.COMPLETED,
        primaryScript = ScriptDirection.MIXED,
        createdAtMillis = now,
        updatedAtMillis = now,
        pageCountEstimate = 12,
      )
    val doc1 =
      RichDocument(
        blocks =
          listOf(
            DocumentBlockNode(
              id = "b1",
              type = DocumentBlockType.PARAGRAPH,
              text = "ستاروں سے آگے جہاں اور بھی ہیں",
              direction = ParagraphDirection.RTL,
              formatting = InlineFormatting(bold = true),
            ),
            DocumentBlockNode(
              id = "b2",
              type = DocumentBlockType.BLOCKQUOTE,
              text = "Beyond the stars lie undiscovered worlds.",
              direction = ParagraphDirection.LTR,
              formatting = InlineFormatting(italic = true),
            ),
          )
      )
    val ch1 =
      Chapter(
        id = "ch-1",
        bookId = book.id,
        title = "Ghazal One",
        orderIndex = 0,
        contentJson = RichDocumentCodec.encodeToTipTapJson(doc1),
        wordCount = 13,
        scriptDirection = ScriptDirection.MIXED,
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    val doc2 =
      RichDocument(
        blocks =
          listOf(
            DocumentBlockNode(
              id = "b3",
              type = DocumentBlockType.PARAGRAPH,
              text = "Final reflections on solitude and craft.",
              direction = ParagraphDirection.LTR,
            )
          )
      )
    val ch2 =
      Chapter(
        id = "ch-2",
        bookId = book.id,
        title = "Epilogue",
        orderIndex = 1,
        contentJson = RichDocumentCodec.encodeToTipTapJson(doc2),
        wordCount = 6,
        scriptDirection = ScriptDirection.ENGLISH_LTR,
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    return book to listOf(ch1, ch2)
  }

  @Test
  fun docxExportBuildsValidOoxmlZipWithBidiAndRoundTripsThroughImporter() {
    val (book, chapters) = sampleBookAndChapters()
    val profile = AuthorProfile(authorName = "Ibrahim", penName = "Safar", vaultSignature = "InkVault Press")
    val outDir = Files.createTempDirectory("inkvault_pub_docx").toFile()

    val artifact =
      ManuscriptExportEngine.exportManuscript(
        book = book,
        chapters = chapters,
        authorProfile = profile,
        options = ManuscriptExportOptions(format = ManuscriptExportFormat.DOCX),
        exportsDirectory = outDir,
      )

    val outFile = File(artifact.filePath)
    assertTrue(outFile.exists() && outFile.length() > 0L)
    assertEquals(64, artifact.sha256Checksum.length)
    assertEquals(19, artifact.wordCount)

    // Verify OOXML structure contains <w:bidi/> and document.xml
    var foundDocXml = false
    var docXmlText = ""
    ZipInputStream(outFile.inputStream()).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: break
        if (entry.name == "word/document.xml") {
          foundDocXml = true
          docXmlText = zip.readBytes().toString(Charsets.UTF_8)
        }
        zip.closeEntry()
      }
    }
    assertTrue(foundDocXml)
    assertTrue(docXmlText.contains("<w:bidi/>"))
    assertTrue(docXmlText.contains("Ibrahim (Safar)"))

    // Round-trip parse with DocumentImportParser
    val reimported =
      DocumentImportParser.parseDocxStream(
        titleHint = "Diwan-e-Safar",
        sourceName = artifact.fileName,
        stream = ByteArrayInputStream(outFile.readBytes()),
        splitMode = ChapterSplitMode.BY_HEADINGS,
      )
    assertTrue(reimported.chapters.any { it.title == "Ghazal One" })
    assertTrue(reimported.chapters.any { it.title == "Epilogue" })
    val combinedText = reimported.chapters.joinToString("\n") { it.blocks.joinToString("\n") { b -> b.text } }
    assertTrue(combinedText.contains("ستاروں سے آگے"))
    assertTrue(combinedText.contains("Beyond the stars"))
  }

  @Test
  fun markdownAndHtmlAndTextExportsIncludeFrontmatterRtlAndColophon() {
    val (book, chapters) = sampleBookAndChapters()
    val profile = AuthorProfile(authorName = "Ibrahim", vaultSignature = "InkVault Studio")
    val outDir = Files.createTempDirectory("inkvault_pub_formats").toFile()

    val mdArtifact =
      ManuscriptExportEngine.exportManuscript(
        book = book,
        chapters = chapters,
        authorProfile = profile,
        options = ManuscriptExportOptions(format = ManuscriptExportFormat.MARKDOWN),
        exportsDirectory = outDir,
      )
    val md = File(mdArtifact.filePath).readText(Charsets.UTF_8)
    assertTrue(md.contains("author: \"Ibrahim\""))
    assertTrue(md.contains("## Table of Contents"))
    assertTrue(md.contains("> *Beyond the stars"))
    assertTrue(md.contains("InkVault Studio"))

    val htmlArtifact =
      ManuscriptExportEngine.exportManuscript(
        book = book,
        chapters = chapters,
        authorProfile = profile,
        options = ManuscriptExportOptions(format = ManuscriptExportFormat.HTML),
        exportsDirectory = outDir,
      )
    val html = File(htmlArtifact.filePath).readText(Charsets.UTF_8)
    assertTrue(html.contains("dir=\"rtl\""))
    assertTrue(html.contains("<!DOCTYPE html>"))
    assertTrue(html.contains("By Ibrahim"))

    val txtArtifact =
      ManuscriptExportEngine.exportManuscript(
        book = book,
        chapters = chapters,
        authorProfile = profile,
        options = ManuscriptExportOptions(format = ManuscriptExportFormat.TXT),
        exportsDirectory = outDir,
      )
    val txt = File(txtArtifact.filePath).readText(Charsets.UTF_8)
    assertTrue(txt.contains("TABLE OF CONTENTS"))
    assertTrue(txt.contains("Diwan-e-Safar"))
  }

  @Test
  fun vaultInsightsCalculatorComputesScriptBreakdownAndReadingTotals() {
    val now = 1_700_000_000_000L
    val books =
      listOf(
        Book(
          id = "b-urdu",
          title = "Urdu Diwan",
          status = BookStatus.DRAFT,
          primaryScript = ScriptDirection.URDU_RTL,
          pageCountEstimate = 10,
          createdAtMillis = now,
          updatedAtMillis = now,
        ),
        Book(
          id = "b-eng",
          title = "Novel Draft",
          status = BookStatus.COMPLETED,
          primaryScript = ScriptDirection.ENGLISH_LTR,
          pageCountEstimate = 20,
          createdAtMillis = now,
          updatedAtMillis = now,
        ),
        Book(
          id = "b-trash",
          title = "Deleted Book",
          status = BookStatus.DELETED,
          primaryScript = ScriptDirection.ENGLISH_LTR,
          pageCountEstimate = 99,
          createdAtMillis = now,
          updatedAtMillis = now,
        ),
      )
    val chapters =
      listOf(
        Chapter(
          id = "c1",
          bookId = "b-urdu",
          title = "One",
          orderIndex = 0,
          contentJson = "{}",
          wordCount = 300,
          createdAtMillis = now,
          updatedAtMillis = now,
        ),
        Chapter(
          id = "c2",
          bookId = "b-eng",
          title = "Two",
          orderIndex = 0,
          contentJson = "{}",
          wordCount = 700,
          createdAtMillis = now,
          updatedAtMillis = now,
        ),
        Chapter(
          id = "c3",
          bookId = "b-trash",
          title = "Trash Ch",
          orderIndex = 0,
          contentJson = "{}",
          wordCount = 5000,
          createdAtMillis = now,
          updatedAtMillis = now,
        ),
      )
    val progress =
      listOf(
        ReadingProgress(
          bookId = "b-eng",
          lastChapterId = "c2",
          lastPageIndex = 2,
          totalPagesSnapshot = 20,
          totalReadingSeconds = 1800L,
        )
      )
    val bookmarks =
      listOf(
        Bookmark(
          id = "bm1",
          bookId = "b-eng",
          chapterId = "c2",
          pageIndex = 1,
          createdAtMillis = now,
        )
      )
    val captures = listOf(CaptureItem(id = "cap1", body = "Idea", createdAtMillis = now))

    val summary =
      VaultInsightsCalculator.computeSummary(
        books = books,
        chapters = chapters,
        readingProgressList = progress,
        bookmarks = bookmarks,
        captures = captures,
      )

    assertEquals(2, summary.activeBooksCount)
    assertEquals(1, summary.draftBooksCount)
    assertEquals(1, summary.completedBooksCount)
    assertEquals(1000, summary.totalWordsCount)
    assertEquals(30, summary.totalEstimatedPages)
    assertEquals(1800L, summary.totalReadingSeconds)
    assertEquals(1, summary.totalBookmarksCount)
    assertEquals(1, summary.totalCapturesCount)
    assertEquals("b-eng", summary.topManuscripts.first().bookId)
    assertEquals(70, summary.scriptDistribution.first { it.script == ScriptDirection.ENGLISH_LTR }.sharePercent)
    assertEquals(30, summary.scriptDistribution.first { it.script == ScriptDirection.URDU_RTL }.sharePercent)
  }
}
