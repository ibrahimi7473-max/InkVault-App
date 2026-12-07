package com.inkvault.personal.feature.pdf

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.pdf.PdfPipelineChoice
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@Composable
fun PdfExportScreen(
  bookId: String,
  viewModel: PdfExportViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  val snackbarHostState = remember { SnackbarHostState() }

  var selectedTab by remember { mutableIntStateOf(0) }
  var showPrototypeSheet by remember { mutableStateOf(false) }

  LaunchedEffect(bookId) {
    viewModel.loadBook(bookId)
  }

  LaunchedEffect(state.statusMessage, state.errorMessage) {
    val msg = state.errorMessage ?: state.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearStatusMessage()
  }

  BackHandler {
    if (showPrototypeSheet) {
      showPrototypeSheet = false
    } else {
      onBack()
    }
  }

  val launchSafSave =
    rememberPdfSafLauncher { uri ->
      viewModel.savePdfToSafUri(context.contentResolver, uri)
    }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("pdf_export_screen"),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    bottomBar = {
      Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
        Column {
          HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedButton(
              onClick = viewModel::generatePdf,
              enabled = !state.isExporting && state.book != null,
              modifier = Modifier.testTag("pdf_regenerate_button"),
            ) {
              Icon(Icons.Outlined.Refresh, contentDescription = "Regenerate PDF", modifier = Modifier.size(16.dp))
              Text(" Render")
            }

            Button(
              onClick = {
                val defaultName =
                  state.artifact?.fileName
                    ?: "${state.book?.title?.lowercase()?.replace(Regex("[^a-z0-9]+"), "_") ?: "manuscript"}.pdf"
                launchSafSave(defaultName)
              },
              enabled = state.artifact != null && !state.isExporting,
              modifier = Modifier.weight(1f).testTag("pdf_download_saf_button"),
            ) {
              Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
              Text(" Save PDF")
            }

            OutlinedButton(
              onClick = {
                val file = viewModel.getShareablePdfFile()
                if (file == null) {
                  viewModel.notifyStatus("Generate PDF before sharing")
                } else {
                  runCatching {
                      val authority = "${context.packageName}.fileprovider"
                      val uri = FileProvider.getUriForFile(context, authority, file)
                      val sendIntent =
                        Intent(Intent.ACTION_SEND).apply {
                          type = "application/pdf"
                          putExtra(Intent.EXTRA_STREAM, uri)
                          putExtra(Intent.EXTRA_SUBJECT, state.book?.title ?: "InkVault PDF")
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                      context.startActivity(Intent.createChooser(sendIntent, "Share InkVault PDF"))
                    }
                    .onFailure { err ->
                      viewModel.notifyStatus(err.message ?: "Unable to share PDF")
                    }
                }
              },
              enabled = state.artifact != null && !state.isExporting,
              modifier = Modifier.testTag("pdf_share_button"),
            ) {
              Icon(Icons.Outlined.Share, contentDescription = "Share PDF", modifier = Modifier.size(16.dp))
              Text(" Share")
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      // Top Bar
      Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xs, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("pdf_back_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back from PDF Export",
              tint = colors.goldAccent,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = state.book?.title?.let { "PDF Studio • $it" } ?: "PDF Export Studio",
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                Icons.Outlined.Lock,
                contentDescription = null,
                tint = colors.goldAccent,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text =
                  if (state.artifact?.manuscriptUnchanged == true)
                    "Source Unchanged (SHA-256) • ${state.options.pipelineChoice.title}"
                  else state.options.pipelineChoice.title,
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("pdf_integrity_subtitle"),
              )
            }
          }
          TextButton(
            onClick = { showPrototypeSheet = true },
            modifier = Modifier.testTag("pdf_open_prototypes_button"),
          ) {
            Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(" Prototypes")
          }
        }
      }
      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val isWide = maxWidth >= 720.dp
        if (isWide) {
          Row(modifier = Modifier.fillMaxSize()) {
            Column(
              modifier =
                Modifier.weight(1f)
                  .fillMaxHeight()
                  .verticalScroll(rememberScrollState())
                  .padding(spacing.md),
              verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
              PdfPreviewViewport(state = state, onSelectPage = viewModel::selectPreviewPage)
              state.artifact?.let { art ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  InkVaultBadge(text = "Fonts: ${art.embeddedFontsSummary}")
                }
              }
            }
            VerticalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
            Column(
              modifier =
                Modifier.weight(1f)
                  .fillMaxHeight()
                  .verticalScroll(rememberScrollState())
                  .padding(spacing.md),
              verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
              PdfLayoutOptionsPanel(
                state = state,
                onSelectPreset = viewModel::setPageSizePreset,
                onCustomDimensions = viewModel::setCustomDimensions,
                onUniformMargin = viewModel::setUniformMargin,
                onFontScale = viewModel::setFontScale,
                onFontOverride = viewModel::setFontOverride,
              )
              HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
              PdfBookElementsPanel(
                state = state,
                onToggleCover = viewModel::setIncludeCoverPage,
                onToggleToc = viewModel::setIncludeTableOfContents,
                onToggleHeader = viewModel::setShowRunningHeader,
                onToggleFooter = viewModel::setShowRunningFooter,
                onTogglePageNumbers = viewModel::setShowPageNumbers,
                onToggleChapterNewPage = viewModel::setStartEachChapterOnNewPage,
                onFooterNoteChange = viewModel::setFooterNote,
                onApplyFooter = viewModel::generatePdf,
              )
            }
          }
        } else {
          Column(
            modifier =
              Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
          ) {
            PdfPreviewViewport(state = state, onSelectPage = viewModel::selectPreviewPage)

            TabRow(
              selectedTabIndex = selectedTab,
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = colors.goldAccent,
            ) {
              Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Size & Fonts") },
                modifier = Modifier.testTag("pdf_tab_layout"),
              )
              Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Book Elements") },
                modifier = Modifier.testTag("pdf_tab_elements"),
              )
            }

            if (selectedTab == 0) {
              PdfLayoutOptionsPanel(
                state = state,
                onSelectPreset = viewModel::setPageSizePreset,
                onCustomDimensions = viewModel::setCustomDimensions,
                onUniformMargin = viewModel::setUniformMargin,
                onFontScale = viewModel::setFontScale,
                onFontOverride = viewModel::setFontOverride,
              )
            } else {
              PdfBookElementsPanel(
                state = state,
                onToggleCover = viewModel::setIncludeCoverPage,
                onToggleToc = viewModel::setIncludeTableOfContents,
                onToggleHeader = viewModel::setShowRunningHeader,
                onToggleFooter = viewModel::setShowRunningFooter,
                onTogglePageNumbers = viewModel::setShowPageNumbers,
                onToggleChapterNewPage = viewModel::setStartEachChapterOnNewPage,
                onFooterNoteChange = viewModel::setFooterNote,
                onApplyFooter = viewModel::generatePdf,
              )
            }
          }
        }
      }
    }
  }

  if (showPrototypeSheet) {
    PdfPrototypeComparisonSheet(
      state = state,
      onSelectPipeline = { choice ->
        if (choice == PdfPipelineChoice.HTML_WEBVIEW_PRINT) {
          val book = state.book
          if (book != null) {
            PdfHtmlPrintBuilder.launchChromiumPrintJob(
              context = context,
              book = book,
              chapters = state.chapters,
              options = state.options,
              onResultMessage = viewModel::notifyStatus,
            )
          }
        } else {
          viewModel.setPipelineChoice(choice)
        }
      },
      onRunBenchmarks = viewModel::runPrototypeBenchmark,
      onLaunchSystemPrint = {
        val book = state.book
        if (book != null) {
          PdfHtmlPrintBuilder.launchChromiumPrintJob(
            context = context,
            book = book,
            chapters = state.chapters,
            options = state.options,
            onResultMessage = viewModel::notifyStatus,
          )
        }
      },
      onDismiss = { showPrototypeSheet = false },
    )
  }
}

@Composable
private fun rememberPdfSafLauncher(onUriPicked: (Uri) -> Unit): (String) -> Unit {
  val owner = LocalActivityResultRegistryOwner.current
  return if (owner != null) {
    val launcher =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
          onUriPicked(uri)
        }
      }
    val launch: (String) -> Unit = { name -> launcher.launch(name) }
    launch
  } else {
    val noop: (String) -> Unit = {}
    noop
  }
}
