package com.inkvault.personal.core.common

import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.DocumentPreferences
import com.inkvault.personal.core.common.model.InlineFormatting
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.TextAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichDocumentCodecTest {

  @Test
  fun `encode and decode preserves multilingual TipTap AST and formatting marks`() {
    val doc =
      RichDocument(
        version = 1,
        preferences =
          DocumentPreferences(
            fontId = "noto_nastaliq_urdu",
            fontSizeSp = 21f,
            lineSpacingMultiplier = 1.9f,
            paragraphSpacingDp = 14f,
            horizontalMarginDp = 24f,
            defaultDirection = ParagraphDirection.AUTO,
          ),
        blocks =
          listOf(
            DocumentBlockNode(
              id = "h1",
              type = DocumentBlockType.HEADING,
              text = "دیوانِ سخن — Preface",
              headingLevel = 2,
              direction = ParagraphDirection.RTL,
              alignment = TextAlignment.CENTER,
              formatting = InlineFormatting(bold = true, textColorHex = "#C8A252"),
            ),
            DocumentBlockNode(
              id = "p1",
              type = DocumentBlockType.PARAGRAPH,
              text = "دلِ ناداں تجھے ہوا کیا ہے",
              direction = ParagraphDirection.RTL,
              alignment = TextAlignment.END,
              fontId = "noto_nastaliq_urdu",
              formatting =
                InlineFormatting(
                  italic = true,
                  underline = true,
                  highlightHex = "#332812",
                  linkUrl = "https://inkvault.local/ghalib",
                ),
            ),
            DocumentBlockNode(
              id = "q1",
              type = DocumentBlockType.BLOCKQUOTE,
              text = "Hazaron khwahishen aisi ke har khwahish pe dam nikle",
              direction = ParagraphDirection.LTR,
            ),
            DocumentBlockNode(
              id = "b1",
              type = DocumentBlockType.BULLET_LIST_ITEM,
              text = "First verse note",
              direction = ParagraphDirection.LTR,
            ),
            DocumentBlockNode(
              id = "o1",
              type = DocumentBlockType.ORDERED_LIST_ITEM,
              text = "Numbered commentary",
              direction = ParagraphDirection.LTR,
              orderedNumber = 1,
            ),
            DocumentBlockNode(
              id = "img1",
              type = DocumentBlockType.IMAGE,
              imagePath = "/data/user/0/com.inkvault.personal/attachments/page1.jpg",
              imageCaption = "Handwritten folio scan",
              alignment = TextAlignment.CENTER,
            ),
            DocumentBlockNode(
              id = "pb1",
              type = DocumentBlockType.PAGE_BREAK,
            ),
          ),
      )

    val json = RichDocumentCodec.encodeToTipTapJson(doc)
    assertTrue(json.contains("\"type\":\"doc\""))
    assertTrue(json.contains("\"type\":\"bulletList\""))
    assertTrue(json.contains("\"type\":\"orderedList\""))
    assertTrue(json.contains("\"type\":\"pageBreak\""))

    val decoded = RichDocumentCodec.decodeFromTipTapJson(json)
    assertEquals(doc.preferences, decoded.preferences)
    assertEquals(doc.blocks.size, decoded.blocks.size)

    assertEquals(DocumentBlockType.HEADING, decoded.blocks[0].type)
    assertEquals(2, decoded.blocks[0].headingLevel)
    assertEquals(ParagraphDirection.RTL, decoded.blocks[0].direction)
    assertEquals(TextAlignment.CENTER, decoded.blocks[0].alignment)
    assertEquals("#C8A252", decoded.blocks[0].formatting.textColorHex)
    assertTrue(decoded.blocks[0].formatting.bold)

    assertEquals("دلِ ناداں تجھے ہوا کیا ہے", decoded.blocks[1].text)
    assertTrue(decoded.blocks[1].formatting.italic)
    assertTrue(decoded.blocks[1].formatting.underline)
    assertEquals("#332812", decoded.blocks[1].formatting.highlightHex)
    assertEquals("https://inkvault.local/ghalib", decoded.blocks[1].formatting.linkUrl)

    assertEquals(DocumentBlockType.BLOCKQUOTE, decoded.blocks[2].type)
    assertEquals(DocumentBlockType.BULLET_LIST_ITEM, decoded.blocks[3].type)
    assertEquals(DocumentBlockType.ORDERED_LIST_ITEM, decoded.blocks[4].type)
    assertEquals(DocumentBlockType.IMAGE, decoded.blocks[5].type)
    assertEquals("Handwritten folio scan", decoded.blocks[5].imageCaption)
    assertEquals(DocumentBlockType.PAGE_BREAK, decoded.blocks[6].type)
  }

  @Test
  fun `word count page estimate and plain text fallback handle Urdu and English accurately`() {
    val fallback = RichDocumentCodec.decodeFromTipTapJson("Plain legacy text", ScriptDirection.ENGLISH_LTR, "inter")
    assertEquals("Plain legacy text", fallback.blocks.first().text)

    val doc =
      RichDocument(
        blocks =
          listOf(
            DocumentBlockNode(id = "1", text = "شاعری اور ادب کی دنیا"),
            DocumentBlockNode(id = "2", text = "Poetry and prose manuscript"),
            DocumentBlockNode(id = "3", type = DocumentBlockType.PAGE_BREAK),
            DocumentBlockNode(id = "4", type = DocumentBlockType.PAGE_BREAK),
          )
      )
    assertEquals(9, RichDocumentCodec.countWords(doc))
    // 2 page breaks -> at least 3 pages
    assertEquals(3, RichDocumentCodec.estimatePageCount(doc))
    val preview = RichDocumentCodec.extractPlainTextPreview(doc)
    assertTrue(preview.contains("شاعری"))
    assertTrue(preview.contains("manuscript"))
  }
}
