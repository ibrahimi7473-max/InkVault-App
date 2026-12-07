package com.inkvault.personal.core.designsystem.cover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.inkvault.personal.core.common.model.CoverBackgroundKind
import com.inkvault.personal.core.common.model.CoverDocument
import com.inkvault.personal.core.common.model.CoverLayer
import com.inkvault.personal.core.common.model.CoverLayerKind
import com.inkvault.personal.core.common.model.CoverOrnamentKind
import com.inkvault.personal.core.common.model.CoverTextAlignment
import com.inkvault.personal.core.common.model.NormalizedCropRect
import com.inkvault.personal.core.common.ports.VaultFileCryptoPort
import com.inkvault.personal.core.designsystem.R
import com.inkvault.personal.core.designsystem.theme.decodeVaultBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

object CoverBitmapRenderer {

  fun renderFrontCoverBitmap(
    context: Context,
    document: CoverDocument,
    widthPx: Int = 600,
    heightPx: Int = 857,
    vaultFileCrypto: VaultFileCryptoPort? = null,
  ): Bitmap {
    val safeWidth = widthPx.coerceAtLeast(100)
    val safeHeight = heightPx.coerceAtLeast(140)
    val bitmap = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    drawBackground(canvas, document, safeWidth, safeHeight, vaultFileCrypto)

    val scale = safeWidth / 300f
    document.layers
      .filter { it.isVisible }
      .forEach { layer ->
        val boxW = layer.widthFraction.coerceIn(0.08f, 1f) * safeWidth
        val boxH = layer.heightFraction.coerceIn(0.04f, 1f) * safeHeight
        val cx = layer.xFraction.coerceIn(0f, 1f) * safeWidth
        val cy = layer.yFraction.coerceIn(0f, 1f) * safeHeight
        val left = cx - boxW / 2f
        val top = cy - boxH / 2f

        canvas.save()
        if (layer.rotationDegrees != 0f) {
          canvas.rotate(layer.rotationDegrees, cx, cy)
        }
        when (layer.kind) {
          CoverLayerKind.ORNAMENT ->
            drawOrnament(canvas, layer, left, top, boxW, boxH, scale)
          CoverLayerKind.IMAGE ->
            drawCroppedImageLayer(canvas, layer, left, top, boxW, boxH, vaultFileCrypto)
          CoverLayerKind.TEXT ->
            drawTextLayer(context, canvas, layer, left, top, boxW, boxH, scale)
        }
        canvas.restore()
      }

    return bitmap
  }

