package com.inkvault.personal.feature.templates

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import com.inkvault.personal.core.common.model.RichDocumentCodec
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.result.AppResult
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.components.InkVaultOutlinedButton
import com.inkvault.personal.core.designsystem.components.InkVaultSectionHeader
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@Composable
fun TemplatesStudioScreen(
  viewModel: TemplatesViewModel,
  onBack: () -> Unit,
  onUseTemplate: (BookTemplate) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val templates by viewModel.templates.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  var editingTemplate by remember { mutableStateOf<BookTemplate?>(null) }
  var showCreateDialog by remember { mutableStateOf(false) }
  var exportedJson by remember { mutableStateOf<String?>(null) }
  var showImportDialog by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.md),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(spacing.sm),
    modifier = modifier.fillMaxSize().testTag("templates_studio_screen"),
  ) {
    item {
      Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("templates_back_button")) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              tint = colors.goldAccent,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            InkVaultOutlinedButton(
              text = "Import JSON",
              icon = Icons.Outlined.FileUpload,
              onClick = { showImportDialog = true },
              modifier = Modifier.testTag("import_template_button"),
            )
            InkVaultGoldButton(
              text = "New Template",
              icon = Icons.Outlined.Add,
              onClick = { showCreateDialog = true },
              modifier = Modifier.testTag("new_custom_template_button"),
            )
          }
        }
        InkVaultSectionHeader(
          title = "Book Templates Studio",
          subtitle = "7 built-in literary templates plus custom JSON-exportable presets",
          trailing = { InkVaultBadge(text = "${templates.size} TOTAL") },
        )
      }
    }

    items(templates, key = { it.id }) { template ->
      TemplateItemCard(
        template = template,
        onUse = { onUseTemplate(template) },
        onDuplicate = { viewModel.duplicateAsCustom(template) },
        onExport = { exportedJson = viewModel.exportTemplateJson(template) },
        onEdit = { editingTemplate = template },
        onDelete = { viewModel.deleteCustomTemplate(template.id) },
      )
    }

    item { Spacer(modifier = Modifier.height(spacing.lg)) }
  }

  if (showCreateDialog || editingTemplate != null) {
    TemplateEditorDialog(
      existing = editingTemplate,
      onDismiss = {
        showCreateDialog = false
        editingTemplate = null
      },
      onSave = { name, desc, script, fontId, docJson ->
        viewModel.saveCustomTemplate(
          existingId = editingTemplate?.id,
          name = name,
          description = desc,
          defaultScript = script,
          defaultFontId = fontId,
          initialDocumentJson = docJson,
        )
        showCreateDialog = false
        editingTemplate = null
      },
    )
  }

  exportedJson?.let { jsonPayload ->
    AlertDialog(
      onDismissRequest = { exportedJson = null },
      title = { Text("Exported Template JSON") },
      text = {
        OutlinedTextField(
          value = jsonPayload,
          onValueChange = {},
          readOnly = true,
          minLines = 6,
          maxLines = 12,
          modifier = Modifier.fillMaxWidth().testTag("exported_template_json"),
        )
      },
      confirmButton = {
        TextButton(onClick = { exportedJson = null }) { Text("Close") }
      },
    )
  }

  if (showImportDialog) {
    ImportTemplateJsonDialog(
      onDismiss = { showImportDialog = false },
      onImport = { raw -> viewModel.importTemplateJson(raw) },
    )
  }
}

