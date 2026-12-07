package com.inkvault.personal.feature.cover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inkvault.personal.core.common.model.Book
import com.inkvault.personal.core.common.model.CoverBackSpec
import com.inkvault.personal.core.common.model.CoverBackgroundKind
import com.inkvault.personal.core.common.model.CoverDesign
import com.inkvault.personal.core.common.model.CoverDocument
import com.inkvault.personal.core.common.model.CoverDocumentCodec
import com.inkvault.personal.core.common.model.CoverLayer
import com.inkvault.personal.core.common.model.CoverLayerKind
import com.inkvault.personal.core.common.model.CoverOrnamentKind
import com.inkvault.personal.core.common.model.CoverSpineSpec
import com.inkvault.personal.core.common.model.CoverSurface
import com.inkvault.personal.core.common.model.CoverTextAlignment
import com.inkvault.personal.core.common.model.CoverTextRole
import com.inkvault.personal.core.common.model.NormalizedCropRect
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.common.ports.CoverMediaPort
import com.inkvault.personal.core.common.repository.BookRepository
import com.inkvault.personal.core.common.repository.CoverDesignRepository
import com.inkvault.personal.core.common.result.AppResult
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CoverEditorTool {
  TEMPLATES,
  BACKGROUND,
  LAYERS,
  TYPOGRAPHY,
  ORNAMENTS,
  SPINE_BACK,
}

data class CoverDesignerUiState(
  val book: Book? = null,
  val activeCoverId: String = "",
  val coverName: String = "Cover Design",
  val surface: CoverSurface = CoverSurface.FRONT,
  val activeTool: CoverEditorTool = CoverEditorTool.TEMPLATES,
  val document: CoverDocument = CoverDocumentCodec.createStarterDocument(),
  val selectedLayerId: String? = null,
  val coverTemplates: List<CoverDesign> = emptyList(),
  val savedCovers: List<CoverDesign> = emptyList(),
  val isSaving: Boolean = false,
  val statusMessage: String? = null,
) {
  val selectedLayer: CoverLayer?
    get() = document.layers.firstOrNull { it.id == selectedLayerId }
}

