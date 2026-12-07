package com.inkvault.personal.core.common.model

import java.util.UUID
import kotlin.math.ceil
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Bidirectional codec between InkVault's [RichDocument] AST and TipTap/ProseMirror JSON (`{"type":"doc","content":[...]}`).
 */
object RichDocumentCodec {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private val WORD_REGEX = Regex("[\\p{L}\\p{N}\\u0600-\\u06FF]+")

  fun createEmpty(
    defaultScript: ScriptDirection = ScriptDirection.MIXED,
    defaultFontId: String = "noto_nastaliq_urdu",
  ): RichDocument {
    val dir =
      when (defaultScript) {
        ScriptDirection.URDU_RTL -> ParagraphDirection.RTL
        ScriptDirection.ENGLISH_LTR,
        ScriptDirection.ROMAN_URDU_LTR -> ParagraphDirection.LTR
        ScriptDirection.MIXED -> ParagraphDirection.AUTO
      }
    return RichDocument(
      preferences =
        DocumentPreferences(
          fontId = defaultFontId,
          fontSizeSp = if (defaultFontId == "noto_nastaliq_urdu") 20f else 17f,
          lineSpacingMultiplier = if (defaultFontId == "noto_nastaliq_urdu") 1.85f else 1.55f,
          defaultDirection = dir,
        ),
      blocks =
        listOf(
          DocumentBlockNode(
            id = UUID.randomUUID().toString(),
            type = DocumentBlockType.PARAGRAPH,
            text = "",
            direction = dir,
          )
        ),
    )
  }

  fun encodeToTipTapJson(document: RichDocument): String {
    val prefs = document.preferences
    val safeBlocks =
      document.blocks.ifEmpty {
        listOf(
          DocumentBlockNode(
            id = UUID.randomUUID().toString(),
            type = DocumentBlockType.PARAGRAPH,
            direction = prefs.defaultDirection,
          )
        )
      }

    var orderedIndex = 0
    val contentArray = buildJsonArray {
      var i = 0
      while (i < safeBlocks.size) {
        val block = safeBlocks[i]
        when (block.type) {
          DocumentBlockType.BULLET_LIST_ITEM -> {
            val items = mutableListOf<DocumentBlockNode>()
            while (i < safeBlocks.size && safeBlocks[i].type == DocumentBlockType.BULLET_LIST_ITEM) {
              items.add(safeBlocks[i])
              i++
            }
            add(
              buildJsonObject {
                put("type", "bulletList")
                put("content", buildJsonArray { items.forEach { add(encodeListItem(it)) } })
              }
            )
          }
          DocumentBlockType.ORDERED_LIST_ITEM -> {
            val items = mutableListOf<DocumentBlockNode>()
            while (i < safeBlocks.size && safeBlocks[i].type == DocumentBlockType.ORDERED_LIST_ITEM) {
              orderedIndex++
              items.add(safeBlocks[i].copy(orderedNumber = orderedIndex))
              i++
            }
            add(
              buildJsonObject {
                put("type", "orderedList")
                put("content", buildJsonArray { items.forEach { add(encodeListItem(it)) } })
              }
            )
          }
          DocumentBlockType.BLOCKQUOTE -> {
            orderedIndex = 0
            add(
              buildJsonObject {
                put("type", "blockquote")
                put("attrs", encodeBlockAttrs(block))
                put("content", buildJsonArray { add(encodeParagraphNode(block, typeOverride = "paragraph")) })
              }
            )
            i++
          }
          DocumentBlockType.HEADING -> {
            orderedIndex = 0
            add(encodeParagraphNode(block, typeOverride = "heading"))
            i++
          }
          DocumentBlockType.PARAGRAPH -> {
            orderedIndex = 0
            add(encodeParagraphNode(block, typeOverride = "paragraph"))
            i++
          }
          DocumentBlockType.IMAGE -> {
            orderedIndex = 0
            add(
              buildJsonObject {
                put("type", "image")
                put(
                  "attrs",
                  buildJsonObject {
                    put("id", block.id)
                    put("src", block.imagePath.orEmpty())
                    put("caption", block.imageCaption)
                    put("dir", block.direction.toHtmlDir())
                    put("textAlign", block.alignment.toCssAlign())
                  },
                )
              }
            )
            i++
          }
          DocumentBlockType.PAGE_BREAK -> {
            orderedIndex = 0
            add(
              buildJsonObject {
                put("type", "pageBreak")
                put("attrs", buildJsonObject { put("id", block.id) })
              }
            )
            i++
          }
        }
      }
    }

    val root = buildJsonObject {
      put("type", "doc")
      put(
        "attrs",
        buildJsonObject {
          put("version", document.version)
          put("fontId", prefs.fontId)
          put("fontSizeSp", prefs.fontSizeSp)
          put("lineSpacingMultiplier", prefs.lineSpacingMultiplier)
          put("paragraphSpacingDp", prefs.paragraphSpacingDp)
          put("horizontalMarginDp", prefs.horizontalMarginDp)
          put("defaultDir", prefs.defaultDirection.toHtmlDir())
        },
      )
      put("content", contentArray)
    }
    return root.toString()
  }

