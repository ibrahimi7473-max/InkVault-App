package com.inkvault.personal.core.designsystem.cover

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkvault.personal.core.common.model.CoverBackgroundKind
import com.inkvault.personal.core.common.model.CoverDocument
import com.inkvault.personal.core.common.model.CoverLayer
import com.inkvault.personal.core.common.model.CoverLayerKind
import com.inkvault.personal.core.common.model.CoverOrnamentKind
import com.inkvault.personal.core.common.model.CoverSurface
import com.inkvault.personal.core.common.model.CoverTextAlignment
import com.inkvault.personal.core.common.model.NormalizedCropRect
import com.inkvault.personal.core.designsystem.theme.InterFontFamily
import com.inkvault.personal.core.designsystem.theme.NotoNaskhArabicFontFamily
import com.inkvault.personal.core.designsystem.theme.NotoNastaliqUrduFontFamily
import com.inkvault.personal.core.designsystem.theme.PlayfairDisplayFontFamily
import java.io.File
import kotlin.math.roundToInt

fun coverFontFamilyForId(fontId: String): FontFamily =
  when (fontId) {
    "noto_nastaliq_urdu" -> NotoNastaliqUrduFontFamily
    "noto_naskh_arabic" -> NotoNaskhArabicFontFamily
    "inter" -> InterFontFamily
    else -> PlayfairDisplayFontFamily
  }

fun parseCoverHexColor(hex: String, fallback: Color = Color(0xFF14151A)): Color {
  return runCatching {
    val clean = hex.trim().removePrefix("#")
    val parsed =
      when (clean.length) {
        6 -> (0xFF000000L or clean.toLong(16))
        8 -> clean.toLong(16)
        else -> return fallback
      }
    Color(parsed)
  }.getOrDefault(fallback)
}

@Composable
fun CoverCanvasPreview(
  document: CoverDocument,
  surface: CoverSurface = CoverSurface.FRONT,
  selectedLayerId: String? = null,
  interactive: Boolean = false,
  onSelectLayer: (String?) -> Unit = {},
  onDragLayer: (layerId: String, deltaXFraction: Float, deltaYFraction: Float) -> Unit = { _, _, _ ->
  },
  modifier: Modifier = Modifier,
) {
  when (surface) {
    CoverSurface.FRONT ->
      FrontCoverCanvas(
        document = document,
        selectedLayerId = selectedLayerId,
        interactive = interactive,
        onSelectLayer = onSelectLayer,
        onDragLayer = onDragLayer,
        modifier = modifier,
      )
    CoverSurface.SPINE -> SpineCoverCanvas(document = document, modifier = modifier)
    CoverSurface.BACK -> BackCoverCanvas(document = document, modifier = modifier)
  }
}

