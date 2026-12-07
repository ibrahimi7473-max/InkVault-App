package com.inkvault.personal.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Publish
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.Category
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateOrEditBookDialog(
  existingBook: Book?,
  categories: List<Category>,
  templates: List<BookTemplate>,
  preselectedTemplate: BookTemplate?,
  defaultAuthorName: String = "",
  defaultScript: ScriptDirection = ScriptDirection.MIXED,
  onDismiss: () -> Unit,
  onSaveNew: (
    title: String,
    subtitle: String,
    author: String,
    categoryId: String?,
    description: String,
    script: ScriptDirection,
    template: BookTemplate?,
  ) -> Unit,
  onUpdateExisting: (
    existing: Book,
    title: String,
    subtitle: String,
    author: String,
    categoryId: String?,
    description: String,
    script: ScriptDirection,
  ) -> Unit,
) {
  var title by remember(existingBook) { mutableStateOf(existingBook?.title.orEmpty()) }
  var subtitle by remember(existingBook) { mutableStateOf(existingBook?.subtitle.orEmpty()) }
  var author by remember(existingBook, defaultAuthorName) {
    mutableStateOf(existingBook?.author ?: defaultAuthorName)
  }
  var description by remember(existingBook) { mutableStateOf(existingBook?.description.orEmpty()) }
  var selectedCategoryId by remember(existingBook) { mutableStateOf(existingBook?.categoryId) }
  var selectedTemplate by remember(existingBook, preselectedTemplate, templates) {
    mutableStateOf(preselectedTemplate ?: templates.firstOrNull())
  }
  var selectedScript by remember(existingBook, preselectedTemplate, defaultScript) {
    mutableStateOf(
      existingBook?.primaryScript ?: preselectedTemplate?.defaultScript ?: defaultScript
    )
  }
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existingBook == null) "Create New Book" else "Edit Book Metadata") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        if (existingBook == null && templates.isNotEmpty()) {
          Text("Template", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            items(templates, key = { it.id }) { template ->
              FilterChip(
                selected = selectedTemplate?.id == template.id,
                onClick = {
                  selectedTemplate = template
                  selectedScript = template.defaultScript
                },
                label = { Text(template.name) },
              )
            }
          }
        }
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("book_title_input"),
        )
        OutlinedTextField(
          value = subtitle,
          onValueChange = { subtitle = it },
          label = { Text("Subtitle") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("book_subtitle_input"),
        )
        OutlinedTextField(
          value = author,
          onValueChange = { author = it },
          label = { Text("Author") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("book_author_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description") },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("book_description_input"),
        )
        Text("Primary Script", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
          ScriptDirection.entries.forEach { script ->
            FilterChip(
              selected = selectedScript == script,
              onClick = { selectedScript = script },
              label = { Text(script.name.replace("_", " ")) },
            )
          }
        }
        if (categories.isNotEmpty()) {
          Text("Category", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            item {
              FilterChip(
                selected = selectedCategoryId == null,
                onClick = { selectedCategoryId = null },
                label = { Text("Uncategorized") },
              )
            }
            items(categories, key = { it.id }) { cat ->
              FilterChip(
                selected = selectedCategoryId == cat.id,
                onClick = { selectedCategoryId = cat.id },
                label = { Text(cat.name) },
              )
            }
          }
        }
        if (existingBook != null) {
          val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
          Text(
            text = "Created: ${formatter.format(Date(existingBook.createdAtMillis))}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedInk,
          )
          Text(
            text = "Modified: ${formatter.format(Date(existingBook.updatedAtMillis))}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedInk,
          )
        }
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = if (existingBook == null) "Create Book" else "Save Changes",
        enabled = title.isNotBlank(),
        modifier = Modifier.testTag("save_book_dialog_button"),
        onClick = {
          if (existingBook == null) {
            onSaveNew(
              title,
              subtitle,
              author,
              selectedCategoryId,
              description,
              selectedScript,
              selectedTemplate,
            )
          } else {
            onUpdateExisting(
              existingBook,
              title,
              subtitle,
              author,
              selectedCategoryId,
              description,
              selectedScript,
            )
          }
          onDismiss()
        },
      )
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun CategoryManagerDialog(
  categories: List<Category>,
  onDismiss: () -> Unit,
  onUpsertCategory: (existingId: String?, name: String, urduName: String) -> Unit,
  onDeleteCategory: (String) -> Unit,
) {
  var editingId by remember { mutableStateOf<String?>(null) }
  var name by remember { mutableStateOf("") }
  var urduName by remember { mutableStateOf("") }
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Manage Categories") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Category Name (English)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("category_name_input"),
        )
        OutlinedTextField(
          value = urduName,
          onValueChange = { urduName = it },
          label = { Text("Urdu Label (Optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("category_urdu_input"),
        )
        InkVaultGoldButton(
          text = if (editingId == null) "Add Category" else "Update Category",
          enabled = name.isNotBlank(),
          modifier = Modifier.fillMaxWidth().testTag("save_category_button"),
          onClick = {
            onUpsertCategory(editingId, name, urduName)
            editingId = null
            name = ""
            urduName = ""
          },
        )
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
          verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
          items(categories, key = { it.id }) { category ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(category.name, style = MaterialTheme.typography.bodyLarge)
                if (category.localizedUrduName.isNotBlank()) {
                  Text(
                    category.localizedUrduName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedInk,
                  )
                }
              }
              IconButton(
                onClick = {
                  editingId = category.id
                  name = category.name
                  urduName = category.localizedUrduName
                }
              ) {
                Icon(Icons.Outlined.Edit, contentDescription = "Edit category", tint = colors.goldAccent)
              }
              IconButton(onClick = { onDeleteCategory(category.id) }) {
                Icon(
                  Icons.Outlined.DeleteOutline,
                  contentDescription = "Delete category",
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookManagementSheet(
  book: Book,
  categoryName: String?,
  onDismiss: () -> Unit,
  onOpenReader: () -> Unit = {},
  onOpenEditor: () -> Unit = {},
  onDesignCover: () -> Unit,
  onExportPdf: () -> Unit = {},
  onOpenPublish: () -> Unit = {},
  onEditMetadata: () -> Unit,
  onChangeStatus: (BookStatus) -> Unit,
  onDuplicate: () -> Unit,
  onMoveOrder: (Int) -> Unit,
  onDeletePermanently: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var confirmPermanentDelete by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    BookManagementContent(
      book = book,
      categoryName = categoryName,
      onOpenReader = {
        onDismiss()
        onOpenReader()
      },
      onOpenEditor = {
        onDismiss()
        onOpenEditor()
      },
      onDesignCover = {
        onDismiss()
        onDesignCover()
      },
      onExportPdf = {
        onDismiss()
        onExportPdf()
      },
      onOpenPublish = {
        onDismiss()
        onOpenPublish()
      },
      onEditMetadata = {
        onDismiss()
        onEditMetadata()
      },
      onChangeStatus = {
        onChangeStatus(it)
        onDismiss()
      },
      onDuplicate = {
        onDuplicate()
        onDismiss()
      },
      onMoveOrder = onMoveOrder,
      onRequestPermanentDelete = { confirmPermanentDelete = true },
    )
  }

  if (confirmPermanentDelete) {
    AlertDialog(
      onDismissRequest = { confirmPermanentDelete = false },
      title = { Text("Delete Permanently?") },
      text = { Text("\"${book.title}\" and all its chapters will be permanently erased.") },
      confirmButton = {
        TextButton(
          onClick = {
            confirmPermanentDelete = false
            onDeletePermanently()
            onDismiss()
          }
        ) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmPermanentDelete = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun BookManagementContent(
  book: Book,
  categoryName: String?,
  onOpenReader: () -> Unit = {},
  onOpenEditor: () -> Unit = {},
  onDesignCover: () -> Unit,
  onExportPdf: () -> Unit = {},
  onOpenPublish: () -> Unit = {},
  onEditMetadata: () -> Unit,
  onChangeStatus: (BookStatus) -> Unit,
  onDuplicate: () -> Unit,
  onMoveOrder: (Int) -> Unit,
  onRequestPermanentDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val formatter = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

  Column(
    modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(spacing.md),
    verticalArrangement = Arrangement.spacedBy(spacing.xs),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = book.title, style = MaterialTheme.typography.headlineMedium)
        if (book.subtitle.isNotBlank()) {
          Text(text = book.subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.mutedInk)
        }
      }
      InkVaultBadge(text = book.status.name)
    }

    Text(
      text =
        buildString {
          if (book.author.isNotBlank()) append("By ${book.author} • ")
          if (!categoryName.isNullOrBlank()) append("$categoryName • ")
          append("${book.pageCountEstimate} pages")
        },
      style = MaterialTheme.typography.labelLarge,
      color = colors.goldAccent,
    )
    if (book.description.isNotBlank()) {
      Text(text = book.description, style = MaterialTheme.typography.bodyMedium, color = colors.mutedInk)
    }
    Text(
      text =
        "Created ${formatter.format(Date(book.createdAtMillis))} • Edited ${formatter.format(Date(book.updatedAtMillis))}",
      style = MaterialTheme.typography.labelSmall,
      color = colors.mutedInk,
    )

    HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

    ManagementActionRow(
      Icons.Outlined.AutoStories,
      "Read Book (Reader Mode)",
      "book_action_read_book",
      onOpenReader,
    )
    ManagementActionRow(
      Icons.AutoMirrored.Outlined.MenuBook,
      "Write / Edit Manuscript",
      "book_action_write_manuscript",
      onOpenEditor,
    )
    ManagementActionRow(
      Icons.Outlined.Palette,
      "Design Book Cover",
      "book_action_design_cover",
      onDesignCover,
    )
    ManagementActionRow(
      Icons.Outlined.PictureAsPdf,
      "Export to PDF",
      "book_action_export_pdf",
      onExportPdf,
    )
    ManagementActionRow(
      Icons.Outlined.Publish,
      "Publish (.docx, .md, .html, .txt)",
      "book_action_publish",
      onOpenPublish,
    )
    ManagementActionRow(Icons.Outlined.Edit, "Edit Book Details", "book_action_edit", onEditMetadata)
    ManagementActionRow(
      Icons.Outlined.ContentCopy,
      "Duplicate Book & Chapters",
      "book_action_duplicate",
      onDuplicate,
    )

    if (book.status != BookStatus.COMPLETED && book.status != BookStatus.DELETED) {
      ManagementActionRow(
        Icons.Outlined.CheckCircleOutline,
        "Mark as Completed",
        "book_action_complete",
      ) {
        onChangeStatus(BookStatus.COMPLETED)
      }
    }
    if (book.status == BookStatus.COMPLETED || book.status == BookStatus.ARCHIVED) {
      ManagementActionRow(
        Icons.Outlined.Edit,
        "Move to Drafts",
        "book_action_draft",
      ) {
        onChangeStatus(BookStatus.DRAFT)
      }
    }
    if (book.status != BookStatus.ARCHIVED && book.status != BookStatus.DELETED) {
      ManagementActionRow(
        Icons.Outlined.Archive,
        "Archive Book",
        "book_action_archive",
      ) {
        onChangeStatus(BookStatus.ARCHIVED)
      }
    }
    if (book.status == BookStatus.DELETED) {
      ManagementActionRow(
        Icons.Outlined.RestoreFromTrash,
        "Restore from Trash",
        "book_action_restore",
      ) {
        onChangeStatus(BookStatus.DRAFT)
      }
      ManagementActionRow(
        Icons.Outlined.DeleteForever,
        "Delete Permanently",
        "book_action_delete_forever",
        onRequestPermanentDelete,
      )
    } else {
      ManagementActionRow(
        Icons.Outlined.DeleteOutline,
        "Move to Recently Deleted",
        "book_action_trash",
      ) {
        onChangeStatus(BookStatus.DELETED)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(top = spacing.xs),
      horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
      InkVaultCard(
        elevated = true,
        onClick = { onMoveOrder(-1) },
        modifier = Modifier.weight(1f).testTag("book_move_up"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(spacing.sm),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Outlined.ArrowUpward, contentDescription = null, tint = colors.goldAccent)
          Text(" Move Earlier", style = MaterialTheme.typography.labelLarge)
        }
      }
      InkVaultCard(
        elevated = true,
        onClick = { onMoveOrder(1) },
        modifier = Modifier.weight(1f).testTag("book_move_down"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(spacing.sm),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Outlined.ArrowDownward, contentDescription = null, tint = colors.goldAccent)
          Text(" Move Later", style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

@Composable
private fun ManagementActionRow(
  icon: ImageVector,
  label: String,
  testTag: String,
  onClick: () -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  InkVaultCard(
    elevated = true,
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.md, vertical = spacing.sm),
      horizontalArrangement = Arrangement.spacedBy(spacing.sm),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(imageVector = icon, contentDescription = label, tint = colors.goldAccent)
      Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
  }
}
