package com.inkvault.personal.core.common.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class CoverSurface {
  FRONT,
  SPINE,
  BACK,
}

@Serializable
enum class CoverBackgroundKind {
  SOLID,
  GRADIENT_LINEAR,
  GRADIENT_RADIAL,
  IMAGE,
}

@Serializable
enum class CoverLayerKind {
  TEXT,
  IMAGE,
  ORNAMENT,
}

@Serializable
enum class CoverTextRole {
  TITLE,
  SUBTITLE,
  AUTHOR,
  CUSTOM,
}

@Serializable
enum class CoverTextAlignment {
  START,
  CENTER,
  END,
}

@Serializable
enum class CoverOrnamentKind {
  GOLD_DOUBLE_BORDER,
  CORNER_FILIGREE,
  GOLD_DIVIDER,
  CRESCENT_MEDALLION,
  DIAMOND_CREST,
}

@Serializable
data class NormalizedCropRect(
  val left: Float = 0f,
  val top: Float = 0f,
  val right: Float = 1f,
  val bottom: Float = 1f,
) {
  fun normalized(): NormalizedCropRect {
    val l = left.coerceIn(0f, 0.9f)
    val t = top.coerceIn(0f, 0.9f)
    val r = right.coerceIn(l + 0.08f, 1f)
    val b = bottom.coerceIn(t + 0.08f, 1f)
    return NormalizedCropRect(l, t, r, b)
  }
}

@Serializable
data class CoverBackgroundSpec(
  val kind: CoverBackgroundKind = CoverBackgroundKind.GRADIENT_LINEAR,
  val primaryHex: String = "#14151A",
  val secondaryHex: String = "#2A2115",
  val imagePath: String? = null,
  val imageCrop: NormalizedCropRect = NormalizedCropRect(),
  val overlayScrimAlpha: Float = 0.35f,
)

@Serializable
data class CoverLayer(
  val id: String,
  val name: String,
  val kind: CoverLayerKind,
  val textRole: CoverTextRole = CoverTextRole.CUSTOM,
  val isVisible: Boolean = true,
  val isLocked: Boolean = false,
  val xFraction: Float = 0.5f,
  val yFraction: Float = 0.5f,
  val widthFraction: Float = 0.82f,
  val heightFraction: Float = 0.16f,
  val rotationDegrees: Float = 0f,
  val opacity: Float = 1f,
  val text: String = "",
  val fontId: String = "playfair_display",
  val fontSizeSp: Float = 26f,
  val colorHex: String = "#F2EFE9",
  val alignment: CoverTextAlignment = CoverTextAlignment.CENTER,
  val isBold: Boolean = true,
  val isItalic: Boolean = false,
  val letterSpacingSp: Float = 0.4f,
  val ornamentKind: CoverOrnamentKind = CoverOrnamentKind.GOLD_DOUBLE_BORDER,
  val accentHex: String = "#C8A252",
  val strokeWidthDp: Float = 2f,
  val imagePath: String? = null,
  val cropRect: NormalizedCropRect = NormalizedCropRect(),
)

@Serializable
data class CoverSpineSpec(
  val titleText: String = "",
  val authorText: String = "",
  val backgroundHex: String = "#14151A",
  val textHex: String = "#C8A252",
  val widthMm: Int = 18,
  val fontId: String = "playfair_display",
)

@Serializable
data class CoverBackSpec(
  val blurbText: String = "",
  val footerText: String = "InkVault Personal Edition",
  val backgroundHex: String = "#111217",
  val textHex: String = "#EAE4D7",
  val accentHex: String = "#C8A252",
  val fontId: String = "inter",
)

@Serializable
data class CoverDocument(
  val surfaceAspectRatio: Float = 0.7f,
  val background: CoverBackgroundSpec = CoverBackgroundSpec(),
  val layers: List<CoverLayer> = emptyList(),
  val spine: CoverSpineSpec = CoverSpineSpec(),
  val back: CoverBackSpec = CoverBackSpec(),
)

object CoverDocumentCodec {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun encode(document: CoverDocument): String = json.encodeToString(document)

  fun decodeOrDefault(rawJson: String): CoverDocument =
    runCatching { json.decodeFromString<CoverDocument>(rawJson) }.getOrElse {
      createStarterDocument()
    }

