package com.inkvault.personal.feature.pdf

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.pagination.PaginatedDocument
import com.inkvault.personal.core.common.pdf.PdfExportOptions
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Prototype B Engine #3: Pure JVM PDF 1.4 vector stream writer (zero Android graphics dependencies).
 * Used to benchmark raw vector PDF stream size/speed and demonstrate why standard PDF 1.4 Type1/CID
 * writers without HarfBuzz OpenType GSUB/GPOS cannot authentically shape cursive Urdu Nastaliq.
 */
object RawPdf14VectorPrototype {

  fun writeVectorPdf(
    book: Book,
    paginated: PaginatedDocument,
    options: PdfExportOptions,
    outputFile: File,
  ): Int {
    outputFile.parentFile?.mkdirs()
    val w = paginated.config.effectivePageWidthPt.roundToInt().coerceAtLeast(220)
    val h = paginated.config.effectivePageHeightPt.roundToInt().coerceAtLeast(280)

    val tocEntries =
      if (options.includeTableOfContents) paginated.tocEntries else emptyList()
    val entriesPerTocPage = ((h - 160) / 26).coerceIn(6, 28)
    val tocChunks =
      if (tocEntries.isNotEmpty()) tocEntries.chunked(entriesPerTocPage) else emptyList()
    val frontMatterCount = (if (options.includeCoverPage) 1 else 0) + tocChunks.size
    val totalPages = frontMatterCount + paginated.pages.size

    val pageStreams = ArrayList<String>()
    if (options.includeCoverPage) {
      pageStreams.add(buildCoverStream(book, w, h))
    }
    tocChunks.forEachIndexed { tocIdx, chunk ->
      val tocLines =
        chunk.map { entry ->
          val resolved = entry.pageIndex + 1 + frontMatterCount
          "${toAsciiSafePdfLine(entry.title).take(54)} .... $resolved"
        }
      pageStreams.add(
        buildBodyStream(
          bookTitle = book.title,
          chapterTitle = if (tocIdx == 0) "Table of Contents" else "Table of Contents (Cont.)",
          pageNumber = pageStreams.size + 1,
          totalPages = totalPages,
          lines = tocLines,
          w = w,
          h = h,
          marginsTop = options.margins.topPt,
          marginsStart = options.margins.startPt,
        )
      )
    }
    paginated.pages.forEachIndexed { _, page ->
      pageStreams.add(
        buildBodyStream(
          bookTitle = book.title,
          chapterTitle = page.chapterTitle,
          pageNumber = pageStreams.size + 1,
          totalPages = totalPages,
          lines = page.slices.map { toAsciiSafePdfLine(it.text) },
          w = w,
          h = h,
          marginsTop = options.margins.topPt,
          marginsStart = options.margins.startPt,
        )
      )
    }
    if (pageStreams.isEmpty()) {
      pageStreams.add(buildCoverStream(book, w, h))
    }

    val pdfBytes = assemblePdf14(pageStreams, w, h)
    FileOutputStream(outputFile).use { it.write(pdfBytes) }
    return pageStreams.size
  }

  private fun buildCoverStream(book: Book, w: Int, h: Int): String = buildString {
    append("0.08 0.08 0.10 rg 0 0 $w $h re f\n")
    append("0.78 0.63 0.32 RG 1.2 w 24 24 ${w - 48} ${h - 48} re S\n")
    append("BT /F1 20 Tf 0.95 0.93 0.90 rg 48 ${h - 180} Td (${escapePdfString(toAsciiSafePdfLine(book.title))}) Tj ET\n")
    if (book.author.isNotBlank()) {
      append("BT /F1 12 Tf 0.78 0.63 0.32 rg 48 84 Td (${escapePdfString(toAsciiSafePdfLine(book.author))}) Tj ET\n")
    }
  }

  private fun buildBodyStream(
    bookTitle: String,
    chapterTitle: String,
    pageNumber: Int,
    totalPages: Int,
    lines: List<String>,
    w: Int,
    h: Int,
    marginsTop: Float,
    marginsStart: Float,
  ): String = buildString {
    append("1 1 1 rg 0 0 $w $h re f\n")
    append("0.78 0.63 0.32 RG 0.5 w ${marginsStart.roundToInt()} ${h - marginsTop.roundToInt()} ${w - (marginsStart * 2).roundToInt()} 0 re S\n")
    append("BT /F1 9 Tf 0.45 0.42 0.38 rg ${marginsStart.roundToInt()} ${h - marginsTop.roundToInt() + 8} Td (${escapePdfString(toAsciiSafePdfLine("$bookTitle - $chapterTitle"))}) Tj ET\n")

    var y = h - marginsTop - 28f
    lines.take(28).forEach { line ->
      if (y > 48f) {
        append("BT /F1 11 Tf 0.10 0.10 0.09 rg ${marginsStart.roundToInt()} ${y.roundToInt()} Td (${escapePdfString(line.take(78))}) Tj ET\n")
        y -= 18f
      }
    }
    append("BT /F1 9 Tf 0.54 0.39 0.12 rg ${w / 2 - 24} 28 Td (Page $pageNumber of $totalPages) Tj ET\n")
  }

  private fun assemblePdf14(pageStreams: List<String>, w: Int, h: Int): ByteArray {
    val out = ByteArrayOutputStream()
    fun writeStr(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))

    val offsets = ArrayList<Int>()
    writeStr("%PDF-1.4\n")

    // Object 1: Catalog, Object 2: Pages, Object 3: Font Helvetica
    val pageCount = pageStreams.size
    val kidsRefs = (0 until pageCount).joinToString(" ") { "${4 + it * 2} 0 R" }

    offsets.add(out.size())
    writeStr("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

    offsets.add(out.size())
    writeStr("2 0 obj\n<< /Type /Pages /Kids [$kidsRefs] /Count $pageCount >>\nendobj\n")

    offsets.add(out.size())
    writeStr("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")

    pageStreams.forEachIndexed { i, streamBody ->
      val pageObjId = 4 + i * 2
      val contentObjId = pageObjId + 1
      offsets.add(out.size())
      writeStr(
        "$pageObjId 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] /Resources << /Font << /F1 3 0 R >> >> /Contents $contentObjId 0 R >>\nendobj\n"
      )
      val streamBytes = streamBody.toByteArray(Charsets.US_ASCII)
      offsets.add(out.size())
      writeStr("$contentObjId 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n")
      out.write(streamBytes)
      writeStr("\nendstream\nendobj\n")
    }

    val xrefPos = out.size()
    writeStr("xref\n0 ${offsets.size + 1}\n")
    writeStr("0000000000 65535 f \n")
    offsets.forEach { offset ->
      writeStr(String.format("%010d 00000 n \n", offset))
    }
    writeStr("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
    return out.toByteArray()
  }

  private fun toAsciiSafePdfLine(raw: String): String {
    val sb = StringBuilder(raw.length)
    raw.forEach { ch ->
      sb.append(
        if (ch.code in 32..126) ch
        else if (ch in '\u0600'..'\u06FF') '?' // Demonstrates non-HarfBuzz Arabic/Urdu failure cleanly
        else ' '
      )
    }
    return sb.toString().trim().ifEmpty { "[RTL / Unicode Line]" }
  }

  private fun escapePdfString(value: String): String =
    value.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
}