  fun decodeFromTipTapJson(
    rawJson: String,
    fallbackScript: ScriptDirection = ScriptDirection.MIXED,
    fallbackFontId: String = "noto_nastaliq_urdu",
  ): RichDocument {
    if (rawJson.isBlank()) return createEmpty(fallbackScript, fallbackFontId)
    return runCatching {
      val root = json.parseToJsonElement(rawJson).jsonObject
      val rootAttrs = root["attrs"]?.jsonObject
      val prefs =
        DocumentPreferences(
          fontId = rootAttrs?.get("fontId")?.jsonPrimitive?.contentOrNull ?: fallbackFontId,
          fontSizeSp = rootAttrs?.get("fontSizeSp")?.jsonPrimitive?.floatOrNull ?: 19f,
          lineSpacingMultiplier =
            rootAttrs?.get("lineSpacingMultiplier")?.jsonPrimitive?.floatOrNull ?: 1.65f,
          paragraphSpacingDp =
            rootAttrs?.get("paragraphSpacingDp")?.jsonPrimitive?.floatOrNull ?: 12f,
          horizontalMarginDp =
            rootAttrs?.get("horizontalMarginDp")?.jsonPrimitive?.floatOrNull ?: 20f,
          defaultDirection =
            parseDirection(rootAttrs?.get("defaultDir")?.jsonPrimitive?.contentOrNull),
        )

      val blocks = mutableListOf<DocumentBlockNode>()
      val content = root["content"]?.jsonArray.orEmpty()
      content.forEach { elem ->
        val obj = elem.jsonObject
        parseTopLevelNode(obj, blocks)
      }

      if (blocks.isEmpty()) {
        blocks.add(
          DocumentBlockNode(
            id = UUID.randomUUID().toString(),
            type = DocumentBlockType.PARAGRAPH,
            direction = prefs.defaultDirection,
          )
        )
      }

      RichDocument(
        version = rootAttrs?.get("version")?.jsonPrimitive?.intOrNull ?: 1,
        preferences = prefs,
        blocks = blocks,
      )
    }.getOrElse {
      // Fallback: treat plain text safely without losing user content
      RichDocument(
        preferences = DocumentPreferences(fontId = fallbackFontId),
        blocks =
          listOf(
            DocumentBlockNode(
              id = UUID.randomUUID().toString(),
              type = DocumentBlockType.PARAGRAPH,
              text = rawJson,
            )
          ),
      )
    }
  }

  fun extractPlainTextPreview(document: RichDocument, maxLength: Int = 220): String {
    val joined =
      document.blocks
        .mapNotNull { block ->
          when (block.type) {
            DocumentBlockType.IMAGE ->
              block.imageCaption.takeIf { it.isNotBlank() }?.let { "[Image: $it]" }
            DocumentBlockType.PAGE_BREAK -> null
            else -> block.text.takeIf { it.isNotBlank() }
          }
        }
        .joinToString("\n")
        .trim()
    return if (joined.length <= maxLength) joined else joined.take(maxLength).trimEnd() + "…"
  }

  fun extractAllSearchableText(document: RichDocument): String =
    document.blocks
      .mapNotNull { block ->
        when (block.type) {
          DocumentBlockType.IMAGE -> block.imageCaption.takeIf { it.isNotBlank() }
          DocumentBlockType.PAGE_BREAK -> null
          else -> block.text.takeIf { it.isNotBlank() }
        }
      }
      .joinToString(" ")
      .trim()

  fun countWords(document: RichDocument): Int =
    document.blocks.sumOf { block ->
      when (block.type) {
        DocumentBlockType.PAGE_BREAK -> 0
        DocumentBlockType.IMAGE -> WORD_REGEX.findAll(block.imageCaption).count()
        else -> WORD_REGEX.findAll(block.text).count()
      }
    }

  fun estimatePageCount(document: RichDocument): Int {
    val manualBreaks = document.blocks.count { it.type == DocumentBlockType.PAGE_BREAK }
    val words = countWords(document)
    val imageWeight = document.blocks.count { it.type == DocumentBlockType.IMAGE } * 60
    val effectiveWords = words + imageWeight
    val wordPages = maxOf(1, ceil(effectiveWords / 230.0).toInt())
    return maxOf(wordPages, manualBreaks + 1)
  }

