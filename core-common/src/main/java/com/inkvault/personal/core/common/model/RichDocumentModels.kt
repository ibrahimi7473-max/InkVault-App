package com.inkvault.personal.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class DocumentBlockType {
  PARAGRAPH,
  HEADING,
  BLOCKQUOTE,
  BULLET_LIST_ITEM,
  ORDERED_LIST_ITEM,
  IMAGE,
  PAGE_BREAK,
}

@Serializable
enum class ParagraphDirection {
  AUTO,
  RTL,
  LTR,
}

@Serializable
enum class TextAlignment {
  START,
  CENTER,
  END,
  JUSTIFY,
}

@Serializable
data class InlineFormatting(
  val bold: Boolean = false,
  val italic: Boolean = false,
  val underline: Boolean = false,
  val textColorHex: String? = null,
  val highlightHex: String? = null,
  val linkUrl: String? = null,
)

@Serializable
data class DocumentBlockNode(
  val id: String,
  val type: DocumentBlockType = DocumentBlockType.PARAGRAPH,
  val text: String = "",
  val headingLevel: Int = 1, // 1..4 when type == HEADING
  val direction: ParagraphDirection = ParagraphDirection.AUTO,
  val alignment: TextAlignment = TextAlignment.START,
  val fontId: String? = null, // null = inherit document default font
  val fontSizeSp: Float? = null, // null = inherit document default size
  val formatting: InlineFormatting = InlineFormatting(),
  val imagePath: String? = null,
  val imageCaption: String = "",
  val orderedNumber: Int = 1,
)

@Serializable
data class DocumentPreferences(
  val fontId: String = "noto_nastaliq_urdu",
  val fontSizeSp: Float = 19f,
  val lineSpacingMultiplier: Float = 1.65f,
  val paragraphSpacingDp: Float = 12f,
  val horizontalMarginDp: Float = 20f,
  val defaultDirection: ParagraphDirection = ParagraphDirection.AUTO,
)

@Serializable
data class RichDocument(
  val version: Int = 1,
  val preferences: DocumentPreferences = DocumentPreferences(),
  val blocks: List<DocumentBlockNode> = emptyList(),
)

@Serializable
data class EditorDraftCheckpoint(
  val chapterId: String,
  val bookId: String,
  val chapterTitle: String,
  val contentJson: String,
  val updatedAtMillis: Long,
)
