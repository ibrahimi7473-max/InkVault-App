package com.inkvault.personal.core.database

import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.SearchHit
import com.inkvault.personal.core.common.model.SearchQueryOptions
import com.inkvault.personal.core.common.model.TextSpanRange
import com.inkvault.personal.core.common.text.UrduNormalizer
import com.inkvault.personal.core.database.entity.ChapterEntity

object FtsSearchEngine {
  private val FTS_TOKEN_CLEAN_REGEX = Regex("[^\\p{L}\\p{N}\\u0600-\\u06FF_]")
  private const val AVG_CHARS_PER_PAGE = 1350

  fun ensureFtsTable(db: SupportSQLiteDatabase): Boolean {
    val alreadyExists =
      runCatching {
          db.query(
              "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'chapters_fts' LIMIT 1"
            )
            .use { it.moveToFirst() }
        }
        .getOrDefault(false)
    if (alreadyExists) return false

    val compileOptions = readCompileOptions(db)
    val supportsFts5 = compileOptions.any { it.contains("FTS5") }

    if (supportsFts5) {
      val fts5Created =
        runCatching {
            db.execSQL(
              """
              CREATE VIRTUAL TABLE IF NOT EXISTS `chapters_fts` USING fts5(
                `chapterId` UNINDEXED,
                `bookId` UNINDEXED,
                `bookTitle`,
                `chapterTitle`,
                `rawText`,
                `normalizedText`,
                tokenize = 'unicode61 remove_diacritics 0'
              )
              """.trimIndent()
            )
            true
          }
          .getOrDefault(false)
      if (fts5Created) return true
    }

    val supportsUnicode61 = compileOptions.none { it.contains("DISABLE_FTS3_UNICODE") }
    if (supportsUnicode61) {
      try {
        db.execSQL(
          """
          CREATE VIRTUAL TABLE IF NOT EXISTS `chapters_fts` USING fts4(
            `chapterId`,
            `bookId`,
            `bookTitle`,
            `chapterTitle`,
            `rawText`,
            `normalizedText`,
            tokenize=unicode61 "remove_diacritics=0"
          )
          """.trimIndent()
        )
        return true
      } catch (_: SQLiteException) {
        // Fallback to plain FTS4 tokenizer below.
      }
    }
    db.execSQL(
      """
      CREATE VIRTUAL TABLE IF NOT EXISTS `chapters_fts` USING fts4(
        `chapterId`,
        `bookId`,
        `bookTitle`,
        `chapterTitle`,
        `rawText`,
        `normalizedText`
      )
      """.trimIndent()
    )
    return true
  }

  private fun readCompileOptions(db: SupportSQLiteDatabase): Set<String> =
    runCatching {
        buildSet {
          db.query("PRAGMA compile_options").use { c ->
            while (c.moveToNext()) {
              add(c.getString(0).orEmpty().uppercase())
            }
          }
        }
      }
      .getOrDefault(emptySet())

  fun detectFtsVersion(db: SupportSQLiteDatabase): String {
    return runCatching {
        db.query("SELECT sql FROM sqlite_master WHERE name = 'chapters_fts' LIMIT 1").use { c ->
          if (c.moveToFirst()) {
            val sql = c.getString(0).orEmpty().lowercase()
            if (sql.contains("fts5")) "FTS5" else "FTS4"
          } else {
            "UNKNOWN"
          }
        }
      }
      .getOrDefault("FTS4")
  }

  fun syncChapter(
    db: SupportSQLiteDatabase,
    chapter: ChapterEntity,
    bookTitle: String,
    isBookActive: Boolean,
  ) {
    ensureFtsTable(db)
    db.execSQL("DELETE FROM `chapters_fts` WHERE `chapterId` = ?", arrayOf(chapter.id))
    if (!isBookActive) return

    val decodedText =
      runCatching {
          RichDocumentCodec.extractAllSearchableText(
            RichDocumentCodec.decodeFromTipTapJson(chapter.contentJson)
          )
        }
        .getOrDefault("")
    val rawText = decodedText.ifBlank { chapter.plainTextPreview }
    val normalizedText = UrduNormalizer.buildSearchTokens("$bookTitle ${chapter.title} $rawText")

    db.execSQL(
      """
      INSERT INTO `chapters_fts`(`chapterId`, `bookId`, `bookTitle`, `chapterTitle`, `rawText`, `normalizedText`)
      VALUES (?, ?, ?, ?, ?, ?)
      """.trimIndent(),
      arrayOf(chapter.id, chapter.bookId, bookTitle, chapter.title, rawText, normalizedText),
    )
  }

