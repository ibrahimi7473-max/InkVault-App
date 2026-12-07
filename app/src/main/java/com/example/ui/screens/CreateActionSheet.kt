package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

enum class CreateActionKind {
  NEW_BOOK,
  IMPORT_DOCUMENT,
  SCAN_OCR,
  QUICK_TEXT,
  VOICE_TO_TEXT,
  AUDIO_RECORDING,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateActionBottomSheet(
  onDismiss: () -> Unit,
  onSelectAction: (CreateActionKind) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("create_bottom_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = spacing.md, vertical = spacing.sm),
      verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
      Text(
        text = stringResource(id = R.string.create_sheet_title),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = stringResource(id = R.string.create_sheet_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.mutedInk,
      )
      HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

      CreateMenuRow(
        icon = Icons.AutoMirrored.Outlined.MenuBook,
        title = stringResource(id = R.string.create_new_book),
        subtitle = stringResource(id = R.string.create_new_book_desc),
        testTag = "create_action_new_book",
        onClick = { onSelectAction(CreateActionKind.NEW_BOOK) },
      )
      CreateMenuRow(
        icon = Icons.Outlined.EditNote,
        title = stringResource(id = R.string.create_quick_text),
        subtitle = stringResource(id = R.string.create_quick_text_desc),
        testTag = "create_action_quick_text",
        onClick = { onSelectAction(CreateActionKind.QUICK_TEXT) },
      )
      CreateMenuRow(
        icon = Icons.Outlined.Mic,
        title = stringResource(id = R.string.create_voice_text),
        subtitle = stringResource(id = R.string.create_voice_text_desc),
        testTag = "create_action_voice_text",
        onClick = { onSelectAction(CreateActionKind.VOICE_TO_TEXT) },
      )
      CreateMenuRow(
        icon = Icons.Outlined.GraphicEq,
        title = stringResource(id = R.string.create_audio_recording),
        subtitle = stringResource(id = R.string.create_audio_recording_desc),
        testTag = "create_action_audio_recording",
        onClick = { onSelectAction(CreateActionKind.AUDIO_RECORDING) },
      )
      CreateMenuRow(
        icon = Icons.Outlined.FileOpen,
        title = stringResource(id = R.string.create_import_doc),
        subtitle = stringResource(id = R.string.create_import_doc_desc),
        testTag = "create_action_import_doc",
        onClick = { onSelectAction(CreateActionKind.IMPORT_DOCUMENT) },
      )
      CreateMenuRow(
        icon = Icons.Outlined.DocumentScanner,
        title = stringResource(id = R.string.create_scan_ocr),
        subtitle = stringResource(id = R.string.create_scan_ocr_desc),
        testTag = "create_action_scan_ocr",
        onClick = { onSelectAction(CreateActionKind.SCAN_OCR) },
      )
      Spacer(modifier = Modifier.height(spacing.md))
    }
  }
}

@Composable
private fun CreateMenuRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  testTag: String,
  onClick: () -> Unit,
) {
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  InkVaultCard(
    elevated = true,
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(spacing.md),
      horizontalArrangement = Arrangement.spacedBy(spacing.md),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        color = colors.goldSubtle,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.size(44.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = colors.goldAccent,
          modifier = Modifier.padding(10.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = colors.mutedInk,
        )
      }
    }
  }
}
