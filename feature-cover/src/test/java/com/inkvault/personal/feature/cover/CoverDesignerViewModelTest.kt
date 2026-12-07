package com.inkvault.personal.feature.cover

import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.BookStatus
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.CoverLayerKind
import com.inkvault.personal.core.common.model.CoverOrnamentKind
import com.inkvault.personal.core.common.model.CoverTextRole
import com.inkvault.personal.core.common.model.NormalizedCropRect
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.ports.CoverMediaPort
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CoverDesignRepository
import com.inkvault.personal.core.common.result.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoverDesignerViewModelTest {

  private val dispatcher = UnconfinedTestDispatcher()

  private lateinit var booksFlow: MutableStateFlow<List<Book>>
  private lateinit var coversFlow: MutableStateFlow<List<CoverDesign>>
  private lateinit var bookRepo: BookRepository
  private lateinit var coverRepo: CoverDesignRepository
  private lateinit var mediaPort: CoverMediaPort
  private lateinit var viewModel: CoverDesignerViewModel

  @Before
  fun setup() {
    Dispatchers.setMain(dispatcher)
    val now = 1_700_000_000_000L
    booksFlow =
      MutableStateFlow(
        listOf(
          Book(
            id = "book-1",
            title = "دیوانِ غالب",
            subtitle = "منتخب غزلیات",
            author = "مرزا اسد اللہ خان",
            primaryScript = ScriptDirection.URDU_RTL,
            createdAtMillis = now,
            updatedAtMillis = now,
          )
        )
      )
    val starterTemplateDoc =
      CoverDocumentCodec.createStarterDocument(
        title = "Obsidian Sample",
        subtitle = "Subtitle",
        author = "Author",
        primaryScript = ScriptDirection.MIXED,
      )
    coversFlow =
      MutableStateFlow(
        listOf(
          CoverDesign(
            id = "cover_tpl_obsidian_gold",
            name = "Obsidian & Gold",
            backgroundHex = "#121318",
            accentHex = "#C8A252",
            isTemplate = true,
            isBuiltIn = true,
            layersJson = CoverDocumentCodec.encode(starterTemplateDoc),
            createdAtMillis = now,
            updatedAtMillis = now,
          )
        )
      )

    bookRepo =
      object : BookRepository {
        override fun observeBooks(includeDeleted: Boolean): Flow<List<Book>> = booksFlow

        override fun observeBookById(bookId: String): Flow<Book?> =
          booksFlow.map { list -> list.firstOrNull { it.id == bookId } }

        override suspend fun upsertBook(book: Book) {
          booksFlow.value = booksFlow.value.filterNot { it.id == book.id } + book
        }

        override suspend fun updateStatus(
          bookId: String,
          status: BookStatus,
          deletedAtMillis: Long?,
        ) = Unit

        override suspend fun updateSortOrders(orderedIds: List<String>) = Unit

        override suspend fun duplicateBook(
          bookId: String,
          newBookId: String,
          copyTitleSuffix: String,
        ) = Unit

        override suspend fun assignCoverDesign(bookId: String, coverDesignId: String?) {
          booksFlow.value =
            booksFlow.value.map {
              if (it.id == bookId) it.copy(coverDesignId = coverDesignId) else it
            }
        }

        override suspend fun updatePageCountEstimate(bookId: String, pageCountEstimate: Int) = Unit

        override suspend fun deleteBookPermanently(bookId: String) = Unit
      }

    coverRepo =
      object : CoverDesignRepository {
        override fun observeCovers(): Flow<List<CoverDesign>> =
          coversFlow.map { list -> list.filterNot { it.isTemplate } }

        override fun observeCoverTemplates(): Flow<List<CoverDesign>> =
          coversFlow.map { list -> list.filter { it.isTemplate } }

        override fun observeCoverById(coverId: String): Flow<CoverDesign?> =
          coversFlow.map { list -> list.firstOrNull { it.id == coverId } }

        override suspend fun getCoverById(coverId: String): CoverDesign? =
          coversFlow.value.firstOrNull { it.id == coverId }

        override suspend fun upsertCover(cover: CoverDesign) {
          coversFlow.value = coversFlow.value.filterNot { it.id == cover.id } + cover
        }

        override suspend fun duplicateCover(
          sourceId: String,
          newId: String,
          copyName: String,
          asTemplate: Boolean,
        ): CoverDesign? {
          val src = coversFlow.value.firstOrNull { it.id == sourceId } ?: return null
          val copy =
            src.copy(id = newId, name = copyName, isTemplate = asTemplate, isBuiltIn = false)
          coversFlow.value = coversFlow.value + copy
          return copy
        }

        override suspend fun deleteCover(coverId: String) {
          coversFlow.value = coversFlow.value.filterNot { it.id == coverId && !it.isBuiltIn }
        }
      }

    mediaPort =
      object : CoverMediaPort {
        override suspend fun importPickedImage(
          uriString: String,
          targetName: String,
        ): AppResult<String> = AppResult.Success("/private/covers/$targetName.jpg")

        override suspend fun saveRenderedCoverPng(
          fileName: String,
          pngBytes: ByteArray,
        ): AppResult<String> = AppResult.Success("/private/covers/$fileName")

        override suspend fun deletePrivateCoverFile(filePath: String) = Unit
      }

    viewModel = CoverDesignerViewModel(bookRepo, coverRepo, mediaPort)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `loadForBook seeds Urdu book metadata and preserves text when applying template`() = runTest {
    val collector = backgroundScope.launch { viewModel.uiState.collect {} }
    viewModel.loadForBook(bookId = "book-1", coverDesignId = null)
    advanceUntilIdle()

    val initialState = viewModel.uiState.value
    assertEquals("دیوانِ غالب", initialState.book?.title)
    val titleLayer = initialState.document.layers.first { it.textRole == CoverTextRole.TITLE }
    assertEquals("دیوانِ غالب", titleLayer.text)

    val tpl = initialState.coverTemplates.first()
    viewModel.applyTemplate(tpl, keepCurrentText = true)
    advanceUntilIdle()

    val appliedTitle =
      viewModel.uiState.value.document.layers.first { it.textRole == CoverTextRole.TITLE }
    assertEquals("دیوانِ غالب", appliedTitle.text)
    collector.cancel()
  }

  @Test
  fun `layer editing image crop spine back and save apply work deterministically`() = runTest {
    val collector = backgroundScope.launch { viewModel.uiState.collect {} }
    viewModel.loadForBook(bookId = "book-1", coverDesignId = null)
    advanceUntilIdle()

    // Import background & crop
    viewModel.importBackgroundImage("content://picker/photo.jpg")
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.document.background.imagePath?.endsWith(".jpg") == true)
    viewModel.updateBackgroundCrop(NormalizedCropRect(0.2f, 0.1f, 0.8f, 0.9f))
    assertEquals(0.2f, viewModel.uiState.value.document.background.imageCrop.left, 0.001f)

    // Add text & ornament, lock/move/visibility/delete
    viewModel.addTextLayer("Dedication", "For My Readers")
    val customTextId = viewModel.uiState.value.selectedLayerId!!
    viewModel.moveLayer(customTextId, 0.1f, -0.05f)
    val movedLayer = viewModel.uiState.value.document.layers.first { it.id == customTextId }
    assertEquals(0.6f, movedLayer.xFraction, 0.001f)

    viewModel.toggleLayerLock(customTextId)
    viewModel.moveLayer(customTextId, 0.2f, 0.2f)
    val lockedLayer = viewModel.uiState.value.document.layers.first { it.id == customTextId }
    assertEquals(0.6f, lockedLayer.xFraction, 0.001f)

    viewModel.toggleLayerVisibility(customTextId)
    assertFalse(viewModel.uiState.value.document.layers.first { it.id == customTextId }.isVisible)

    viewModel.addOrnamentLayer(CoverOrnamentKind.CRESCENT_MEDALLION)
    val ornId = viewModel.uiState.value.selectedLayerId!!
    assertTrue(viewModel.uiState.value.document.layers.any { it.id == ornId })
    viewModel.moveLayerZOrder(ornId, -1)
    viewModel.deleteLayer(customTextId)
    assertFalse(viewModel.uiState.value.document.layers.any { it.id == customTextId })

    // Spine & back updates
    viewModel.updateSpine { it.copy(titleText = "Diwan Spine") }
    viewModel.updateBackCover { it.copy(blurbText = "Edition Synopsis") }
    assertEquals("Diwan Spine", viewModel.uiState.value.document.spine.titleText)
    assertEquals("Edition Synopsis", viewModel.uiState.value.document.back.blurbText)

    // Save & Apply
    viewModel.saveAndApplyToBook { byteArrayOf(1, 2, 3, 4) }
    advanceUntilIdle()
    val updatedBook = bookRepo.observeBookById("book-1").first()
    assertNotNull(updatedBook?.coverDesignId)
    val savedCover = coverRepo.getCoverById(updatedBook!!.coverDesignId!!)
    assertNotNull(savedCover)
    assertTrue(savedCover?.thumbnailPath?.endsWith(".png") == true)

    // Save as custom template & duplicate
    viewModel.saveAsCustomTemplate("Emerald Signature") { byteArrayOf(5, 6, 7) }
    advanceUntilIdle()
    assertTrue(
      coverRepo.observeCoverTemplates().first().any { it.name == "Emerald Signature" && !it.isBuiltIn }
    )

    val beforeId = viewModel.uiState.value.activeCoverId
    viewModel.duplicateCurrentCover("Cloned Edition")
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.activeCoverId != beforeId)
    assertEquals("Cloned Edition", viewModel.uiState.value.coverName)

    collector.cancel()
  }
}
