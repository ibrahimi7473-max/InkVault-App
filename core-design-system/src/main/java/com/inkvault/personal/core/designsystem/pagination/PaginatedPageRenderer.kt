package com.inkvault.personal.core.designsystem.pagination

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.TextAlignment
import com.inkvault.personal.core.common.pagination.PaginatedBlockSlice
import com.inkvault.personal.core.common.pagination.PaginatedPage
import com.inkvault.personal.core.common.pagination.PaginationConfig
import com.inkvault.personal.core.designsystem.cover.coverFontFamilyForId
import com.inkvault.personal.core.designsystem.cover.parseCoverHexColor
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import java.io.File

@Composable
fun PaginatedPageCard(
  page: PaginatedPage,
  totalPages: Int,
  config: PaginationConfig,
  bookTitle: String,
  modifier: Modifier = Modifier,
  paperColor: Color = MaterialTheme.colorScheme.surface,
  inkColor: Color = MaterialTheme.colorScheme.onSurface,
  accentColor: Color = InkVaultThemeTokens.colors.goldAccent,
  mutedColor: Color = InkVaultThemeTokens.colors.mutedInk,
) {
  val aspectRatio =
    (config.effectivePageWidthPt / config.effectivePageHeightPt).coerceIn(0.45f, 1.4f)

  BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
    val fittedWidth =
      if (constraints.hasBoundedHeight) {
        minOf(maxWidth, maxHeight * aspectRatio)
      } else {
        maxWidth
      }
    val fittedHeight = fittedWidth / aspectRatio

    Surface(
      color = paperColor,
      shape = MaterialTheme.shapes.medium,
      tonalElevation = 2.dp,
      shadowElevation = 4.dp,
      modifier =
        Modifier.width(fittedWidth)
          .height(fittedHeight)
          .border(0.75.dp, InkVaultThemeTokens.colors.hairlineDivider, MaterialTheme.shapes.medium)
          .testTag("paginated_page_card_${page.pageIndex}"),
    ) {
      val scaleFactor = (fittedWidth.value / config.effectivePageWidthPt).coerceAtLeast(0.18f)
      val topPad = (config.margins.topPt * scaleFactor).coerceIn(4f, 48f).dp
      val bottomPad = (config.margins.bottomPt * scaleFactor).coerceIn(4f, 48f).dp
      val startPad = (config.margins.startPt * scaleFactor).coerceIn(6f, 48f).dp
      val endPad = (config.margins.endPt * scaleFactor).coerceIn(6f, 48f).dp
      val metaFontSp = (11f * scaleFactor).coerceIn(7.5f, 12f).sp

      Column(
        modifier =
          Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad, start = startPad, end = endPad)
      ) {
        if (config.showRunningHeader) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = (4f * scaleFactor).coerceIn(2f, 6f).dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = bookTitle,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = metaFontSp),
              color = mutedColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = page.chapterTitle,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = metaFontSp),
              color = accentColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          HorizontalDivider(thickness = 0.5.dp, color = accentColor.copy(alpha = 0.35f))
          Spacer(modifier = Modifier.height((4f * scaleFactor).coerceIn(2f, 6f).dp))
        }

        Column(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy((6f * scaleFactor).coerceIn(2f, 14f).dp),
        ) {
          page.slices.forEach { slice ->
            PaginatedSliceItem(
              slice = slice,
              scaleFactor = scaleFactor,
              inkColor = inkColor,
              accentColor = accentColor,
              mutedColor = mutedColor,
            )
          }
        }

        if (config.showPageNumbers) {
          Spacer(modifier = Modifier.height((3f * scaleFactor).coerceIn(1f, 4f).dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
          ) {
            Text(
              text = "${page.pageNumber} / $totalPages",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = metaFontSp),
              color = mutedColor,
              modifier = Modifier.testTag("paginated_page_number_${page.pageIndex}"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PaginatedSliceItem(
  slice: PaginatedBlockSlice,
  scaleFactor: Float,
  inkColor: Color,
  accentColor: Color,
  mutedColor: Color,
) {
  if (slice.blockType == DocumentBlockType.IMAGE) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      val bitmap = rememberBoundedPageBitmap(slice.imagePath)
      val renderedH = (slice.imageHeightPt * scaleFactor).coerceIn(48f, 240f).dp
      if (bitmap != null) {
        Image(
          bitmap = bitmap,
          contentDescription = slice.imageCaption.ifBlank { "Manuscript illustration" },
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxWidth().height(renderedH).clip(MaterialTheme.shapes.small),
        )
      } else {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(renderedH)
              .background(mutedColor.copy(alpha = 0.12f), MaterialTheme.shapes.small),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = slice.imagePath?.substringAfterLast('/') ?: "Figure",
            style = MaterialTheme.typography.labelSmall,
            color = mutedColor,
          )
        }
      }
      if (slice.imageCaption.isNotBlank()) {
        Text(
          text = slice.imageCaption,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontStyle = FontStyle.Italic,
              fontFamily = coverFontFamilyForId(slice.fontId),
            ),
          color = mutedColor,
          textAlign = TextAlign.Center,
        )
      }
    }
    return
  }

  val scaledSp = (slice.fontSizeSp * scaleFactor).coerceIn(8f, 34f)
  val textDir =
    when (slice.direction) {
      ParagraphDirection.RTL -> TextDirection.Rtl
      ParagraphDirection.LTR -> TextDirection.Ltr
      ParagraphDirection.AUTO -> TextDirection.Content
    }
  val textAlign =
    when (slice.alignment) {
      TextAlignment.CENTER -> TextAlign.Center
      TextAlignment.END -> TextAlign.End
      TextAlignment.JUSTIFY -> TextAlign.Justify
      TextAlignment.START -> TextAlign.Start
    }
  val color =
    when {
      !slice.formatting.textColorHex.isNullOrBlank() ->
        parseCoverHexColor(slice.formatting.textColorHex!!, inkColor)
      !slice.formatting.linkUrl.isNullOrBlank() -> accentColor
      slice.blockType == DocumentBlockType.HEADING && slice.headingLevel <= 2 -> accentColor
      else -> inkColor
    }
  val textDecoration =
    if (slice.formatting.underline || !slice.formatting.linkUrl.isNullOrBlank())
      TextDecoration.Underline
    else TextDecoration.None
  val highlightBg =
    slice.formatting.highlightHex?.let { parseCoverHexColor(it, Color.Transparent) }
      ?: if (slice.blockType == DocumentBlockType.BLOCKQUOTE) accentColor.copy(alpha = 0.1f)
      else Color.Transparent

  val style =
    TextStyle(
      fontFamily = coverFontFamilyForId(slice.fontId),
      fontSize = scaledSp.sp,
      lineHeight = (scaledSp * slice.lineSpacingMultiplier).sp,
      fontWeight =
        if (slice.formatting.bold || slice.blockType == DocumentBlockType.HEADING) FontWeight.Bold
        else FontWeight.Normal,
      fontStyle =
        if (slice.formatting.italic || slice.blockType == DocumentBlockType.BLOCKQUOTE)
          FontStyle.Italic
        else FontStyle.Normal,
      color = color,
      textDecoration = textDecoration,
      textAlign = textAlign,
      textDirection = textDir,
    )

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(highlightBg, MaterialTheme.shapes.extraSmall)
        .padding(horizontal = if (highlightBg != Color.Transparent) 4.dp else 0.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.Top,
  ) {
    if (slice.blockType == DocumentBlockType.BLOCKQUOTE) {
      Box(modifier = Modifier.width(2.dp).height(18.dp).background(accentColor))
    } else if (slice.blockType == DocumentBlockType.BULLET_LIST_ITEM && !slice.isContinuation) {
      Text(text = "•", style = style.copy(color = accentColor))
    } else if (slice.blockType == DocumentBlockType.ORDERED_LIST_ITEM && !slice.isContinuation) {
      Text(text = "${slice.orderedNumber}.", style = style.copy(color = accentColor))
    }
    Text(text = slice.text, style = style, modifier = Modifier.weight(1f))
  }
}

@Composable
private fun rememberBoundedPageBitmap(path: String?): ImageBitmap? {
  val crypto = com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto.current
  return remember(path, crypto) {
    if (path.isNullOrBlank()) return@remember null
    val file = File(path)
    if (!file.exists()) return@remember null
    runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      com.inkvault.personal.core.designsystem.theme.decodeVaultBitmap(file, crypto, bounds)
      var sample = 1
      while (bounds.outWidth / sample > 800 || bounds.outHeight / sample > 800) {
        sample *= 2
      }
      val opts = BitmapFactory.Options().apply { inSampleSize = sample }
      com.inkvault.personal.core.designsystem.theme.decodeVaultBitmap(file, crypto, opts)?.asImageBitmap()
    }.getOrNull()
  }
}