@Composable
private fun FrontCoverCanvas(
  document: CoverDocument,
  selectedLayerId: String?,
  interactive: Boolean,
  onSelectLayer: (String?) -> Unit,
  onDragLayer: (String, Float, Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val bg = document.background
  val primaryColor = parseCoverHexColor(bg.primaryHex, Color(0xFF14151A))
  val secondaryColor = parseCoverHexColor(bg.secondaryHex, Color(0xFF282012))
  val bgBitmap = rememberCroppedCoverBitmap(bg.imagePath, bg.imageCrop)

  BoxWithConstraints(
    modifier =
      modifier
        .aspectRatio(document.surfaceAspectRatio.coerceIn(0.55f, 0.9f))
        .clip(RoundedCornerShape(8.dp))
        .background(
          brush =
            when (bg.kind) {
              CoverBackgroundKind.SOLID,
              CoverBackgroundKind.IMAGE -> Brush.linearGradient(listOf(primaryColor, primaryColor))
              CoverBackgroundKind.GRADIENT_LINEAR ->
                Brush.linearGradient(listOf(primaryColor, secondaryColor))
              CoverBackgroundKind.GRADIENT_RADIAL ->
                Brush.radialGradient(listOf(secondaryColor, primaryColor))
            }
        )
        .let { base ->
          if (interactive) {
            base.pointerInput(Unit) { detectTapGestures { onSelectLayer(null) } }
          } else {
            base
          }
        }
  ) {
    if (bg.kind == CoverBackgroundKind.IMAGE && bgBitmap != null) {
      Image(
        bitmap = bgBitmap,
        contentDescription = "Cover background image",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      if (bg.overlayScrimAlpha > 0f) {
        Box(
          modifier =
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = bg.overlayScrimAlpha.coerceIn(0f, 0.85f)))
        )
      }
    }

    val canvasWidthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)
    val canvasHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
    val scaleFactor = (maxWidth.value / 300f).coerceIn(0.32f, 2.5f)

    document.layers
      .filter { it.isVisible }
      .forEach { layer ->
        val layerWidthPx = (layer.widthFraction.coerceIn(0.08f, 1f) * canvasWidthPx)
        val layerHeightPx = (layer.heightFraction.coerceIn(0.04f, 1f) * canvasHeightPx)
        val centerX = layer.xFraction.coerceIn(0f, 1f) * canvasWidthPx
        val centerY = layer.yFraction.coerceIn(0f, 1f) * canvasHeightPx
        val topLeftX = (centerX - layerWidthPx / 2f).roundToInt()
        val topLeftY = (centerY - layerHeightPx / 2f).roundToInt()
        val isSelected = interactive && selectedLayerId == layer.id

        val layerModifier =
          Modifier.offset { IntOffset(topLeftX, topLeftY) }
            .size(
              width = with(LocalDensity.current) { layerWidthPx.toDp() },
              height = with(LocalDensity.current) { layerHeightPx.toDp() },
            )
            .rotate(layer.rotationDegrees)
            .alpha(layer.opacity.coerceIn(0.05f, 1f))
            .let { mod ->
              if (interactive) {
                mod
                  .pointerInput(layer.id, layer.isLocked) {
                    detectTapGestures { onSelectLayer(layer.id) }
                  }
                  .let { dragMod ->
                    if (!layer.isLocked) {
                      dragMod.pointerInput(layer.id, canvasWidthPx, canvasHeightPx) {
                        detectDragGestures { change, dragAmount ->
                          change.consume()
                          onSelectLayer(layer.id)
                          onDragLayer(
                            layer.id,
                            dragAmount.x / canvasWidthPx,
                            dragAmount.y / canvasHeightPx,
                          )
                        }
                      }
                    } else {
                      dragMod
                    }
                  }
              } else {
                mod
              }
            }
            .let { mod ->
              if (isSelected) {
                mod.border(1.5.dp, Color(0xFFE3C888), RoundedCornerShape(4.dp))
              } else {
                mod
              }
            }

        Box(modifier = layerModifier, contentAlignment = Alignment.Center) {
          when (layer.kind) {
            CoverLayerKind.ORNAMENT -> OrnamentLayerGraphic(layer = layer, scaleFactor = scaleFactor)
            CoverLayerKind.IMAGE -> {
              val layerBmp = rememberCroppedCoverBitmap(layer.imagePath, layer.cropRect)
              if (layerBmp != null) {
                Image(
                  bitmap = layerBmp,
                  contentDescription = layer.name,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)),
                )
              }
            }
            CoverLayerKind.TEXT -> {
              val fontFamily = coverFontFamilyForId(layer.fontId)
              val isNastaliq = layer.fontId == "noto_nastaliq_urdu"
              val scaledSp = (layer.fontSizeSp * scaleFactor).coerceAtLeast(6f)
              val textAlign =
                when (layer.alignment) {
                  CoverTextAlignment.START -> TextAlign.Start
                  CoverTextAlignment.CENTER -> TextAlign.Center
                  CoverTextAlignment.END -> TextAlign.End
                }
              Text(
                text = layer.text,
                style =
                  TextStyle(
                    fontFamily = fontFamily,
                    fontSize = scaledSp.sp,
                    lineHeight = (scaledSp * if (isNastaliq) 1.75f else 1.28f).sp,
                    fontWeight = if (layer.isBold) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (layer.isItalic) FontStyle.Italic else FontStyle.Normal,
                    letterSpacing = (layer.letterSpacingSp * scaleFactor).sp,
                    color = parseCoverHexColor(layer.colorHex, Color(0xFFF2EFE9)),
                    textAlign = textAlign,
                    textDirection = TextDirection.ContentOrLtr,
                  ),
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = (4 * scaleFactor).dp),
              )
            }
          }
        }
      }
  }
}