  private fun parseTopLevelNode(obj: JsonObject, out: MutableList<DocumentBlockNode>) {
    val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val attrs = obj["attrs"]?.jsonObject
    when (type) {
      "heading" -> {
        out.add(parseTextBlock(obj, DocumentBlockType.HEADING, attrs))
      }
      "paragraph" -> {
        out.add(parseTextBlock(obj, DocumentBlockType.PARAGRAPH, attrs))
      }
      "blockquote" -> {
        val children = obj["content"]?.jsonArray.orEmpty()
        if (children.isEmpty()) {
          out.add(parseTextBlock(obj, DocumentBlockType.BLOCKQUOTE, attrs))
        } else {
          children.forEach { child ->
            val childObj = child.jsonObject
            val childAttrs = childObj["attrs"]?.jsonObject ?: attrs
            out.add(parseTextBlock(childObj, DocumentBlockType.BLOCKQUOTE, childAttrs))
          }
        }
      }
      "bulletList" -> {
        obj["content"]?.jsonArray.orEmpty().forEach { liElem ->
          parseListItem(liElem.jsonObject, DocumentBlockType.BULLET_LIST_ITEM, 1, out)
        }
      }
      "orderedList" -> {
        obj["content"]?.jsonArray.orEmpty().forEachIndexed { idx, liElem ->
          parseListItem(liElem.jsonObject, DocumentBlockType.ORDERED_LIST_ITEM, idx + 1, out)
        }
      }
      "image" -> {
        out.add(
          DocumentBlockNode(
            id = attrs?.get("id")?.jsonPrimitive?.contentOrNull ?: UUID.randomUUID().toString(),
            type = DocumentBlockType.IMAGE,
            direction = parseDirection(attrs?.get("dir")?.jsonPrimitive?.contentOrNull),
            alignment = parseAlignment(attrs?.get("textAlign")?.jsonPrimitive?.contentOrNull),
            imagePath = attrs?.get("src")?.jsonPrimitive?.contentOrNull,
            imageCaption = attrs?.get("caption")?.jsonPrimitive?.contentOrNull.orEmpty(),
          )
        )
      }
      "pageBreak",
      "horizontalRule" -> {
        out.add(
          DocumentBlockNode(
            id = attrs?.get("id")?.jsonPrimitive?.contentOrNull ?: UUID.randomUUID().toString(),
            type = DocumentBlockType.PAGE_BREAK,
          )
        )
      }
      else -> {
        if (obj["content"] != null || obj["text"] != null) {
          out.add(parseTextBlock(obj, DocumentBlockType.PARAGRAPH, attrs))
        }
      }
    }
  }

  private fun parseListItem(
    liObj: JsonObject,
    blockType: DocumentBlockType,
    number: Int,
    out: MutableList<DocumentBlockNode>,
  ) {
    val children = liObj["content"]?.jsonArray.orEmpty()
    if (children.isEmpty()) {
      out.add(
        parseTextBlock(liObj, blockType, liObj["attrs"]?.jsonObject).copy(orderedNumber = number)
      )
    } else {
      children.forEach { child ->
        val childObj = child.jsonObject
        val attrs = childObj["attrs"]?.jsonObject ?: liObj["attrs"]?.jsonObject
        out.add(parseTextBlock(childObj, blockType, attrs).copy(orderedNumber = number))
      }
    }
  }

