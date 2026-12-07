package com.inkvault.personal.feature.publish

import android.content.ContentResolver
import android.net.Uri
import com.inkvault.personal.core.common.model.AuthorProfile
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ManuscriptExportArtifact
import com.inkvault.personal.core.common.model.ManuscriptExportFormat
import com.inkvault.personal.core.common.model.ManuscriptExportOptions
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.TextAlignment
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ManuscriptExportEngine {

  fun exportManuscript(
    book: Book,
    chapters: List<Chapter>,
    authorProfile: AuthorProfile,
    options: ManuscriptExportOptions,
    exportsDirectory: File,
    nowMillis: Long = System.currentTimeMillis(),
  ): ManuscriptExportArtifact {
    if (!exportsDirectory.exists()) {
      exportsDirectory.mkdirs()
    }
    val ordered = chapters.sortedBy { it.orderIndex }
    val resolvedAuthor =
      book.author.trim().ifBlank { authorProfile.authorName.trim() }
    val safeSlug =
      book.title
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .ifBlank { "manuscript" }
        .take(36)
    val fileName = "${safeSlug}_${book.id.take(6)}.${options.format.extension}"
    val outputFile = File(exportsDirectory, fileName)

    val bytes: ByteArray =
      when (options.format) {
        ManuscriptExportFormat.DOCX ->
          buildDocxBytes(book, ordered, resolvedAuthor, authorProfile, options, nowMillis)
        ManuscriptExportFormat.MARKDOWN ->
          buildMarkdownString(book, ordered, resolvedAuthor, authorProfile, options, nowMillis)
            .toByteArray(Charsets.UTF_8)
        ManuscriptExportFormat.HTML ->
          buildHtmlString(book, ordered, resolvedAuthor, authorProfile, options, nowMillis)
            .toByteArray(Charsets.UTF_8)
        ManuscriptExportFormat.TXT ->
          buildPlainTextString(book, ordered, resolvedAuthor, authorProfile, options, nowMillis)
            .toByteArray(Charsets.UTF_8)
      }

    outputFile.writeBytes(bytes)
    val sha256 =
      MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }

    return ManuscriptExportArtifact(
      bookId = book.id,
      bookTitle = book.title,
      format = options.format,
      fileName = fileName,
      filePath = outputFile.absolutePath,
      byteSize = outputFile.length(),
      chapterCount = ordered.size,
      wordCount = ordered.sumOf { it.wordCount },
      sha256Checksum = sha256,
      exportedAtMillis = nowMillis,
    )
  }

  fun copyExportToSafUri(
    contentResolver: ContentResolver,
    sourceFile: File,
    destinationUri: Uri,
  ) {
    require(sourceFile.exists() && sourceFile.length() > 0L) {
      "Export file missing or empty; please generate again."
    }
    contentResolver.openOutputStream(destinationUri)?.use { out ->
      FileInputStream(sourceFile).use { input -> input.copyTo(out) }
    } ?: error("Unable to open selected destination document.")
  }

  fun buildPreviewSnippet(
    book: Book,
    chapters: List<Chapter>,
    authorProfile: AuthorProfile,
    options: ManuscriptExportOptions,
    maxChars: Int = 900,
  ): String {
    val ordered = chapters.sortedBy { it.orderIndex }
    val resolvedAuthor = book.author.trim().ifBlank { authorProfile.authorName.trim() }
    val raw =
      when (options.format) {
        ManuscriptExportFormat.MARKDOWN ->
          buildMarkdownString(book, ordered, resolvedAuthor, authorProfile, options, System.currentTimeMillis())
        ManuscriptExportFormat.HTML ->
          buildHtmlString(book, ordered, resolvedAuthor, authorProfile, options, System.currentTimeMillis())
        ManuscriptExportFormat.TXT,
        ManuscriptExportFormat.DOCX ->
          buildPlainTextString(book, ordered, resolvedAuthor, authorProfile, options, System.currentTimeMillis())
      }
    return if (raw.length <= maxChars) raw else raw.take(maxChars).trimEnd() + "\n..."
  }

  fun buildMarkdownString(
    book: Book,
    chapters: List<Chapter>,
    resolvedAuthor: String,
    authorProfile: AuthorProfile,
    options: ManuscriptExportOptions,
    nowMillis: Long,
  ): String {
    val sb = StringBuilder()
    sb.appendLine("---")
    sb.appendLine("title: \"${book.title.replace("\"", "\\\"")}\"")
    if (book.subtitle.isNotBlank()) {
      sb.appendLine("subtitle: \"${book.subtitle.replace("\"", "\\\"")}\"")
    }
    if (resolvedAuthor.isNotBlank()) {
      sb.appendLine("author: \"${resolvedAuthor.replace("\"", "\\\"")}\"")
    }
    if (authorProfile.penName.isNotBlank()) {
      sb.appendLine("pen_name: \"${authorProfile.penName.replace("\"", "\\\"")}\"")
    }
    sb.appendLine("script: \"${book.primaryScript.name}\"")
    sb.appendLine("signature: \"${authorProfile.vaultSignature.replace("\"", "\\\"")}\"")
    sb.appendLine("---")
    sb.appendLine()
    sb.appendLine("# ${book.title}")
    if (book.subtitle.isNotBlank()) {
      sb.appendLine("_${book.subtitle}_")
    }
    if (resolvedAuthor.isNotBlank()) {
      val penSuffix =
        if (authorProfile.penName.isNotBlank() && authorProfile.penName != resolvedAuthor) {
          " (${authorProfile.penName})"
        } else {
          ""
        }
      sb.appendLine("**By $resolvedAuthor$penSuffix**")
    }
    if (book.description.isNotBlank()) {
      sb.appendLine()
      sb.appendLine("> ${book.description.replace("\n", "\n> ")}")
    }
    sb.appendLine()

    if (options.includeTableOfContents && chapters.isNotEmpty()) {
      sb.appendLine("## Table of Contents")
      chapters.forEachIndexed { idx, ch ->
        val slug = ch.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "chapter-${idx + 1}" }
        sb.appendLine("${idx + 1}. [${ch.title}](#$slug) — ${ch.wordCount} words")
      }
      sb.appendLine()
    }

    chapters.forEachIndexed { chIdx, chapter ->
      if (options.includeChapterDividers && chIdx > 0) {
        sb.appendLine("---")
        sb.appendLine()
      }
      sb.appendLine("# ${chapter.title}")
      sb.appendLine()
      val doc = RichDocumentCodec.decodeFromTipTapJson(
        rawJson = chapter.contentJson,
        fallbackScript = chapter.scriptDirection,
        fallbackFontId = book.defaultFontId,
      )
      renderBlocksToMarkdown(doc, sb)
      sb.appendLine()
    }

    if (options.includeAuthorColophon) {
      val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(nowMillis))
      sb.appendLine("---")
      sb.appendLine("_Exported via ${authorProfile.vaultSignature.ifBlank { "InkVault Personal Edition" }} on $dateLabel._")
    }
    return sb.toString().trim() + "\n"
  }

  private fun renderBlocksToMarkdown(doc: RichDocument, sb: StringBuilder) {
    for (block in doc.blocks) {
      when (block.type) {
        DocumentBlockType.PAGE_BREAK -> {
          sb.appendLine("---")
          sb.appendLine()
        }
        DocumentBlockType.IMAGE -> {
          val cap = block.imageCaption.ifBlank { "Manuscript Image" }
          sb.appendLine("![${cap}](${block.imagePath.orEmpty()})")
          sb.appendLine()
        }
        DocumentBlockType.HEADING -> {
          val hashes = "#".repeat(block.headingLevel.coerceIn(1, 4))
          if (block.text.isNotBlank()) {
            sb.appendLine("$hashes ${formatInlineMarkdown(block)}")
            sb.appendLine()
          }
        }
        DocumentBlockType.BLOCKQUOTE -> {
          if (block.text.isNotBlank()) {
            val formatted = formatInlineMarkdown(block)
            formatted.lines().forEach { line -> sb.appendLine("> $line") }
            sb.appendLine()
          }
        }
        DocumentBlockType.BULLET_LIST_ITEM -> {
          if (block.text.isNotBlank()) {
            sb.appendLine("- ${formatInlineMarkdown(block)}")
          }
        }
        DocumentBlockType.ORDERED_LIST_ITEM -> {
          if (block.text.isNotBlank()) {
            val num = block.orderedNumber.takeIf { it > 0 } ?: 1
            sb.appendLine("$num. ${formatInlineMarkdown(block)}")
          }
        }
        DocumentBlockType.PARAGRAPH -> {
          if (block.text.isNotBlank()) {
            sb.appendLine(formatInlineMarkdown(block))
            sb.appendLine()
          }
        }
      }
    }
  }

  private fun formatInlineMarkdown(block: DocumentBlockNode): String {
    var txt = block.text.trim()
    if (block.formatting.bold) txt = "**$txt**"
    if (block.formatting.italic) txt = "*$txt*"
    if (!block.formatting.linkUrl.isNullOrBlank()) {
      txt = "[$txt](${block.formatting.linkUrl})"
    }
    return txt
  }

  fun buildPlainTextString(
    book: Book,
    chapters: List<Chapter>,
    resolvedAuthor: String,
    authorProfile: AuthorProfile,
    options: ManuscriptExportOptions,
    nowMillis: Long,
  ): String {
    val sb = StringBuilder()
    sb.appendLine(book.title)
    if (book.subtitle.isNotBlank()) sb.appendLine(book.subtitle)
    if (resolvedAuthor.isNotBlank()) sb.appendLine("By $resolvedAuthor")
    if (book.description.isNotBlank()) {
      sb.appendLine()
      sb.appendLine(book.description)
    }
    sb.appendLine("=".repeat(book.title.length.coerceIn(12, 48)))
    sb.appendLine()

    if (options.includeTableOfContents && chapters.isNotEmpty()) {
      sb.appendLine("TABLE OF CONTENTS")
      chapters.forEachIndexed { idx, ch ->
        sb.appendLine("  ${idx + 1}. ${ch.title} (${ch.wordCount} words)")
      }
      sb.appendLine()
    }

    chapters.forEachIndexed { chIdx, chapter ->
      if (options.includeChapterDividers && chIdx > 0) {
        sb.appendLine("--- Page / Chapter Break ---")
        sb.appendLine()
      }
      sb.appendLine(chapter.title)
      sb.appendLine("-".repeat(chapter.title.length.coerceIn(8, 36)))
      sb.appendLine()
      val doc = RichDocumentCodec.decodeFromTipTapJson(
        rawJson = chapter.contentJson,
        fallbackScript = chapter.scriptDirection,
        fallbackFontId = book.defaultFontId,
      )
      for (block in doc.blocks) {
        when (block.type) {
          DocumentBlockType.PAGE_BREAK -> {
            sb.appendLine("---")
            sb.appendLine()
          }
          DocumentBlockType.IMAGE -> {
            val caption = block.imageCaption.ifBlank { "Image attachment" }
            sb.appendLine("[$caption]")
            sb.appendLine()
          }
          DocumentBlockType.BULLET_LIST_ITEM -> {
            if (block.text.isNotBlank()) sb.appendLine("• ${block.text.trim()}")
          }
          DocumentBlockType.ORDERED_LIST_ITEM -> {
            if (block.text.isNotBlank()) {
              val n = block.orderedNumber.takeIf { it > 0 } ?: 1
              sb.appendLine("$n. ${block.text.trim()}")
            }
          }
          DocumentBlockType.BLOCKQUOTE -> {
            if (block.text.isNotBlank()) {
              sb.appendLine("“${block.text.trim()}”")
              sb.appendLine()
            }
          }
          DocumentBlockType.HEADING,
          DocumentBlockType.PARAGRAPH -> {
            if (block.text.isNotBlank()) {
              sb.appendLine(block.text.trim())
              sb.appendLine()
            }
          }
        }
      }
    }

    if (options.includeAuthorColophon) {
      val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(nowMillis))
      sb.appendLine()
      sb.appendLine("— ${authorProfile.vaultSignature.ifBlank { "InkVault Personal Edition" }} • $dateLabel —")
    }
    return sb.toString().trim() + "\n"
  }

  fun buildHtmlString(
    book: Book,
    chapters: List<Chapter>,
    resolvedAuthor: String,
    authorProfile: AuthorProfile,
    options: ManuscriptExportOptions,
    nowMillis: Long,
  ): String {
    val rootDir =
      if (book.primaryScript == ScriptDirection.URDU_RTL) "rtl" else "ltr"
    val sb = StringBuilder()
    sb.appendLine("<!DOCTYPE html>")
    sb.appendLine("<html lang=\"en\" dir=\"$rootDir\">")
    sb.appendLine("<head>")
    sb.appendLine("<meta charset=\"UTF-8\"/>")
    sb.appendLine("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"/>")
    sb.appendLine("<title>${escapeXml(book.title)}</title>")
    sb.appendLine("<style>")
    sb.appendLine("body{background:#121216;color:#F2EFE9;font-family:Georgia,'Noto Naskh Arabic',serif;margin:0;padding:24px;line-height:1.8;}")
    sb.appendLine(".book{max-width:740px;margin:0 auto;background:#1A1A20;border:1px solid #353028;border-radius:12px;padding:32px;}")
    sb.appendLine("h1,h2,h3,h4{color:#C8A252;margin-top:1.4em;}")
    sb.appendLine("blockquote{border-inline-start:3px solid #C8A252;padding:8px 16px;color:#D8D2C5;background:rgba(200,162,82,0.08);margin:16px 0;}")
    sb.appendLine("hr{border:none;border-top:1px solid #353028;margin:28px 0;}")
    sb.appendLine(".meta{color:#AFA89B;font-size:0.95rem;margin-bottom:20px;}")
    sb.appendLine(".colophon{margin-top:32px;padding-top:16px;border-top:1px solid #353028;color:#C8A252;font-size:0.85rem;text-align:center;}")
    sb.appendLine("</style>")
    sb.appendLine("</head>")
    sb.appendLine("<body><article class=\"book\">")
    sb.appendLine("<header>")
    sb.appendLine("<h1>${escapeXml(book.title)}</h1>")
    if (book.subtitle.isNotBlank()) {
      sb.appendLine("<p class=\"meta\">${escapeXml(book.subtitle)}</p>")
    }
    if (resolvedAuthor.isNotBlank()) {
      val penSuffix =
        if (authorProfile.penName.isNotBlank() && authorProfile.penName != resolvedAuthor) {
          " (${authorProfile.penName})"
        } else ""
      sb.appendLine("<p class=\"meta\">By ${escapeXml(resolvedAuthor + penSuffix)}</p>")
    }
    if (book.description.isNotBlank()) {
      sb.appendLine("<blockquote>${escapeXml(book.description)}</blockquote>")
    }
    sb.appendLine("</header>")

    if (options.includeTableOfContents && chapters.isNotEmpty()) {
      sb.appendLine("<nav><h2>Contents</h2><ol>")
      chapters.forEachIndexed { idx, ch ->
        sb.appendLine("<li><a style=\"color:#C8A252\" href=\"#ch-$idx\">${escapeXml(ch.title)}</a></li>")
      }
      sb.appendLine("</ol></nav>")
    }

    chapters.forEachIndexed { chIdx, chapter ->
      if (options.includeChapterDividers && chIdx > 0) sb.appendLine("<hr/>")
      val chDir =
        when (chapter.scriptDirection) {
          ScriptDirection.URDU_RTL -> "rtl"
          ScriptDirection.ENGLISH_LTR,
          ScriptDirection.ROMAN_URDU_LTR -> "ltr"
          ScriptDirection.MIXED -> "auto"
        }
      sb.appendLine("<section id=\"ch-$chIdx\" dir=\"$chDir\">")
      sb.appendLine("<h2>${escapeXml(chapter.title)}</h2>")
      val doc = RichDocumentCodec.decodeFromTipTapJson(
        rawJson = chapter.contentJson,
        fallbackScript = chapter.scriptDirection,
        fallbackFontId = book.defaultFontId,
      )
      for (block in doc.blocks) {
        val dirAttr = htmlDirAttr(block)
        val styleAttr = htmlAlignStyle(block.alignment)
        val inner = wrapHtmlInline(escapeXml(block.text), block)
        when (block.type) {
          DocumentBlockType.PAGE_BREAK -> sb.appendLine("<hr/>")
          DocumentBlockType.IMAGE -> {
            if (block.imageCaption.isNotBlank()) {
              sb.appendLine("<p class=\"meta\" style=\"text-align:center\">[${escapeXml(block.imageCaption)}]</p>")
            }
          }
          DocumentBlockType.HEADING -> {
            if (block.text.isNotBlank()) {
              val lvl = block.headingLevel.coerceIn(1, 4)
              sb.appendLine("<h$lvl dir=\"$dirAttr\"$styleAttr>$inner</h$lvl>")
            }
          }
          DocumentBlockType.BLOCKQUOTE -> {
            if (block.text.isNotBlank()) {
              sb.appendLine("<blockquote dir=\"$dirAttr\"$styleAttr>$inner</blockquote>")
            }
          }
          DocumentBlockType.BULLET_LIST_ITEM -> {
            if (block.text.isNotBlank()) sb.appendLine("<ul><li dir=\"$dirAttr\">$inner</li></ul>")
          }
          DocumentBlockType.ORDERED_LIST_ITEM -> {
            if (block.text.isNotBlank()) sb.appendLine("<ol start=\"${block.orderedNumber.coerceAtLeast(1)}\"><li dir=\"$dirAttr\">$inner</li></ol>")
          }
          DocumentBlockType.PARAGRAPH -> {
            if (block.text.isNotBlank()) {
              sb.appendLine("<p dir=\"$dirAttr\"$styleAttr>$inner</p>")
            }
          }
        }
      }
      sb.appendLine("</section>")
    }

    if (options.includeAuthorColophon) {
      val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(nowMillis))
      val sig = authorProfile.vaultSignature.ifBlank { "InkVault Personal Edition" }
      sb.appendLine("<footer class=\"colophon\">${escapeXml(sig)} • Exported $dateLabel</footer>")
    }
    sb.appendLine("</article></body></html>")
    return sb.toString()
  }

  private fun htmlDirAttr(block: DocumentBlockNode): String =
    when (block.direction) {
      ParagraphDirection.RTL -> "rtl"
      ParagraphDirection.LTR -> "ltr"
      ParagraphDirection.AUTO -> if (containsArabicOrUrdu(block.text)) "rtl" else "auto"
    }

  private fun htmlAlignStyle(alignment: TextAlignment): String =
    when (alignment) {
      TextAlignment.CENTER -> " style=\"text-align:center\""
      TextAlignment.END -> " style=\"text-align:end\""
      TextAlignment.JUSTIFY -> " style=\"text-align:justify\""
      TextAlignment.START -> ""
    }

  private fun wrapHtmlInline(escapedText: String, block: DocumentBlockNode): String {
    var res = escapedText.replace("\n", "<br/>")
    if (block.formatting.bold) res = "<strong>$res</strong>"
    if (block.formatting.italic) res = "<em>$res</em>"
    if (block.formatting.underline) res = "<u>$res</u>"
    if (!block.formatting.linkUrl.isNullOrBlank()) {
      res = "<a style=\"color:#C8A252\" href=\"${escapeXml(block.formatting.linkUrl!!)}\">$res</a>"
    }
    return res
  }

  /**
   * Builds a standards-compliant OOXML (.docx) ZIP archive directly in Kotlin with [ZipOutputStream],
   * encoding headings, blockquotes, bullet/numbered items, bold/italic/underline runs, page breaks,
   * and <w:bidi/> right-to-left paragraph attributes for Urdu/Arabic script.
   */
  fun buildDocxBytes(
    book: Book,
    chapters: List<Chapter>,
    resolvedAuthor: String,
    authorProfile: AuthorProfile,
    options: ManuscriptExportOptions,
    nowMillis: Long,
  ): ByteArray {
    val contentTypesXml =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
        <Default Extension="xml" ContentType="application/xml"/>
        <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
        <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
      </Types>
      """.trimIndent()

    val rootRelsXml =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
      </Relationships>
      """.trimIndent()

    val docRelsXml =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
      </Relationships>
      """.trimIndent()

    val stylesXml =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
        <w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>
        <w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:rPr><w:b/><w:sz w:val="44"/></w:rPr></w:style>
        <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:sz w:val="32"/></w:rPr></w:style>
        <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:rPr><w:b/><w:sz w:val="28"/></w:rPr></w:style>
        <w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:rPr><w:b/><w:sz w:val="24"/></w:rPr></w:style>
        <w:style w:type="paragraph" w:styleId="Heading4"><w:name w:val="heading 4"/><w:rPr><w:b/><w:sz w:val="22"/></w:rPr></w:style>
        <w:style w:type="paragraph" w:styleId="Quote"><w:name w:val="Quote"/><w:rPr><w:i/></w:rPr></w:style>
      </w:styles>
      """.trimIndent()

    val documentXml = buildWordDocumentXml(book, chapters, resolvedAuthor, authorProfile, options, nowMillis)

    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      writeZipTextEntry(zip, "[Content_Types].xml", contentTypesXml)
      writeZipTextEntry(zip, "_rels/.rels", rootRelsXml)
      writeZipTextEntry(zip, "word/_rels/document.xml.rels", docRelsXml)
      writeZipTextEntry(zip, "word/styles.xml", stylesXml)
      writeZipTextEntry(zip, "word/document.xml", documentXml)
    }
    return out.toByteArray()
  }

  private fun buildWordDocumentXml(
    book: Book,
    chapters: List<Chapter>,
    resolvedAuthor: String,
    authorProfile: AuthorProfile,
    options: ManuscriptExportOptions,
    nowMillis: Long,
  ): String {
    val body = StringBuilder()

    // Title & Author metadata paragraphs
    appendWordParagraph(
      sb = body,
      text = book.title,
      styleId = "Title",
      isRtl = containsArabicOrUrdu(book.title),
      bold = true,
    )
    if (book.subtitle.isNotBlank()) {
      appendWordParagraph(
        sb = body,
        text = book.subtitle,
        styleId = "Normal",
        isRtl = containsArabicOrUrdu(book.subtitle),
        italic = true,
      )
    }
    if (resolvedAuthor.isNotBlank()) {
      val authorLine =
        if (authorProfile.penName.isNotBlank() && authorProfile.penName != resolvedAuthor) {
          "By $resolvedAuthor (${authorProfile.penName})"
        } else {
          "By $resolvedAuthor"
        }
      appendWordParagraph(sb = body, text = authorLine, styleId = "Normal", isRtl = containsArabicOrUrdu(authorLine))
    }
    if (book.description.isNotBlank()) {
      appendWordParagraph(
        sb = body,
        text = book.description,
        styleId = "Quote",
        isRtl = containsArabicOrUrdu(book.description),
        italic = true,
      )
    }

    if (options.includeTableOfContents && chapters.isNotEmpty()) {
      appendWordParagraph(sb = body, text = "Table of Contents", styleId = "Heading2", bold = true)
      chapters.forEachIndexed { idx, ch ->
        appendWordParagraph(
          sb = body,
          text = "${idx + 1}. ${ch.title} (${ch.wordCount} words)",
          styleId = "Normal",
          isRtl = containsArabicOrUrdu(ch.title),
        )
      }
    }

    chapters.forEachIndexed { chIdx, chapter ->
      if (options.includeChapterDividers && chIdx > 0) {
        body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
      }
      appendWordParagraph(
        sb = body,
        text = chapter.title,
        styleId = "Heading1",
        isRtl = chapter.scriptDirection == ScriptDirection.URDU_RTL || containsArabicOrUrdu(chapter.title),
        bold = true,
      )
      val doc = RichDocumentCodec.decodeFromTipTapJson(
        rawJson = chapter.contentJson,
        fallbackScript = chapter.scriptDirection,
        fallbackFontId = book.defaultFontId,
      )
      for (block in doc.blocks) {
        when (block.type) {
          DocumentBlockType.PAGE_BREAK -> {
            body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
          }
          DocumentBlockType.IMAGE -> {
            if (block.imageCaption.isNotBlank()) {
              appendWordParagraph(
                sb = body,
                text = "[Image: ${block.imageCaption}]",
                styleId = "Normal",
                italic = true,
              )
            }
          }
          DocumentBlockType.HEADING -> {
            if (block.text.isNotBlank()) {
              val style = "Heading${block.headingLevel.coerceIn(1, 4)}"
              appendWordParagraph(
                sb = body,
                text = block.text,
                styleId = style,
                isRtl = isBlockRtl(block),
                bold = true,
                italic = block.formatting.italic,
                underline = block.formatting.underline,
              )
            }
          }
          DocumentBlockType.BLOCKQUOTE -> {
            if (block.text.isNotBlank()) {
              appendWordParagraph(
                sb = body,
                text = block.text,
                styleId = "Quote",
                isRtl = isBlockRtl(block),
                bold = block.formatting.bold,
                italic = true,
                underline = block.formatting.underline,
              )
            }
          }
          DocumentBlockType.BULLET_LIST_ITEM -> {
            if (block.text.isNotBlank()) {
              appendWordParagraph(
                sb = body,
                text = "• ${block.text}",
                styleId = "Normal",
                isRtl = isBlockRtl(block),
                bold = block.formatting.bold,
                italic = block.formatting.italic,
                underline = block.formatting.underline,
              )
            }
          }
          DocumentBlockType.ORDERED_LIST_ITEM -> {
            if (block.text.isNotBlank()) {
              val num = block.orderedNumber.coerceAtLeast(1)
              appendWordParagraph(
                sb = body,
                text = "$num. ${block.text}",
                styleId = "Normal",
                isRtl = isBlockRtl(block),
                bold = block.formatting.bold,
                italic = block.formatting.italic,
                underline = block.formatting.underline,
              )
            }
          }
          DocumentBlockType.PARAGRAPH -> {
            if (block.text.isNotBlank()) {
              appendWordParagraph(
                sb = body,
                text = block.text,
                styleId = "Normal",
                isRtl = isBlockRtl(block),
                bold = block.formatting.bold,
                italic = block.formatting.italic,
                underline = block.formatting.underline,
              )
            }
          }
        }
      }
    }

    if (options.includeAuthorColophon) {
      val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(nowMillis))
      val sig = authorProfile.vaultSignature.ifBlank { "InkVault Personal Edition" }
      appendWordParagraph(sb = body, text = "$sig • Exported $dateLabel", styleId = "Normal", italic = true)
    }

    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $body
    <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>
  </w:body>
