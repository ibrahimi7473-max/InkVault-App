package com.inkvault.personal.core.backup

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.inkvault.personal.core.common.model.AppLanguage
import com.inkvault.personal.core.common.model.AppThemeMode
import com.inkvault.personal.core.common.model.AutoBackupFrequency
import com.inkvault.personal.core.common.model.BackupArchiveMode
import com.inkvault.personal.core.common.model.BackupInspectOutcome
import com.inkvault.personal.core.common.model.BackupRestoreOutcome
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.Bookmark
import com.inkvault.personal.core.common.model.BookshelfLayoutMode
import com.inkvault.personal.core.common.model.CaptureItem
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.common.model.Category
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.CoverLayer
import com.inkvault.personal.core.common.model.CoverLayerKind
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.EditorDraftCheckpoint
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.ReadingModeLayout
import com.inkvault.personal.core.common.model.ReadingProgress
import com.inkvault.personal.core.common.model.RestoreConflictStrategy
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.SearchQueryOptions
import com.inkvault.personal.core.common.model.VersionSnapshot
import com.inkvault.personal.core.common.result.AppResult
import com.inkvault.personal.core.database.InkVaultDatabaseModule
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import com.inkvault.personal.core.storage.AppPreferencesStore
import com.inkvault.personal.core.storage.PrivateStorageManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InkVaultBackupEngineTest {

  private lateinit var baseContext: Context
  private val openedDatabases = mutableListOf<InkVaultDatabaseModule>()
  private val tempRoots = mutableListOf<File>()

  private data class DeviceVaultHarness(
    val rootDir: File,
    val context: Context,
    val securityVault: SecurityVaultCoordinator,
    val privateStorage: PrivateStorageManager,
    val preferencesStore: AppPreferencesStore,
    val dbModule: InkVaultDatabaseModule,
    val engine: InkVaultBackupEngine,
  )

  @Before
  fun setUp() {
    baseContext = ApplicationProvider.getApplicationContext()
    InkVaultBackupRuntime.provider = null
  }

  @After
  fun tearDown() {
    InkVaultBackupRuntime.provider = null
    openedDatabases.forEach { runCatching { it.close() } }
    openedDatabases.clear()
    tempRoots.forEach { it.deleteRecursively() }
    tempRoots.clear()
  }

  private fun createDeviceHarness(
    name: String,
    pbkdf2Iterations: Int = BackupArchiveCrypto.DEFAULT_PBKDF2_ITERATIONS,
  ): DeviceVaultHarness {
    val root = File(baseContext.cacheDir, "device_${name}_${System.nanoTime()}").apply { mkdirs() }
    tempRoots += root
    val isolatedFiles = File(root, "files").apply { mkdirs() }
    val isolatedContext =
      object : ContextWrapper(baseContext) {
        override fun getFilesDir(): File = isolatedFiles

        override fun getApplicationContext(): Context = this
      }
    val security = SecurityVaultCoordinator(isolatedContext)
    val storage = PrivateStorageManager(security)
    val prefs = AppPreferencesStore(isolatedContext)
    val dbModule = InkVaultDatabaseModule(isolatedContext, inMemory = true)
    openedDatabases += dbModule
    val engine =
      InkVaultBackupEngine(
        context = isolatedContext,
        databaseBridge = dbModule.vaultSnapshotBridge,
        preferencesStore = prefs,
        privateStorage = storage,
        securityVault = security,
        pbkdf2Iterations = pbkdf2Iterations,
      )
    return DeviceVaultHarness(root, isolatedContext, security, storage, prefs, dbModule, engine)
  }

  @Test
  fun `cross-device full backup and restore recovers books covers attachments audio fonts bookmarks snapshots settings and FTS`() =
    runTest {
      assertEquals(600_000, BackupArchiveCrypto.DEFAULT_PBKDF2_ITERATIONS)

      val deviceA = createDeviceHarness("source_a")
      val now = 1_710_000_000_000L

      // Write Tink-encrypted media on Device A
      val coverThumbFile = File(deviceA.privateStorage.coversDirectory(), "diwan_cover.png")
      val coverBgFile = File(deviceA.privateStorage.coversDirectory(), "diwan_bg.png")
      val attachmentFile = File(deviceA.privateStorage.attachmentsDirectory(), "calligraphy_plate.jpg")
      val audioFile = File(deviceA.privateStorage.audioDirectory(), "ghazal_recitation.m4a")
      val customFontFile = File(deviceA.privateStorage.fontsDirectory(), "JameelCustom.ttf")

      val coverThumbBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
      val coverBgBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 9, 8, 7, 6)
      val attachmentBytes = "attachment-image-binary-payload".toByteArray()
      val audioBytes = "private-audio-note-m4a-stream".toByteArray()
      val fontBytes = "OTTO-fake-ttf-font-data-for-test".toByteArray()

      assertTrue(deviceA.privateStorage.fileCrypto().writeEncryptedBytes(coverThumbFile, coverThumbBytes) is AppResult.Success<*>)
      assertTrue(deviceA.privateStorage.fileCrypto().writeEncryptedBytes(coverBgFile, coverBgBytes) is AppResult.Success<*>)
      assertTrue(deviceA.privateStorage.fileCrypto().writeEncryptedBytes(attachmentFile, attachmentBytes) is AppResult.Success<*>)
      assertTrue(deviceA.privateStorage.fileCrypto().writeEncryptedBytes(audioFile, audioBytes) is AppResult.Success<*>)
      assertTrue(deviceA.privateStorage.fileCrypto().writeEncryptedBytes(customFontFile, fontBytes) is AppResult.Success<*>)

      deviceA.preferencesStore.setThemeMode(AppThemeMode.LIGHT_IVORY_GOLD)
      deviceA.preferencesStore.setAppLanguage(AppLanguage.URDU)
      deviceA.preferencesStore.setBookshelfLayoutMode(BookshelfLayoutMode.COMPACT_LIST)

      val coverDoc =
        CoverDocumentCodec.createStarterDocument(title = "دیوانِ محبت", author = "شاعر").let { base ->
          base.copy(
            background = base.background.copy(imagePath = coverBgFile.absolutePath),
            layers =
              base.layers +
                CoverLayer(
                  id = "img_1",
                  name = "Crest",
                  kind = CoverLayerKind.IMAGE,
                  imagePath = coverBgFile.absolutePath,
                ),
          )
        }
      deviceA.dbModule.categoryRepository.upsertCategory(
        Category(id = "cat-poetry", name = "Poetry", localizedUrduName = "شاعری", sortOrder = 0, createdAtMillis = now)
      )
      deviceA.dbModule.coverDesignRepository.upsertCover(
        CoverDesign(
          id = "cov-diwan",
          name = "Diwan Gold Cover",
          layersJson = CoverDocumentCodec.encode(coverDoc),
          thumbnailPath = coverThumbFile.absolutePath,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      deviceA.dbModule.bookRepository.upsertBook(
        Book(
          id = "book-diwan",
          title = "Diwan-e-Ishq",
          subtitle = "Kulliyat",
          author = "Mirza",
          categoryId = "cat-poetry",
          status = BookStatus.DRAFT,
          primaryScript = ScriptDirection.MIXED,
          coverDesignId = "cov-diwan",
          pageCountEstimate = 12,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      val chapterJson =
        RichDocumentCodec.encodeToTipTapJson(
          RichDocument(
            blocks =
              listOf(
                DocumentBlockNode(
                  id = "b1",
                  type = DocumentBlockType.PARAGRAPH,
                  text = "محبت کے چراغ جلتے رہے — Eternal Lanterns",
                  direction = ParagraphDirection.AUTO,
                ),
                DocumentBlockNode(
                  id = "b2",
                  type = DocumentBlockType.IMAGE,
                  imagePath = attachmentFile.absolutePath,
                  imageCaption = "Plate 1",
                ),
              )
          )
        )
      deviceA.dbModule.chapterRepository.upsertChapter(
        Chapter(
          id = "ch-1",
          bookId = "book-diwan",
          title = "Bab-e-Ishq",
          orderIndex = 0,
          contentJson = chapterJson,
          plainTextPreview = "محبت کے چراغ جلتے رہے",
          wordCount = 7,
          scriptDirection = ScriptDirection.MIXED,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      deviceA.dbModule.versionSnapshotRepository.createSnapshot(
        VersionSnapshot(
          id = "snap-1",
          bookId = "book-diwan",
          chapterId = "ch-1",
          label = "First Draft",
          isAutoSnapshot = false,
          snapshotJson = chapterJson,
          createdAtMillis = now,
        )
      )
      deviceA.dbModule.editorDraftRepository.saveDraft(
        EditorDraftCheckpoint(
          chapterId = "ch-1",
          bookId = "book-diwan",
          chapterTitle = "Bab-e-Ishq",
          contentJson = chapterJson,
          updatedAtMillis = now,
        )
      )
      deviceA.dbModule.bookmarkRepository.upsertBookmark(
        Bookmark(
          id = "bm-1",
          bookId = "book-diwan",
          chapterId = "ch-1",
          pageIndex = 3,
          note = "Favorite couplet",
          createdAtMillis = now,
          chapterTitle = "Bab-e-Ishq",
        )
      )
      deviceA.dbModule.readingProgressRepository.upsertProgress(
        ReadingProgress(
          bookId = "book-diwan",
          lastChapterId = "ch-1",
          lastPageIndex = 3,
          totalPagesSnapshot = 12,
          readingMode = ReadingModeLayout.VERTICAL_CONTINUOUS,
          lastReadAtMillis = now,
        )
      )
      deviceA.dbModule.captureRepository.upsertCapture(
        CaptureItem(
          id = "cap-audio-1",
          title = "Night Recitation",
          body = "Recited verse 1",
          kind = CaptureKind.AUDIO,
          audioPath = audioFile.absolutePath,
          audioDurationMillis = 12_500L,
          movedToBookId = "book-diwan",
          movedToChapterId = "ch-1",
          createdAtMillis = now,
        )
      )

      val archiveFile = File(deviceA.rootDir, "cross_device_backup.inkvault")
      val passphrase = "SecretVaultPass!2026".toCharArray()
      val createRes = deviceA.engine.createBackupToFile(archiveFile, passphrase.copyOf(), BackupArchiveMode.FULL)
      assertTrue(createRes is AppResult.Success)
      assertTrue(archiveFile.exists())

      // Mutate local preferences before restoring onto Device B to prove settings restoration works.
      val deviceB = createDeviceHarness("target_b")
      deviceB.preferencesStore.setThemeMode(AppThemeMode.DARK_CHARCOAL_GOLD)
      deviceB.preferencesStore.setAppLanguage(AppLanguage.ENGLISH)
      deviceB.preferencesStore.setBookshelfLayoutMode(BookshelfLayoutMode.TWO_COLUMN_GRID)

      // Inspect first on Device B
      val inspectOutcome = deviceB.engine.inspectArchiveFile(archiveFile, passphrase.copyOf())
      assertTrue(inspectOutcome is BackupInspectOutcome.Success)
      val preview = (inspectOutcome as BackupInspectOutcome.Success).preview
      assertEquals(1, preview.bookCount)
      assertEquals(1, preview.chapterCount)
      assertEquals(5, preview.mediaCount)
      assertFalse(preview.isIncremental)

      // Restore onto Device B (brand-new vault root with independent Keystore!)
      val restoreOutcome =
        deviceB.engine.restoreFromArchiveFile(
          file = archiveFile,
          passphrase = passphrase,
          strategy = RestoreConflictStrategy.REPLACE_ALL,
          restorePreferences = true,
          createPreRestoreSafetyBackup = true,
        )
      assertTrue("Expected Success but got $restoreOutcome", restoreOutcome is BackupRestoreOutcome.Success)
      val restoreResult = (restoreOutcome as BackupRestoreOutcome.Success).result
      assertEquals(1, restoreResult.restoredBooksCount)
      assertEquals(1, restoreResult.restoredChaptersCount)
      assertEquals(5, restoreResult.restoredMediaCount)
      assertTrue(restoreResult.restoredSettings)
      assertNotNull(restoreResult.safetySnapshotPath)

      // Verify restored DB entities on Device B
      val restoredBook = deviceB.dbModule.bookRepository.observeBookById("book-diwan").first()
      assertNotNull(restoredBook)
      assertEquals("Diwan-e-Ishq", restoredBook!!.title)
      assertEquals("cat-poetry", restoredBook.categoryId)

      val restoredCover = deviceB.dbModule.coverDesignRepository.getCoverById("cov-diwan")!!
      assertNotNull(restoredCover.thumbnailPath)
      assertNotEquals(coverThumbFile.absolutePath, restoredCover.thumbnailPath)
      assertTrue(restoredCover.thumbnailPath!!.startsWith(deviceB.privateStorage.coversDirectory().absolutePath))
      val restoredCoverFile = File(restoredCover.thumbnailPath!!)
      assertTrue(deviceB.privateStorage.fileCrypto().isEncryptedFile(restoredCoverFile))
      assertArrayEquals(coverThumbBytes, deviceB.privateStorage.fileCrypto().readDecryptedBytes(restoredCoverFile))

      val restoredChapter = deviceB.dbModule.chapterRepository.getChapterById("ch-1")!!
      val restoredDoc = RichDocumentCodec.decodeFromTipTapJson(restoredChapter.contentJson)
      val restoredImgPath = restoredDoc.blocks.first { it.type == DocumentBlockType.IMAGE }.imagePath!!
      assertNotEquals(attachmentFile.absolutePath, restoredImgPath)
      assertTrue(restoredImgPath.startsWith(deviceB.privateStorage.attachmentsDirectory().absolutePath))
      assertTrue(deviceB.privateStorage.fileCrypto().isEncryptedFile(File(restoredImgPath)))
      assertArrayEquals(attachmentBytes, deviceB.privateStorage.fileCrypto().readDecryptedBytes(File(restoredImgPath)))

      val restoredCapture = deviceB.dbModule.captureRepository.getCaptureById("cap-audio-1")!!
      assertNotNull(restoredCapture.audioPath)
      assertTrue(restoredCapture.audioPath!!.startsWith(deviceB.privateStorage.audioDirectory().absolutePath))
      assertTrue(deviceB.privateStorage.fileCrypto().isEncryptedFile(File(restoredCapture.audioPath!!)))
      assertArrayEquals(audioBytes, deviceB.privateStorage.fileCrypto().readDecryptedBytes(File(restoredCapture.audioPath!!)))

      val restoredFontFile = File(deviceB.privateStorage.fontsDirectory(), "JameelCustom.ttf")
      assertTrue(restoredFontFile.exists())
      assertTrue(deviceB.privateStorage.fileCrypto().isEncryptedFile(restoredFontFile))
      assertArrayEquals(fontBytes, deviceB.privateStorage.fileCrypto().readDecryptedBytes(restoredFontFile))

      assertEquals(1, deviceB.dbModule.bookmarkRepository.observeBookmarksForBook("book-diwan").first().size)
      assertEquals(1, deviceB.dbModule.versionSnapshotRepository.observeSnapshotsForChapter("ch-1").first().size)
      assertNotNull(deviceB.dbModule.editorDraftRepository.getDraftForChapter("ch-1"))
      assertEquals(3, deviceB.dbModule.readingProgressRepository.getProgressForBook("book-diwan")?.lastPageIndex)

      // Verify restored Preferences
      assertEquals(AppThemeMode.LIGHT_IVORY_GOLD, deviceB.preferencesStore.themeMode.first())
      assertEquals(AppLanguage.URDU, deviceB.preferencesStore.appLanguage.first())
      assertEquals(BookshelfLayoutMode.COMPACT_LIST, deviceB.preferencesStore.bookshelfLayoutMode.first())

      // Verify FTS search works immediately on restored DB
      val hits = deviceB.dbModule.searchRepository.search(SearchQueryOptions(query = "محبت"))
      assertTrue(hits.any { it.chapterId == "ch-1" })
    }

  @Test
  fun `corrupted inkvault byte flip and wrong password fail cleanly before touching live database`() =
    runTest {
      val harness = createDeviceHarness("integrity_check", pbkdf2Iterations = 2_000)
      val now = 1_710_000_000_000L

      harness.dbModule.bookRepository.upsertBook(
        Book(
          id = "live-book",
          title = "Live Sanctuary Manuscript",
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      harness.dbModule.chapterRepository.upsertChapter(
        Chapter(
          id = "live-ch",
          bookId = "live-book",
          title = "Protected Chapter",
          orderIndex = 0,
          contentJson = RichDocumentCodec.encodeToTipTapJson(RichDocumentCodec.createEmpty()),
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      val backupFile = File(harness.rootDir, "valid.inkvault")
      val res =
        harness.engine.createBackupToFile(
          backupFile,
          "CorrectPassword123".toCharArray(),
          BackupArchiveMode.FULL,
        )
      assertTrue(res is AppResult.Success)

      // 1. Wrong password fails inspect & restore cleanly without mutating live DB
      val wrongInspect = harness.engine.inspectArchiveFile(backupFile, "WrongPassword999".toCharArray())
      assertTrue(wrongInspect is BackupInspectOutcome.WrongPasswordOrCorrupted)

      val wrongRestore =
        harness.engine.restoreFromArchiveFile(
          backupFile,
          "WrongPassword999".toCharArray(),
          RestoreConflictStrategy.REPLACE_ALL,
        )
      assertTrue(wrongRestore is BackupRestoreOutcome.WrongPasswordOrCorrupted)

      // 2. Flip 1 byte near ciphertext tail -> tamper / corruption detected before touching live DB
      val corruptedFile = File(harness.rootDir, "corrupted_byte_flip.inkvault")
      val bytes = backupFile.readBytes()
      val flipIndex = bytes.size - 10
      bytes[flipIndex] = (bytes[flipIndex].toInt() xor 0x01).toByte()
      corruptedFile.writeBytes(bytes)

      val corruptInspect = harness.engine.inspectArchiveFile(corruptedFile, "CorrectPassword123".toCharArray())
      assertTrue(corruptInspect is BackupInspectOutcome.WrongPasswordOrCorrupted)

      val corruptRestore =
        harness.engine.restoreFromArchiveFile(
          corruptedFile,
          "CorrectPassword123".toCharArray(),
          RestoreConflictStrategy.REPLACE_ALL,
        )
      assertTrue(corruptRestore is BackupRestoreOutcome.WrongPasswordOrCorrupted)

      // 3. Craft an archive with valid encryption but mismatched payload SHA-256 -> IntegrityFailed
      val tamperedShaFile = File(harness.rootDir, "tampered_sha.inkvault")
      val zipBytes =
        ByteArrayOutputStream().apply {
          ZipOutputStream(this).use { zip ->
            val badManifest =
              """{"formatVersion":1,"appVersionName":"1.0","createdAtMillis":1000,"isIncremental":false,"bookCount":0,"chapterCount":0,"payloadSha256":"0000000000000000000000000000000000000000000000000000000000000000"}"""
            zip.putNextEntry(ZipEntry(BackupManifest.MANIFEST_ENTRY))
            zip.write(badManifest.toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(BackupManifest.PAYLOAD_ENTRY))
            zip.write("""{"formatVersion":1}""".toByteArray())
            zip.closeEntry()
          }
        }.toByteArray()
      tamperedShaFile.outputStream().use { out ->
        BackupArchiveCrypto.encryptStream(
          ByteArrayInputStream(zipBytes),
          out,
          "CorrectPassword123".toCharArray(),
          iterations = 2_000,
        )
      }
      val shaFailOutcome =
        harness.engine.restoreFromArchiveFile(
          tamperedShaFile,
          "CorrectPassword123".toCharArray(),
          RestoreConflictStrategy.REPLACE_ALL,
        )
      assertTrue(shaFailOutcome is BackupRestoreOutcome.IntegrityFailed)

      // Live database book must remain 100% untouched after all failed attempts
      val survivingBooks = harness.dbModule.bookRepository.observeBooks(includeDeleted = true).first()
      assertEquals(1, survivingBooks.size)
      assertEquals("Live Sanctuary Manuscript", survivingBooks.first().title)
    }

  @Test
  fun `zip slip entry incremental delta selective restore and safety rollback work safely`() =
    runTest {
      val harness = createDeviceHarness("incremental_safety", pbkdf2Iterations = 2_000)

      // Zip-Slip path traversal rejection
      val zipSlipArchive = File(harness.rootDir, "zip_slip.inkvault")
      val evilZip =
        ByteArrayOutputStream().apply {
          ZipOutputStream(this).use { zip ->
            zip.putNextEntry(ZipEntry("../../evil.txt"))
            zip.write("malicious".toByteArray())
            zip.closeEntry()
          }
        }.toByteArray()
      zipSlipArchive.outputStream().use { out ->
        BackupArchiveCrypto.encryptStream(
          ByteArrayInputStream(evilZip),
          out,
          "Pass1234".toCharArray(),
          iterations = 2_000,
        )
      }
      val zipSlipRes =
        harness.engine.inspectArchiveFile(zipSlipArchive, "Pass1234".toCharArray())
      assertTrue(zipSlipRes is BackupInspectOutcome.IntegrityFailed)

      // Seed Book A at t=1000 -> Full Backup 1
      harness.dbModule.bookRepository.upsertBook(
        Book(id = "book-a", title = "Book Alpha", createdAtMillis = 1000L, updatedAtMillis = 1000L)
      )
      val fullFile = File(harness.rootDir, "full1.inkvault")
      assertTrue(
        harness.engine.createBackupToFile(fullFile, "Pass1234".toCharArray(), BackupArchiveMode.FULL)
          is AppResult.Success
      )

      // Add Book B at t=2000 -> Incremental Backup 2 should contain only Book B
      harness.dbModule.bookRepository.upsertBook(
        Book(id = "book-b", title = "Book Beta", createdAtMillis = 2000L, updatedAtMillis = 2000L)
      )
      val incFile = File(harness.rootDir, "inc2.inkvault")
      val incCreate =
        harness.engine.createBackupToFile(incFile, "Pass1234".toCharArray(), BackupArchiveMode.INCREMENTAL)
      assertTrue(incCreate is AppResult.Success)
      assertTrue((incCreate as AppResult.Success).data.isIncremental)
      assertEquals(1, incCreate.data.bookCount)

      // Replace live DB with Book C (local work that should generate safety snapshot on restore!)
      harness.dbModule.bookRepository.deleteBookPermanently("book-a")
      harness.dbModule.bookRepository.deleteBookPermanently("book-b")
      harness.dbModule.bookRepository.upsertBook(
        Book(id = "book-c", title = "Local Book Charlie", createdAtMillis = 3000L, updatedAtMillis = 3000L)
      )

      // Selective merge restore of incremental Book B keeps Book C and adds Book B, creating a safety snapshot of Book C
      val partialRestore =
        harness.engine.restoreFromArchiveFile(
          file = incFile,
          passphrase = "Pass1234".toCharArray(),
          strategy = RestoreConflictStrategy.MERGE_UPDATE_EXISTING,
          selectedBookIds = setOf("book-b"),
          createPreRestoreSafetyBackup = true,
        )
      assertTrue(partialRestore is BackupRestoreOutcome.Success)
      val safetyPath = (partialRestore as BackupRestoreOutcome.Success).result.safetySnapshotPath!!
      val afterPartialIds = harness.dbModule.bookRepository.observeBooks().first().map { it.id }.toSet()
      assertEquals(setOf("book-b", "book-c"), afterPartialIds)

      // Roll back via automatic safety snapshot -> back to only Book C!
      val rollback = harness.engine.restoreLocalSafetySnapshot(File(safetyPath))
      assertTrue(rollback is BackupRestoreOutcome.Success)
      val rolledBackIds = harness.dbModule.bookRepository.observeBooks().first().map { it.id }.toSet()
      assertEquals(setOf("book-c"), rolledBackIds)
    }

  @Test
  fun `workmanager auto backup executes backup and enforces retention policy`() =
    runTest {
      val harness = createDeviceHarness("workmanager", pbkdf2Iterations = 2_000)
      harness.dbModule.bookRepository.upsertBook(
        Book(id = "book-wm", title = "Scheduled Diary", createdAtMillis = 1000L, updatedAtMillis = 1000L)
      )
      assertTrue(harness.securityVault.setAutoBackupPassphrase("AutoPass2026"))
      harness.preferencesStore.setAutoBackupFrequency(AutoBackupFrequency.DAILY)
      harness.preferencesStore.setAutoBackupRetentionCount(2)

      InkVaultBackupRuntime.provider = {
        object : AutoBackupDependencies {
          override val backupEngine: InkVaultBackupEngine = harness.engine
          override val securityVault: SecurityVaultCoordinator = harness.securityVault
          override val preferencesStore: AppPreferencesStore = harness.preferencesStore
        }
      }

      val worker = TestListenableWorkerBuilder<AutoBackupWorker>(harness.context).build()
      val workerResult = worker.doWork()
      assertEquals(ListenableWorker.Result.success(), workerResult)

      // Run 2 more auto-backups and verify retention caps auto backups at 2
      val pass = harness.securityVault.getAutoBackupPassphrase()!!
      Thread.sleep(10)
      harness.engine.createLocalBackup(pass.copyOf(), BackupArchiveMode.FULL, isAutoBackup = true)
      Thread.sleep(10)
      harness.engine.createLocalBackup(pass, BackupArchiveMode.FULL, isAutoBackup = true)
      val pruned = harness.engine.enforceRetentionPolicy(2)
      assertEquals(1, pruned)

      val autoFiles =
        harness.engine.listLocalBackups().filter { it.isAutoBackup }
      assertEquals(2, autoFiles.size)
    }
}