class CoverDesignerViewModel(
  private val bookRepository: BookRepository,
  private val coverDesignRepository: CoverDesignRepository,
  private val coverMediaPort: CoverMediaPort,
) : ViewModel() {

  private data class DraftState(
    val book: Book? = null,
    val activeCoverId: String = UUID.randomUUID().toString(),
    val coverName: String = "Custom Cover",
    val surface: CoverSurface = CoverSurface.FRONT,
    val activeTool: CoverEditorTool = CoverEditorTool.TEMPLATES,
    val document: CoverDocument = CoverDocumentCodec.createStarterDocument(),
    val selectedLayerId: String? = "layer_title",
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
  )

  private val draftState = MutableStateFlow(DraftState())

  val uiState: StateFlow<CoverDesignerUiState> =
    combine(
        draftState,
        coverDesignRepository.observeCoverTemplates(),
        coverDesignRepository.observeCovers(),
      ) { draft, templates, savedCovers ->
        CoverDesignerUiState(
          book = draft.book,
          activeCoverId = draft.activeCoverId,
          coverName = draft.coverName,
          surface = draft.surface,
          activeTool = draft.activeTool,
          document = draft.document,
          selectedLayerId = draft.selectedLayerId,
          coverTemplates = templates,
          savedCovers = savedCovers,
          isSaving = draft.isSaving,
          statusMessage = draft.statusMessage,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CoverDesignerUiState(),
      )

  fun loadForBook(bookId: String, coverDesignId: String?) {
    viewModelScope.launch {
      val book = bookRepository.observeBookById(bookId).first()
      val resolvedCoverId = coverDesignId ?: book?.coverDesignId
      val existingCover = resolvedCoverId?.let { coverDesignRepository.getCoverById(it) }

      if (existingCover != null) {
        val decoded = CoverDocumentCodec.decodeOrDefault(existingCover.layersJson)
        draftState.update {
          it.copy(
            book = book,
            activeCoverId = existingCover.id,
            coverName = existingCover.name,
            document = decoded,
            selectedLayerId = decoded.layers.lastOrNull { l -> l.kind == CoverLayerKind.TEXT }?.id,
            statusMessage = null,
          )
        }
      } else {
        val starter =
          CoverDocumentCodec.createStarterDocument(
            title = book?.title.orEmpty().ifBlank { "Untitled Manuscript" },
            subtitle = book?.subtitle.orEmpty(),
            author = book?.author.orEmpty(),
            primaryScript = book?.primaryScript ?: ScriptDirection.MIXED,
          )
        draftState.update {
          it.copy(
            book = book,
            activeCoverId = UUID.randomUUID().toString(),
            coverName = "${book?.title.orEmpty().ifBlank { "Book" }} Cover",
            document = starter,
            selectedLayerId = "layer_title",
            statusMessage = null,
          )
        }
      }
    }
  }

  fun clearStatusMessage() {
    draftState.update { it.copy(statusMessage = null) }
  }

  fun setCoverName(name: String) {
    draftState.update { it.copy(coverName = name) }
  }

  fun selectSurface(surface: CoverSurface) {
    draftState.update { it.copy(surface = surface) }
  }

  fun selectTool(tool: CoverEditorTool) {
    draftState.update { it.copy(activeTool = tool) }
  }

  fun selectLayer(layerId: String?) {
    draftState.update { it.copy(selectedLayerId = layerId) }
  }

  fun applyTemplate(template: CoverDesign, keepCurrentText: Boolean = true) {
    val templateDoc = CoverDocumentCodec.decodeOrDefault(template.layersJson)
    draftState.update { current ->
      val currentDoc = current.document
      val mergedLayers =
        if (!keepCurrentText) {
          templateDoc.layers
        } else {
          val oldTitle =
            currentDoc.layers.firstOrNull { it.textRole == CoverTextRole.TITLE }?.text
              ?: current.book?.title.orEmpty()
          val oldSubtitle =
            currentDoc.layers.firstOrNull { it.textRole == CoverTextRole.SUBTITLE }?.text
              ?: current.book?.subtitle.orEmpty()
          val oldAuthor =
            currentDoc.layers.firstOrNull { it.textRole == CoverTextRole.AUTHOR }?.text
              ?: current.book?.author.orEmpty()
          templateDoc.layers.map { layer ->
            when (layer.textRole) {
              CoverTextRole.TITLE -> if (oldTitle.isNotBlank()) layer.copy(text = oldTitle) else layer
              CoverTextRole.SUBTITLE ->
                layer.copy(text = oldSubtitle, isVisible = oldSubtitle.isNotBlank())
              CoverTextRole.AUTHOR ->
                layer.copy(text = oldAuthor, isVisible = oldAuthor.isNotBlank())
              CoverTextRole.CUSTOM -> layer
            }
          }
        }
      current.copy(
        document = templateDoc.copy(layers = mergedLayers),
        selectedLayerId = mergedLayers.firstOrNull { it.textRole == CoverTextRole.TITLE }?.id,
        statusMessage = "Applied ${template.name}",
      )
    }
  }

  fun loadExistingCover(cover: CoverDesign) {
    val decoded = CoverDocumentCodec.decodeOrDefault(cover.layersJson)
    draftState.update {
      it.copy(
        activeCoverId = cover.id,
        coverName = cover.name,
        document = decoded,
        selectedLayerId = decoded.layers.firstOrNull { l -> l.kind == CoverLayerKind.TEXT }?.id,
        statusMessage = "Loaded ${cover.name}",
      )
    }
  }

  fun updateBackgroundKind(kind: CoverBackgroundKind) {
    draftState.update {
      it.copy(document = it.document.copy(background = it.document.background.copy(kind = kind)))
    }
  }

  fun updateBackgroundColors(primaryHex: String, secondaryHex: String) {
    draftState.update {
      it.copy(
        document =
          it.document.copy(
            background =
              it.document.background.copy(primaryHex = primaryHex, secondaryHex = secondaryHex)
          )
      )
    }
  }

  fun updateBackgroundScrim(alpha: Float) {
    draftState.update {
      it.copy(
        document =
          it.document.copy(
            background =
              it.document.background.copy(overlayScrimAlpha = alpha.coerceIn(0f, 0.85f))
          )
      )
    }
  }

  fun updateBackgroundCrop(cropRect: NormalizedCropRect) {
    draftState.update {
      it.copy(
        document =
          it.document.copy(
            background = it.document.background.copy(imageCrop = cropRect.normalized())
          )
      )
    }
  }

  fun importBackgroundImage(uriString: String) {
    viewModelScope.launch {
      val name = "bg_${draftState.value.activeCoverId}_${System.currentTimeMillis()}"
      when (val res = coverMediaPort.importPickedImage(uriString, name)) {
        is AppResult.Success -> {
          draftState.update {
            it.copy(
              document =
                it.document.copy(
                  background =
                    it.document.background.copy(
                      kind = CoverBackgroundKind.IMAGE,
                      imagePath = res.data,
                      imageCrop = NormalizedCropRect(),
                    )
                ),
              statusMessage = "Background image added",
            )
          }
        }
        is AppResult.Error -> {
          draftState.update { it.copy(statusMessage = res.message) }
        }
      }
    }
  }

  fun importImageLayer(uriString: String) {
    viewModelScope.launch {
      val layerId = "img_${UUID.randomUUID()}"
      when (val res = coverMediaPort.importPickedImage(uriString, layerId)) {
        is AppResult.Success -> {
          val layer =
            CoverLayer(
              id = layerId,
              name = "Image Layer",
              kind = CoverLayerKind.IMAGE,
              xFraction = 0.5f,
              yFraction = 0.28f,
              widthFraction = 0.48f,
              heightFraction = 0.26f,
              imagePath = res.data,
              cropRect = NormalizedCropRect(),
            )
          draftState.update {
            it.copy(
              document = it.document.copy(layers = it.document.layers + layer),
              selectedLayerId = layerId,
              statusMessage = "Image layer added",
            )
          }
        }
        is AppResult.Error -> {
          draftState.update { it.copy(statusMessage = res.message) }
        }
      }
    }
  }

  fun addTextLayer(label: String = "Custom Text", initialText: String = "New Verse") {
    val id = "text_${UUID.randomUUID()}"
    val layer =
      CoverLayer(
        id = id,
        name = label,
        kind = CoverLayerKind.TEXT,
        textRole = CoverTextRole.CUSTOM,
        xFraction = 0.5f,
        yFraction = 0.52f,
        widthFraction = 0.78f,
        heightFraction = 0.14f,
        text = initialText,
        fontId = "playfair_display",
        fontSizeSp = 18f,
        colorHex = "#E3C888",
      )
    draftState.update {
      it.copy(
        document = it.document.copy(layers = it.document.layers + layer),
        selectedLayerId = id,
      )
    }
  }

  fun addOrnamentLayer(kind: CoverOrnamentKind, accentHex: String = "#C8A252") {
    val id = "orn_${UUID.randomUUID()}"
    val isBorder = kind == CoverOrnamentKind.GOLD_DOUBLE_BORDER || kind == CoverOrnamentKind.CORNER_FILIGREE
    val layer =
      CoverLayer(
        id = id,
        name = kind.name.replace("_", " "),
        kind = CoverLayerKind.ORNAMENT,
        xFraction = 0.5f,
        yFraction = if (kind == CoverOrnamentKind.GOLD_DIVIDER) 0.56f else 0.5f,
        widthFraction = if (isBorder) 0.90f else 0.44f,
        heightFraction =
          when (kind) {
            CoverOrnamentKind.GOLD_DOUBLE_BORDER,
            CoverOrnamentKind.CORNER_FILIGREE -> 0.92f
            CoverOrnamentKind.GOLD_DIVIDER -> 0.05f
            else -> 0.24f
          },
        ornamentKind = kind,
        accentHex = accentHex,
      )
    draftState.update {
      it.copy(
        document = it.document.copy(layers = it.document.layers + layer),
        selectedLayerId = id,
      )
    }
  }

  fun updateSelectedLayer(transform: (CoverLayer) -> CoverLayer) {
    val targetId = draftState.value.selectedLayerId ?: return
    updateLayerById(targetId, transform)
  }

  fun updateLayerById(layerId: String, transform: (CoverLayer) -> CoverLayer) {
    draftState.update { current ->
      val updated =
        current.document.layers.map { layer ->
          if (layer.id == layerId) transform(layer) else layer
        }
      current.copy(document = current.document.copy(layers = updated))
    }
  }

  fun moveLayer(layerId: String, deltaXFraction: Float, deltaYFraction: Float) {
    updateLayerById(layerId) { layer ->
      if (layer.isLocked) layer
      else {
        layer.copy(
          xFraction = (layer.xFraction + deltaXFraction).coerceIn(0.05f, 0.95f),
          yFraction = (layer.yFraction + deltaYFraction).coerceIn(0.05f, 0.95f),
        )
      }
    }
  }

  fun alignSelectedLayer(horizontal: CoverTextAlignment? = null, verticalFraction: Float? = null) {
    updateSelectedLayer { layer ->
      if (layer.isLocked) layer
      else {
        val newX =
          when (horizontal) {
            CoverTextAlignment.START -> 0.44f
            CoverTextAlignment.CENTER -> 0.50f
            CoverTextAlignment.END -> 0.56f
            null -> layer.xFraction
          }
        layer.copy(
          xFraction = if (horizontal == CoverTextAlignment.CENTER) 0.5f else newX,
          yFraction = verticalFraction ?: layer.yFraction,
          alignment = horizontal ?: layer.alignment,
        )
      }
    }
  }

  fun toggleLayerVisibility(layerId: String) {
    updateLayerById(layerId) { it.copy(isVisible = !it.isVisible) }
  }

  fun toggleLayerLock(layerId: String) {
    updateLayerById(layerId) { it.copy(isLocked = !it.isLocked) }
  }

  fun moveLayerZOrder(layerId: String, delta: Int) {
    draftState.update { current ->
      val list = current.document.layers.toMutableList()
      val idx = list.indexOfFirst { it.id == layerId }
      if (idx == -1) return@update current
      val target = (idx + delta).coerceIn(0, list.lastIndex)
      if (target == idx) return@update current
      val moved = list.removeAt(idx)
      list.add(target, moved)
      current.copy(document = current.document.copy(layers = list))
    }
  }

  fun deleteLayer(layerId: String) {
    draftState.update { current ->
      val remaining = current.document.layers.filterNot { it.id == layerId }
      current.copy(
        document = current.document.copy(layers = remaining),
        selectedLayerId =
          if (current.selectedLayerId == layerId) remaining.lastOrNull()?.id
          else current.selectedLayerId,
      )
    }
  }

  fun updateSpine(transform: (CoverSpineSpec) -> CoverSpineSpec) {
    draftState.update {
      it.copy(document = it.document.copy(spine = transform(it.document.spine)))
    }
  }

  fun updateBackCover(transform: (CoverBackSpec) -> CoverBackSpec) {
    draftState.update {
      it.copy(document = it.document.copy(back = transform(it.document.back)))
    }
  }

  fun saveAndApplyToBook(renderThumbnailPng: (CoverDocument) -> ByteArray?) {
    val current = draftState.value
    val name = current.coverName.trim().ifEmpty { "Book Cover" }
    draftState.update { it.copy(isSaving = true) }

    viewModelScope.launch {
      val thumbPath =
        renderThumbnailPng(current.document)?.let { bytes ->
          when (val saved = coverMediaPort.saveRenderedCoverPng("thumb_${current.activeCoverId}.png", bytes)) {
            is AppResult.Success -> saved.data
            is AppResult.Error -> null
          }
        }
      val now = System.currentTimeMillis()
      val cover =
        CoverDesign(
          id = current.activeCoverId,
          name = name,
          backgroundHex = current.document.background.primaryHex,
          accentHex =
            current.document.layers.firstOrNull { it.kind == CoverLayerKind.ORNAMENT }?.accentHex
              ?: "#C8A252",
          isTemplate = false,
          isBuiltIn = false,
          layersJson = CoverDocumentCodec.encode(current.document),
          thumbnailPath = thumbPath,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      coverDesignRepository.upsertCover(cover)
      current.book?.let { bookRepository.assignCoverDesign(it.id, cover.id) }
      draftState.update {
        it.copy(
          isSaving = false,
          statusMessage = "Cover saved & applied to book",
        )
      }
    }
  }

  fun saveAsCustomTemplate(templateName: String, renderThumbnailPng: (CoverDocument) -> ByteArray?) {
    val cleanName = templateName.trim()
    if (cleanName.isEmpty()) return
    val current = draftState.value
    viewModelScope.launch {
      val templateId = "cover_custom_tpl_${UUID.randomUUID()}"
      val thumbPath =
        renderThumbnailPng(current.document)?.let { bytes ->
          when (val saved = coverMediaPort.saveRenderedCoverPng("thumb_$templateId.png", bytes)) {
            is AppResult.Success -> saved.data
            is AppResult.Error -> null
          }
        }
      val now = System.currentTimeMillis()
      coverDesignRepository.upsertCover(
        CoverDesign(
          id = templateId,
          name = cleanName,
          backgroundHex = current.document.background.primaryHex,
          accentHex = "#C8A252",
          isTemplate = true,
          isBuiltIn = false,
          layersJson = CoverDocumentCodec.encode(current.document),
          thumbnailPath = thumbPath,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
      draftState.update { it.copy(statusMessage = "Saved template \"$cleanName\"") }
    }
  }

  fun duplicateCurrentCover(newName: String? = null) {
    val current = draftState.value
    val copyId = UUID.randomUUID().toString()
    val copyTitle = newName?.trim()?.takeIf { it.isNotEmpty() } ?: "${current.coverName} (Copy)"
    val now = System.currentTimeMillis()
    viewModelScope.launch {
      val duplicated =
        CoverDesign(
          id = copyId,
          name = copyTitle,
          backgroundHex = current.document.background.primaryHex,
          accentHex = "#C8A252",
          isTemplate = false,
          isBuiltIn = false,
          layersJson = CoverDocumentCodec.encode(current.document),
          thumbnailPath = null,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      coverDesignRepository.upsertCover(duplicated)
      draftState.update {
        it.copy(
          activeCoverId = copyId,
          coverName = copyTitle,
          statusMessage = "Duplicated as \"$copyTitle\"",
        )
      }
    }
  }

  fun deleteSavedCover(coverId: String) {
    viewModelScope.launch {
      coverDesignRepository.deleteCover(coverId)
      draftState.update { it.copy(statusMessage = "Cover removed") }
    }
  }

  companion object {
    fun factory(
      bookRepository: BookRepository,
      coverDesignRepository: CoverDesignRepository,
      coverMediaPort: CoverMediaPort,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return CoverDesignerViewModel(
            bookRepository = bookRepository,
            coverDesignRepository = coverDesignRepository,
            coverMediaPort = coverMediaPort,
          )
            as T
        }
      }
  }
}
