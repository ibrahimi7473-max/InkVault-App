package com.example.ui.localization

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.inkvault.personal.core.common.model.AppLanguage
import java.util.Locale

@Composable
fun ProvideLocalizedResources(
  appLanguage: AppLanguage,
  content: @Composable () -> Unit,
) {
  val baseContext = LocalContext.current
  val baseConfig = LocalConfiguration.current
  val locale = remember(appLanguage) {
    when (appLanguage) {
      AppLanguage.ENGLISH -> Locale.ENGLISH
      AppLanguage.URDU -> Locale.forLanguageTag("ur")
    }
  }

  val localizedConfig = remember(baseConfig, locale) {
    Configuration(baseConfig).apply {
      setLocale(locale)
      setLayoutDirection(locale)
    }
  }

  val localizedContext = remember(baseContext, localizedConfig) {
    baseContext.createConfigurationContext(localizedConfig)
  }

  CompositionLocalProvider(
    LocalContext provides localizedContext,
    LocalConfiguration provides localizedConfig,
    content = content,
  )
}
