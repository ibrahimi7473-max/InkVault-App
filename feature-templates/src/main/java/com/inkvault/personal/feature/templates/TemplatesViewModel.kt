package com.inkvault.personal.feature.templates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.BookTemplateKind
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.repository.TemplateRepository
import com.inkvault.personal.core.common.result.AppResult
import java.util.UUID
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class TemplatesViewModel(
  private val templateRepository: TemplateRepository,
) : ViewModel() {

  private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
  }

  val templates: StateFlow<List<BookTemplate>> =
    templateRepository.observeTemplates().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  fun saveCustomTemplate(
    existingId: String?,
    name: String,
    description: String,
    defaultScript: ScriptDirection,
    defaultFontId: String,
    initialDocumentJson: String,
  ) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    val now = System.currentTimeMillis()
    val docJson =
      initialDocumentJson.trim().ifEmpty { """{"type":"doc","content":[{"type":"paragraph"}]}""" }

    viewModelScope.launch {
      val existing = existingId?.let { id -> templates.value.firstOrNull { it.id == id } }
      val template =
        BookTemplate(
          id = existing?.id ?: "custom_${UUID.randomUUID()}",
          name = cleanName,
          kind = BookTemplateKind.CUSTOM,
          description = description.trim(),
          defaultScript = defaultScript,
          defaultFontId = defaultFontId,
          initialDocumentJson = docJson,
          isBuiltIn = false,
          createdAtMillis = existing?.createdAtMillis ?: now,
          updatedAtMillis = now,
        )
      templateRepository.upsertTemplate(template)
    }
  }

  fun duplicateAsCustom(source: BookTemplate) {
    val now = System.currentTimeMillis()
    viewModelScope.launch {
      templateRepository.upsertTemplate(
        source.copy(
          id = "custom_${UUID.randomUUID()}",
          name = "${source.name} (Custom)",
          kind = BookTemplateKind.CUSTOM,
          isBuiltIn = false,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
    }
  }

  fun deleteCustomTemplate(templateId: String) {
    viewModelScope.launch { templateRepository.deleteCustomTemplate(templateId) }
  }

  fun exportTemplateJson(template: BookTemplate): String = json.encodeToString(template)

  fun importTemplateJson(rawJson: String): AppResult<BookTemplate> {
    return try {
      val parsed = json.decodeFromString<BookTemplate>(rawJson.trim())
      if (parsed.name.isBlank()) {
        return AppResult.Error("Template name cannot be blank.")
      }
      val now = System.currentTimeMillis()
      val imported =
        parsed.copy(
          id = "custom_${UUID.randomUUID()}",
          kind = BookTemplateKind.CUSTOM,
          isBuiltIn = false,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      viewModelScope.launch { templateRepository.upsertTemplate(imported) }
      AppResult.Success(imported)
    } catch (e: Exception) {
      AppResult.Error(e.message ?: "Invalid template JSON format.", e)
    }
  }

  companion object {
    fun factory(templateRepository: TemplateRepository): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return TemplatesViewModel(templateRepository) as T
        }
      }
  }
}