  private fun parseTextBlock(
    nodeObj: JsonObject,
    type: DocumentBlockType,
    attrs: JsonObject?,
  ): DocumentBlockNode {
    val (text, formatting) = extractInlineTextAndFormatting(nodeObj["content"]?.jsonArray)
    val fallbackText = nodeObj["text"]?.jsonPrimitive?.contentOrNull
    return DocumentBlockNode(
      id = attrs?.get("id")?.jsonPrimitive?.contentOrNull ?: UUID.randomUUID().toString(),
      type = type,
      text = fallbackText ?: text,
      headingLevel = (attrs?.get("level")?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 4),
      direction = parseDirection(attrs?.get("dir")?.jsonPrimitive?.contentOrNull),
      alignment = parseAlignment(attrs?.get("textAlign")?.jsonPrimitive?.contentOrNull),
      fontId = attrs?.get("fontId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
      fontSizeSp = attrs?.get("fontSizeSp")?.jsonPrimitive?.floatOrNull,
      formatting = formatting,
    )
  }

  private fun extractInlineTextAndFormatting(contentArray: JsonArray?): Pair<String, InlineFormatting> {
    if (contentArray == null || contentArray.isEmpty()) return "" to InlineFormatting()
    val sb = StringBuilder()
    var bold = false
    var italic = false
    var underline = false
    var textColor: String? = null
    var highlight: String? = null
    var linkUrl: String? = null

    contentArray.forEach { elem ->
      val obj = elem.jsonObject
      when (obj["type"]?.jsonPrimitive?.contentOrNull) {
        "hardBreak" -> sb.append('\n')
        "text" -> {
          sb.append(obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
          obj["marks"]?.jsonArray.orEmpty().forEach { markElem ->
            val mark = markElem.jsonObject
            val markType = mark["type"]?.jsonPrimitive?.contentOrNull
            val markAttrs = mark["attrs"]?.jsonObject
            when (markType) {
              "bold" -> bold = true
              "italic" -> italic = true
              "underline" -> underline = true
              "textStyle" -> {
                markAttrs?.get("color")?.jsonPrimitive?.contentOrNull?.let { textColor = it }
              }
              "highlight" -> {
                markAttrs?.get("color")?.jsonPrimitive?.contentOrNull?.let { highlight = it }
              }
              "link" -> {
                markAttrs?.get("href")?.jsonPrimitive?.contentOrNull?.let { linkUrl = it }
              }
            }
          }
        }
      }
    }
    return sb.toString() to
      InlineFormatting(
        bold = bold,
        italic = italic,
        underline = underline,
        textColorHex = textColor,
        highlightHex = highlight,
        linkUrl = linkUrl,
      )
  }

  private fun encodeListItem(block: DocumentBlockNode): JsonObject = buildJsonObject {
    put("type", "listItem")
    put("content", buildJsonArray { add(encodeParagraphNode(block, typeOverride = "paragraph")) })
  }

  private fun encodeParagraphNode(block: DocumentBlockNode, typeOverride: String): JsonObject =
    buildJsonObject {
      put("type", typeOverride)
      put("attrs", encodeBlockAttrs(block))
      if (block.text.isNotEmpty()) {
        val marks = buildMarksArray(block.formatting)
        put(
          "content",
          buildJsonArray {
            add(
              buildJsonObject {
                put("type", "text")
                put("text", block.text)
                if (marks.isNotEmpty()) put("marks", marks)
              }
            )
          },
        )
      }
    }

  private fun encodeBlockAttrs(block: DocumentBlockNode): JsonObject = buildJsonObject {
    put("id", block.id)
    put("dir", block.direction.toHtmlDir())
    put("textAlign", block.alignment.toCssAlign())
    if (block.type == DocumentBlockType.HEADING) {
      put("level", block.headingLevel.coerceIn(1, 4))
    }
    if (block.fontId != null) put("fontId", block.fontId)
    if (block.fontSizeSp != null) put("fontSizeSp", block.fontSizeSp)
  }

  private fun buildMarksArray(fmt: InlineFormatting): JsonArray = buildJsonArray {
    if (fmt.bold) add(buildJsonObject { put("type", "bold") })
    if (fmt.italic) add(buildJsonObject { put("type", "italic") })
    if (fmt.underline) add(buildJsonObject { put("type", "underline") })
    if (!fmt.textColorHex.isNullOrBlank()) {
      add(
        buildJsonObject {
          put("type", "textStyle")
          put("attrs", buildJsonObject { put("color", fmt.textColorHex) })
        }
      )
    }
    if (!fmt.highlightHex.isNullOrBlank()) {
      add(
        buildJsonObject {
          put("type", "highlight")
          put("attrs", buildJsonObject { put("color", fmt.highlightHex) })
        }
      )
    }
    if (!fmt.linkUrl.isNullOrBlank()) {
      add(
        buildJsonObject {
          put("type", "link")
          put("attrs", buildJsonObject { put("href", fmt.linkUrl) })
        }
      )
    }
  }

  private fun ParagraphDirection.toHtmlDir(): String =
    when (this) {
      ParagraphDirection.AUTO -> "auto"
      ParagraphDirection.RTL -> "rtl"
      ParagraphDirection.LTR -> "ltr"
    }

  private fun TextAlignment.toCssAlign(): String =
    when (this) {
      TextAlignment.START -> "start"
      TextAlignment.CENTER -> "center"
      TextAlignment.END -> "end"
      TextAlignment.JUSTIFY -> "justify"
    }

  private fun parseDirection(raw: String?): ParagraphDirection =
    when (raw?.lowercase()) {
      "rtl" -> ParagraphDirection.RTL
      "ltr" -> ParagraphDirection.LTR
      else -> ParagraphDirection.AUTO
    }

  private fun parseAlignment(raw: String?): TextAlignment =
    when (raw?.lowercase()) {
      "center" -> TextAlignment.CENTER
      "end",
      "right" -> TextAlignment.END
      "justify" -> TextAlignment.JUSTIFY
      else -> TextAlignment.START
    }
}
