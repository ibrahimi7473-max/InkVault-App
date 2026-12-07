package com.inkvault.personal.feature.templates

import com.inkvault.personal.core.common.model.BookTemplate
import com.inkvault.personal.core.common.model.BookTemplateKind
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.repository.TemplateRepository
import com.inkvault.personal.core.common.result.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TemplatesViewModelTest {

  private val dispatcher = UnconfinedTestDispatcher()

  private class FakeTemplateRepository(initial: List<BookTemplate> = emptyList()) :
    TemplateRepository {
    private val store = MutableStateFlow(initial)

    override fun observeTemplates(): Flow<List<BookTemplate>> = store

    override suspend fun upsertTemplate(template: BookTemplate) {
      store.value = store.value.filterNot { it.id == template.id } + template
    }

    override suspend fun deleteCustomTemplate(templateId: String) {
      store.value = store.value.filterNot { it.id == templateId && !it.isBuiltIn }
    }
  }

  private val builtInPoetry =
    BookTemplate(
      id = "tpl_poetry",
      name = "Poetry Collection",
      kind = BookTemplateKind.POETRY_COLLECTION,
      description = "Structured anthology for Nazms and verses.",
      defaultScript = ScriptDirection.MIXED,
      defaultFontId = "noto_nastaliq_urdu",
      initialDocumentJson = """{"type":"doc","content":[{"type":"paragraph"}]}""",
      isBuiltIn = true,
      createdAtMillis = 100L,
      updatedAtMillis = 100L,
    )

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `save, edit, duplicate, and delete custom templates preserves built-in presets`() = runTest {
    val repo = FakeTemplateRepository(listOf(builtInPoetry))
    val vm = TemplatesViewModel(repo)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.templates.collect {} }

    vm.saveCustomTemplate(
      existingId = null,
      name = "Rubaiyat Notebook",
      description = "Four-line stanza format",
      defaultScript = ScriptDirection.URDU_RTL,
      defaultFontId = "noto_nastaliq_urdu",
      initialDocumentJson = "",
    )

    val created = vm.templates.value.firstOrNull { it.name == "Rubaiyat Notebook" }
    assertTrue(created != null)
    assertFalse(created!!.isBuiltIn)
    assertEquals(BookTemplateKind.CUSTOM, created.kind)

    vm.saveCustomTemplate(
      existingId = created.id,
      name = "Rubaiyat Diwan",
      description = "Updated description",
      defaultScript = ScriptDirection.URDU_RTL,
      defaultFontId = "noto_nastaliq_urdu",
      initialDocumentJson = """{"type":"doc","content":[]}""",
    )
    val edited = vm.templates.value.first { it.id == created.id }
    assertEquals("Rubaiyat Diwan", edited.name)

    vm.duplicateAsCustom(builtInPoetry)
    assertTrue(vm.templates.value.any { it.name == "Poetry Collection (Custom)" && !it.isBuiltIn })

    // Built-in template cannot be deleted; custom template can be deleted
    vm.deleteCustomTemplate(builtInPoetry.id)
    assertTrue(vm.templates.value.any { it.id == builtInPoetry.id })

    vm.deleteCustomTemplate(created.id)
    assertFalse(vm.templates.value.any { it.id == created.id })
  }

  @Test
  fun `export and import template JSON round-trips cleanly and rejects invalid JSON`() = runTest {
    val repo = FakeTemplateRepository(listOf(builtInPoetry))
    val vm = TemplatesViewModel(repo)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.templates.collect {} }

    val exported = vm.exportTemplateJson(builtInPoetry)
    val success = vm.importTemplateJson(exported)
    assertTrue(success is AppResult.Success)
    val imported = (success as AppResult.Success).data
    assertFalse(imported.isBuiltIn)
    assertEquals(BookTemplateKind.CUSTOM, imported.kind)
    assertTrue(vm.templates.value.any { it.id == imported.id })

    val invalid = vm.importTemplateJson("{not valid json")
    assertTrue(invalid is AppResult.Error)

    val blankNameJson = exported.replace("Poetry Collection", "   ")
    val blankResult = vm.importTemplateJson(blankNameJson)
    assertTrue(blankResult is AppResult.Error)
  }
}
