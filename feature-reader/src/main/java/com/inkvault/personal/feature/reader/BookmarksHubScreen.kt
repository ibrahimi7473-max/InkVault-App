package com.inkvault.personal.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultEmptyState
import com.inkvault.personal.core.designsystem.components.InkVaultSectionHeader
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun BookmarksHubScreen(
  viewModel: BookmarksHubViewModel,
  title: String,
  subtitle: String,
  emptyTitle: String,
  emptyDescription: String,
  emptyActionLabel: String,
  onOpenBookAtPage: (bookId: String, pageIndex: Int, chapterId: String?) -> Unit,
  onNavigateToLibrary: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.md),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(spacing.md),
    modifier = modifier.fillMaxSize().testTag("bookmarks_screen"),
  ) {
    item {
      InkVaultSectionHeader(
        title = title,
        subtitle = subtitle,
        trailing = {
          if (state.totalReadingSecondsAllBooks > 0L) {
            InkVaultBadge(text = "${formatReadingDuration(state.totalReadingSecondsAllBooks)} read")
          }
        },
        modifier = Modifier.widthIn(max = 720.dp),
      )
    }

    if (state.readingHistory.isNotEmpty()) {
      item {
        Text(
          text = "Continue Reading & History",
          style = MaterialTheme.typography.titleMedium,
          color = colors.goldAccent,
          modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
        )
      }
      items(state.readingHistory, key = { "hist_${it.book.id}" }) { item ->
        InkVaultCard(
          elevated = true,
          onClick = {
            onOpenBookAtPage(
              item.book.id,
              item.progress.lastPageIndex,
              item.progress.lastChapterId,
            )
          },
          modifier =
            Modifier.fillMaxWidth()
              .widthIn(max = 720.dp)
              .testTag("reading_history_card_${item.book.id}"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = colors.goldAccent)
                Text(
                  text = item.book.title,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              InkVaultBadge(text = "${item.percentComplete}%")
            }
            LinearProgressIndicator(
              progress = { item.percentComplete / 100f },
              color = colors.goldAccent,
              trackColor = colors.hairlineDivider,
              modifier = Modifier.fillMaxWidth(),
            )
            Text(
              text =
                "Page ${item.progress.lastPageIndex + 1} of ${item.progress.totalPagesSnapshot} • ${formatReadingDuration(item.progress.totalReadingSeconds)} • ${formatter.format(Date(item.progress.lastReadAtMillis))}",
              style = MaterialTheme.typography.labelSmall,
              color = colors.mutedInk,
            )
          }
        }
      }
    }

    if (state.bookmarks.isNotEmpty()) {
      item {
        Text(
          text = "Saved Bookmarks (${state.bookmarks.size})",
          style = MaterialTheme.typography.titleMedium,
          color = colors.goldAccent,
          modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
        )
      }
      items(state.bookmarks, key = { "bm_${it.bookmark.id}" }) { item ->
        val bm = item.bookmark
        InkVaultCard(
          elevated = true,
          onClick = { onOpenBookAtPage(bm.bookId, bm.pageIndex, bm.chapterId) },
          modifier =
            Modifier.fillMaxWidth()
              .widthIn(max = 720.dp)
              .testTag("bookmark_card_${bm.id}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Filled.Bookmark, contentDescription = null, tint = colors.goldAccent)
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = item.book?.title ?: "Book",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    "Page ${bm.pageIndex + 1}${if (bm.chapterTitle.isNotBlank()) " • ${bm.chapterTitle}" else ""}",
                  style = MaterialTheme.typography.labelLarge,
                  color = colors.goldAccent,
                )
                if (bm.note.isNotBlank()) {
                  Text(
                    text = bm.note,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = formatter.format(Date(bm.createdAtMillis)),
                  style = MaterialTheme.typography.labelSmall,
                  color = colors.mutedInk,
                )
              }
            }
            IconButton(
              onClick = { viewModel.deleteBookmark(bm.id) },
              modifier = Modifier.testTag("delete_bookmark_${bm.id}"),
            ) {
              Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Delete bookmark",
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }

    if (state.bookmarks.isEmpty() && state.readingHistory.isEmpty()) {
      item {
        InkVaultEmptyState(
          icon = Icons.Outlined.BookmarkBorder,
          title = emptyTitle,
          description = emptyDescription,
          actionLabel = emptyActionLabel,
          onAction = onNavigateToLibrary,
          modifier = Modifier.testTag("bookmarks_empty_state"),
        )
      }
    }
  }
}
