package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.localization.ProvideLocalizedResources
import com.example.ui.navigation.InkVaultAppShell
import com.inkvault.personal.core.database.InkVaultDatabase
import com.inkvault.personal.core.designsystem.pagination.AndroidStaticLayoutTextMeasurer
import com.inkvault.personal.core.designsystem.theme.InkVaultTheme
import com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto
import com.inkvault.personal.core.security.BiometricPromptHelper
import com.inkvault.personal.feature.account.AuthorProfileViewModel
import com.inkvault.personal.feature.capture.CaptureInboxViewModel
import com.inkvault.personal.feature.cover.CoverDesignerViewModel
import com.inkvault.personal.feature.diagnostics.DiagnosticsViewModel
import com.inkvault.personal.feature.editor.WritingStudioViewModel
import com.inkvault.personal.feature.importdoc.ImportViewModel
import com.inkvault.personal.feature.library.LibraryViewModel
import com.inkvault.personal.feature.ocr.OcrViewModel
import com.inkvault.personal.feature.pdf.PdfExportViewModel
import com.inkvault.personal.feature.publish.PublishInsightsViewModel
import com.inkvault.personal.feature.reader.BookmarksHubViewModel
import com.inkvault.personal.feature.reader.ReaderViewModel
import com.inkvault.personal.feature.search.SearchViewModel
import com.inkvault.personal.feature.settings.BackupRecoveryViewModel
import com.inkvault.personal.feature.settings.SecuritySettingsViewModel
import com.inkvault.personal.feature.settings.VaultLockScreen
import com.inkvault.personal.feature.templates.TemplatesViewModel