  fun createStarterDocument(
    title: String = "Untitled Manuscript",
    subtitle: String = "",
    author: String = "",
    primaryScript: ScriptDirection = ScriptDirection.MIXED,
    primaryHex: String = "#14151A",
    secondaryHex: String = "#2A2115",
    accentHex: String = "#C8A252",
    textHex: String = "#F2EFE9",
    ornamentKind: CoverOrnamentKind = CoverOrnamentKind.GOLD_DOUBLE_BORDER,
  ): CoverDocument {
    val titleFont =
      when (primaryScript) {
        ScriptDirection.URDU_RTL -> "noto_nastaliq_urdu"
        else -> "playfair_display"
      }
    val subFont =
      when (primaryScript) {
        ScriptDirection.URDU_RTL -> "noto_naskh_arabic"
        else -> "inter"
      }
    val layers = buildList {
      add(
        CoverLayer(
          id = "layer_border",
          name = "Luxury Frame",
          kind = CoverLayerKind.ORNAMENT,
          xFraction = 0.5f,
          yFraction = 0.5f,
          widthFraction = 0.9f,
          heightFraction = 0.92f,
          ornamentKind = ornamentKind,
          accentHex = accentHex,
          strokeWidthDp = 2f,
        )
      )
      add(
        CoverLayer(
          id = "layer_divider",
          name = "Gold Divider",
          kind = CoverLayerKind.ORNAMENT,
          xFraction = 0.5f,
          yFraction = 0.58f,
          widthFraction = 0.45f,
          heightFraction = 0.05f,
          ornamentKind = CoverOrnamentKind.GOLD_DIVIDER,
          accentHex = accentHex,
          strokeWidthDp = 1.6f,
        )
      )
      add(
        CoverLayer(
          id = "layer_title",
          name = "Title",
          kind = CoverLayerKind.TEXT,
          textRole = CoverTextRole.TITLE,
          xFraction = 0.5f,
          yFraction = 0.40f,
          widthFraction = 0.80f,
          heightFraction = 0.22f,
          text = title,
          fontId = titleFont,
          fontSizeSp = if (primaryScript == ScriptDirection.URDU_RTL) 30f else 28f,
          colorHex = textHex,
          alignment = CoverTextAlignment.CENTER,
          isBold = true,
        )
      )
      add(
        CoverLayer(
          id = "layer_subtitle",
          name = "Subtitle",
          kind = CoverLayerKind.TEXT,
          textRole = CoverTextRole.SUBTITLE,
          isVisible = subtitle.isNotBlank(),
          xFraction = 0.5f,
          yFraction = 0.65f,
          widthFraction = 0.76f,
          heightFraction = 0.12f,
          text = subtitle,
          fontId = subFont,
          fontSizeSp = 15f,
          colorHex = accentHex,
          alignment = CoverTextAlignment.CENTER,
          isBold = false,
          isItalic = true,
        )
      )
      add(
        CoverLayer(
          id = "layer_author",
          name = "Author",
          kind = CoverLayerKind.TEXT,
          textRole = CoverTextRole.AUTHOR,
          isVisible = author.isNotBlank(),
          xFraction = 0.5f,
          yFraction = 0.84f,
          widthFraction = 0.72f,
          heightFraction = 0.08f,
          text = author,
          fontId = subFont,
          fontSizeSp = 14f,
          colorHex = textHex,
          alignment = CoverTextAlignment.CENTER,
          isBold = false,
          letterSpacingSp = 1.2f,
        )
      )
    }

    return CoverDocument(
      background =
        CoverBackgroundSpec(
          kind = CoverBackgroundKind.GRADIENT_LINEAR,
          primaryHex = primaryHex,
          secondaryHex = secondaryHex,
        ),
      layers = layers,
      spine =
        CoverSpineSpec(
          titleText = title,
          authorText = author,
          backgroundHex = primaryHex,
          textHex = accentHex,
          fontId = titleFont,
        ),
      back =
        CoverBackSpec(
          blurbText = subtitle.ifBlank { "Private edition archived in InkVault." },
          backgroundHex = primaryHex,
          textHex = textHex,
          accentHex = accentHex,
          fontId = subFont,
        ),
    )
  }
}