</w:document>"""
  }

  private fun appendWordParagraph(
    sb: StringBuilder,
    text: String,
    styleId: String,
    isRtl: Boolean = false,
    bold: Boolean = false,
    italic: Boolean = false,
    underline: Boolean = false,
  ) {
    sb.append("<w:p>")
    sb.append("<w:pPr><w:pStyle w:val=\"$styleId\"/>")
    if (isRtl) {
      sb.append("<w:bidi/>")
    }
    sb.append("</w:pPr>")
    sb.append("<w:r>")
    if (bold || italic || underline) {
      sb.append("<w:rPr>")
      if (bold) sb.append("<w:b/>")
      if (italic) sb.append("<w:i/>")
      if (underline) sb.append("<w:u w:val=\"single\"/>")
      sb.append("</w:rPr>")
    }
    val lines = text.replace("\r\n", "\n").split('\n')
    lines.forEachIndexed { idx, line ->
      if (idx > 0) sb.append("<w:br/>")
      sb.append("<w:t xml:space=\"preserve\">${escapeXml(line)}</w:t>")
    }
    sb.append("</w:r></w:p>")
  }

  private fun writeZipTextEntry(zip: ZipOutputStream, entryName: String, content: String) {
    zip.putNextEntry(ZipEntry(entryName))
    zip.write(content.toByteArray(Charsets.UTF_8))
    zip.closeEntry()
  }

  private fun isBlockRtl(block: DocumentBlockNode): Boolean =
    when (block.direction) {
      ParagraphDirection.RTL -> true
      ParagraphDirection.LTR -> false
      ParagraphDirection.AUTO -> containsArabicOrUrdu(block.text)
    }

  private fun containsArabicOrUrdu(text: String): Boolean =
    text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }

  private fun escapeXml(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      when (ch) {
        '&' -> sb.append("&amp;")
        '<' -> sb.append("&lt;")
        '>' -> sb.append("&gt;")
        '"' -> sb.append("&quot;")
        '\'' -> sb.append("&apos;")
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }
}