class MainActivity : FragmentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as InkVaultApplication).container

    setContent {
      val shellViewModel: InkVaultShellViewModel =
        viewModel(factory = InkVaultShellViewModel.factory(container))
      val libraryViewModel: LibraryViewModel =
        viewModel(
          factory =
            LibraryViewModel.factory(
              bookRepository = container.bookRepository,
              chapterRepository = container.chapterRepository,
              categoryRepository = container.categoryRepository,
              templateRepository = container.templateRepository,
              layoutModeFlow = container.preferencesStore.bookshelfLayoutMode,
              onPersistLayoutMode = container.preferencesStore::setBookshelfLayoutMode,
              coverDesignRepository = container.coverDesignRepository,
            )
        )
      val templatesViewModel: TemplatesViewModel =
        viewModel(factory = TemplatesViewModel.factory(container.templateRepository))
      val coverDesignerViewModel: CoverDesignerViewModel =
        viewModel(
          factory =
            CoverDesignerViewModel.factory(
              bookRepository = container.bookRepository,
              coverDesignRepository = container.coverDesignRepository,
              coverMediaPort = container.coverMediaPort,
            )
        )
      val writingStudioViewModel: WritingStudioViewModel =
        viewModel(
          factory =
            WritingStudioViewModel.factory(
              bookRepository = container.bookRepository,
              chapterRepository = container.chapterRepository,
              versionSnapshotRepository = container.versionSnapshotRepository,
              editorDraftRepository = container.editorDraftRepository,
              editorMediaPort = container.editorMediaPort,
              writingGoalsFlow = container.preferencesStore.writingGoalsConfig,
              onRecordWordsAdded = container.preferencesStore::recordWordsWrittenToday,
              onUpdateSprintMinutes = container.preferencesStore::updateFocusSprintMinutes,
              onCompletedFocusSprint = container.preferencesStore::recordCompletedFocusSprint,
            )
        )
      val readerViewModel: ReaderViewModel =
        viewModel(
          factory =
            ReaderViewModel.factory(
              bookRepository = container.bookRepository,
              chapterRepository = container.chapterRepository,
              bookmarkRepository = container.bookmarkRepository,
              readingProgressRepository = container.readingProgressRepository,
              measurer = AndroidStaticLayoutTextMeasurer(applicationContext, container.vaultFileCrypto),
            )
        )
      val bookmarksHubViewModel: BookmarksHubViewModel =
        viewModel(
          factory =
            BookmarksHubViewModel.factory(
              bookRepository = container.bookRepository,
              bookmarkRepository = container.bookmarkRepository,
              readingProgressRepository = container.readingProgressRepository,
            )
        )
      val pdfExportViewModel: PdfExportViewModel =
        viewModel(
          factory =
            PdfExportViewModel.factory(
              context = applicationContext,
              bookRepository = container.bookRepository,
              chapterRepository = container.chapterRepository,
              coverDesignRepository = container.coverDesignRepository,
              exportsDirectory = container.pdfExportsDirectory,
              vaultFileCrypto = container.vaultFileCrypto,
              authorProfileFlow = container.preferencesStore.authorProfile,
            )
        )
      val searchViewModel: SearchViewModel =
        viewModel(factory = SearchViewModel.factory(container.searchRepository))
      val captureInboxViewModel: CaptureInboxViewModel =
        viewModel(
          factory =
            CaptureInboxViewModel.factory(
              captureRepository = container.captureRepository,
              bookRepository = container.bookRepository,
              chapterRepository = container.chapterRepository,
              audioDirectory = container.privateAudioDirectory,
              cloudSpeechPort = container.speechTranscriptionPort,
              vaultFileCrypto = container.vaultFileCrypto,
            )
        )
      val securityViewModel: SecuritySettingsViewModel =
        viewModel(
          factory =
            SecuritySettingsViewModel.factory(
              securityVault = container.securityVault,
              databaseName = InkVaultDatabase.DATABASE_NAME,
            )
        )
      val backupViewModel: BackupRecoveryViewModel =
        viewModel(
          factory =
            BackupRecoveryViewModel.factory(
              backupEngine = container.backupEngine,
              autoBackupScheduler = container.autoBackupScheduler,
              preferencesStore = container.preferencesStore,
              securityVault = container.securityVault,
            )
        )
      val importViewModel: ImportViewModel =
        viewModel(
          factory =
            ImportViewModel.factory(
              context = applicationContext,
              bookRepository = container.bookRepository,
              chapterRepository = container.chapterRepository,
              diagnosticsSink = container.diagnosticsSink,
            )
        )
      val ocrViewModel: OcrViewModel =
        viewModel(
          factory =
            OcrViewModel.factory(
              context = applicationContext,
              ocrEnginePort = container.ocrEnginePort,
              bookRepository = container.bookRepository,
              chapterRepository = container.chapterRepository,
              captureRepository = container.captureRepository,
              diagnosticsSink = container.diagnosticsSink,
            )
        )
      val diagnosticsViewModel: DiagnosticsViewModel =
        viewModel(
          factory =
            DiagnosticsViewModel.factory(
              context = applicationContext,
              databaseBridge = container.vaultSnapshotBridge,
              securityVault = container.securityVault,
              privateStorage = container.privateStorage,
              preferencesStore = container.preferencesStore,
              backupEngine = container.backupEngine,
              cloudSyncGateway = container.cloudSyncGateway,
              diagnosticsSink = container.diagnosticsSink,
              appVersionName = BuildConfig.VERSION_NAME,
            )
        )
      val authorProfileViewModel: AuthorProfileViewModel =
        viewModel(
          factory =
            AuthorProfileViewModel.factory(
              preferencesStore = container.preferencesStore,
              diagnosticsSink = container.diagnosticsSink,
            )
        )
      val publishInsightsViewModel: PublishInsightsViewModel =
        viewModel(
          factory =
            PublishInsightsViewModel.factory(
              bookRepository = container.bookRepository,
              chapterRepository = container.chapterRepository,
              readingProgressRepository = container.readingProgressRepository,
              bookmarkRepository = container.bookmarkRepository,
              captureRepository = container.captureRepository,
              preferencesStore = container.preferencesStore,
              exportsDirectory = container.pdfExportsDirectory,
              diagnosticsSink = container.diagnosticsSink,
            )
        )

      val state by shellViewModel.uiState.collectAsStateWithLifecycle()
      val securityState by securityViewModel.uiState.collectAsStateWithLifecycle()

      LaunchedEffect(securityState.vault.isPinConfigured, securityState.vault.isScreenShieldEnabled) {
        if (securityState.vault.isPinConfigured && securityState.vault.isScreenShieldEnabled) {
          window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }

      val requestBiometricUnlock = {
        BiometricPromptHelper.authenticate(
          activity = this@MainActivity,
          title = getString(R.string.biometric_prompt_title),
          subtitle = getString(R.string.biometric_prompt_subtitle),
          negativeButtonText = getString(R.string.biometric_use_pin),
          onSuccess = securityViewModel::onBiometricUnlockSucceeded,
          onError = securityViewModel::onBiometricPromptError,
        )
      }

      LaunchedEffect(securityState.vault.isLocked, securityState.vault.isBiometricEnabled) {
        if (securityState.vault.isLocked && securityState.vault.isBiometricEnabled) {
          requestBiometricUnlock()
        }
      }

      CompositionLocalProvider(LocalVaultFileCrypto provides container.vaultFileCrypto) {
        InkVaultTheme(themeMode = state.themeMode, appLanguage = state.appLanguage) {
          ProvideLocalizedResources(appLanguage = state.appLanguage) {
            androidx.compose.foundation.layout.Box(
              modifier = androidx.compose.ui.Modifier.fillMaxSize()
            ) {
              androidx.compose.foundation.layout.Box(
                modifier =
                  androidx.compose.ui.Modifier.fillMaxSize()
                    .then(
                      if (securityState.vault.isLocked) {
                        Modifier.clearAndSetSemantics {}
                      } else {
                        Modifier
                      }
                    )
              ) {
                InkVaultAppShell(
                  state = state,
                  libraryViewModel = libraryViewModel,
                  templatesViewModel = templatesViewModel,
                  coverDesignerViewModel = coverDesignerViewModel,
                  writingStudioViewModel = writingStudioViewModel,
                  readerViewModel = readerViewModel,
                  bookmarksHubViewModel = bookmarksHubViewModel,
                  pdfExportViewModel = pdfExportViewModel,
                  searchViewModel = searchViewModel,
                  captureInboxViewModel = captureInboxViewModel,
                  attachmentsDirectory = container.editorAttachmentsDirectory,
                  onSelectTheme = shellViewModel::setThemeMode,
                  onSelectLanguage = shellViewModel::setAppLanguage,
                  securityViewModel = securityViewModel,
                  backupViewModel = backupViewModel,
                  importViewModel = importViewModel,
                  ocrViewModel = ocrViewModel,
                  diagnosticsViewModel = diagnosticsViewModel,
                  authorProfileViewModel = authorProfileViewModel,
                  publishInsightsViewModel = publishInsightsViewModel,
                )
              }
              if (securityState.vault.isLocked) {
                VaultLockScreen(
                  state = securityState,
                  onAppendDigit = securityViewModel::appendUnlockDigit,
                  onBackspace = securityViewModel::backspaceUnlockDigit,
                  onSubmitPin = securityViewModel::submitUnlockPin,
                  onRequestBiometric = requestBiometricUnlock,
                )
              }
            }
          }
        }
      }
    }
  }
}