@Composable
private fun OrnamentLayerGraphic(layer: CoverLayer, scaleFactor: Float) {
  val accent = parseCoverHexColor(layer.accentHex, Color(0xFFC8A252))
  Canvas(modifier = Modifier.fillMaxSize()) {
    val strokePx = (layer.strokeWidthDp * density * scaleFactor).coerceAtLeast(1.5f)
    when (layer.ornamentKind) {
      CoverOrnamentKind.GOLD_DOUBLE_BORDER -> {
        drawRect(color = accent, style = Stroke(width = strokePx))
        val inset = strokePx * 3.5f
        if (size.width > inset * 2 && size.height > inset * 2) {
          drawRect(
            color = accent.copy(alpha = 0.65f),
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            style = Stroke(width = strokePx * 0.6f),
          )
        }
      }
      CoverOrnamentKind.CORNER_FILIGREE -> {
        val len = (minOf(size.width, size.height) * 0.16f).coerceAtLeast(12f)
        // Top-left
        drawLine(accent, Offset(0f, 0f), Offset(len, 0f), strokeWidth = strokePx)
        drawLine(accent, Offset(0f, 0f), Offset(0f, len), strokeWidth = strokePx)
        // Top-right
        drawLine(accent, Offset(size.width, 0f), Offset(size.width - len, 0f), strokeWidth = strokePx)
        drawLine(accent, Offset(size.width, 0f), Offset(size.width, len), strokeWidth = strokePx)
        // Bottom-left
        drawLine(accent, Offset(0f, size.height), Offset(len, size.height), strokeWidth = strokePx)
        drawLine(accent, Offset(0f, size.height), Offset(0f, size.height - len), strokeWidth = strokePx)
        // Bottom-right
        drawLine(
          accent,
          Offset(size.width, size.height),
          Offset(size.width - len, size.height),
          strokeWidth = strokePx,
        )
        drawLine(
          accent,
          Offset(size.width, size.height),
          Offset(size.width, size.height - len),
          strokeWidth = strokePx,
        )
      }
      CoverOrnamentKind.GOLD_DIVIDER -> {
        val cy = size.height / 2f
        val cx = size.width / 2f
        val r = (minOf(size.height * 0.35f, 8f * scaleFactor)).coerceAtLeast(3f)
        drawLine(accent.copy(alpha = 0.85f), Offset(0f, cy), Offset(cx - r * 2f, cy), strokePx)
        drawLine(
          accent.copy(alpha = 0.85f),
          Offset(cx + r * 2f, cy),
          Offset(size.width, cy),
          strokePx,
        )
        val diamond =
          Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r, cy)
            close()
          }
        drawPath(diamond, color = accent)
      }
      CoverOrnamentKind.CRESCENT_MEDALLION -> {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = minOf(size.width, size.height) * 0.24f
        drawCircle(accent.copy(alpha = 0.45f), radius = radius * 1.4f, center = Offset(cx, cy), style = Stroke(strokePx * 0.7f))
        drawCircle(accent, radius = radius, center = Offset(cx, cy), style = Stroke(strokePx))
        drawCircle(accent.copy(alpha = 0.8f), radius = radius * 0.35f, center = Offset(cx + radius * 0.25f, cy))
      }
      CoverOrnamentKind.DIAMOND_CREST -> {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rx = size.width * 0.42f
        val ry = size.height * 0.42f
        val path =
          Path().apply {
            moveTo(cx, cy - ry)
            lineTo(cx + rx, cy)
            lineTo(cx, cy + ry)
            lineTo(cx - rx, cy)
            close()
          }
        drawPath(path, color = accent, style = Stroke(width = strokePx))
        drawRect(color = accent.copy(alpha = 0.45f), style = Stroke(width = strokePx * 0.6f))
      }
    }
  }
}

