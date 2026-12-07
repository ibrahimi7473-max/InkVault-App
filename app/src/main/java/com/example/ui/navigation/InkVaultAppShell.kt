package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.InkVaultShellUiState
import com.example.R
import com.example.ui.screens.BookmarksTabScreen
import com.example.ui.screens.CreateActionBottomSheet
import com.example.ui.screens.CreateActionKind
import com.example.ui.screens.InboxTabScreen
import com.example.ui.screens.SettingsTabScreen
import com.example.ui.splash.InkVaultSplashOverlay
import com.inkvault.personal.core.common.model.AppLanguage
import com.inkvault.personal.core.common.model.AppThemeMode
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.CaptureKind
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import com.inkvault.personal.feature.account.AuthorProfileViewModel
import com.inkvault.personal.feature.capture.CaptureInboxViewModel
import com.inkvault.personal.feature.capture.InboxRoute
import com.inkvault.personal.feature.capture.QuickCaptureComposerDialog
import com.inkvault.personal.feature.cover.CoverDesignerRoute
import com.inkvault.personal.feature.cover.CoverDesignerScreen
import com.inkvault.personal.feature.cover.CoverDesignerViewModel
import com.inkvault.personal.feature.diagnostics.DiagnosticsRoute
import com.inkvault.personal.feature.diagnostics.DiagnosticsScreen
import com.inkvault.personal.feature.diagnostics.DiagnosticsViewModel
import com.inkvault.personal.feature.editor.EditorRoute
import com.inkvault.personal.feature.editor.WritingStudioScreen
import com.inkvault.personal.feature.editor.WritingStudioViewModel
import com.inkvault.personal.feature.importdoc.ImportRoute
import com.inkvault.personal.feature.importdoc.ImportScreen
import com.inkvault.personal.feature.importdoc.ImportViewModel
import com.inkvault.personal.feature.library.LibraryRoute
import com.inkvault.personal.feature.library.LibraryScreen
import com.inkvault.personal.feature.library.LibraryViewModel
import com.inkvault.personal.feature.ocr.OcrRoute
import com.inkvault.personal.feature.ocr.OcrScreen
import com.inkvault.personal.feature.ocr.OcrViewModel
import com.inkvault.personal.feature.pdf.PdfExportRoute
import com.inkvault.personal.feature.pdf.PdfExportScreen
import com.inkvault.personal.feature.pdf.PdfExportViewModel
import com.inkvault.personal.feature.publish.PublishInsightsRoute
import com.inkvault.personal.feature.publish.PublishInsightsScreen
import com.inkvault.personal.feature.publish.PublishInsightsViewModel
import com.inkvault.personal.feature.reader.BookmarksHubViewModel
import com.inkvault.personal.feature.reader.BookmarksRoute
import com.inkvault.personal.feature.reader.ReaderRoute
import com.inkvault.personal.feature.reader.ReaderScreen
import com.inkvault.personal.feature.reader.ReaderViewModel
import com.inkvault.personal.feature.search.SearchRoute
import com.inkvault.personal.feature.search.SearchScreen
import com.inkvault.personal.feature.search.SearchViewModel
import com.inkvault.personal.feature.settings.SettingsRoute
import com.inkvault.personal.feature.templates.TemplatesRoute
import com.inkvault.personal.feature.templates.TemplatesStudioScreen
import com.inkvault.personal.feature.templates.TemplatesViewModel
import java.io.File