@Composable
private fun TemplateItemCard(
  template: BookTemplate,
  onUse: () -> Unit,
  onDuplicate: () -> Unit,
  onExport: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  InkVaultCard(elevated = true, modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(spacing.md),
      verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = template.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
          InkVaultBadge(text = if (template.isBuiltIn) "BUILT-IN" else "CUSTOM")
          InkVaultBadge(text = template.defaultScript.name.substringBefore("_"))
        }
      }
      Text(
        text = template.description,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.mutedInk,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        InkVaultGoldButton(
          text = "Use Template",
          onClick = onUse,
          modifier = Modifier.testTag("use_template_${template.id}"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onDuplicate) {
            Icon(
              Icons.Outlined.ContentCopy,
              contentDescription = "Duplicate as custom template",
              tint = colors.goldAccent,
            )
          }
          IconButton(onClick = onExport) {
            Icon(
              Icons.Outlined.Share,
              contentDescription = "Export template JSON",
              tint = colors.mutedInk,
            )
          }
          if (!template.isBuiltIn) {
            IconButton(onClick = onEdit) {
              Icon(
                Icons.Outlined.Edit,
                contentDescription = "Edit custom template",
                tint = colors.goldAccent,
              )
            }
            IconButton(onClick = onDelete) {
              Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Delete custom template",
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateEditorDialog(
  existing: BookTemplate?,
  onDismiss: () -> Unit,
  onSave: (String, String, ScriptDirection, String, String) -> Unit,
) {
  var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
  var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
  var script by remember(existing) { mutableStateOf(existing?.defaultScript ?: ScriptDirection.MIXED) }
  var fontId by remember(existing) { mutableStateOf(existing?.defaultFontId ?: "noto_nastaliq_urdu") }
  var docJson by remember(existing) {
    mutableStateOf(
      existing?.initialDocumentJson ?: """{"type":"doc","content":[{"type":"paragraph"}]}"""
    )
  }
  val spacing = InkVaultThemeTokens.spacing

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "New Custom Template" else "Edit Custom Template") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Template Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("custom_template_name_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("custom_template_desc_input"),
        )
        Text("Default Script", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
          ScriptDirection.entries.forEach { dir ->
            FilterChip(
              selected = script == dir,
              onClick = { script = dir },
              label = { Text(dir.name.replace("_", " ")) },
            )
          }
        }
        Text("Starter Structure", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
          FilterChip(
            selected = false,
            onClick = {
              docJson =
                RichDocumentCodec.encodeToTipTapJson(
                  RichDocument(
                    blocks =
                      listOf(
                        DocumentBlockNode(
                          id = "tpl-h",
                          type = DocumentBlockType.HEADING,
                          headingLevel = 1,
                          text = "غزلِ نو",
                          direction = ParagraphDirection.RTL,
                        ),
                        DocumentBlockNode(
                          id = "tpl-p",
                          type = DocumentBlockType.PARAGRAPH,
                          text = "مطلع یہاں تحریر کریں…",
                          direction = ParagraphDirection.RTL,
                        ),
                      )
                  )
                )
              script = ScriptDirection.URDU_RTL
            },
            label = { Text("Ghazal Couplets") },
            modifier = Modifier.testTag("template_starter_ghazal"),
          )
          FilterChip(
            selected = false,
            onClick = {
              docJson =
                RichDocumentCodec.encodeToTipTapJson(
                  RichDocument(
                    blocks =
                      listOf(
                        DocumentBlockNode(
                          id = "tpl-ph",
                          type = DocumentBlockType.HEADING,
                          headingLevel = 1,
                          text = "Chapter Opening",
                          direction = ParagraphDirection.LTR,
                        ),
                        DocumentBlockNode(
                          id = "tpl-pp",
                          type = DocumentBlockType.PARAGRAPH,
                          text = "Begin your narrative scene here…",
                          direction = ParagraphDirection.LTR,
                        ),
                      )
                  )
                )
              script = ScriptDirection.ENGLISH_LTR
            },
            label = { Text("Prose Chapter") },
            modifier = Modifier.testTag("template_starter_prose"),
          )
          FilterChip(
            selected = false,
            onClick = {
              docJson =
                RichDocumentCodec.encodeToTipTapJson(
                  RichDocument(
                    blocks =
                      listOf(
                        DocumentBlockNode(
                          id = "tpl-qb",
                          type = DocumentBlockType.BLOCKQUOTE,
                          text = "Thought or aphorism…",
                          direction = ParagraphDirection.AUTO,
                        )
                      )
                  )
                )
              script = ScriptDirection.MIXED
            },
            label = { Text("Quote Folio") },
            modifier = Modifier.testTag("template_starter_quote"),
          )
        }
        OutlinedTextField(
          value = docJson,
          onValueChange = { docJson = it },
          label = { Text("Initial Document JSON") },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Save",
        enabled = name.isNotBlank(),
        modifier = Modifier.testTag("save_custom_template_button"),
        onClick = { onSave(name, description, script, fontId, docJson) },
      )
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun ImportTemplateJsonDialog(
  onDismiss: () -> Unit,
  onImport: (String) -> AppResult<BookTemplate>,
) {
  var rawJson by remember { mutableStateOf("") }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  val spacing = InkVaultThemeTokens.spacing

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Import Template JSON") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        OutlinedTextField(
          value = rawJson,
          onValueChange = {
            rawJson = it
            errorMsg = null
          },
          label = { Text("Paste Template JSON") },
          minLines = 4,
          maxLines = 8,
          modifier = Modifier.fillMaxWidth().testTag("import_template_json_input"),
        )
        if (errorMsg != null) {
          Text(
            text = errorMsg.orEmpty(),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    },
    confirmButton = {
      InkVaultGoldButton(
        text = "Import",
        enabled = rawJson.isNotBlank(),
        modifier = Modifier.testTag("confirm_import_template_button"),
        onClick = {
          when (val result = onImport(rawJson)) {
            is AppResult.Success -> onDismiss()
            is AppResult.Error -> errorMsg = result.message
          }
        },
      )
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
