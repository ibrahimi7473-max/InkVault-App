package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.inkvault.personal.feature.capture.CaptureInboxViewModel
import com.inkvault.personal.feature.capture.InboxScreen

@Composable
fun InboxTabScreen(
  viewModel: CaptureInboxViewModel,
  onOpenMovedChapter: (bookId: String, chapterId: String) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  InboxScreen(
    viewModel = viewModel,
    onOpenMovedChapter = onOpenMovedChapter,
    modifier = modifier,
  )
}
