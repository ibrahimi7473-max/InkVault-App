package com.inkvault.personal.feature.pdf

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.TextAlignment
import com.inkvault.personal.core.common.pagination.PageSizePreset
import com.inkvault.personal.core.common.pdf.PdfExportOptions
import kotlin.math.roundToInt

/**
 * Prototype B Engine #2: Self-contained HTML5 + CSS @page generator for Chromium Blink/HarfBuzz
 * printing via Android's [PrintManager] & WebView PrintDocumentAdapter.
 */
object PdfHtmlPrintBuilder {

  fun buildPrintableHtml(
    book: Book,
    chapters: List<Chapter>,
    options: PdfExportOptions,
  ): String {
    val widthPt =
      when (options.pageSizePreset) {
        PageSizePreset.CUSTOM -> options.customWidthPt
        else -> options.pageSizePreset.widthPt
      }.roundToInt()
    val heightPt =
      when (options.pageSizePreset) {
        PageSizePreset.CUSTOM -> options.customHeightPt
        else -> options.pageSizePreset.heightPt
      }.roundToInt()

    val sb = StringBuilder(4096)
    sb.append(
      """
      <!DOCTYPE html>
      <html>
      <head>
        <meta charset="utf-8" />
        <style>
          @page {
            size: ${widthPt}pt ${heightPt}pt;
            margin: ${options.margins.topPt}pt ${options.margins.endPt}pt ${options.margins.bottomPt}pt ${options.margins.startPt}pt;
          }
          body {
            font-family: 'Noto Nastaliq Urdu', 'Noto Naskh Arabic', 'Playfair Display', serif;
            color: #1A1917;
            background: #FFFFFF;
            margin: 0;
            padding: 0;
          }
          .cover {
            page-break-after: always;
            min-height: 85vh;
            display: flex;
            flex-direction: column;
            justify-content: center;
            align-items: center;
            text-align: center;
            background: #14151A;
            color: #F2EFE9;
            padding: 40pt;
            border: 1.5pt solid #C8A252;
          }
          .cover h1 { color: #E3C888; font-size: 26pt; margin-bottom: 10pt; }
          .cover p { color: #C8A252; font-size: 13pt; }
          .toc { page-break-after: always; }
          .toc h2 { border-bottom: 1pt solid #C8A252; padding-bottom: 6pt; }
          .chapter { ${if (options.startEachChapterOnNewPage) "page-break-before: always;" else ""} }
          .page-break { page-break-after: always; }
          blockquote { border-inline-start: 3pt solid #C8A252; padding-inline-start: 10pt; font-style: italic; }
        </style>
      </head>
      <body>
      """.trimIndent()
    )

    if (options.includeCoverPage) {
      sb.append("<section class='cover'>")
      sb.append("<h1>${escapeHtml(book.title)}</h1>")
      if (book.subtitle.isNotBlank()) sb.append("<p>${escapeHtml(book.subtitle)}</p>")
      if (book.author.isNotBlank()) sb.append("<p>${escapeHtml(book.author)}</p>")
      sb.append("</section>")
    }

    val orderedChapters = chapters.sortedBy { it.orderIndex }
    if (options.includeTableOfContents && orderedChapters.isNotEmpty()) {
      sb.append("<section class='toc'><h2>Table of Contents</h2><ol>")
      orderedChapters.forEach { ch ->
        sb.append("<li>${escapeHtml(ch.title)}</li>")
      }
      sb.append("</ol></section>")
    }

    orderedChapters.forEach { chapter ->
      val doc =
        RichDocumentCodec.decodeFromTipTapJson(
          rawJson = chapter.contentJson,
          fallbackScript = chapter.scriptDirection,
          fallbackFontId = book.defaultFontId,
        )
      sb.append("<article class='chapter'>")
      sb.append("<h2>${escapeHtml(chapter.title)}</h2>")
      doc.blocks.forEach { block ->
        val dirAttr =
          when (block.direction) {
            ParagraphDirection.RTL -> "rtl"
            ParagraphDirection.LTR -> "ltr"
            ParagraphDirection.AUTO -> "auto"
          }
        val alignCss =
          when (block.alignment) {
            TextAlignment.CENTER -> "center"
            TextAlignment.END -> "end"
            TextAlignment.JUSTIFY -> "justify"
            TextAlignment.START -> "start"
          }
        val fontSize = ((block.fontSizeSp ?: doc.preferences.fontSizeSp) * options.fontScale).roundToInt()
        val styleAttr = "font-size:${fontSize}pt;line-height:${doc.preferences.lineSpacingMultiplier};text-align:$alignCss;"
        when (block.type) {
          DocumentBlockType.PAGE_BREAK -> sb.append("<div class='page-break'></div>")
          DocumentBlockType.HEADING -> {
            val lvl = block.headingLevel.coerceIn(1, 4)
            sb.append("<h$lvl dir='$dirAttr' style='$styleAttr'>${escapeHtml(block.text)}</h$lvl>")
          }
          DocumentBlockType.BLOCKQUOTE ->
            sb.append("<blockquote dir='$dirAttr' style='$styleAttr'>${escapeHtml(block.text)}</blockquote>")
          DocumentBlockType.BULLET_LIST_ITEM ->
            sb.append("<p dir='$dirAttr' style='$styleAttr'>&bull; ${escapeHtml(block.text)}</p>")
          DocumentBlockType.ORDERED_LIST_ITEM ->
            sb.append("<p dir='$dirAttr' style='$styleAttr'>${block.orderedNumber}. ${escapeHtml(block.text)}</p>")
          DocumentBlockType.IMAGE -> {
            if (block.imageCaption.isNotBlank()) {
              sb.append("<figure><figcaption>${escapeHtml(block.imageCaption)}</figcaption></figure>")
            }
          }
          DocumentBlockType.PARAGRAPH ->
            sb.append("<p dir='$dirAttr' style='$styleAttr'>${escapeHtml(block.text)}</p>")
        }
      }
      sb.append("</article>")
    }

    sb.append("</body></html>")
    return sb.toString()
  }

  /**
   * Launches Android's system Chromium Print / Save-as-PDF dialog for users who explicitly pick
   * the WebView HTML print fallback.
   */
  fun launchChromiumPrintJob(
    context: Context,
    book: Book,
    chapters: List<Chapter>,
    options: PdfExportOptions,
    onResultMessage: (String) -> Unit,
  ) {
    runCatching {
        val html = buildPrintableHtml(book, chapters, options)
        val webView = WebView(context)
        webView.webViewClient =
          object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
              val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
              if (printManager != null && view != null) {
                val jobName = "${book.title.take(32)} - InkVault Print"
                val adapter = view.createPrintDocumentAdapter(jobName)
                val mediaSize =
                  when (options.pageSizePreset) {
                    PageSizePreset.A4 -> PrintAttributes.MediaSize.ISO_A4
                    PageSizePreset.A5 -> PrintAttributes.MediaSize.ISO_A5
                    else -> PrintAttributes.MediaSize.NA_GOVT_LETTER
                  }
                val attrs = PrintAttributes.Builder().setMediaSize(mediaSize).build()
                printManager.print(jobName, adapter, attrs)
                onResultMessage("Chromium print sheet opened for \"${book.title}\"")
              } else {
                onResultMessage("System PrintManager unavailable on this device")
              }
            }
          }
        webView.loadDataWithBaseURL("https://inkvault.local/", html, "text/html", "UTF-8", null)
      }
      .onFailure { err ->
        onResultMessage(err.message ?: "Unable to launch Chromium print service")
      }
  }

  private fun escapeHtml(text: String): String =
    text
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
}