@Composable
fun InkVaultAppShell(
  state: InkVaultShellUiState,
  libraryViewModel: LibraryViewModel,
  templatesViewModel: TemplatesViewModel,
  coverDesignerViewModel: CoverDesignerViewModel,
  writingStudioViewModel: WritingStudioViewModel,
  readerViewModel: ReaderViewModel,
  bookmarksHubViewModel: BookmarksHubViewModel,
  pdfExportViewModel: PdfExportViewModel,
  searchViewModel: SearchViewModel,
  captureInboxViewModel: CaptureInboxViewModel,
  attachmentsDirectory: File? = null,
  onSelectTheme: (AppThemeMode) -> Unit,
  onSelectLanguage: (AppLanguage) -> Unit,
  showSplashInitially: Boolean = true,
  securityViewModel: com.inkvault.personal.feature.settings.SecuritySettingsViewModel? = null,
  backupViewModel: com.inkvault.personal.feature.settings.BackupRecoveryViewModel? = null,
  importViewModel: ImportViewModel? = null,
  ocrViewModel: OcrViewModel? = null,
  diagnosticsViewModel: DiagnosticsViewModel? = null,
  authorProfileViewModel: AuthorProfileViewModel? = null,
  publishInsightsViewModel: PublishInsightsViewModel? = null,
) {
  LaunchedEffect(state.authorProfile.authorName) {
    importViewModel?.updateDefaultAuthor(state.authorProfile.authorName)
    ocrViewModel?.updateDefaultAuthor(state.authorProfile.authorName)
  }
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing

  var showSplash by rememberSaveable { mutableStateOf(showSplashInitially) }
  var showCreateSheet by remember { mutableStateOf(false) }
  var createRequestNonce by remember { mutableIntStateOf(0) }
  var pendingCreateTemplate by remember { mutableStateOf<BookTemplate?>(null) }
  var activeQuickCaptureKind by remember { mutableStateOf<CreateActionKind?>(null) }

  fun navigateTopLevel(route: Any) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  val isCoverDesigner = currentDestination?.hasRoute<CoverDesignerRoute>() == true
  val isEditor = currentDestination?.hasRoute<EditorRoute>() == true
  val isReader = currentDestination?.hasRoute<ReaderRoute>() == true
  val isPdfExport = currentDestination?.hasRoute<PdfExportRoute>() == true
  val isSearch = currentDestination?.hasRoute<SearchRoute>() == true
  val isImport = currentDestination?.hasRoute<ImportRoute>() == true
  val isOcr = currentDestination?.hasRoute<OcrRoute>() == true
  val isDiagnostics = currentDestination?.hasRoute<DiagnosticsRoute>() == true
  val isPublishInsights = currentDestination?.hasRoute<PublishInsightsRoute>() == true
  val isFullScreenStudio =
    isCoverDesigner ||
      isEditor ||
      isReader ||
      isPdfExport ||
      isSearch ||
      isImport ||
      isOcr ||
      isDiagnostics ||
      isPublishInsights
  val isLibrary =
    currentDestination?.hasRoute<LibraryRoute>() == true ||
      currentDestination?.hasRoute<TemplatesRoute>() == true
  val isInbox = currentDestination?.hasRoute<InboxRoute>() == true
  val isBookmarks = currentDestination?.hasRoute<BookmarksRoute>() == true
  val isSettings = currentDestination?.hasRoute<SettingsRoute>() == true

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isWideLayout = maxWidth >= 600.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      contentWindowInsets = WindowInsets.safeDrawing,
      containerColor = MaterialTheme.colorScheme.background,
      bottomBar = {
        if (!isWideLayout && !isFullScreenStudio) {
          Column {
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 0.dp,
            ) {
              NavigationBarItem(
                selected = isLibrary,
                onClick = { navigateTopLevel(LibraryRoute) },
                icon = {
                  Icon(
                    imageVector =
                      if (isLibrary) Icons.AutoMirrored.Filled.MenuBook
                      else Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = stringResource(id = R.string.nav_library),
                  )
                },
                label = {
                  Text(
                    text = stringResource(id = R.string.nav_library),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors = bottomBarItemColors(),
                modifier = Modifier.testTag("nav_library"),
              )
              NavigationBarItem(
                selected = isInbox,
                onClick = { navigateTopLevel(InboxRoute) },
                icon = {
                  Icon(
                    imageVector = if (isInbox) Icons.Filled.Inbox else Icons.Outlined.Inbox,
                    contentDescription = stringResource(id = R.string.nav_inbox),
                  )
                },
                label = {
                  Text(
                    text = stringResource(id = R.string.nav_inbox),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors = bottomBarItemColors(),
                modifier = Modifier.testTag("nav_inbox"),
              )
              NavigationBarItem(
                selected = false,
                onClick = { showCreateSheet = true },
                icon = {
                  Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(40.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(id = R.string.nav_create),
                      )
                    }
                  }
                },
                label = {
                  Text(
                    text = stringResource(id = R.string.nav_create),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors = bottomBarItemColors(),
                modifier = Modifier.testTag("nav_create"),
              )
              NavigationBarItem(
                selected = isBookmarks,
                onClick = { navigateTopLevel(BookmarksRoute) },
                icon = {
                  Icon(
                    imageVector =
                      if (isBookmarks) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(id = R.string.nav_bookmarks),
                  )
                },
                label = {
                  Text(
                    text = stringResource(id = R.string.nav_bookmarks),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors = bottomBarItemColors(),
                modifier = Modifier.testTag("nav_bookmarks"),
              )
              NavigationBarItem(
                selected = isSettings,
                onClick = { navigateTopLevel(SettingsRoute) },
                icon = {
                  Icon(
                    imageVector = if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings,
                    contentDescription = stringResource(id = R.string.nav_settings),
                  )
                },
                label = {
                  Text(
                    text = stringResource(id = R.string.nav_settings),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors = bottomBarItemColors(),
                modifier = Modifier.testTag("nav_settings"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (isWideLayout && !isFullScreenStudio) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            header = {
              Spacer(modifier = Modifier.height(spacing.sm))
              FloatingActionButton(
                onClick = { showCreateSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                modifier = Modifier.testTag("rail_create"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Add,
                  contentDescription = stringResource(id = R.string.nav_create),
                )
              }
              Spacer(modifier = Modifier.height(spacing.sm))
            },
            modifier = Modifier.fillMaxHeight().testTag("navigation_rail"),
          ) {
            NavigationRailItem(
              selected = isLibrary,
              onClick = { navigateTopLevel(LibraryRoute) },
              icon = {
                Icon(
                  imageVector =
                    if (isLibrary) Icons.AutoMirrored.Filled.MenuBook
                    else Icons.AutoMirrored.Outlined.MenuBook,
                  contentDescription = stringResource(id = R.string.nav_library),
                )
              },
              label = { Text(stringResource(id = R.string.nav_library)) },
              colors = railItemColors(),
              modifier = Modifier.testTag("rail_library"),
            )
            NavigationRailItem(
              selected = isInbox,
              onClick = { navigateTopLevel(InboxRoute) },
              icon = {
                Icon(
                  imageVector = if (isInbox) Icons.Filled.Inbox else Icons.Outlined.Inbox,
                  contentDescription = stringResource(id = R.string.nav_inbox),
                )
              },
              label = { Text(stringResource(id = R.string.nav_inbox)) },
              colors = railItemColors(),
              modifier = Modifier.testTag("rail_inbox"),
            )
            NavigationRailItem(
              selected = isBookmarks,
              onClick = { navigateTopLevel(BookmarksRoute) },
              icon = {
                Icon(
                  imageVector =
                    if (isBookmarks) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                  contentDescription = stringResource(id = R.string.nav_bookmarks),
                )
              },
              label = { Text(stringResource(id = R.string.nav_bookmarks)) },
              colors = railItemColors(),
              modifier = Modifier.testTag("rail_bookmarks"),
            )
            NavigationRailItem(
              selected = isSettings,
              onClick = { navigateTopLevel(SettingsRoute) },
              icon = {
                Icon(
                  imageVector = if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings,
                  contentDescription = stringResource(id = R.string.nav_settings),
                )
              },
              label = { Text(stringResource(id = R.string.nav_settings)) },
              colors = railItemColors(),
              modifier = Modifier.testTag("rail_settings"),
            )
          }
          VerticalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
        }

        NavHost(
          navController = navController,
          startDestination = LibraryRoute,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
          composable<LibraryRoute> {
            LibraryScreen(
              viewModel = libraryViewModel,
              isWideLayout = isWideLayout,
              externalCreateTriggerTemplate = pendingCreateTemplate,
              externalCreateRequestNonce = createRequestNonce,
              onConsumeExternalCreateTrigger = {
                pendingCreateTemplate = null
                createRequestNonce = 0
              },
              onOpenTemplatesStudio = {
                navController.navigate(TemplatesRoute) { launchSingleTop = true }
              },
              onOpenCoverDesigner = { book ->
                navController.navigate(
                  CoverDesignerRoute(bookId = book.id, coverDesignId = book.coverDesignId)
                ) {
                  launchSingleTop = true
                }
              },
              onOpenEditor = { book ->
                navController.navigate(EditorRoute(bookId = book.id)) {
                  launchSingleTop = true
                }
              },
              onOpenReader = { book ->
                navController.navigate(ReaderRoute(bookId = book.id)) {
                  launchSingleTop = true
                }
              },
              onOpenPdfExport = { book ->
                navController.navigate(PdfExportRoute(bookId = book.id)) {
                  launchSingleTop = true
                }
              },
              onOpenPublishBook = { book ->
                if (publishInsightsViewModel != null) {
                  navController.navigate(PublishInsightsRoute(initialBookId = book.id)) {
                    launchSingleTop = true
                  }
                }
              },
              onOpenGlobalSearch = {
                navController.navigate(SearchRoute) { launchSingleTop = true }
              },
              onOpenImport = {
                if (importViewModel != null) {
                  navController.navigate(ImportRoute) { launchSingleTop = true }
                }
              },
              onOpenOcr = {
                if (ocrViewModel != null) {
                  navController.navigate(OcrRoute()) { launchSingleTop = true }
                }
              },
              onOpenPublishInsights = {
                if (publishInsightsViewModel != null) {
                  navController.navigate(PublishInsightsRoute()) { launchSingleTop = true }
                }
              },
              defaultAuthorName = state.authorProfile.authorName,
              defaultScript = state.authorProfile.preferredScript,
              writingGoals = state.writingGoals,
            )
          }
          composable<TemplatesRoute> {
            TemplatesStudioScreen(
              viewModel = templatesViewModel,
              onBack = { navController.popBackStack() },
              onUseTemplate = { template ->
                pendingCreateTemplate = template
                createRequestNonce++
                navController.popBackStack()
              },
            )
          }
          composable<CoverDesignerRoute> { backStack ->
            val route = backStack.toRoute<CoverDesignerRoute>()
            CoverDesignerScreen(
              bookId = route.bookId,
              coverDesignId = route.coverDesignId,
              viewModel = coverDesignerViewModel,
              onBack = { navController.popBackStack() },
            )
          }
          composable<EditorRoute> { backStack ->
            val route = backStack.toRoute<EditorRoute>()
            WritingStudioScreen(
              bookId = route.bookId,
              chapterId = route.chapterId,
              viewModel = writingStudioViewModel,
              attachmentsDirectory = attachmentsDirectory,
              onOpenPdfExport = { bId ->
                navController.navigate(PdfExportRoute(bookId = bId)) {
                  launchSingleTop = true
                }
              },
              onBack = { navController.popBackStack() },
            )
          }
          composable<ReaderRoute> { backStack ->
            val route = backStack.toRoute<ReaderRoute>()
            ReaderScreen(
              bookId = route.bookId,
              initialPageIndex = route.initialPageIndex,
              initialChapterId = route.initialChapterId,
              viewModel = readerViewModel,
              onOpenEditor = { bId, chId ->
                navController.navigate(EditorRoute(bookId = bId, chapterId = chId)) {
                  launchSingleTop = true
                }
              },
              onOpenPdfExport = { bId ->
                navController.navigate(PdfExportRoute(bookId = bId)) {
                  launchSingleTop = true
                }
              },
              onBack = { navController.popBackStack() },
            )
          }
          composable<PdfExportRoute> { backStack ->
            val route = backStack.toRoute<PdfExportRoute>()
            PdfExportScreen(
              bookId = route.bookId,
              viewModel = pdfExportViewModel,
              onBack = { navController.popBackStack() },
            )
          }
          composable<SearchRoute> {
            SearchScreen(
              viewModel = searchViewModel,
              onOpenReaderAtPage = { bId, _, chId ->
                navController.navigate(
                  ReaderRoute(
                    bookId = bId,
                    initialPageIndex = null,
                    initialChapterId = chId,
                  )
                ) {
                  launchSingleTop = true
                }
              },
              onOpenEditorAtChapter = { bId, chId ->
                navController.navigate(EditorRoute(bookId = bId, chapterId = chId)) {
                  launchSingleTop = true
                }
              },
              onBack = { navController.popBackStack() },
            )
          }
          composable<InboxRoute> {
            InboxTabScreen(
              viewModel = captureInboxViewModel,
              onOpenMovedChapter = { bId, chId ->
                navController.navigate(EditorRoute(bookId = bId, chapterId = chId)) {
                  launchSingleTop = true
                }
              },
            )
          }
          composable<BookmarksRoute> {
            BookmarksTabScreen(
              viewModel = bookmarksHubViewModel,
              onOpenBookAtPage = { bId, pageIndex, chId ->
                navController.navigate(
                  ReaderRoute(
                    bookId = bId,
                    initialPageIndex = pageIndex,
                    initialChapterId = chId,
                  )
                ) {
                  launchSingleTop = true
                }
              },
              onNavigateToLibrary = { navigateTopLevel(LibraryRoute) },
            )
          }
          composable<SettingsRoute> {
            SettingsTabScreen(
              state = state,
              onSelectTheme = onSelectTheme,
              onSelectLanguage = onSelectLanguage,
              securityViewModel = securityViewModel,
              backupViewModel = backupViewModel,
              onOpenDiagnostics =
                if (diagnosticsViewModel != null && authorProfileViewModel != null) {
                  { navController.navigate(DiagnosticsRoute) { launchSingleTop = true } }
                } else {
                  null
                },
              onOpenPublishInsights =
                if (publishInsightsViewModel != null) {
                  { navController.navigate(PublishInsightsRoute()) { launchSingleTop = true } }
                } else {
                  null
                },
            )
          }
          composable<ImportRoute> {
            if (importViewModel != null) {
              ImportScreen(
                viewModel = importViewModel,
                onBack = { navController.popBackStack() },
                onOpenBookInEditor = { bId, chId ->
                  navController.navigate(EditorRoute(bookId = bId, chapterId = chId)) {
                    launchSingleTop = true
                  }
                },
                onSendPdfToOcr = { pdfUri ->
                  navController.navigate(OcrRoute(initialPdfUriString = pdfUri.toString())) {
                    launchSingleTop = true
                  }
                },
              )
            }
          }
          composable<OcrRoute> { backStack ->
            val route = backStack.toRoute<OcrRoute>()
            if (ocrViewModel != null) {
              OcrScreen(
                viewModel = ocrViewModel,
                initialPdfUriString = route.initialPdfUriString,
                onBack = { navController.popBackStack() },
                onOpenBookInEditor = { bId, chId ->
                  navController.navigate(EditorRoute(bookId = bId, chapterId = chId)) {
                    launchSingleTop = true
                  }
                },
              )
            }
          }
          composable<DiagnosticsRoute> {
            if (diagnosticsViewModel != null && authorProfileViewModel != null) {
              DiagnosticsScreen(
                viewModel = diagnosticsViewModel,
                authorProfileViewModel = authorProfileViewModel,
                onBack = { navController.popBackStack() },
                onOpenBackupSettings = {
                  navController.popBackStack()
                  navigateTopLevel(SettingsRoute)
                },
              )
            }
          }
          composable<PublishInsightsRoute> { backStack ->
            val route = backStack.toRoute<PublishInsightsRoute>()
            if (publishInsightsViewModel != null) {
              PublishInsightsScreen(
                viewModel = publishInsightsViewModel,
                initialBookId = route.initialBookId,
                onBack = { navController.popBackStack() },
                onOpenPdfStudio = { bId ->
                  navController.navigate(PdfExportRoute(bookId = bId)) {
                    launchSingleTop = true
                  }
                },
              )
            }
          }
        }
      }
    }

    if (showCreateSheet) {
      CreateActionBottomSheet(
        onDismiss = { showCreateSheet = false },
        onSelectAction = { action ->
          showCreateSheet = false
          when (action) {
            CreateActionKind.NEW_BOOK -> {
              pendingCreateTemplate = state.templates.firstOrNull()
              createRequestNonce++
              navigateTopLevel(LibraryRoute)
            }
            CreateActionKind.IMPORT_DOCUMENT -> {
              if (importViewModel != null) {
                navController.navigate(ImportRoute) { launchSingleTop = true }
              }
            }
            CreateActionKind.SCAN_OCR -> {
              if (ocrViewModel != null) {
                navController.navigate(OcrRoute()) { launchSingleTop = true }
              }
            }
            CreateActionKind.QUICK_TEXT,
            CreateActionKind.VOICE_TO_TEXT,
            CreateActionKind.AUDIO_RECORDING -> {
              activeQuickCaptureKind = action
            }
          }
        },
      )
    }

    activeQuickCaptureKind?.let { kind ->
      val captureKind =
        when (kind) {
          CreateActionKind.VOICE_TO_TEXT -> CaptureKind.VOICE_TO_TEXT
          CreateActionKind.AUDIO_RECORDING -> CaptureKind.AUDIO
          else -> CaptureKind.TEXT
        }
      QuickCaptureComposerDialog(
        initialKind = captureKind,
        audioDirectory = captureInboxViewModel.audioDirectory,
        cloudSpeechConfigured = captureInboxViewModel.uiState.value.cloudSpeechConfigured,
        cloudSpeechProviderLabel = captureInboxViewModel.uiState.value.cloudSpeechProviderLabel,
        onDismiss = { activeQuickCaptureKind = null },
        onSaveCapture = { title, body, savedKind, audioPath, durationMs ->
          captureInboxViewModel.addCapture(
            title = title,
            body = body,
            kind = savedKind,
            audioPath = audioPath,
            audioDurationMillis = durationMs,
          )
          navigateTopLevel(InboxRoute)
        },
      )
    }

    InkVaultSplashOverlay(visible = showSplash, onDismiss = { showSplash = false })
  }
}

@Composable
private fun bottomBarItemColors() =
  NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = InkVaultThemeTokens.colors.goldSubtle,
    unselectedIconColor = InkVaultThemeTokens.colors.mutedInk,
    unselectedTextColor = InkVaultThemeTokens.colors.mutedInk,
  )

@Composable
private fun railItemColors() =
  NavigationRailItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = InkVaultThemeTokens.colors.goldSubtle,
    unselectedIconColor = InkVaultThemeTokens.colors.mutedInk,
    unselectedTextColor = InkVaultThemeTokens.colors.mutedInk,
  )
