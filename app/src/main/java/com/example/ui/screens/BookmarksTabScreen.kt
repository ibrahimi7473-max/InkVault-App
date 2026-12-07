package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.R
import com.inkvault.personal.feature.reader.BookmarksHubScreen
import com.inkvault.personal.feature.reader.BookmarksHubViewModel

@Composable
fun BookmarksTabScreen(
  viewModel: BookmarksHubViewModel,
  onOpenBookAtPage: (bookId: String, pageIndex: Int, chapterId: String?) -> Unit,
  onNavigateToLibrary: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BookmarksHubScreen(
    viewModel = viewModel,
    title = stringResource(id = R.string.bookmarks_title),
    subtitle = stringResource(id = R.string.bookmarks_subtitle),
    emptyTitle = stringResource(id = R.string.bookmarks_empty_title),
    emptyDescription = stringResource(id = R.string.bookmarks_empty_desc),
    emptyActionLabel = stringResource(id = R.string.nav_library),
    onOpenBookAtPage = onOpenBookAtPage,
    onNavigateToLibrary = onNavigateToLibrary,
    modifier = modifier,
  )
}