@Composable
private fun SpineCoverCanvas(document: CoverDocument, modifier: Modifier = Modifier) {
  val spine = document.spine
  val bgColor = parseCoverHexColor(spine.backgroundHex, Color(0xFF14151A))
  val textColor = parseCoverHexColor(spine.textHex, Color(0xFFC8A252))
  val fontFamily = coverFontFamilyForId(spine.fontId)

  Box(
    modifier = modifier.aspectRatio(document.surfaceAspectRatio.coerceIn(0.55f, 0.9f)),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.width(72.dp)
          .fillMaxHeight()
          .clip(RoundedCornerShape(6.dp))
          .background(bgColor)
          .border(1.dp, textColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
          .padding(vertical = 18.dp, horizontal = 8.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        HorizontalDivider(color = textColor, thickness = 1.dp)
        Text(
          text = spine.titleText.ifBlank { "Untitled" },
          style =
            TextStyle(
              fontFamily = fontFamily,
              fontSize = 15.sp,
              fontWeight = FontWeight.SemiBold,
              color = textColor,
              textAlign = TextAlign.Center,
            ),
          modifier = Modifier.rotate(-90f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (spine.authorText.isNotBlank()) {
            Text(
              text = spine.authorText,
              style = MaterialTheme.typography.labelSmall.copy(color = textColor.copy(alpha = 0.85f)),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          HorizontalDivider(color = textColor, thickness = 1.dp)
        }
      }
    }
  }
}

@Composable
private fun BackCoverCanvas(document: CoverDocument, modifier: Modifier = Modifier) {
  val back = document.back
  val bgColor = parseCoverHexColor(back.backgroundHex, Color(0xFF111217))
  val textColor = parseCoverHexColor(back.textHex, Color(0xFFEAE4D7))
  val accentColor = parseCoverHexColor(back.accentHex, Color(0xFFC8A252))
  val fontFamily = coverFontFamilyForId(back.fontId)

  Box(
    modifier =
      modifier
        .aspectRatio(document.surfaceAspectRatio.coerceIn(0.55f, 0.9f))
        .clip(RoundedCornerShape(8.dp))
        .background(bgColor)
        .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
        .padding(24.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.SpaceBetween,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      HorizontalDivider(color = accentColor.copy(alpha = 0.6f), thickness = 1.dp)
      Text(
        text = back.blurbText.ifBlank { "Back cover synopsis" },
        style =
          TextStyle(
            fontFamily = fontFamily,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            color = textColor,
            textAlign = TextAlign.Center,
            textDirection = TextDirection.ContentOrLtr,
          ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
      )
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = accentColor.copy(alpha = 0.6f), thickness = 1.dp)
        Text(
          text = back.footerText,
          style = MaterialTheme.typography.labelSmall.copy(color = accentColor),
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
fun rememberCroppedCoverBitmap(
  imagePath: String?,
  cropRect: NormalizedCropRect,
): ImageBitmap? {
  val crypto = com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto.current
  return remember(imagePath, cropRect, crypto) {
    if (imagePath.isNullOrBlank()) return@remember null
    val file = File(imagePath)
    if (!file.exists()) return@remember null
    runCatching {
      val decoded =
        com.inkvault.personal.core.designsystem.theme.decodeVaultBitmap(file, crypto)
          ?: return@runCatching null
      val rect = cropRect.normalized()
      val x = (rect.left * decoded.width).roundToInt().coerceIn(0, decoded.width - 1)
      val y = (rect.top * decoded.height).roundToInt().coerceIn(0, decoded.height - 1)
      val w = ((rect.right - rect.left) * decoded.width).roundToInt().coerceIn(1, decoded.width - x)
      val h = ((rect.bottom - rect.top) * decoded.height).roundToInt().coerceIn(1, decoded.height - y)
      val cropped =
        if (x == 0 && y == 0 && w == decoded.width && h == decoded.height) {
          decoded
        } else {
          Bitmap.createBitmap(decoded, x, y, w, h).also { decoded.recycle() }
        }
      cropped.asImageBitmap()
    }.getOrNull()
  }
}
