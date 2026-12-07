package com.inkvault.personal.core.designsystem.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.common.model.AppLanguage
import com.inkvault.personal.core.common.model.AppThemeMode
import com.inkvault.personal.core.common.ports.VaultFileCryptoPort
import java.io.File

val InkVaultShapes =
  Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
  )

@Immutable
data class InkVaultSpacing(
  val xxs: Dp = 4.dp,
  val xs: Dp = 8.dp,
  val sm: Dp = 12.dp,
  val md: Dp = 16.dp,
  val lg: Dp = 24.dp,
  val xl: Dp = 32.dp,
  val xxl: Dp = 48.dp,
)

val LocalInkVaultExtendedColors = staticCompositionLocalOf { DarkExtendedColors }
val LocalInkVaultSpacing = staticCompositionLocalOf { InkVaultSpacing() }
val LocalVaultFileCrypto = staticCompositionLocalOf<VaultFileCryptoPort?> { null }

fun decodeVaultBitmap(
  file: File,
  crypto: VaultFileCryptoPort?,
  options: BitmapFactory.Options? = null,
): Bitmap? {
  if (!file.exists()) return null
  if (crypto == null) {
    return BitmapFactory.decodeFile(file.absolutePath, options)
  }
  return runCatching {
      crypto.openDecryptingInputStream(file).use { stream ->
        BitmapFactory.decodeStream(stream, null, options)
      }
    }
    .getOrNull()
}

object InkVaultThemeTokens {
  val colors: InkVaultExtendedColors
    @Composable @ReadOnlyComposable get() = LocalInkVaultExtendedColors.current

  val spacing: InkVaultSpacing
    @Composable @ReadOnlyComposable get() = LocalInkVaultSpacing.current
}

@Composable
fun InkVaultTheme(
  themeMode: AppThemeMode = AppThemeMode.DARK_CHARCOAL_GOLD,
  appLanguage: AppLanguage = AppLanguage.ENGLISH,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when (themeMode) {
      AppThemeMode.DARK_CHARCOAL_GOLD -> InkVaultDarkColorScheme
      AppThemeMode.LIGHT_IVORY_GOLD -> InkVaultLightColorScheme
      AppThemeMode.SEPIA -> InkVaultSepiaColorScheme
    }
  val extendedColors =
    when (themeMode) {
      AppThemeMode.DARK_CHARCOAL_GOLD -> DarkExtendedColors
      AppThemeMode.LIGHT_IVORY_GOLD -> LightExtendedColors
      AppThemeMode.SEPIA -> SepiaExtendedColors
    }
  val layoutDirection =
    when (appLanguage) {
      AppLanguage.URDU -> LayoutDirection.Rtl
      AppLanguage.ENGLISH -> LayoutDirection.Ltr
    }

  CompositionLocalProvider(
    LocalInkVaultExtendedColors provides extendedColors,
    LocalInkVaultSpacing provides InkVaultSpacing(),
    LocalLayoutDirection provides layoutDirection,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = InkVaultTypography,
      shapes = InkVaultShapes,
      content = content,
    )
  }
}