  fun encodePng(bitmap: Bitmap): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
  }

  private fun drawBackground(
    canvas: Canvas,
    document: CoverDocument,
    widthPx: Int,
    heightPx: Int,
    vaultFileCrypto: VaultFileCryptoPort?,
  ) {
    val bg = document.background
    val primary = parseAndroidColor(bg.primaryHex, 0xFF14151A.toInt())
    val secondary = parseAndroidColor(bg.secondaryHex, 0xFF282012.toInt())

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    when (bg.kind) {
      CoverBackgroundKind.SOLID,
      CoverBackgroundKind.IMAGE -> paint.color = primary
      CoverBackgroundKind.GRADIENT_LINEAR -> {
        paint.shader =
          LinearGradient(
            0f,
            0f,
            widthPx.toFloat(),
            heightPx.toFloat(),
            primary,
            secondary,
            Shader.TileMode.CLAMP,
          )
      }
      CoverBackgroundKind.GRADIENT_RADIAL -> {
        paint.shader =
          RadialGradient(
            widthPx / 2f,
            heightPx / 2f,
            maxOf(widthPx, heightPx) * 0.7f,
            secondary,
            primary,
            Shader.TileMode.CLAMP,
          )
      }
    }
    canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)

    if (bg.kind == CoverBackgroundKind.IMAGE && !bg.imagePath.isNullOrBlank()) {
      drawBitmapCropped(
        canvas = canvas,
        imagePath = bg.imagePath!!,
        cropRect = bg.imageCrop,
        destRect = RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()),
        alphaInt = 255,
        vaultFileCrypto = vaultFileCrypto,
      )
      val scrimAlpha = (bg.overlayScrimAlpha.coerceIn(0f, 0.85f) * 255).roundToInt()
      if (scrimAlpha > 0) {
        val scrimPaint = Paint().apply { color = Color.argb(scrimAlpha, 0, 0, 0) }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), scrimPaint)
      }
    }
  }

  private fun drawCroppedImageLayer(
    canvas: Canvas,
    layer: CoverLayer,
    left: Float,
    top: Float,
    boxW: Float,
    boxH: Float,
    vaultFileCrypto: VaultFileCryptoPort?,
  ) {
    val path = layer.imagePath ?: return
    val alphaInt = (layer.opacity.coerceIn(0.05f, 1f) * 255).roundToInt()
    drawBitmapCropped(
      canvas = canvas,
      imagePath = path,
      cropRect = layer.cropRect,
      destRect = RectF(left, top, left + boxW, top + boxH),
      alphaInt = alphaInt,
      vaultFileCrypto = vaultFileCrypto,
    )
  }

  private fun drawBitmapCropped(
    canvas: Canvas,
    imagePath: String,
    cropRect: NormalizedCropRect,
    destRect: RectF,
    alphaInt: Int,
    vaultFileCrypto: VaultFileCryptoPort?,
  ) {
    val file = File(imagePath)
    if (!file.exists()) return
    val bmp = decodeVaultBitmap(file, vaultFileCrypto) ?: return
    try {
      val norm = cropRect.normalized()
      val srcLeft = (norm.left * bmp.width).roundToInt().coerceIn(0, bmp.width - 1)
      val srcTop = (norm.top * bmp.height).roundToInt().coerceIn(0, bmp.height - 1)
      val srcRight = (norm.right * bmp.width).roundToInt().coerceIn(srcLeft + 1, bmp.width)
      val srcBottom = (norm.bottom * bmp.height).roundToInt().coerceIn(srcTop + 1, bmp.height)
      val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { alpha = alphaInt }
      canvas.drawBitmap(bmp, Rect(srcLeft, srcTop, srcRight, srcBottom), destRect, paint)
    } finally {
      bmp.recycle()
    }
  }

  private fun drawOrnament(
    canvas: Canvas,
    layer: CoverLayer,
    left: Float,
    top: Float,
    boxW: Float,
    boxH: Float,
    scale: Float,
  ) {
    val accent = parseAndroidColor(layer.accentHex, 0xFFC8A252.toInt())
    val alphaInt = (layer.opacity.coerceIn(0.05f, 1f) * 255).roundToInt()
    val strokePx = (layer.strokeWidthDp * scale * 1.4f).coerceAtLeast(2f)
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        alpha = alphaInt
        style = Paint.Style.STROKE
        strokeWidth = strokePx
      }

    val right = left + boxW
    val bottom = top + boxH
    val cx = left + boxW / 2f
    val cy = top + boxH / 2f

    when (layer.ornamentKind) {
      CoverOrnamentKind.GOLD_DOUBLE_BORDER -> {
        canvas.drawRect(left, top, right, bottom, paint)
        val inset = strokePx * 3.5f
        if (boxW > inset * 2 && boxH > inset * 2) {
          paint.strokeWidth = strokePx * 0.6f
          paint.alpha = (alphaInt * 0.65f).roundToInt()
          canvas.drawRect(left + inset, top + inset, right - inset, bottom - inset, paint)
        }
      }
      CoverOrnamentKind.CORNER_FILIGREE -> {
        val len = (min(boxW, boxH) * 0.16f).coerceAtLeast(16f)
        canvas.drawLine(left, top, left + len, top, paint)
        canvas.drawLine(left, top, left, top + len, paint)
        canvas.drawLine(right, top, right - len, top, paint)
        canvas.drawLine(right, top, right, top + len, paint)
        canvas.drawLine(left, bottom, left + len, bottom, paint)
        canvas.drawLine(left, bottom, left, bottom - len, paint)
        canvas.drawLine(right, bottom, right - len, bottom, paint)
        canvas.drawLine(right, bottom, right, bottom - len, paint)
      }
      CoverOrnamentKind.GOLD_DIVIDER -> {
        val r = (min(boxH * 0.35f, 10f * scale)).coerceAtLeast(4f)
        canvas.drawLine(left, cy, cx - r * 2f, cy, paint)
        canvas.drawLine(cx + r * 2f, cy, right, cy, paint)
        val fillPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            alpha = alphaInt
            style = Paint.Style.FILL
          }
        val diamond =
          Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r, cy)
            close()
          }
        canvas.drawPath(diamond, fillPaint)
      }
      CoverOrnamentKind.CRESCENT_MEDALLION -> {
        val radius = min(boxW, boxH) * 0.24f
        canvas.drawCircle(cx, cy, radius, paint)
        paint.strokeWidth = strokePx * 0.7f
        paint.alpha = (alphaInt * 0.45f).roundToInt()
        canvas.drawCircle(cx, cy, radius * 1.4f, paint)
        val dotPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            alpha = (alphaInt * 0.8f).roundToInt()
            style = Paint.Style.FILL
          }
        canvas.drawCircle(cx + radius * 0.25f, cy, radius * 0.35f, dotPaint)
      }
      CoverOrnamentKind.DIAMOND_CREST -> {
        val rx = boxW * 0.42f
        val ry = boxH * 0.42f
        val diamond =
          Path().apply {
            moveTo(cx, cy - ry)
            lineTo(cx + rx, cy)
            lineTo(cx, cy + ry)
            lineTo(cx - rx, cy)
            close()
          }
        canvas.drawPath(diamond, paint)
        paint.strokeWidth = strokePx * 0.6f
        paint.alpha = (alphaInt * 0.45f).roundToInt()
        canvas.drawRect(left, top, right, bottom, paint)
      }
    }
  }

  private fun drawTextLayer(
    context: Context,
    canvas: Canvas,
    layer: CoverLayer,
    left: Float,
    top: Float,
    boxW: Float,
    boxH: Float,
    scale: Float,
  ) {
    if (layer.text.isBlank()) return
    val baseTypeface = loadTypeface(context, layer.fontId)
    val styleFlags =
      when {
        layer.isBold && layer.isItalic -> Typeface.BOLD_ITALIC
        layer.isBold -> Typeface.BOLD
        layer.isItalic -> Typeface.ITALIC
        else -> Typeface.NORMAL
      }
    val textColor = parseAndroidColor(layer.colorHex, 0xFFF2EFE9.toInt())
    val alphaInt = (layer.opacity.coerceIn(0.05f, 1f) * 255).roundToInt()

    val paint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(baseTypeface, styleFlags)
        textSize = (layer.fontSizeSp * scale).coerceAtLeast(10f)
        color = textColor
        alpha = alphaInt
        letterSpacing = (layer.letterSpacingSp / 16f).coerceIn(0f, 0.5f)
      }

    val align =
      when (layer.alignment) {
        CoverTextAlignment.START -> Layout.Alignment.ALIGN_NORMAL
        CoverTextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
        CoverTextAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
      }

    val availWidth = boxW.roundToInt().coerceAtLeast(24)
    val layout =
      StaticLayout.Builder.obtain(layer.text, 0, layer.text.length, paint, availWidth)
        .setAlignment(align)
        .setLineSpacing(0f, if (layer.fontId == "noto_nastaliq_urdu") 1.45f else 1.15f)
        .build()

    val textHeight = layout.height.toFloat()
    val dy = top + ((boxH - textHeight) / 2f).coerceAtLeast(0f)

    canvas.save()
    canvas.clipRect(left, top, left + boxW, top + boxH)
    canvas.translate(left, dy)
    layout.draw(canvas)
    canvas.restore()
  }

  private fun loadTypeface(context: Context, fontId: String): Typeface {
    val resId =
      when (fontId) {
        "noto_nastaliq_urdu" -> R.font.noto_nastaliq_urdu
        "noto_naskh_arabic" -> R.font.noto_naskh_arabic
        "inter" -> R.font.inter
        else -> R.font.playfair_display
      }
    return runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
      ?: if (fontId == "inter") Typeface.SANS_SERIF else Typeface.SERIF
  }

  private fun parseAndroidColor(hex: String, fallback: Int): Int {
    return runCatching { Color.parseColor(hex.trim()) }.getOrDefault(fallback)
  }
}