  fun deleteChapter(db: SupportSQLiteDatabase, chapterId: String) {
    ensureFtsTable(db)
    db.execSQL("DELETE FROM `chapters_fts` WHERE `chapterId` = ?", arrayOf(chapterId))
  }

  fun deleteBook(db: SupportSQLiteDatabase, bookId: String) {
    ensureFtsTable(db)
    db.execSQL("DELETE FROM `chapters_fts` WHERE `bookId` = ?", arrayOf(bookId))
  }

  fun syncBookChapters(db: SupportSQLiteDatabase, bookId: String) {
    ensureFtsTable(db)
    db.execSQL("DELETE FROM `chapters_fts` WHERE `bookId` = ?", arrayOf(bookId))
    var bookTitle = ""
    var isActive = false
    db.query("SELECT title, status FROM books WHERE id = ? LIMIT 1", arrayOf(bookId)).use { c ->
      if (c.moveToFirst()) {
        bookTitle = c.getString(0).orEmpty()
        isActive = c.getString(1) != "DELETED"
      }
    }
    if (!isActive) return

    val chaptersToInsert = mutableListOf<Array<Any>>()
    db.query(
        """
        SELECT id, title, contentJson, plainTextPreview
        FROM chapters
        WHERE bookId = ?
        ORDER BY orderIndex ASC
        """.trimIndent(),
        arrayOf(bookId),
      )
      .use { c ->
        while (c.moveToNext()) {
          val chId = c.getString(0)
          val chTitle = c.getString(1)
          val contentJson = c.getString(2)
          val preview = c.getString(3)
          val rawText =
            runCatching {
                RichDocumentCodec.extractAllSearchableText(
                  RichDocumentCodec.decodeFromTipTapJson(contentJson)
                )
              }
              .getOrDefault("")
              .ifBlank { preview }
          val normalizedText = UrduNormalizer.buildSearchTokens("$bookTitle $chTitle $rawText")
          chaptersToInsert += arrayOf(chId, bookId, bookTitle, chTitle, rawText, normalizedText)
        }
      }

    for (args in chaptersToInsert) {
      db.execSQL(
        """
        INSERT INTO `chapters_fts`(`chapterId`, `bookId`, `bookTitle`, `chapterTitle`, `rawText`, `normalizedText`)
        VALUES (?, ?, ?, ?, ?, ?)
        """.trimIndent(),
        args,
      )
    }
  }

