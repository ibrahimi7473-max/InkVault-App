package com.example.di

import android.content.Context
import com.inkvault.personal.core.backup.AutoBackupDependencies
import com.inkvault.personal.core.backup.AutoBackupScheduler
import com.inkvault.personal.core.backup.InkVaultBackupEngine
import com.inkvault.personal.core.common.ports.CloudSyncGateway
import com.inkvault.personal.core.common.ports.CoverMediaPort
import com.inkvault.personal.core.common.ports.DiagnosticsSink
import com.inkvault.personal.core.common.ports.DisabledCloudSpeechTranscriptionPort
import com.inkvault.personal.core.common.ports.EditorMediaPort
import com.inkvault.personal.core.common.ports.InMemoryDiagnosticsSink
import com.inkvault.personal.core.common.ports.OcrEnginePort
import com.inkvault.personal.core.common.ports.OfflineOnlyCloudGateway
import com.inkvault.personal.core.common.ports.SpeechTranscriptionPort
import com.inkvault.personal.core.common.ports.VaultFileCryptoPort
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.BookmarkRepository
import com.inkvault.personal.core.common.repository.CaptureRepository
import com.inkvault.personal.core.common.repository.CategoryRepository
import com.inkvault.personal.core.common.repository.ChapterRepository
import com.inkvault.personal.core.common.repository.EditorDraftRepository
import com.inkvault.personal.core.common.repository.ReadingProgressRepository
import com.inkvault.personal.core.common.repository.SearchRepository
import com.inkvault.personal.core.common.repository.VersionSnapshotRepository
import com.inkvault.personal.core.common.result.DefaultDispatcherProvider
import com.inkvault.personal.core.common.result.DispatcherProvider
import com.inkvault.personal.core.database.InkVaultDatabase
import com.inkvault.personal.core.database.InkVaultDatabaseModule
import com.inkvault.personal.core.database.repository.RoomCoverDesignRepository
import com.inkvault.personal.core.database.repository.RoomTemplateRepository
import com.inkvault.personal.core.database.repository.RoomVaultSnapshotBridge
import com.inkvault.personal.core.security.SecurityVaultCoordinator
import com.inkvault.personal.core.storage.AppPreferencesStore
import com.inkvault.personal.core.storage.LocalCoverMediaStore
import com.inkvault.personal.core.storage.LocalEditorMediaStore
import com.inkvault.personal.core.storage.PrivateStorageManager
import com.inkvault.personal.feature.ocr.MlKitOcrEnginePort
import java.io.File
import kotlinx.coroutines.withContext

class InkVaultContainer(context: Context) : AutoBackupDependencies {
  val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
  override val securityVault: SecurityVaultCoordinator = SecurityVaultCoordinator(context)
  val vaultFileCrypto: VaultFileCryptoPort
    get() = securityVault.fileCrypto
  val privateStorage: PrivateStorageManager = PrivateStorageManager(securityVault)
  override val preferencesStore: AppPreferencesStore = AppPreferencesStore(context)
  val coverMediaPort: CoverMediaPort = LocalCoverMediaStore(context, privateStorage)
  val editorMediaPort: EditorMediaPort = LocalEditorMediaStore(context, privateStorage)
  val editorAttachmentsDirectory: File
    get() = privateStorage.attachmentsDirectory()
  val pdfExportsDirectory: File
    get() = privateStorage.exportsDirectory()
  val privateAudioDirectory: File
    get() = privateStorage.audioDirectory()

  private val dbOpenHelperFactory =
    securityVault.createDatabaseOpenHelperFactory(InkVaultDatabase.DATABASE_NAME)

  private val databaseModule: InkVaultDatabaseModule =
    InkVaultDatabaseModule(
      context = context,
      openHelperFactory = dbOpenHelperFactory,
    )

  val bookRepository: BookRepository = databaseModule.bookRepository
  val chapterRepository: ChapterRepository = databaseModule.chapterRepository
  val versionSnapshotRepository: VersionSnapshotRepository = databaseModule.versionSnapshotRepository
  val editorDraftRepository: EditorDraftRepository = databaseModule.editorDraftRepository
  val categoryRepository: CategoryRepository = databaseModule.categoryRepository
  val templateRepository: RoomTemplateRepository = databaseModule.templateRepository
  val coverDesignRepository: RoomCoverDesignRepository = databaseModule.coverDesignRepository
  val bookmarkRepository: BookmarkRepository = databaseModule.bookmarkRepository
  val readingProgressRepository: ReadingProgressRepository = databaseModule.readingProgressRepository
  val searchRepository: SearchRepository = databaseModule.searchRepository
  val captureRepository: CaptureRepository = databaseModule.captureRepository
  val vaultSnapshotBridge: RoomVaultSnapshotBridge = databaseModule.vaultSnapshotBridge

  override val backupEngine: InkVaultBackupEngine =
    InkVaultBackupEngine(
      context = context.applicationContext,
      databaseBridge = databaseModule.vaultSnapshotBridge,
      preferencesStore = preferencesStore,
      privateStorage = privateStorage,
      securityVault = securityVault,
    )
  val autoBackupScheduler: AutoBackupScheduler = AutoBackupScheduler(context.applicationContext)

  val cloudSyncGateway: CloudSyncGateway = OfflineOnlyCloudGateway()
  val speechTranscriptionPort: SpeechTranscriptionPort = DisabledCloudSpeechTranscriptionPort()
  val ocrEnginePort: OcrEnginePort = MlKitOcrEnginePort()
  val diagnosticsSink: DiagnosticsSink = InMemoryDiagnosticsSink()

  suspend fun performStartupVaultMaintenance() {
    withContext(dispatchers.io) {
      securityVault.secureWipeTempAndLegacyMedia()
      securityVault.refreshDatabaseAndTempStatus(InkVaultDatabase.DATABASE_NAME)
      diagnosticsSink.recordEvent(
        category = "VAULT",
        summary = "Vault initialized (SQLCipher + Keystore maintenance complete)",
      )
    }
  }
}
