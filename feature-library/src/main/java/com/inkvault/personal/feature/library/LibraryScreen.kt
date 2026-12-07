package com.inkvault.personal.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.BookshelfLayoutMode
import com.inkvault.personal.core.common.model.BookshelfSortOrder
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.model.WritingGoalsConfig
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultEmptyState
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.components.InkVaultSectionHeader
import com.inkvault.personal.core.designsystem.cover.CoverCanvasPreview
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@Composable
fun LibraryScreen(
  viewModel: LibraryViewModel,
  isWideLayout: Boolean,
  externalCreateTriggerTemplate: BookTemplate?,
  externalCreateRequestNonce: Int = 0,
  onConsumeExternalCreateTrigger: () -> Unit,
  onOpenTemplatesStudio: () -> Unit,
  onOpenCoverDesigner: (Book) -> Unit = {},
  onOpenEditor: (Book) -> Unit = {},
  onOpenReader: (Book) -> Unit = {},
  onOpenPdfExport: (Book) -> Unit = {},
  onOpenPublishBook: (Book) -> Unit = {},
  onOpenGlobalSearch: () -> Unit = {},
  onOpenImport: () -> Unit = {},
  onOpenOcr: () -> Unit = {},
  onOpenPublishInsights: () -> Unit = {},
  defaultAuthorName: String = "",
  defaultScript: ScriptDirection = ScriptDirection.MIXED,
  writingGoals: WritingGoalsConfig? = null,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  var showCreateDialog by remember { mutableStateOf(false) }
  var preselectedTemplate by remember { mutableStateOf<BookTemplate?>(null) }
  var editingBook by remember { mutableStateOf<Book?>(null) }
  var inspectingBook by remember { mutableStateOf<Book?>(null) }
  var showCategoryManager by remember { mutableStateOf(false) }
  var showSortMenu by remember { mutableStateOf(false) }
  var confirmDeleteFromPane by remember { mutableStateOf<Book?>(null) }

  LaunchedEffect(externalCreateRequestNonce) {
    if (externalCreateRequestNonce > 0) {
      preselectedTemplate = externalCreateTriggerTemplate ?: state.templates.firstOrNull()
      editingBook = null
      showCreateDialog = true
      onConsumeExternalCreateTrigger()
    }
  }

  val gridColumns =
    when {
      state.layoutMode == BookshelfLayoutMode.COMPACT_LIST -> GridCells.Fixed(1)
      isWideLayout -> GridCells.Adaptive(minSize = 180.dp)
      else -> GridCells.Fixed(2)
    }

  Row(modifier = modifier.fillMaxSize().testTag("library_screen")) {
    LazyVerticalGrid(
      columns = gridColumns,
      contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
      horizontalArrangement = Arrangement.spacedBy(spacing.sm),
      verticalArrangement = Arrangement.spacedBy(spacing.xs),
      modifier = Modifier.weight(1f).fillMaxHeight(),
    ) {
      item(span = { GridItemSpan(maxLineSpan) }) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
          InkVaultSectionHeader(
            title = "Personal Library",
            trailing = {
              InkVaultBadge(text = "${state.allActiveCount} Books")
              InkVaultBadge(text = "${state.totalActivePages} Pages")
            },
          )

          if (writingGoals != null && state.filter != LibraryFilter.TRASH) {
            val latestBook = state.books.maxByOrNull { it.updatedAtMillis }
            Surface(
              onClick = onOpenPublishInsights,
              color = colors.elevatedCard,
              shape = MaterialTheme.shapes.small,
              modifier = Modifier.fillMaxWidth().testTag("library_writing_pulse_card"),
            ) {
              Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(start = spacing.sm, end = spacing.xs),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text =
                      "Today: ${writingGoals.todayWordsWritten}/${writingGoals.dailyWordGoal} w • ${writingGoals.totalFocusSessionsCompleted} sprints",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.goldAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(vertical = spacing.xs),
                  )
                  if (latestBook != null) {
                    TextButton(
                      onClick = { onOpenEditor(latestBook) },
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                      modifier = Modifier.testTag("library_resume_write_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = "Resume ${latestBook.title}",
                        tint = colors.goldAccent,
                        modifier = Modifier.padding(end = 2.dp),
                      )
                      Text(
                        text = "Resume ${latestBook.title}",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
                LinearProgressIndicator(
                  progress = { writingGoals.goalProgressFraction },
                  color = colors.goldAccent,
                  trackColor = colors.hairlineDivider,
                  modifier = Modifier.fillMaxWidth().height(2.dp),
                )
              }
            }
          }

          // Search + Toolbar row
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = state.searchQuery,
              onValueChange = viewModel::setSearchQuery,
              placeholder = { Text("Search title, author, Urdu...") },
              leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search") },
              trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                  IconButton(onClick = { viewModel.setSearchQuery("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                  }
                }
              },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("library_search_input"),
            )
            IconButton(
              onClick = onOpenGlobalSearch,
              modifier = Modifier.testTag("library_global_search_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ManageSearch,
                contentDescription = "Deep Search Across All Chapters",
                tint = colors.goldAccent,
              )
            }
            Box {
              IconButton(
                onClick = { showSortMenu = true },
                modifier = Modifier.testTag("library_sort_button"),
              ) {
                Icon(
                  Icons.AutoMirrored.Outlined.Sort,
                  contentDescription = "Sort books",
                  tint = colors.goldAccent,
                )
              }
              DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                SortMenuItem("Recently Edited", BookshelfSortOrder.RECENTLY_EDITED, state.sortOrder) {
                  viewModel.setSortOrder(it)
                  showSortMenu = false
                }
                SortMenuItem("Recently Created", BookshelfSortOrder.RECENTLY_CREATED, state.sortOrder) {
                  viewModel.setSortOrder(it)
                  showSortMenu = false
                }
                SortMenuItem("Alphabetical (A–Z)", BookshelfSortOrder.ALPHABETICAL, state.sortOrder) {
                  viewModel.setSortOrder(it)
                  showSortMenu = false
                }
                SortMenuItem("Custom Order", BookshelfSortOrder.CUSTOM, state.sortOrder) {
                  viewModel.setSortOrder(it)
                  showSortMenu = false
                }
              }
            }
            IconButton(
              onClick = viewModel::toggleLayoutMode,
              modifier = Modifier.testTag("library_layout_toggle"),
            ) {
              Icon(
                imageVector =
                  if (state.layoutMode == BookshelfLayoutMode.TWO_COLUMN_GRID)
                    Icons.AutoMirrored.Outlined.ViewList
                  else Icons.Outlined.GridView,
                contentDescription = "Toggle bookshelf layout",
                tint = colors.goldAccent,
              )
            }
          }

          // Action Strip: New Book, Categories, Templates Studio
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier.testTag("library_action_strip"),
          ) {
            item {
              InkVaultGoldButton(
                text = "New Book",
                icon = Icons.Outlined.Add,
                onClick = {
                  preselectedTemplate = state.templates.firstOrNull()
                  showCreateDialog = true
                },
                modifier = Modifier.testTag("library_new_book_button"),
              )
            }
            item {
              InkVaultOutlinedButton(
                text = "Categories (${state.categories.size})",
                icon = Icons.Outlined.Category,
                onClick = { showCategoryManager = true },
                modifier = Modifier.testTag("library_categories_button"),
              )
            }
            item {
              InkVaultOutlinedButton(
                text = "Templates (${state.templates.size})",
                icon = Icons.Outlined.DashboardCustomize,
                onClick = onOpenTemplatesStudio,
                modifier = Modifier.testTag("library_templates_button"),
              )
            }
            item {
              InkVaultOutlinedButton(
                text = "Import",
                icon = Icons.Outlined.FileOpen,
                onClick = onOpenImport,
                modifier = Modifier.testTag("library_import_button"),
              )
            }
            item {
              InkVaultOutlinedButton(
                text = "Scan OCR",
                icon = Icons.Outlined.DocumentScanner,
                onClick = onOpenOcr,
                modifier = Modifier.testTag("library_ocr_button"),
              )
            }
            item {
              InkVaultOutlinedButton(
                text = "Insights",
                icon = Icons.Outlined.AutoGraph,
                onClick = onOpenPublishInsights,
                modifier = Modifier.testTag("library_publish_insights_button"),
              )
            }
          }

          // Status Filter Chips
          LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            item {
              LibraryFilterChip("All Active", LibraryFilter.ACTIVE_ALL, state.filter, "filter_all") {
                viewModel.setFilter(it)
              }
            }
            item {
              LibraryFilterChip("Drafts", LibraryFilter.DRAFT, state.filter, "filter_draft") {
                viewModel.setFilter(it)
              }
            }
            item {
              LibraryFilterChip(
                "Completed",
                LibraryFilter.COMPLETED,
                state.filter,
                "filter_completed",
              ) {
                viewModel.setFilter(it)
              }
            }
            item {
              LibraryFilterChip("Archived", LibraryFilter.ARCHIVED, state.filter, "filter_archived") {
                viewModel.setFilter(it)
              }
            }
            item {
              LibraryFilterChip(
                "Recently Deleted",
                LibraryFilter.TRASH,
                state.filter,
                "filter_trash",
              ) {
                viewModel.setFilter(it)
              }
            }
          }

          // Category Filter Chips
          if (state.categories.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
              item {
                FilterChip(
                  selected = state.selectedCategoryId == null,
                  onClick = { viewModel.setCategoryFilter(null) },
                  label = { Text("All Categories") },
                )
              }
              items(state.categories, key = { it.id }) { category ->
                FilterChip(
                  selected = state.selectedCategoryId == category.id,
                  onClick = { viewModel.setCategoryFilter(category.id) },
                  label = { Text(category.name) },
                )
              }
            }
          }
        }
      }

      if (state.books.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
          InkVaultEmptyState(
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            title =
              if (state.searchQuery.isNotBlank() || state.filter != LibraryFilter.ACTIVE_ALL)
                "No Matching Books"
              else "Your Bookshelf Awaits",
            description =
              if (state.searchQuery.isNotBlank())
                "Try clearing filters or searching in English, Urdu, or Roman Urdu."
              else
                "Create a book from 7 literary templates including Poetry, Shayari, Quotes, Novel, or Journal.",
            actionLabel = if (state.filter == LibraryFilter.ACTIVE_ALL) "Create Book" else null,
            onAction =
              if (state.filter == LibraryFilter.ACTIVE_ALL) {
                {
                  preselectedTemplate = state.templates.firstOrNull()
                  showCreateDialog = true
                }
              } else null,
            modifier = Modifier.testTag("library_empty_state"),
          )
        }
      } else {
        items(state.books, key = { it.id }) { book ->
          val categoryName = state.categories.firstOrNull { it.id == book.categoryId }?.name
          val coverDesign = book.coverDesignId?.let { state.coverDesignsById[it] }
          if (state.layoutMode == BookshelfLayoutMode.TWO_COLUMN_GRID) {
            BookshelfGridCoverCard(
              book = book,
              coverDesign = coverDesign,
              categoryName = categoryName,
              onClick = {
                viewModel.selectBook(book.id)
                if (!isWideLayout) inspectingBook = book
              },
            )
          } else {
            BookshelfListCard(
              book = book,
              coverDesign = coverDesign,
              categoryName = categoryName,
              onClick = {
                viewModel.selectBook(book.id)
                if (!isWideLayout) inspectingBook = book
              },
            )
          }
        }
      }
    }

    // Canonical Tablet List-Detail Pane
    if (isWideLayout && state.selectedBook != null) {
      val selected = state.selectedBook!!
      val categoryName = state.categories.firstOrNull { it.id == selected.categoryId }?.name
      VerticalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
      Box(modifier = Modifier.width(340.dp).fillMaxHeight().testTag("library_detail_pane")) {
        BookManagementContent(
          book = selected,
          categoryName = categoryName,
          onOpenReader = { onOpenReader(selected) },
          onOpenEditor = { onOpenEditor(selected) },
          onDesignCover = { onOpenCoverDesigner(selected) },
          onExportPdf = { onOpenPdfExport(selected) },
          onOpenPublish = { onOpenPublishBook(selected) },
          onEditMetadata = { editingBook = selected },
          onChangeStatus = { viewModel.updateBookStatus(selected.id, it) },
          onDuplicate = { viewModel.duplicateBook(selected.id) },
          onMoveOrder = { viewModel.moveBookInCustomOrder(selected.id, it) },
          onRequestPermanentDelete = { confirmDeleteFromPane = selected },
        )
      }
    }
  }

  if (showCreateDialog || editingBook != null) {
    CreateOrEditBookDialog(
      existingBook = editingBook,
      categories = state.categories,
      templates = state.templates,
      preselectedTemplate = preselectedTemplate,
      defaultAuthorName = defaultAuthorName,
      defaultScript = defaultScript,
      onDismiss = {
        showCreateDialog = false
        editingBook = null
      },
      onSaveNew = { title, subtitle, author, catId, desc, script, template ->
        viewModel.createBook(title, subtitle, author, catId, desc, script, template)
      },
      onUpdateExisting = { existing, title, subtitle, author, catId, desc, script ->
        viewModel.updateBookMetadata(existing, title, subtitle, author, catId, desc, script)
      },
    )
  }

  if (showCategoryManager) {
    CategoryManagerDialog(
      categories = state.categories,
      onDismiss = { showCategoryManager = false },
      onUpsertCategory = viewModel::upsertCategory,
      onDeleteCategory = viewModel::deleteCategory,
    )
  }

  inspectingBook?.let { book ->
    val latestBook = state.books.firstOrNull { it.id == book.id } ?: book
    val catName = state.categories.firstOrNull { it.id == latestBook.categoryId }?.name
    BookManagementSheet(
      book = latestBook,
      categoryName = catName,
      onDismiss = { inspectingBook = null },
      onOpenReader = { onOpenReader(latestBook) },
      onOpenEditor = { onOpenEditor(latestBook) },
      onDesignCover = { onOpenCoverDesigner(latestBook) },
      onExportPdf = { onOpenPdfExport(latestBook) },
      onOpenPublish = { onOpenPublishBook(latestBook) },
      onEditMetadata = { editingBook = latestBook },
      onChangeStatus = { viewModel.updateBookStatus(latestBook.id, it) },
      onDuplicate = { viewModel.duplicateBook(latestBook.id) },
      onMoveOrder = { viewModel.moveBookInCustomOrder(latestBook.id, it) },
      onDeletePermanently = { viewModel.deleteBookPermanently(latestBook.id) },
    )
  }

  confirmDeleteFromPane?.let { target ->
    AlertDialog(
      onDismissRequest = { confirmDeleteFromPane = null },
      title = { Text("Delete Permanently?") },
      text = { Text("\"${target.title}\" and all its chapters will be permanently erased.") },
      confirmButton = {
        TextButton(
          onClick = {
            confirmDeleteFromPane = null
            viewModel.deleteBookPermanently(target.id)
          }
        ) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmDeleteFromPane = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun BookshelfGridCoverCard(
  book: Book,
  coverDesign: CoverDesign?,
  categoryName: String?,
  onClick: () -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  InkVaultCard(
    elevated = true,
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().testTag("book_card_${book.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(spacing.sm),
      verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
      if (coverDesign != null) {
        val coverDoc =
          remember(coverDesign.layersJson) {
            CoverDocumentCodec.decodeOrDefault(coverDesign.layersJson)
          }
        Box(modifier = Modifier.fillMaxWidth()) {
          CoverCanvasPreview(document = coverDoc, modifier = Modifier.fillMaxWidth())
          Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            InkVaultBadge(text = book.status.name)
            if (!categoryName.isNullOrBlank()) {
              InkVaultBadge(text = categoryName)
            }
          }
        }
      } else {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .aspectRatio(0.72f)
              .clip(MaterialTheme.shapes.small)
              .background(
                Brush.linearGradient(
                  listOf(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                  )
                )
              )
              .padding(spacing.sm),
        ) {
          Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              InkVaultBadge(text = book.status.name)
              if (!categoryName.isNullOrBlank()) {
                InkVaultBadge(text = categoryName)
              }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = book.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
              if (book.subtitle.isNotBlank()) {
                Text(
                  text = book.subtitle,
                  style = MaterialTheme.typography.bodyMedium,
                  color = colors.mutedInk,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (book.author.isNotBlank()) {
                Text(
                  text = book.author,
                  style = MaterialTheme.typography.labelLarge,
                  color = colors.goldAccent,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${book.pageCountEstimate} pp",
          style = MaterialTheme.typography.labelSmall,
          color = colors.mutedInk,
        )
        Text(
          text = book.primaryScript.name.substringBefore("_"),
          style = MaterialTheme.typography.labelSmall,
          color = colors.goldAccent,
        )
      }
    }
  }
}

@Composable
private fun BookshelfListCard(
  book: Book,
  coverDesign: CoverDesign?,
  categoryName: String?,
  onClick: () -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  InkVaultCard(
    elevated = true,
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().testTag("book_card_${book.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(spacing.md),
      horizontalArrangement = Arrangement.spacedBy(spacing.sm),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (coverDesign != null) {
        val coverDoc =
          remember(coverDesign.layersJson) {
            CoverDocumentCodec.decodeOrDefault(coverDesign.layersJson)
          }
        CoverCanvasPreview(document = coverDoc, modifier = Modifier.width(42.dp))
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = book.title, style = MaterialTheme.typography.titleLarge)
        if (book.author.isNotBlank() || !categoryName.isNullOrBlank()) {
          Text(
            text = listOfNotNull(book.author.takeIf { it.isNotBlank() }, categoryName).joinToString(" • "),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mutedInk,
          )
        }
      }
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        InkVaultBadge(text = book.status.name)
        Text("${book.pageCountEstimate} pp", style = MaterialTheme.typography.labelSmall, color = colors.goldAccent)
      }
    }
  }
}

@Composable
private fun LibraryFilterChip(
  label: String,
  target: LibraryFilter,
  current: LibraryFilter,
  testTag: String,
  onSelect: (LibraryFilter) -> Unit,
) {
  FilterChip(
    selected = target == current,
    onClick = { onSelect(target) },
    label = { Text(label) },
    modifier = Modifier.testTag(testTag),
  )
}

@Composable
private fun SortMenuItem(
  label: String,
  order: BookshelfSortOrder,
  current: BookshelfSortOrder,
  onSelect: (BookshelfSortOrder) -> Unit,
) {
  DropdownMenuItem(
    text = {
      Text(
        text = if (order == current) "• $label" else label,
        color =
          if (order == current) InkVaultThemeTokens.colors.goldAccent
          else MaterialTheme.colorScheme.onSurface,
      )
    },
    onClick = { onSelect(order) },
  )
}
