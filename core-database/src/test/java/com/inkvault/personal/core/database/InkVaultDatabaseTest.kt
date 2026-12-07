package com.inkvault.personal.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.common.model.Category
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.EditorDraftCheckpoint
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.ReaderThemeChoice
import com.inkvault.personal.core.common.model.ReadingModeLayout
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.SearchHistoryEntry
import com.inkvault.personal.core.common.model.SearchQueryOptions
import com.inkvault.personal.core.common.model.VersionSnapshot
import com.inkvault.personal.core.database.repository.RoomBookRepository
import com.inkvault.personal.core.database.repository.RoomBookmarkRepository
import com.inkvault.personal.core.database.repository.RoomCaptureRepository
import com.inkvault.personal.core.database.repository.RoomCategoryRepository
import com.inkvault.personal.core.database.repository.RoomChapterRepository
import com.inkvault.personal.core.database.repository.RoomCoverDesignRepository
import com.inkvault.personal.core.database.repository.RoomEditorDraftRepository
import com.inkvault.personal.core.database.repository.RoomReadingProgressRepository
import com.inkvault.personal.core.database.repository.RoomSearchRepository
import com.inkvault.personal.core.database.repository.RoomTemplateRepository
import com.inkvault.personal.core.database.repository.RoomVersionSnapshotRepository
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InkVaultDatabaseTest {

  private lateinit var db: InkVaultDatabase
  private lateinit var bookRepo: RoomBookRepository
  private lateinit var chapterRepo: RoomChapterRepository
  private lateinit var categoryRepo: RoomCategoryRepository
  private lateinit var templateRepo: RoomTemplateRepository
  private lateinit var coverDesignRepo: RoomCoverDesignRepository
  private lateinit var snapshotRepo: RoomVersionSnapshotRepository
  private lateinit var draftRepo: RoomEditorDraftRepository
  private lateinit var bookmarkRepo: RoomBookmarkRepository
  private lateinit var progressRepo: RoomReadingProgressRepository
  private lateinit var searchRepo: RoomSearchRepository
  private lateinit var captureRepo: RoomCaptureRepository

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = InkVaultDatabase.create(context, inMemory = true)
    bookRepo = RoomBookRepository(db, db.bookDao(), db.chapterDao())
    chapterRepo = RoomChapterRepository(db, db.chapterDao())
    categoryRepo = RoomCategoryRepository(db.categoryDao())
    templateRepo = RoomTemplateRepository(db.templateDao())
    coverDesignRepo = RoomCoverDesignRepository(db.coverDesignDao())
    snapshotRepo = RoomVersionSnapshotRepository(db.versionSnapshotDao())
    draftRepo = RoomEditorDraftRepository(db.editorDraftDao())
    bookmarkRepo = RoomBookmarkRepository(db.bookmarkDao())
    progressRepo = RoomReadingProgressRepository(db.readingProgressDao())
    searchRepo = RoomSearchRepository(db, db.searchHistoryDao())
    captureRepo = RoomCaptureRepository(db.captureDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `built-in templates seed idempotently with all 7 required presets`() = runTest {
    templateRepo.ensureBuiltInTemplatesSeeded()
    templateRepo.ensureBuiltInTemplatesSeeded()
    val templates = templateRepo.observeTemplates().first()
    assertEquals(7, templates.size)
    assertTrue(templates.any { it.name == "Shayari Collection" })
    assertTrue(templates.any { it.name == "Poetry Collection" })
  }

  @Test
  fun `built-in cover templates seed idempotently and custom covers duplicate and assign cleanly`() =
    runTest {
      coverDesignRepo.ensureBuiltInCoverTemplatesSeeded()
      coverDesignRepo.ensureBuiltInCoverTemplatesSeeded()
      val coverTemplates = coverDesignRepo.observeCoverTemplates().first()
      assertEquals(6, coverTemplates.size)

      val firstTpl = coverTemplates.first()
      coverDesignRepo.deleteCover(firstTpl.id)
      assertEquals(6, coverDesignRepo.observeCoverTemplates().first().size)

      val cloned =
        coverDesignRepo.duplicateCover(
          sourceId = firstTpl.id,
          newId = "cover-custom-1",
          copyName = "My Diwan Cover",
          asTemplate = false,
        )
      assertNotNull(cloned)
      assertTrue(coverDesignRepo.observeCovers().first().any { it.id == "cover-custom-1" })

      val now = 1_700_000_000_000L
      bookRepo.upsertBook(
        Book(
          id = "book-cover-test",
          title = "Test",
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      bookRepo.assignCoverDesign("book-cover-test", "cover-custom-1")
      assertEquals(
        "cover-custom-1",
        bookRepo.observeBookById("book-cover-test").first()?.coverDesignId,
      )
      assertTrue(CoverDocumentCodec.decodeOrDefault(cloned!!.layersJson).layers.isNotEmpty())
    }

  @Test
  fun `version snapshots prune old autosaves and editor draft checkpoints persist across reload`() =
    runTest {
      val now = 1_700_000_000_000L
      bookRepo.upsertBook(
        Book(id = "book-snap", title = "Diwan", createdAtMillis = now, updatedAtMillis = now)
      )
      chapterRepo.upsertChapter(
        Chapter(
          id = "chap-snap",
          bookId = "book-snap",
          title = "Chapter 1",
          orderIndex = 0,
          contentJson = """{"type":"doc","content":[]}""",
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      // Save & recover draft checkpoint
      draftRepo.saveDraft(
        EditorDraftCheckpoint(
          chapterId = "chap-snap",
          bookId = "book-snap",
          chapterTitle = "Recovered Title",
          contentJson = """{"type":"doc","content":[{"type":"paragraph"}]}""",
          updatedAtMillis = now + 500,
        )
      )
      val recovered = draftRepo.getDraftForChapter("chap-snap")
      assertEquals("Recovered Title", recovered?.chapterTitle)
      draftRepo.clearDraftForChapter("chap-snap")
      assertNull(draftRepo.getDraftForChapter("chap-snap"))

      // Create 4 auto snapshots with maxAutoPerChapter = 2, plus 1 manual snapshot
      for (i in 1..4) {
        snapshotRepo.createSnapshot(
          VersionSnapshot(
            id = "auto-$i",
            bookId = "book-snap",
            chapterId = "chap-snap",
            label = "Auto $i",
            isAutoSnapshot = true,
            snapshotJson = """{"type":"doc"}""",
            createdAtMillis = now + i * 1000L,
          ),
          maxAutoPerChapter = 2,
        )
      }
      snapshotRepo.createSnapshot(
        VersionSnapshot(
          id = "manual-1",
          bookId = "book-snap",
          chapterId = "chap-snap",
          label = "Manual Checkpoint",
          isAutoSnapshot = false,
          snapshotJson = """{"type":"doc"}""",
          createdAtMillis = now + 5000L,
        ),
        maxAutoPerChapter = 2,
      )

      val remaining = snapshotRepo.observeSnapshotsForChapter("chap-snap").first()
      assertEquals(3, remaining.size)
      assertTrue(remaining.any { it.id == "manual-1" })
      assertTrue(remaining.any { it.id == "auto-4" })
      assertTrue(remaining.any { it.id == "auto-3" })
    }

  @Test
  fun `book chapter and category repositories persist and cascade cleanly`() = runTest {
    val now = 1_700_000_000_000L
    categoryRepo.upsertCategory(
      Category(
        id = "cat-1",
        name = "Ghazals",
        localizedUrduName = "غزلیں",
        sortOrder = 0,
        createdAtMillis = now,
      )
    )
    bookRepo.upsertBook(
      Book(
        id = "book-1",
        title = "نوائے شوق",
        author = "Personal Author",
        categoryId = "cat-1",
        status = BookStatus.DRAFT,
        primaryScript = ScriptDirection.URDU_RTL,
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    )
    chapterRepo.upsertChapter(
      Chapter(
        id = "chap-1",
        bookId = "book-1",
        title = "غزل اول",
        orderIndex = 0,
        contentJson = """{"type":"doc","content":[]}""",
        plainTextPreview = "دل ناداں تجھے ہوا کیا ہے",
        wordCount = 6,
        scriptDirection = ScriptDirection.URDU_RTL,
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    )

    val books = bookRepo.observeBooks().first()
    assertEquals(1, books.size)
    assertEquals("نوائے شوق", books.first().title)

    bookRepo.duplicateBook(bookId = "book-1", newBookId = "book-2")
    val duplicatedList = bookRepo.observeBooks().first()
    assertEquals(2, duplicatedList.size)
    val copiedChapters = chapterRepo.observeChaptersForBook("book-2").first()
    assertEquals(1, copiedChapters.size)
    assertEquals("غزل اول", copiedChapters.first().title)

    bookRepo.updateSortOrders(listOf("book-2", "book-1"))
    val reordered = bookRepo.observeBooks().first()
    assertEquals("book-2", reordered.first().id)

    bookRepo.deleteBookPermanently("book-1")
    bookRepo.deleteBookPermanently("book-2")
    assertTrue(bookRepo.observeBooks().first().isEmpty())
    assertTrue(chapterRepo.observeChaptersForBook("book-1").first().isEmpty())
  }

  @Test
  fun `bookmarks and reading progress persist across reopen and cascade on book delete`() = runTest {
    val now = 1_700_000_000_000L
    bookRepo.upsertBook(
      Book(id = "book-read", title = "Diwan", createdAtMillis = now, updatedAtMillis = now)
    )
    bookmarkRepo.upsertBookmark(
      Bookmark(
        id = "bm-1",
        bookId = "book-read",
        chapterId = "ch-1",
        pageIndex = 4,
        note = "Favorite couplet",
        createdAtMillis = now,
        chapterTitle = "Ghazal 1",
        blockId = "blk-9",
        charOffset = 42,
      )
    )
    progressRepo.upsertProgress(
      ReadingProgress(
        bookId = "book-read",
        lastChapterId = "ch-1",
        lastPageIndex = 4,
        totalPagesSnapshot = 12,
        readingMode = ReadingModeLayout.VERTICAL_CONTINUOUS,
        readerTheme = ReaderThemeChoice.SEPIA,
        fontScale = 1.25f,
        lineSpacingMultiplier = 1.9f,
        marginPt = 36f,
        fontOverrideId = "noto_nastaliq_urdu",
        totalReadingSeconds = 180L,
        sessionsCount = 2,
        lastReadAtMillis = now + 1000L,
      )
    )

    val loadedBm = bookmarkRepo.observeBookmarksForBook("book-read").first()
    assertEquals(1, loadedBm.size)
    assertEquals("Favorite couplet", loadedBm.first().note)
    assertEquals(4, loadedBm.first().pageIndex)

    val loadedProg = progressRepo.getProgressForBook("book-read")
    assertNotNull(loadedProg)
    assertEquals(ReadingModeLayout.VERTICAL_CONTINUOUS, loadedProg?.readingMode)
    assertEquals(180L, loadedProg?.totalReadingSeconds)
    assertEquals(4, loadedProg?.lastPageIndex)

    bookRepo.deleteBookPermanently("book-read")
    assertTrue(bookmarkRepo.observeAllBookmarks().first().isEmpty())
    assertNull(progressRepo.getProgressForBook("book-read"))
  }

  @Test
  fun `fts5 search handles Urdu diacritics Roman aliases fuzzy fallback and excludes deleted books`() =
    runTest {
      val now = 1_700_000_000_000L
      val doc1 =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "b1",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "یہ شاعِری اور كِتابیں دل کی باتیں ہیں — Ishq aur Shairi ki kitab.",
                  direction = ParagraphDirection.AUTO,
                )
              )
          )
        )
      val doc2 =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "b2",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "Yahan khuda aur mohabbat ka zikr hai across classical prose.",
                  direction = ParagraphDirection.LTR,
                )
              )
          )
        )
      bookRepo.upsertBook(
        Book(
          id = "book-fts-1",
          title = "دیوانِ سخن",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      chapterRepo.upsertChapter(
        Chapter(
          id = "ch-fts-1",
          bookId = "book-fts-1",
          title = "غزل اول",
          orderIndex = 0,
          contentJson = doc1,
          plainTextPreview = "یہ شاعِری اور كِتابیں",
          wordCount = 12,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      chapterRepo.upsertChapter(
        Chapter(
          id = "ch-fts-2",
          bookId = "book-fts-1",
          title = "Prose Chapter",
          orderIndex = 1,
          contentJson = doc2,
          plainTextPreview = "Yahan khuda aur mohabbat ka zikr hai across classical prose.",
          wordCount = 10,
          scriptDirection = ScriptDirection.ROMAN_URDU_LTR,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      // 1. Urdu diacritic & variant-insensitive query
      val urduHits = searchRepo.search(SearchQueryOptions(query = "شاعری کتابین"))
      assertEquals(1, urduHits.size)
      assertEquals("ch-fts-1", urduHits.first().chapterId)
      assertTrue(urduHits.first().matchRanges.isNotEmpty())

      // 2. Roman-Urdu alias match: "shayari" matches "Shairi", "khoda" matches "khuda"
      val aliasHits =
        searchRepo.search(SearchQueryOptions(query = "shayari", includeRomanAliases = true))
      assertTrue(aliasHits.any { it.chapterId == "ch-fts-1" })
      val khudaHits =
        searchRepo.search(SearchQueryOptions(query = "khoda", includeRomanAliases = true))
      assertTrue(khudaHits.any { it.chapterId == "ch-fts-2" })

      // 3. Fuzzy typo fallback: "clasical" matches "classical" (not in alias table)
      val fuzzyHits =
        searchRepo.search(
          SearchQueryOptions(
            query = "clasical",
            includeRomanAliases = false,
            includeFuzzyFallback = true,
          )
        )
      assertTrue(fuzzyHits.any { it.chapterId == "ch-fts-2" && it.matchedViaFuzzy })

      // 4. Soft-deleting book excludes its chapters from search; restoring re-enables them
      bookRepo.updateStatus("book-fts-1", BookStatus.DELETED, deletedAtMillis = now)
      assertTrue(searchRepo.search(SearchQueryOptions(query = "شاعری")).isEmpty())
      bookRepo.updateStatus("book-fts-1", BookStatus.DRAFT, deletedAtMillis = null)
      assertEquals(1, searchRepo.search(SearchQueryOptions(query = "شاعری")).size)
    }

  @Test
  fun `prototype c benchmark indexes 3000 plus pages and returns exact and alias queries under 150ms`() =
    runTest {
      val now = 1_700_000_000_000L
      val fillerParagraph =
        "یہ ایک طویل ادبی نثر اور شاعری کا نمونہ ہے جس میں اردو اور انگریزی الفاظ یکجا محفوظ ہیں۔ " +
          "Literary manuscript lines flow smoothly across measured pages with typography preservation. "
      val tenPageBody = buildString {
        repeat(75) { append(fillerParagraph) }
      } // ~13,800 chars -> ~10+ pages per chapter; 300 chapters = 3,000+ pages!

      val writableDb = db.openHelper.writableDatabase
      writableDb.beginTransaction()
      try {
        val bookStmt =
          writableDb.compileStatement(
            """
            INSERT INTO books(id, title, subtitle, author, categoryId, description, status, primaryScript, defaultFontId, coverDesignId, pageCountEstimate, sortOrder, syncEnabled, createdAtMillis, updatedAtMillis, deletedAtMillis)
            VALUES (?, ?, '', 'Bench Author', NULL, '', 'DRAFT', 'MIXED', 'noto_nastaliq_urdu', NULL, 150, ?, 0, ?, ?, NULL)
            """.trimIndent()
          )
        val chStmt =
          writableDb.compileStatement(
            """
            INSERT INTO chapters(id, bookId, title, orderIndex, contentJson, plainTextPreview, normalizedSearchText, wordCount, scriptDirection, createdAtMillis, updatedAtMillis)
            VALUES (?, ?, ?, ?, ?, ?, ?, 2200, 'MIXED', ?, ?)
            """.trimIndent()
          )
        for (b in 0 until 20) {
          val bookId = "bench-book-$b"
          bookStmt.clearBindings()
          bookStmt.bindString(1, bookId)
          bookStmt.bindString(2, "Benchmark Volume $b")
          bookStmt.bindLong(3, b.toLong())
          bookStmt.bindLong(4, now)
          bookStmt.bindLong(5, now)
          bookStmt.executeInsert()

          for (c in 0 until 15) {
            val idx = b * 15 + c
            val chId = "bench-ch-$idx"
            val specialMarker =
              when (idx) {
                42 -> " دلِ مضطر اور Shairi کا خزانہ۔ "
                187 -> " Khuda ki rahmat aur Zindagi ka safar۔ "
                else -> " "
              }
            val raw = tenPageBody + specialMarker
            val json =
              RichDocumentCodec.encodeToTipTapJson(
                RichDocument(
                  blocks =
                    listOf(
                      DocumentBlockNode(
                        id = "blk-$idx",
                        type = DocumentBlockType.PARAGRAPH,
                        text = raw,
                      )
                    )
                )
              )
            chStmt.clearBindings()
            chStmt.bindString(1, chId)
            chStmt.bindString(2, bookId)
            chStmt.bindString(3, "Bab $idx")
            chStmt.bindLong(4, c.toLong())
            chStmt.bindString(5, json)
            chStmt.bindString(6, raw.take(200))
            chStmt.bindString(7, raw.take(200))
            chStmt.bindLong(8, now)
            chStmt.bindLong(9, now)
            chStmt.executeInsert()
          }
        }
        bookStmt.close()
        chStmt.close()
        writableDb.setTransactionSuccessful()
      } finally {
        writableDb.endTransaction()
      }

      searchRepo.rebuildFtsIndex()
      assertEquals(300, searchRepo.getIndexedChapterCount())

      // Warm one trivial pragma / SQLite page cache check then measure exact + alias search
      var exactHits = emptyList<com.inkvault.personal.core.common.model.SearchHit>()
      val exactMs = measureTimeMillis {
        exactHits = searchRepo.search(SearchQueryOptions(query = "مضطر"))
      }
      var aliasHits = emptyList<com.inkvault.personal.core.common.model.SearchHit>()
      val aliasMs = measureTimeMillis {
        aliasHits =
          searchRepo.search(SearchQueryOptions(query = "shayari", includeRomanAliases = true))
      }

      assertTrue("Expected ch-42 in exactHits", exactHits.any { it.chapterId == "bench-ch-42" })
      assertTrue("Expected ch-42 in aliasHits", aliasHits.any { it.chapterId == "bench-ch-42" })
      assertTrue(
        "Prototype C exact search across 3,000+ pages exceeded 150ms: ${exactMs}ms",
        exactMs < 150L,
      )
      assertTrue(
        "Prototype C alias search across 3,000+ pages exceeded 150ms: ${aliasMs}ms",
        aliasMs < 150L,
      )
    }

  @Test
  fun `capture and search history repositories persist and deduplicate cleanly`() = runTest {
    val now = 1_700_000_000_000L
    captureRepo.upsertCapture(
      CaptureItem(
        id = "cap-1",
        title = "Evening Couplet",
        body = "شامِ فراق اب نہ پوچھ",
        kind = CaptureKind.TEXT,
        createdAtMillis = now,
      )
    )
    captureRepo.markMovedToChapter("cap-1", "book-9", "ch-9")
    val savedCap = captureRepo.getCaptureById("cap-1")
    assertNotNull(savedCap)
    assertEquals("book-9", savedCap?.movedToBookId)
    assertEquals("ch-9", savedCap?.movedToChapterId)

    searchRepo.recordSearchHistory(
      SearchHistoryEntry(
        id = "sh-1",
        query = "Shayari",
        normalizedQuery = "sairi",
        resultCount = 3,
        searchedAtMillis = now,
      )
    )
    searchRepo.recordSearchHistory(
      SearchHistoryEntry(
        id = "sh-2",
        query = "Shairi",
        normalizedQuery = "sairi",
        resultCount = 4,
        searchedAtMillis = now + 500L,
      )
    )
    val history = searchRepo.observeSearchHistory().first()
    assertEquals(1, history.size)
    assertEquals("Shairi", history.first().query)

    searchRepo.clearSearchHistory()
    assertTrue(searchRepo.observeSearchHistory().first().isEmpty())
  }

  @Test
  fun `fts4 fallback and uppercase boolean operator keywords work without sqlite errors`() =
    runTest {
      val now = 1_700_000_000_000L
      val doc =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "b-fts4",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "یہ شاعِری اور کِتاب ہے — Shairi ki kitab AND OR NOT NEAR notes.",
                  direction = ParagraphDirection.AUTO,
                )
              )
          )
        )
      bookRepo.upsertBook(
        Book(
          id = "book-fts4",
          title = "دیوانِ سخن",
          primaryScript = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      chapterRepo.upsertChapter(
        Chapter(
          id = "ch-fts4",
          bookId = "book-fts4",
          title = "بابِ شاعری",
          orderIndex = 0,
          contentJson = doc,
          plainTextPreview = "یہ شاعِری اور کِتاب ہے — Shairi ki kitab",
          wordCount = 12,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      val writableDb = db.openHelper.writableDatabase
      // Verify repeated ensureFtsTable calls are idempotent.
      FtsSearchEngine.ensureFtsTable(writableDb)
      FtsSearchEngine.ensureFtsTable(writableDb)

      // Uppercase FTS reserved words must be sanitized cleanly to lowercase tokens.
      val operatorQueryHits = searchRepo.search(SearchQueryOptions(query = "AND OR NOT NEAR"))
      assertTrue(operatorQueryHits.any { it.chapterId == "ch-fts4" })

      // Simulate AOSP Android SQLite without FTS5 by recreating chapters_fts explicitly with fts4.
      writableDb.execSQL("DROP TABLE IF EXISTS `chapters_fts`")
      writableDb.execSQL(
        """
        CREATE VIRTUAL TABLE `chapters_fts` USING fts4(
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
      FtsSearchEngine.ensureFtsTable(writableDb)
      assertEquals("FTS4", FtsSearchEngine.detectFtsVersion(writableDb))

      searchRepo.rebuildFtsIndex()
      val multiWordAliasHits =
        searchRepo.search(SearchQueryOptions(query = "shayari kitab", includeRomanAliases = true))
      assertTrue(multiWordAliasHits.any { it.chapterId == "ch-fts4" })

      val urduHits = searchRepo.search(SearchQueryOptions(query = "شاعری"))
      assertTrue(urduHits.any { it.chapterId == "ch-fts4" })
    }
}

