package com.inkvault.personal.feature.editor

import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection

data class ChapterMatchHit(
  val chapterId: String,
  val chapterTitle: String,
  val matchCount: Int,
  val sampleSnippet: String,
)

data class ManuscriptMatchSummary(
  val query: String,
  val activeChapterMatches: Int,
  val totalBookMatches: Int,
  val chapterHits: List<ChapterMatchHit>,
)

object FindAndReplaceEngine {

  fun countOccurrences(
    text: String,
    query: String,
    matchCase: Boolean,
  ): Int {
    if (query.isEmpty() || text.isEmpty()) return 0
    var count = 0
    var startIndex = 0
    while (startIndex <= text.length - query.length) {
      val foundIndex = text.indexOf(query, startIndex = startIndex, ignoreCase = !matchCase)
      if (foundIndex < 0) break
      count++
      startIndex = foundIndex + query.length.coerceAtLeast(1)
    }
    return count
  }

  fun replaceOccurrences(
    text: String,
    query: String,
    replacement: String,
    matchCase: Boolean,
  ): Pair<String, Int> {
    if (query.isEmpty() || text.isEmpty()) return text to 0
    val sb = StringBuilder(text.length)
    var startIndex = 0
    var count = 0
    while (true) {
      val foundIndex = text.indexOf(query, startIndex = startIndex, ignoreCase = !matchCase)
      if (foundIndex < 0) {
        sb.append(text, startIndex, text.length)
        break
      }
      sb.append(text, startIndex, foundIndex)
      sb.append(replacement)
      count++
      startIndex = foundIndex + query.length
    }
    return sb.toString() to count
  }

  fun countMatchesInDocument(
    document: RichDocument,
    query: String,
    matchCase: Boolean,
  ): Int {
    if (query.isBlank()) return 0
    return document.blocks.sumOf { block ->
      when (block.type) {
        DocumentBlockType.PAGE_BREAK -> 0
        DocumentBlockType.IMAGE -> countOccurrences(block.imageCaption, query, matchCase)
        else -> countOccurrences(block.text, query, matchCase)
      }
    }
  }

  fun replaceInDocument(
    document: RichDocument,
    query: String,
    replacement: String,
    matchCase: Boolean,
  ): Pair<RichDocument, Int> {
    if (query.isEmpty()) return document to 0
    var totalReplaced = 0
    val updatedBlocks =
      document.blocks.map { block ->
        when (block.type) {
          DocumentBlockType.PAGE_BREAK -> block
          DocumentBlockType.IMAGE -> {
            val (nextCaption, replaced) =
              replaceOccurrences(block.imageCaption, query, replacement, matchCase)
            totalReplaced += replaced
            if (replaced > 0) block.copy(imageCaption = nextCaption) else block
          }
          else -> {
            val (nextText, replaced) =
              replaceOccurrences(block.text, query, replacement, matchCase)
            totalReplaced += replaced
            if (replaced > 0) block.copy(text = nextText) else block
          }
        }
      }
    if (totalReplaced == 0) return document to 0
    return document.copy(blocks = updatedBlocks) to totalReplaced
  }

  fun analyzeChapters(
    chapters: List<Chapter>,
    activeChapterId: String?,
    activeDocument: RichDocument,
    query: String,
    matchCase: Boolean,
    fallbackScript: ScriptDirection = ScriptDirection.MIXED,
    fallbackFontId: String = "noto_nastaliq_urdu",
  ): ManuscriptMatchSummary {
    if (query.isEmpty()) {
      return ManuscriptMatchSummary(
        query = query,
        activeChapterMatches = 0,
        totalBookMatches = 0,
        chapterHits = emptyList(),
      )
    }

    var activeMatches = 0
    var totalMatches = 0
    val hits = mutableListOf<ChapterMatchHit>()

    for (chapter in chapters) {
      val doc =
        if (chapter.id == activeChapterId) {
          activeDocument
        } else {
          RichDocumentCodec.decodeFromTipTapJson(
            rawJson = chapter.contentJson,
            fallbackScript = fallbackScript,
            fallbackFontId = fallbackFontId,
          )
        }
      val count = countMatchesInDocument(doc, query, matchCase)
      if (chapter.id == activeChapterId) {
        activeMatches = count
      }
      if (count > 0) {
        totalMatches += count
        val sample = extractSampleSnippet(doc, query, matchCase)
        hits +=
          ChapterMatchHit(
            chapterId = chapter.id,
            chapterTitle = chapter.title,
            matchCount = count,
            sampleSnippet = sample,
          )
      }
    }

    return ManuscriptMatchSummary(
      query = query,
      activeChapterMatches = activeMatches,
      totalBookMatches = totalMatches,
      chapterHits = hits,
    )
  }

  private fun extractSampleSnippet(
    document: RichDocument,
    query: String,
    matchCase: Boolean,
  ): String {
    for (block in document.blocks) {
      val source =
        if (block.type == DocumentBlockType.IMAGE) block.imageCaption else block.text
      val idx = source.indexOf(query, ignoreCase = !matchCase)
      if (idx >= 0) {
        val start = (idx - 24).coerceAtLeast(0)
        val end = (idx + query.length + 36).coerceAtMost(source.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < source.length) "…" else ""
        return "$prefix${source.substring(start, end)}$suffix"
      }
    }
    return ""
  }
}
