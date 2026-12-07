package com.inkvault.personal.core.designsystem.pagination

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.TextAlignment
import com.inkvault.personal.core.common.pagination.HeuristicTextLayoutMeasurer
import com.inkvault.personal.core.common.pagination.MeasuredLineBreak
import com.inkvault.personal.core.common.pagination.TextLayoutMeasurer
import com.inkvault.personal.core.common.pagination.TextMeasureSpec
import com.inkvault.personal.core.common.ports.VaultFileCryptoPort
import com.inkvault.personal.core.designsystem.R
import com.inkvault.personal.core.designsystem.theme.decodeVaultBitmap
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hardware-independent Android [StaticLayout] + Minikin/HarfBuzz text measurer that uses
 * bundled TTF fonts (Noto Nastaliq Urdu, Noto Naskh Arabic, Playfair Display, Inter)
 * for accurate line wrapping, RTL/BiDi handling, and ascender/descender spacing.
 */
class AndroidStaticLayoutTextMeasurer(
  private val context: Context,
  private val vaultFileCrypto: VaultFileCryptoPort? = null,
) : TextLayoutMeasurer {

  private val typefaceCache = ConcurrentHashMap<String, Typeface>()
  private val imageAspectCache = ConcurrentHashMap<String, Float>()
  private val fallback = HeuristicTextLayoutMeasurer()

  override fun measureText(spec: TextMeasureSpec): MeasuredLineBreak {
    val text = spec.text
    if (text.isEmpty()) {
      return fallback.measureText(spec)
    }

    val widthPx = max(40, spec.widthPt.roundToInt())
    val baseTypeface = resolveTypeface(spec.fontId)
    val styleBits =
      when {
        spec.isBold && spec.isItalic -> Typeface.BOLD_ITALIC
        spec.isBold -> Typeface.BOLD
        spec.isItalic -> Typeface.ITALIC
        else -> Typeface.NORMAL
      }

    val paint =
      TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        textSize = spec.fontSizeSp
        typeface = Typeface.create(baseTypeface, styleBits)
      }

    val textDir =
      when (spec.direction) {
        ParagraphDirection.RTL -> TextDirectionHeuristics.RTL
        ParagraphDirection.LTR -> TextDirectionHeuristics.LTR
        ParagraphDirection.AUTO -> TextDirectionHeuristics.FIRSTSTRONG_LTR
      }

    val layoutAlign =
      when (spec.alignment) {
        TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
        TextAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
        TextAlignment.START,
        TextAlignment.JUSTIFY -> Layout.Alignment.ALIGN_NORMAL
      }

    val builder =
      StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
        .setAlignment(layoutAlign)
        .setTextDirection(textDir)
        .setLineSpacing(0f, spec.lineSpacingMultiplier)
        .setIncludePad(true)
        .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)

    if (spec.alignment == TextAlignment.JUSTIFY) {
      builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
    }

    val layout = builder.build()
    val lineCount = layout.lineCount.coerceAtLeast(1)
    val ends = IntArray(lineCount)
    val bottoms = FloatArray(lineCount)
    for (i in 0 until lineCount) {
      ends[i] = layout.getLineEnd(i).coerceIn(0, text.length)
      bottoms[i] = layout.getLineBottom(i).toFloat().coerceAtLeast((i + 1) * spec.fontSizeSp)
    }
    return MeasuredLineBreak(
      lineEndOffsets = ends,
      cumulativeLineBottomsPt = bottoms,
      totalHeightPt = bottoms.last(),
    )
  }

  override fun measureImageSizePt(
    imagePath: String?,
    maxWidthPt: Float,
    maxHeightPt: Float,
  ): Pair<Float, Float> {
    if (imagePath.isNullOrBlank()) {
      return fallback.measureImageSizePt(null, maxWidthPt, maxHeightPt)
    }
    val aspect =
      imageAspectCache.getOrPut(imagePath) {
        val file = File(imagePath)
        if (!file.exists()) {
          0.65f
        } else {
          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          decodeVaultBitmap(file, vaultFileCrypto, bounds)
          if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            (bounds.outHeight.toFloat() / bounds.outWidth.toFloat()).coerceIn(0.25f, 2.2f)
          } else {
            0.65f
          }
        }
      }

    val w = max(72f, maxWidthPt * 0.9f)
    var h = w * aspect
    if (h > maxHeightPt) {
      h = maxHeightPt
      val scaledW = (h / aspect).coerceIn(72f, maxWidthPt)
      return scaledW to h
    }
    return w to h.coerceAtLeast(64f)
  }

  private fun resolveTypeface(fontId: String): Typeface =
    typefaceCache.getOrPut(fontId) {
      val resId =
        when (fontId) {
          "noto_nastaliq_urdu" -> R.font.noto_nastaliq_urdu
          "noto_naskh_arabic" -> R.font.noto_naskh_arabic
          "inter" -> R.font.inter
          else -> R.font.playfair_display
        }
      ResourcesCompat.getFont(context, resId) ?: Typeface.SERIF
    }
}
