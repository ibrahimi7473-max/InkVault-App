package com.inkvault.personal.feature.publish

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.ScriptDistributionItem
import com.inkvault.personal.core.common.model.TopManuscriptStat
import com.inkvault.personal.core.common.model.VaultPortfolioSummary

object VaultInsightsCalculator {

  fun computeSummary(
    books: List<Book>,
    chapters: List<Chapter>,
    readingProgressList: List<ReadingProgress>,
    bookmarks: List<Bookmark>,
    captures: List<CaptureItem>,
  ): VaultPortfolioSummary {
    val nonDeletedBooks = books.filter { it.status != BookStatus.DELETED }
    val activeBooks =
      nonDeletedBooks.filter { it.status == BookStatus.DRAFT || it.status == BookStatus.COMPLETED }
    val draftBooks = nonDeletedBooks.count { it.status == BookStatus.DRAFT }
    val completedBooks = nonDeletedBooks.count { it.status == BookStatus.COMPLETED }
    val archivedBooks = nonDeletedBooks.count { it.status == BookStatus.ARCHIVED }

    val nonDeletedIds = nonDeletedBooks.mapTo(HashSet()) { it.id }
    val chaptersByBook = chapters.filter { it.bookId in nonDeletedIds }.groupBy { it.bookId }
    val progressByBook = readingProgressList.associateBy { it.bookId }

    val totalWords = chaptersByBook.values.flatten().sumOf { it.wordCount }
    val totalChapters = chaptersByBook.values.sumOf { it.size }
    val totalPages = activeBooks.sumOf { it.pageCountEstimate }
    val totalReadingSeconds = readingProgressList.sumOf { it.totalReadingSeconds }

    val scriptDistribution =
      ScriptDirection.entries
        .mapNotNull { script ->
          val matchingBooks = activeBooks.filter { it.primaryScript == script }
          if (matchingBooks.isEmpty()) {
            null
          } else {
            val wordsForScript =
              matchingBooks.sumOf { b -> chaptersByBook[b.id].orEmpty().sumOf { it.wordCount } }
            val denominator = totalWords.coerceAtLeast(1)
            val sharePercent =
              if (totalWords > 0) ((wordsForScript * 100f) / denominator).toInt().coerceIn(0, 100)
              else ((matchingBooks.size * 100f) / activeBooks.size.coerceAtLeast(1)).toInt()
            ScriptDistributionItem(
              script = script,
              bookCount = matchingBooks.size,
              wordCount = wordsForScript,
              sharePercent = sharePercent,
            )
          }
        }
        .sortedByDescending { it.wordCount }

    val topManuscripts =
      activeBooks
        .map { book ->
          val bookChapters = chaptersByBook[book.id].orEmpty()
          TopManuscriptStat(
            bookId = book.id,
            title = book.title,
            author = book.author,
            status = book.status,
            primaryScript = book.primaryScript,
            chapterCount = bookChapters.size,
            wordCount = bookChapters.sumOf { it.wordCount },
            readingSeconds = progressByBook[book.id]?.totalReadingSeconds ?: 0L,
          )
        }
        .sortedWith(compareByDescending<TopManuscriptStat> { it.wordCount }.thenBy { it.title })
        .take(5)

    return VaultPortfolioSummary(
      activeBooksCount = activeBooks.size,
      draftBooksCount = draftBooks,
      completedBooksCount = completedBooks,
      archivedBooksCount = archivedBooks,
      totalChaptersCount = totalChapters,
      totalWordsCount = totalWords,
      totalEstimatedPages = totalPages,
      totalBookmarksCount = bookmarks.size,
      totalCapturesCount = captures.size,
      totalReadingSeconds = totalReadingSeconds,
      scriptDistribution = scriptDistribution,
      topManuscripts = topManuscripts,
    )
  }
}
