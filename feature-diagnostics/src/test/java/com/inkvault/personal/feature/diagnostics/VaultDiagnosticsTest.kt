package com.inkvault.personal.feature.diagnostics

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.inkvault.personal.core.backup.InkVaultBackupEngine
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.Chapter
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.ports.InMemoryDiagnosticsSink
import com.inkvault.personal.core.common.ports.OfflineOnlyCloudGateway
import com.inkvault.personal.core.database.InkVaultDatabaseModule
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import com.inkvault.personal.core.storage.AppPreferencesStore
import com.inkvault.personal.core.storage.PrivateStorageManager
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultDiagnosticsTest {

  @Test
  fun `diagnostics engine audits encrypted files fts health rebuild and excludes manuscript body`() = runBlocking {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val root = File(base.cacheDir, "diag_test_${System.nanoTime()}").apply { mkdirs() }
    val filesDir = File(root, "files").apply { mkdirs() }
    val isolatedContext =
      object : ContextWrapper(base) {
        override fun getFilesDir(): File = filesDir
        override fun getApplicationContext(): Context = this
      }

    val dbModule = InkVaultDatabaseModule(isolatedContext, inMemory = true)
    try {
      val securityVault = SecurityVaultCoordinator(isolatedContext)
      val privateStorage = PrivateStorageManager(securityVault)
      val prefs = AppPreferencesStore(isolatedContext)
      val backupEngine =
        InkVaultBackupEngine(
          context = isolatedContext,
          databaseBridge = dbModule.vaultSnapshotBridge,
          preferencesStore = prefs,
          privateStorage = privateStorage,
          securityVault = securityVault,
          pbkdf2Iterations = 2_000,
        )
      val sink = InMemoryDiagnosticsSink()
      sink.recordEvent("IMPORT", "Parsed MARKDOWN (1 ch)", 14L)

      val secretText = "PRIVATE_VERSE_NEVER_LEAK_TO_TELEMETRY"
      val docJson = RichDocumentCodec.encodeToTipTapJson(RichDocument())
      dbModule.bookRepository.upsertBook(
        Book(
          id = "diag-b1",
          title = "Secret Book Title",
          createdAtMillis = 1000L,
          updatedAtMillis = 1000L,
        )
      )
      dbModule.chapterRepository.upsertChapter(
        Chapter(
          id = "diag-c1",
          bookId = "diag-b1",
          title = "Chapter 1",
          orderIndex = 0,
          contentJson = docJson,
          plainTextPreview = secretText,
          wordCount = 5,
          createdAtMillis = 1000L,
          updatedAtMillis = 1000L,
        )
      )
      privateStorage.fileCrypto().writeEncryptedBytes(
        File(privateStorage.attachmentsDirectory(), "img.enc"),
        byteArrayOf(1, 2, 3, 4),
      )
      File(privateStorage.tempDirectory(), "scratch.tmp").writeText("temp")

      val engine =
        VaultDiagnosticsEngine(
          context = isolatedContext,
          databaseBridge = dbModule.vaultSnapshotBridge,
          securityVault = securityVault,
          privateStorage = privateStorage,
          preferencesStore = prefs,
          backupEngine = backupEngine,
          cloudSyncGateway = OfflineOnlyCloudGateway(),
          diagnosticsSink = sink,
        )

      val vm =
        DiagnosticsViewModel(
          appContext = isolatedContext,
          diagnosticsEngine = engine,
          databaseBridge = dbModule.vaultSnapshotBridge,
          privateStorage = privateStorage,
          securityVault = securityVault,
          cloudSyncGateway = OfflineOnlyCloudGateway(),
          diagnosticsSink = sink,
        )

      val deadline = System.currentTimeMillis() + 5_000
      while (vm.uiState.value.report == null && System.currentTimeMillis() < deadline) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        delay(25)
      }

      val report = vm.uiState.value.report!!
      assertEquals(1, report.totalActiveBooks)
      assertEquals(1, report.totalChapters)
      assertTrue(report.ftsHealth.isHealthy)
      val attachStat = report.storageStats.first { it.categoryKey == "attachments" }
      assertEquals(1, attachStat.fileCount)
      assertEquals(1, attachStat.encryptedCount)

      val serialized = engine.serializeSanitizedReport(report)
      assertFalse(serialized.contains(secretText))
      assertFalse(serialized.contains("Secret Book Title"))

      vm.wipeTempCache()
      val wipeDeadline = System.currentTimeMillis() + 5_000
      while (
        (privateStorage.tempDirectory().listFiles()?.isNotEmpty() == true) &&
          System.currentTimeMillis() < wipeDeadline
      ) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        delay(25)
      }
      assertEquals(0, privateStorage.tempDirectory().listFiles()?.size ?: 0)

      vm.rebuildFtsIndex()
      val ftsDeadline = System.currentTimeMillis() + 5_000
      while (vm.uiState.value.isRebuildingFts && System.currentTimeMillis() < ftsDeadline) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        delay(25)
      }
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      assertTrue(vm.uiState.value.report?.ftsHealth?.isHealthy == true)
    } finally {
      dbModule.close()
      root.deleteRecursively()
    }
  }
}
