package com.example.ui.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import kotlinx.coroutines.delay

@Composable
fun InkVaultSplashOverlay(
  visible: Boolean,
  onDismiss: () -> Unit,
) {
  LaunchedEffect(visible) {
    if (visible) {
      delay(650L)
      onDismiss()
    }
  }

  AnimatedVisibility(
    visible = visible,
    exit = fadeOut(animationSpec = tween(durationMillis = 280)),
  ) {
    val colors = InkVaultThemeTokens.colors
    val spacing = InkVaultThemeTokens.spacing
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .clickable(onClick = onDismiss)
          .testTag("splash_overlay"),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Image(
          painter = painterResource(id = R.drawable.launcher_crest),
          contentDescription = stringResource(id = R.string.app_name),
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(96.dp).clip(MaterialTheme.shapes.large),
        )
        Spacer(modifier = Modifier.height(spacing.md))
        Text(
          text = stringResource(id = R.string.app_name),
          style = MaterialTheme.typography.displaySmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(spacing.xxs))
        Text(
          text = stringResource(id = R.string.app_edition),
          style = MaterialTheme.typography.labelLarge,
          color = colors.goldAccent,
        )
      }
    }
  }
}
