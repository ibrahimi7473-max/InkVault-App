package com.inkvault.personal.feature.importdoc

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ScriptDirection
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentImportTest {

  @Test
  fun `markdown parser splits headings preserves formatting and detects urdu rtl`() {
    val md =
      """
      # دیباچہ
      یہ ایک *خوبصورت* اور **اہم** تحریر ہے۔

      > ستاروں سے آگے جہاں اور بھی ہیں

      # Chapter Two
      - First item
      - Second item
      """
        .trimIndent()

    val preview =
      DocumentImportParser.parseTextOrMarkdown(
        titleHint = "Kulliyat",
        sourceName = "kulliyat.md",
        rawText = md,
        format = ImportFormat.MARKDOWN,
        splitMode = ChapterSplitMode.BY_HEADINGS,
      )

    assertEquals(2, preview.chapters.size)
    assertEquals("دیباچہ", preview.chapters[0].title)
    assertEquals(ScriptDirection.URDU_RTL, preview.chapters[0].scriptDirection)
    assertTrue(preview.chapters[0].blocks.any { it.type == DocumentBlockType.BLOCKQUOTE })
    val firstPara = preview.chapters[0].blocks.first { it.type == DocumentBlockType.PARAGRAPH }
    assertTrue(firstPara.formatting.italic || firstPara.formatting.bold)

    assertEquals("Chapter Two", preview.chapters[1].title)
    assertTrue(preview.chapters[1].blocks.any { it.type == DocumentBlockType.BULLET_LIST_ITEM })
  }

  @Test
  fun `docx parser extracts document xml paragraphs formatting and bidi script`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val docxFile = File(context.cacheDir, "sample_${System.nanoTime()}.docx")
    try {
      val docXml =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:body>
            <w:p>
              <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
              <w:r><w:t>Preface Chapter</w:t></w:r>
            </w:p>
            <w:p>
              <w:r>
                <w:rPr><w:b/></w:rPr>
                <w:t>Bold insight</w:t>
              </w:r>
              <w:r><w:t> in the opening paragraph.</w:t></w:r>
            </w:p>
            <w:p>
              <w:pPr><w:bidi/></w:pPr>
              <w:r><w:t>محبت اور روشنی کا سفر</w:t></w:r>
            </w:p>
          </w:body>
        </w:document>
        """
          .trimIndent()

      ZipOutputStream(docxFile.outputStream()).use { zip ->
        zip.putNextEntry(ZipEntry("word/document.xml"))
        zip.write(docXml.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }

      val preview =
        DocumentImportParser.parseFromUri(
          context = context,
          uri = Uri.fromFile(docxFile),
          splitMode = ChapterSplitMode.BY_HEADINGS,
        )

      assertEquals(ImportFormat.DOCX, preview.sourceFormat)
      assertEquals(1, preview.chapters.size)
      assertEquals("Preface Chapter", preview.chapters[0].title)
      assertTrue(preview.totalWordCount >= 8)
      assertFalse(preview.requiresOcrFallback)
    } finally {
      docxFile.delete()
    }
  }

  @Test
  fun `pdf text stream extraction identifies selectable text and flags empty scans for ocr`() {
    val textPdfBytes =
      """
      %PDF-1.4
      1 0 obj << /Length 48 >> stream
      BT (InkVault digital manuscript) Tj ET
      endstream endobj
      """.trimIndent().toByteArray(Charsets.ISO_8859_1)

    val extracted = DocumentImportParser.extractSelectableTextFromPdfBytes(textPdfBytes)
    assertTrue(extracted.contains("InkVault digital manuscript"))

    val scannedPdfBytes = "%PDF-1.4\n1 0 obj << /Type /Page >> endobj".toByteArray(Charsets.ISO_8859_1)
    assertTrue(DocumentImportParser.extractSelectableTextFromPdfBytes(scannedPdfBytes).isBlank())
  }
}
