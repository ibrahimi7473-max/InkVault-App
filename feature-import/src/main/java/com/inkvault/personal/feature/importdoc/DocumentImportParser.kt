package com.inkvault.personal.feature.importdoc

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.InlineFormatting
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.ScriptDirection
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

object DocumentImportParser {
  private const val MAX_DOCX_BYTES = 24L * 1024L * 1024L
  private const val MAX_DOCX_ENTRIES = 500
  private val WORD_REGEX = Regex("[\\p{L}\\p{N}\\u0600-\\u06FF]+")
  private val ORDERED_LIST_REGEX = Regex("^(\\d+)[.)]\\s+(.+)$")
  private val CHAPTER_HEADER_REGEX =
    Regex("^(chapter\\s+\\d+|bab\\b|باب\\s+.*|فصل\\s+.*)$", RegexOption.IGNORE_CASE)
  private val ROMAN_URDU_HINT_WORDS =
    setOf("ishq", "khuda", "shairi", "shayari", "ghazal", "mohabbat", "dil", "yaad", "zindagi", "kitab", "wafa", "safar")

  fun parseFromUri(
    context: Context,
    uri: Uri,
    splitMode: ChapterSplitMode = ChapterSplitMode.BY_HEADINGS,
  ): ImportedDocumentPreview {
    val displayName = resolveDisplayName(context, uri)
    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
    val ext = displayName.substringAfterLast('.', "").lowercase()

    return when {
      ext == "docx" || mime.contains("wordprocessingml") -> {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          parseDocxStream(
            titleHint = displayName.substringBeforeLast('.', displayName),
            sourceName = displayName,
            stream = stream,
            splitMode = splitMode,
          )
        }
          ?: error("Unable to open selected DOCX file.")
      }
      ext == "pdf" || mime == "application/pdf" -> {
        parsePdfUri(context, uri, displayName, splitMode)
      }
      ext == "md" || ext == "markdown" || mime.contains("markdown") -> {
        val text =
          context.contentResolver.openInputStream(uri)?.use {
            it.bufferedReader(Charsets.UTF_8).readText()
          }
            ?: error("Unable to read Markdown document.")
        parseTextOrMarkdown(
          titleHint = displayName.substringBeforeLast('.', displayName),
          sourceName = displayName,
          rawText = text,
          format = ImportFormat.MARKDOWN,
          splitMode = splitMode,
        )
      }
      else -> {
        val text =
          context.contentResolver.openInputStream(uri)?.use {
            it.bufferedReader(Charsets.UTF_8).readText()
          }
            ?: error("Unable to read text document.")
        parseTextOrMarkdown(
          titleHint = displayName.substringBeforeLast('.', displayName),
          sourceName = displayName,
          rawText = text,
          format = ImportFormat.TXT,
          splitMode = splitMode,
        )
      }
    }
  }

  fun parseTextOrMarkdown(
    titleHint: String,
    sourceName: String,
    rawText: String,
    format: ImportFormat,
    splitMode: ChapterSplitMode = ChapterSplitMode.BY_HEADINGS,
  ): ImportedDocumentPreview {
    val cleanTitle = titleHint.trim().ifBlank { "Imported Manuscript" }
    val blocks =
      if (format == ImportFormat.MARKDOWN) {
        parseMarkdownBlocks(rawText)
      } else {
        parsePlainTextBlocks(rawText)
      }

    val chapters =
      partitionBlocksIntoChapters(
        blocks = blocks,
        fallbackChapterTitle = cleanTitle,
        splitByHeadings = splitMode == ChapterSplitMode.BY_HEADINGS,
      )
    val allText = chapters.joinToString("\n") { it.previewText }
    return ImportedDocumentPreview(
      sourceName = sourceName,
      sourceFormat = format,
      suggestedTitle = cleanTitle,
      suggestedScript = detectScriptDirection(allText),
      chapters = chapters,
      totalWordCount = chapters.sumOf { it.wordCount },
      warnings =
        if (allText.isBlank()) listOf("The selected file did not contain readable text.") else emptyList(),
    )
  }

  fun parseDocxStream(
    titleHint: String,
    sourceName: String,
    stream: InputStream,
    splitMode: ChapterSplitMode = ChapterSplitMode.BY_HEADINGS,
  ): ImportedDocumentPreview {
    var documentXmlBytes: ByteArray? = null
    var entryCount = 0
    var totalExtracted = 0L

    ZipInputStream(stream).use { zip ->
      val buf = ByteArray(8192)
      while (true) {
        val entry = zip.nextEntry ?: break
        entryCount++
        require(entryCount <= MAX_DOCX_ENTRIES) { "DOCX exceeds maximum ZIP entry limit." }
        val name = entry.name
        require(!name.contains("..") && !name.startsWith("/")) { "Unsafe ZIP entry in DOCX." }

        if (name == "word/document.xml") {
          val out = ByteArrayOutputStream()
          while (true) {
            val read = zip.read(buf)
            if (read <= 0) break
            totalExtracted += read
            require(totalExtracted <= MAX_DOCX_BYTES) { "DOCX XML exceeds safe size budget." }
            out.write(buf, 0, read)
          }
          documentXmlBytes = out.toByteArray()
          zip.closeEntry()
          break
        }
        zip.closeEntry()
      }
    }

    val xml = documentXmlBytes ?: error("Invalid DOCX: missing word/document.xml.")
    val blocks = parseWordDocumentXml(xml)
    val cleanTitle = titleHint.trim().ifBlank { "Imported Word Document" }
    val chapters =
      partitionBlocksIntoChapters(
        blocks = blocks,
        fallbackChapterTitle = cleanTitle,
        splitByHeadings = splitMode == ChapterSplitMode.BY_HEADINGS,
      )
    val allText = chapters.joinToString("\n") { it.previewText }
    return ImportedDocumentPreview(
      sourceName = sourceName,
      sourceFormat = ImportFormat.DOCX,
      suggestedTitle = cleanTitle,
      suggestedScript = detectScriptDirection(allText),
      chapters = chapters,
      totalWordCount = chapters.sumOf { it.wordCount },
      warnings =
        if (allText.isBlank()) listOf("No paragraph text found in word/document.xml.") else emptyList(),
    )
  }

  private fun parsePdfUri(
    context: Context,
    uri: Uri,
    displayName: String,
    splitMode: ChapterSplitMode,
  ): ImportedDocumentPreview {
    val cleanTitle = displayName.substringBeforeLast('.', displayName).ifBlank { "Imported PDF" }
    val tempPdf = File(context.cacheDir, "import_${UUID.randomUUID()}.pdf")
    try {
      context.contentResolver.openInputStream(uri)?.use { input ->
        tempPdf.outputStream().use { out -> input.copyTo(out) }
      } ?: error("Unable to open PDF file.")

      val pageCount =
        runCatching {
            ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
              PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
          }
          .getOrDefault(0)

      val pdfBytes = tempPdf.readBytes()
      val extractedText = extractSelectableTextFromPdfBytes(pdfBytes)
      val requiresOcr = extractedText.replace(Regex("\\s+"), "").length < 20
      val warnings = mutableListOf<String>()
      if (requiresOcr) {
        warnings +=
          "This PDF appears scanned or uses outline glyphs ($pageCount page(s)). Send its pages directly to InkVault Page OCR Studio to extract text."
      }
      val blocks =
        if (extractedText.isNotBlank()) parsePlainTextBlocks(extractedText)
        else listOf(
          DocumentBlockNode(
            id = UUID.randomUUID().toString(),
            type = DocumentBlockType.PARAGRAPH,
            text = "",
          )
        )
      val chapters =
        partitionBlocksIntoChapters(
          blocks = blocks,
          fallbackChapterTitle = cleanTitle,
          splitByHeadings = splitMode == ChapterSplitMode.BY_HEADINGS,
        )
      return ImportedDocumentPreview(
        sourceName = displayName,
        sourceFormat = ImportFormat.PDF,
        suggestedTitle = cleanTitle,
        suggestedScript = detectScriptDirection(extractedText),
        chapters = chapters,
        totalWordCount = chapters.sumOf { it.wordCount },
        pageCountHint = pageCount,
        requiresOcrFallback = requiresOcr,
        warnings = warnings,
        pdfSourceUriString = uri.toString(),
      )
    } finally {
      tempPdf.delete()
    }
  }

  /**
   * Lightweight pure-Kotlin PDF text extractor scanning uncompressed and FlateDecode PDF streams
   * for literal `(...) Tj` and array `[...] TJ` text operators. Handles scanned PDFs gracefully by
   * signaling [requiresOcrFallback] when no selectable text streams are present.
   */
  internal fun extractSelectableTextFromPdfBytes(pdfBytes: ByteArray): String {
    val raw = pdfBytes.toString(Charsets.ISO_8859_1)
    val sb = StringBuilder()
    var searchIdx = 0
    while (searchIdx < raw.length) {
      val streamStart = raw.indexOf("stream", searchIdx)
      if (streamStart < 0) break
      val endStream = raw.indexOf("endstream", streamStart + 6)
      if (endStream < 0) break

      var payloadStart = streamStart + 6
      if (payloadStart < raw.length && raw[payloadStart] == '\r') payloadStart++
      if (payloadStart < raw.length && raw[payloadStart] == '\n') payloadStart++
      var payloadEnd = endStream
      while (payloadEnd > payloadStart && (raw[payloadEnd - 1] == '\n' || raw[payloadEnd - 1] == '\r')) {
        payloadEnd--
      }

      if (payloadEnd > payloadStart) {
        val headerWindow = raw.substring(maxOf(0, streamStart - 220), streamStart)
        val rawSlice = pdfBytes.copyOfRange(payloadStart, payloadEnd)
        val decodedStream =
          if (headerWindow.contains("/FlateDecode")) {
            runCatching {
                InflaterInputStream(ByteArrayInputStream(rawSlice)).use { inf ->
                  inf.readBytes().toString(Charsets.ISO_8859_1)
                }
              }
              .getOrNull()
          } else {
            rawSlice.toString(Charsets.ISO_8859_1)
          }

        if (!decodedStream.isNullOrBlank()) {
          val textFromOps = extractPdfTextOperators(decodedStream)
          if (textFromOps.isNotBlank()) {
            if (sb.isNotEmpty()) sb.append("\n\n")
            sb.append(textFromOps)
          }
        }
      }
      searchIdx = endStream + 9
    }
    return sb.toString().trim()
  }

  private fun extractPdfTextOperators(content: String): String {
    val out = StringBuilder()
    val literalRegex = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)\\s*Tj")
    val arrayRegex = Regex("\\[(.*?)\\]\\s*TJ", RegexOption.DOT_MATCHES_ALL)
    val innerLiteralRegex = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)")

    val lines = content.split('\n')
    for (line in lines) {
      val trimmed = line.trim()
      var lineMatched = false
      literalRegex.findAll(trimmed).forEach { m ->
        val txt = unescapePdfLiteral(m.groupValues[1])
        if (txt.isNotEmpty()) {
          out.append(txt)
          lineMatched = true
        }
      }
      if (!lineMatched) {
        arrayRegex.findAll(trimmed).forEach { m ->
          val body = m.groupValues[1]
          innerLiteralRegex.findAll(body).forEach { inner ->
            val txt = unescapePdfLiteral(inner.groupValues[1])
            if (txt.isNotEmpty()) {
              out.append(txt)
              lineMatched = true
            }
          }
        }
      }
      if (lineMatched && (trimmed.endsWith("T*") || trimmed.endsWith("Td") || trimmed.endsWith("TD") || trimmed.endsWith("Tj") || trimmed.endsWith("TJ"))) {
        out.append('\n')
      }
    }
    return out.toString().replace(Regex("\n{3,}"), "\n\n").trim()
  }

  private fun unescapePdfLiteral(raw: String): String {
    val sb = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
      val ch = raw[i]
      if (ch == '\\' && i + 1 < raw.length) {
        val next = raw[i + 1]
        when (next) {
          'n' -> { sb.append('\n'); i += 2 }
          'r' -> { sb.append('\r'); i += 2 }
          't' -> { sb.append('\t'); i += 2 }
          '(', ')', '\\' -> { sb.append(next); i += 2 }
          else -> { sb.append(next); i += 2 }
        }
      } else {
        sb.append(ch)
        i++
      }
    }
    return sb.toString()
  }

  internal fun parseWordDocumentXml(xmlBytes: ByteArray): List<DocumentBlockNode> {
    val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
    val parser = factory.newPullParser()
    parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

    val blocks = mutableListOf<DocumentBlockNode>()
    var inParagraph = false
    var inRun = false
    var inText = false
    var currentStyle = ""
    var currentBidi = false
    var runBold = false
    var runItalic = false
    var runUnderline = false

    val paraText = StringBuilder()
    var anyBold = false
    var anyItalic = false
    var anyUnderline = false
    var orderedCounter = 0

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      val rawName = parser.name.orEmpty()
      val localName = rawName.substringAfter(':')
      when (event) {
        XmlPullParser.START_TAG -> {
          when (localName) {
            "p" -> {
              inParagraph = true
              currentStyle = ""
              currentBidi = false
              paraText.clear()
              anyBold = false
              anyItalic = false
              anyUnderline = false
            }
            "pStyle" -> if (inParagraph) {
              currentStyle = parser.getAttributeValue(null, "w:val")
                ?: parser.getAttributeValue(null, "val").orEmpty()
            }
            "bidi" -> if (inParagraph) {
              val v = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val")
              if (v != "0" && v != "false") currentBidi = true
            }
            "r" -> if (inParagraph) {
              inRun = true
              runBold = false
              runItalic = false
              runUnderline = false
            }
            "b" -> if (inRun) {
              val v = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val")
              if (v != "0" && v != "false") runBold = true
            }
            "i" -> if (inRun) {
              val v = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val")
              if (v != "0" && v != "false") runItalic = true
            }
            "u" -> if (inRun) {
              val v = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val")
              if (v != "none") runUnderline = true
            }
            "t" -> if (inRun) {
              inText = true
              if (runBold) anyBold = true
              if (runItalic) anyItalic = true
              if (runUnderline) anyUnderline = true
            }
            "br" -> if (inRun) {
              paraText.append('\n')
            }
            "tab" -> if (inRun) {
              paraText.append("    ")
            }
          }
        }
        XmlPullParser.TEXT -> {
          if (inParagraph && inRun && inText) {
            paraText.append(parser.text.orEmpty())
          }
        }
        XmlPullParser.END_TAG -> {
          when (localName) {
            "t" -> inText = false
            "r" -> inRun = false
            "p" -> {
              val text = paraText.toString().trimEnd()
              if (text.isNotBlank()) {
                val styleLower = currentStyle.lowercase()
                val headingLevel =
                  when {
                    styleLower.contains("title") || styleLower == "heading1" || styleLower == "1" -> 1
                    styleLower == "heading2" || styleLower == "2" -> 2
                    styleLower == "heading3" || styleLower == "3" -> 3
                    styleLower == "heading4" || styleLower == "4" -> 4
                    else -> 0
                  }
                val isQuote = styleLower.contains("quote")
                val blockType =
                  when {
                    headingLevel > 0 -> DocumentBlockType.HEADING
                    isQuote -> DocumentBlockType.BLOCKQUOTE
                    else -> DocumentBlockType.PARAGRAPH
                  }
                if (blockType != DocumentBlockType.ORDERED_LIST_ITEM) {
                  orderedCounter = 0
                }
                val dir =
                  if (currentBidi || containsArabicScript(text)) ParagraphDirection.RTL
                  else ParagraphDirection.AUTO
                blocks +=
                  DocumentBlockNode(
                    id = UUID.randomUUID().toString(),
                    type = blockType,
                    text = text,
                    headingLevel = if (headingLevel > 0) headingLevel else 1,
                    direction = dir,
                    formatting =
                      InlineFormatting(
                        bold = anyBold,
                        italic = anyItalic,
                        underline = anyUnderline,
                      ),
                    orderedNumber = orderedCounter,
                  )
              }
              inParagraph = false
            }
          }
        }
      }
      event = parser.next()
    }
    return blocks
  }

  private fun parsePlainTextBlocks(rawText: String): List<DocumentBlockNode> {
    val blocks = mutableListOf<DocumentBlockNode>()
    val lines = rawText.replace("\r\n", "\n").split('\n')
    val paraBuf = StringBuilder()

    fun flushParagraph() {
      val txt = paraBuf.toString().trim()
      paraBuf.clear()
      if (txt.isBlank()) return
      val isHeading = txt.lines().size == 1 && CHAPTER_HEADER_REGEX.matches(txt)
      blocks +=
        DocumentBlockNode(
          id = UUID.randomUUID().toString(),
          type = if (isHeading) DocumentBlockType.HEADING else DocumentBlockType.PARAGRAPH,
          text = txt,
          headingLevel = 1,
          direction = inferParagraphDirection(txt),
        )
    }

    for (line in lines) {
      val trimmed = line.trim()
      when {
        trimmed.isEmpty() -> flushParagraph()
        trimmed == "---" || trimmed == "***" -> {
          flushParagraph()
          blocks +=
            DocumentBlockNode(
              id = UUID.randomUUID().toString(),
              type = DocumentBlockType.PAGE_BREAK,
            )
        }
        CHAPTER_HEADER_REGEX.matches(trimmed) -> {
          flushParagraph()
          blocks +=
            DocumentBlockNode(
              id = UUID.randomUUID().toString(),
              type = DocumentBlockType.HEADING,
              headingLevel = 1,
              text = trimmed,
              direction = inferParagraphDirection(trimmed),
            )
        }
        else -> {
          if (paraBuf.isNotEmpty()) paraBuf.append('\n')
          paraBuf.append(line.trimEnd())
        }
      }
    }
    flushParagraph()
    return blocks
  }

  private fun parseMarkdownBlocks(rawText: String): List<DocumentBlockNode> {
    val blocks = mutableListOf<DocumentBlockNode>()
    val lines = rawText.replace("\r\n", "\n").split('\n')
    val paraBuf = StringBuilder()
    var orderedIdx = 0

    fun flushParagraph() {
      val raw = paraBuf.toString().trim()
      paraBuf.clear()
      if (raw.isBlank()) return
      val (clean, fmt) = stripMarkdownInlineFormatting(raw)
      blocks +=
        DocumentBlockNode(
          id = UUID.randomUUID().toString(),
          type = DocumentBlockType.PARAGRAPH,
          text = clean,
          direction = inferParagraphDirection(clean),
          formatting = fmt,
        )
    }

    for (rawLine in lines) {
      val line = rawLine.trimEnd()
      val trimmed = line.trim()
      when {
        trimmed.isEmpty() -> {
          flushParagraph()
          orderedIdx = 0
        }
        trimmed == "---" || trimmed == "***" || trimmed == "___" -> {
          flushParagraph()
          orderedIdx = 0
          blocks +=
            DocumentBlockNode(
              id = UUID.randomUUID().toString(),
              type = DocumentBlockType.PAGE_BREAK,
            )
        }
        trimmed.startsWith("#") -> {
          flushParagraph()
          orderedIdx = 0
          val hashes = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 4)
          val headingText = trimmed.drop(hashes).trim()
          if (headingText.isNotEmpty()) {
            val (clean, fmt) = stripMarkdownInlineFormatting(headingText)
            blocks +=
              DocumentBlockNode(
                id = UUID.randomUUID().toString(),
                type = DocumentBlockType.HEADING,
                headingLevel = hashes,
                text = clean,
                direction = inferParagraphDirection(clean),
                formatting = fmt,
              )
          }
        }
        trimmed.startsWith(">") -> {
          flushParagraph()
          orderedIdx = 0
          val quoteBody = trimmed.removePrefix(">").trim()
          val (clean, fmt) = stripMarkdownInlineFormatting(quoteBody)
          blocks +=
            DocumentBlockNode(
              id = UUID.randomUUID().toString(),
              type = DocumentBlockType.BLOCKQUOTE,
              text = clean,
              direction = inferParagraphDirection(clean),
              formatting = fmt,
            )
        }
        trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
          flushParagraph()
          orderedIdx = 0
          val itemBody = trimmed.drop(2).trim()
          val (clean, fmt) = stripMarkdownInlineFormatting(itemBody)
          blocks +=
            DocumentBlockNode(
              id = UUID.randomUUID().toString(),
              type = DocumentBlockType.BULLET_LIST_ITEM,
              text = clean,
              direction = inferParagraphDirection(clean),
              formatting = fmt,
            )
        }
        ORDERED_LIST_REGEX.matches(trimmed) -> {
          flushParagraph()
          orderedIdx++
          val match = ORDERED_LIST_REGEX.find(trimmed)!!
          val (clean, fmt) = stripMarkdownInlineFormatting(match.groupValues[2].trim())
          blocks +=
            DocumentBlockNode(
              id = UUID.randomUUID().toString(),
              type = DocumentBlockType.ORDERED_LIST_ITEM,
              text = clean,
              orderedNumber = orderedIdx,
              direction = inferParagraphDirection(clean),
              formatting = fmt,
            )
        }
        else -> {
          orderedIdx = 0
          if (paraBuf.isNotEmpty()) paraBuf.append('\n')
          paraBuf.append(trimmed)
        }
      }
    }
    flushParagraph()
    return blocks
  }

  private fun stripMarkdownInlineFormatting(raw: String): Pair<String, InlineFormatting> {
    var bold = false
    var italic = false
    var result = raw
    if (result.contains("**")) {
      bold = true
      result = result.replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
    }
    if (result.contains("__")) {
      bold = true
      result = result.replace(Regex("__(.+?)__"), "$1")
    }
    if (Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)").containsMatchIn(result)) {
      italic = true
      result = result.replace(Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), "$1")
    }
    return result to InlineFormatting(bold = bold, italic = italic)
  }

  fun partitionBlocksIntoChapters(
    blocks: List<DocumentBlockNode>,
    fallbackChapterTitle: String,
    splitByHeadings: Boolean,
  ): List<ImportedChapterDraft> {
    val cleanBlocks =
      blocks.ifEmpty {
        listOf(DocumentBlockNode(id = UUID.randomUUID().toString(), type = DocumentBlockType.PARAGRAPH, text = ""))
      }

    if (!splitByHeadings) {
      return listOf(buildChapterDraft(fallbackChapterTitle.ifBlank { "Chapter 1" }, cleanBlocks))
    }

    val result = mutableListOf<ImportedChapterDraft>()
    var currentTitle = fallbackChapterTitle.ifBlank { "Chapter 1" }
    val currentBlocks = mutableListOf<DocumentBlockNode>()

    for (block in cleanBlocks) {
      val isSplitHeading =
        block.type == DocumentBlockType.HEADING && block.headingLevel == 1 && block.text.isNotBlank()
      if (isSplitHeading) {
        if (currentBlocks.isNotEmpty()) {
          result += buildChapterDraft(currentTitle, currentBlocks.toList())
          currentBlocks.clear()
        }
        currentTitle = block.text.trim().take(80)
      }
      currentBlocks += block
    }
    if (currentBlocks.isNotEmpty()) {
      result += buildChapterDraft(currentTitle, currentBlocks.toList())
    }
    return result.ifEmpty { listOf(buildChapterDraft(fallbackChapterTitle, cleanBlocks)) }
  }

  private fun buildChapterDraft(
    title: String,
    blocks: List<DocumentBlockNode>,
  ): ImportedChapterDraft {
    val plain = blocks.mapNotNull { it.text.takeIf { t -> t.isNotBlank() } }.joinToString("\n")
    val words = WORD_REGEX.findAll(plain).count()
    return ImportedChapterDraft(
      id = UUID.randomUUID().toString(),
      title = title.ifBlank { "Imported Chapter" },
      blocks = blocks,
      wordCount = words,
      previewText = plain.take(260),
      scriptDirection = detectScriptDirection(plain),
    )
  }

  fun detectScriptDirection(text: String): ScriptDirection {
    if (text.isBlank()) return ScriptDirection.MIXED
    var arabicChars = 0
    var latinChars = 0
    for (ch in text) {
      when {
        ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' -> arabicChars++
        ch in 'A'..'Z' || ch in 'a'..'z' -> latinChars++
      }
    }
    if (arabicChars == 0 && latinChars == 0) return ScriptDirection.MIXED
    if (arabicChars > 0 && latinChars == 0) return ScriptDirection.URDU_RTL
    if (arabicChars > latinChars * 2) return ScriptDirection.URDU_RTL
    if (arabicChars > 0 && latinChars > 0) return ScriptDirection.MIXED

    val tokens = text.lowercase().split(Regex("\\s+")).take(120)
    val romanMatches = tokens.count { it.trim(',', '.', '!', '?', ';', ':') in ROMAN_URDU_HINT_WORDS }
    return if (romanMatches >= 2) ScriptDirection.ROMAN_URDU_LTR else ScriptDirection.ENGLISH_LTR
  }

  private fun inferParagraphDirection(text: String): ParagraphDirection {
    val hasArabic = containsArabicScript(text)
    val hasLatin = text.any { it in 'A'..'Z' || it in 'a'..'z' }
    return when {
      hasArabic && !hasLatin -> ParagraphDirection.RTL
      hasArabic && hasLatin -> ParagraphDirection.AUTO
      hasLatin -> ParagraphDirection.LTR
      else -> ParagraphDirection.AUTO
    }
  }

  private fun containsArabicScript(text: String): Boolean =
    text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }

  private fun resolveDisplayName(context: Context, uri: Uri): String {
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
              val name = cursor.getString(idx)
              if (!name.isNullOrBlank()) return name
            }
          }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "document.txt"
  }
}