  fun rebuildAll(db: SupportSQLiteDatabase) {
    ensureFtsTable(db)
    db.beginTransaction()
    try {
      db.execSQL("DELETE FROM `chapters_fts`")
      val stmt =
        db.compileStatement(
          """
          INSERT INTO `chapters_fts`(`chapterId`, `bookId`, `bookTitle`, `chapterTitle`, `rawText`, `normalizedText`)
          VALUES (?, ?, ?, ?, ?, ?)
          """.trimIndent()
        )
      db.query(
          """
          SELECT c.id, c.bookId, b.title, c.title, c.contentJson, c.plainTextPreview
          FROM chapters c
          INNER JOIN books b ON b.id = c.bookId
          WHERE b.status != 'DELETED'
          """.trimIndent()
        )
        .use { cursor ->
          while (cursor.moveToNext()) {
            val chId = cursor.getString(0)
            val bookId = cursor.getString(1)
            val bookTitle = cursor.getString(2)
            val chTitle = cursor.getString(3)
            val contentJson = cursor.getString(4)
            val preview = cursor.getString(5)
            val rawText =
              runCatching {
                  RichDocumentCodec.extractAllSearchableText(
                    RichDocumentCodec.decodeFromTipTapJson(contentJson)
                  )
                }
                .getOrDefault("")
                .ifBlank { preview }
            val normalizedText = UrduNormalizer.buildSearchTokens("$bookTitle $chTitle $rawText")
            stmt.clearBindings()
            stmt.bindString(1, chId)
            stmt.bindString(2, bookId)
            stmt.bindString(3, bookTitle)
            stmt.bindString(4, chTitle)
            stmt.bindString(5, rawText)
            stmt.bindString(6, normalizedText)
            stmt.executeInsert()
          }
        }
      stmt.close()
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  fun countIndexedChapters(db: SupportSQLiteDatabase): Int {
    ensureFtsTable(db)
    return db.query("SELECT COUNT(*) FROM `chapters_fts`").use { c ->
      if (c.moveToFirst()) c.getInt(0) else 0
    }
  }

  fun search(db: SupportSQLiteDatabase, options: SearchQueryOptions): List<SearchHit> {
    ensureFtsTable(db)
    val expansion = UrduNormalizer.expandQueryTerms(options.query, options.includeRomanAliases)
    if (expansion.rawTerms.isEmpty()) return emptyList()

    val ftsVersion = detectFtsVersion(db)
    val supportsParentheses =
      ftsVersion == "FTS5" || readCompileOptions(db).any { it.contains("PARENTHESIS") }
    val ftsExpr = buildFtsMatchExpression(expansion, options.includeRomanAliases, supportsParentheses)
    val results = linkedMapOf<String, SearchHit>()
    val highlightTerms =
      if (options.includeRomanAliases) expansion.aliasExpandedTerms + expansion.rawTerms
      else expansion.primaryNormalizedTerms + expansion.rawTerms

    if (ftsExpr.isNotBlank()) {
      val orderClause =
        if (ftsVersion == "FTS5") "ORDER BY bm25(chapters_fts) ASC, c.updatedAtMillis DESC"
        else "ORDER BY c.updatedAtMillis DESC"

      val sqlBuilder = StringBuilder(
        """
        SELECT
          c.id,
          c.bookId,
          b.title,
          c.title,
          c.orderIndex,
          c.scriptDirection,
          c.updatedAtMillis,
          chapters_fts.rawText,
          chapters_fts.normalizedText
        FROM chapters_fts
        INNER JOIN chapters c ON c.id = chapters_fts.chapterId
        INNER JOIN books b ON b.id = c.bookId
        WHERE chapters_fts MATCH ?
          AND b.status != 'DELETED'
        """.trimIndent()
      )
      val args = mutableListOf<Any>(ftsExpr)
      if (!options.bookIdFilter.isNullOrBlank()) {
        sqlBuilder.append(" AND c.bookId = ?")
        args += options.bookIdFilter!!
      }
      if (options.scriptFilter != null) {
        sqlBuilder.append(" AND c.scriptDirection = ?")
        args += options.scriptFilter!!.name
      }
      sqlBuilder.append(" $orderClause LIMIT ?")
      args += options.limit.coerceIn(1, 200)

      try {
        db.query(sqlBuilder.toString(), args.toTypedArray()).use { c ->
          while (c.moveToNext()) {
            val chapterId = c.getString(0)
            val bookId = c.getString(1)
            val bookTitle = c.getString(2)
            val chapterTitle = c.getString(3)
            val orderIndex = c.getInt(4)
            val scriptDir =
              ScriptDirection.entries.firstOrNull { it.name == c.getString(5) }
                ?: ScriptDirection.MIXED
            val updatedAt = c.getLong(6)
            val rawText = c.getString(7)
            val storedNormalizedText = c.getString(8)

            val combinedForSnippet = rawText.ifBlank { chapterTitle }
            val snippetResult =
              UrduNormalizer.extractHighlightedSnippet(
                fullText = combinedForSnippet,
                matchTerms = highlightTerms,
              )

            val directHit =
              expansion.rawTerms.any {
                combinedForSnippet.contains(it, ignoreCase = true) ||
                  chapterTitle.contains(it, ignoreCase = true) ||
                  bookTitle.contains(it, ignoreCase = true)
              } ||
                expansion.primaryNormalizedTerms.any {
                  it.isNotBlank() && storedNormalizedText.contains(it, ignoreCase = true)
                }

            val firstMatchPos = findFirstCharOffset(combinedForSnippet, highlightTerms)
            val estPage = (firstMatchPos / AVG_CHARS_PER_PAGE).coerceAtLeast(0)

            results[chapterId] =
              SearchHit(
                bookId = bookId,
                bookTitle = bookTitle,
                chapterId = chapterId,
                chapterTitle = chapterTitle,
                chapterOrderIndex = orderIndex,
                estimatedPageIndex = estPage,
                scriptDirection = scriptDir,
                snippet = snippetResult.snippet.ifBlank { chapterTitle },
                matchRanges = snippetResult.matchRanges.map { TextSpanRange(it.first, it.second) },
                matchCount = snippetResult.matchCount.coerceAtLeast(1),
                matchedViaAlias = options.includeRomanAliases && !directHit,
                matchedViaFuzzy = false,
                updatedAtMillis = updatedAt,
              )
          }
        }
      } catch (_: SQLiteException) {
        // Fall through cleanly to fuzzy fallback when an edge-case query fails FTS MATCH.
      }
    }

    if (options.includeFuzzyFallback && results.size < options.limit) {
      val fuzzyQueryTokens = expansion.primaryNormalizedTerms.ifEmpty { expansion.rawTerms }
      val sqlBuilder = StringBuilder(
        """
        SELECT c.id, c.bookId, b.title, c.title, c.orderIndex, c.scriptDirection, c.updatedAtMillis, c.plainTextPreview, c.normalizedSearchText
        FROM chapters c
        INNER JOIN books b ON b.id = c.bookId
        WHERE b.status != 'DELETED'
        """.trimIndent()
      )
      val args = mutableListOf<Any>()
      if (!options.bookIdFilter.isNullOrBlank()) {
        sqlBuilder.append(" AND c.bookId = ?")
        args += options.bookIdFilter!!
      }
      if (options.scriptFilter != null) {
        sqlBuilder.append(" AND c.scriptDirection = ?")
        args += options.scriptFilter!!.name
      }
      sqlBuilder.append(" ORDER BY c.updatedAtMillis DESC LIMIT 400")

      db.query(sqlBuilder.toString(), args.toTypedArray()).use { c ->
        while (c.moveToNext() && results.size < options.limit) {
          val chapterId = c.getString(0)
          if (results.containsKey(chapterId)) continue

          val bookId = c.getString(1)
          val bookTitle = c.getString(2)
          val chapterTitle = c.getString(3)
          val orderIndex = c.getInt(4)
          val scriptDir =
            ScriptDirection.entries.firstOrNull { it.name == c.getString(5) }
              ?: ScriptDirection.MIXED
          val updatedAt = c.getLong(6)
          val preview = c.getString(7)
          val normalizedText = c.getString(8)

          val fuzzyWord =
            UrduNormalizer.findFuzzyMatchInTokens(
              queryTokens = fuzzyQueryTokens,
              candidateText = "$bookTitle $chapterTitle $preview $normalizedText",
              maxDistance = 2,
            )
          if (fuzzyWord != null) {
            val snippetText = preview.ifBlank { chapterTitle }
            val snippetResult =
              UrduNormalizer.extractHighlightedSnippet(
                fullText = snippetText,
                matchTerms = listOf(fuzzyWord) + highlightTerms,
              )
            results[chapterId] =
              SearchHit(
                bookId = bookId,
                bookTitle = bookTitle,
                chapterId = chapterId,
                chapterTitle = chapterTitle,
                chapterOrderIndex = orderIndex,
                estimatedPageIndex = 0,
                scriptDirection = scriptDir,
                snippet = snippetResult.snippet.ifBlank { chapterTitle },
                matchRanges = snippetResult.matchRanges.map { TextSpanRange(it.first, it.second) },
                matchCount = snippetResult.matchCount.coerceAtLeast(1),
                matchedViaAlias = false,
                matchedViaFuzzy = true,
                updatedAtMillis = updatedAt,
              )
          }
        }
      }
    }

    return results.values.toList()
  }

  private fun buildFtsMatchExpression(
    expansion: UrduNormalizer.QueryExpansion,
    includeRomanAliases: Boolean,
    supportsParentheses: Boolean,
  ): String {
    val groups = mutableListOf<String>()
    for (rawToken in expansion.rawTerms) {
      val urduNorm = UrduNormalizer.normalizeUrdu(rawToken)
      val romanNorm = UrduNormalizer.normalizeRomanUrdu(urduNorm)
      val variants = linkedSetOf<String>()
      variants += sanitizeFtsToken(rawToken)
      variants += sanitizeFtsToken(urduNorm)
      variants += sanitizeFtsToken(romanNorm)
      if (includeRomanAliases) {
        UrduNormalizer.expandRomanAliases(rawToken).forEach { variants += sanitizeFtsToken(it) }
        UrduNormalizer.expandRomanAliases(urduNorm).forEach { variants += sanitizeFtsToken(it) }
      }
      val cleanVariants = variants.filter { it.isNotBlank() }
      if (cleanVariants.size == 1) {
        groups += "${cleanVariants.first()}*"
      } else if (cleanVariants.size > 1) {
        val joined = cleanVariants.joinToString(" OR ") { "$it*" }
        groups += if (supportsParentheses) "($joined)" else joined
      }
    }
    return if (supportsParentheses) groups.joinToString(" AND ") else groups.joinToString(" ")
  }

  private fun sanitizeFtsToken(token: String): String =
    FTS_TOKEN_CLEAN_REGEX.replace(token.trim(), "").lowercase()

  private fun findFirstCharOffset(text: String, terms: List<String>): Int {
    var earliest = Int.MAX_VALUE
    for (term in terms) {
      if (term.length < 2) continue
      val idx = text.indexOf(term, ignoreCase = true)
      if (idx in 0 until earliest) {
        earliest = idx
      }
    }
    return if (earliest == Int.MAX_VALUE) 0 else earliest
  }
}
