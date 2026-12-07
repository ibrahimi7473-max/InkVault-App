package com.inkvault.personal.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@Composable
fun InkVaultCard(
  modifier: Modifier = Modifier,
  elevated: Boolean = false,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = InkVaultThemeTokens.colors
  val container = if (elevated) colors.elevatedCard else MaterialTheme.colorScheme.surface
  val cardColors = CardDefaults.cardColors(containerColor = container)
  val border = BorderStroke(0.5.dp, colors.hairlineDivider)

  if (onClick != null) {
    Card(
      onClick = onClick,
      modifier = modifier,
      shape = MaterialTheme.shapes.medium,
      colors = cardColors,
      border = border,
      content = content,
    )
  } else {
    Card(
      modifier = modifier,
      shape = MaterialTheme.shapes.medium,
      colors = cardColors,
      border = border,
      content = content,
    )
  }
}

@Composable
fun InkVaultGoldButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  enabled: Boolean = true,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier.minimumInteractiveComponentSize(),
    shape = MaterialTheme.shapes.small,
    colors =
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp).padding(end = 4.dp),
      )
    }
    Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
  }
}

@Composable
fun InkVaultOutlinedButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  enabled: Boolean = true,
) {
  val colors = InkVaultThemeTokens.colors
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier.minimumInteractiveComponentSize(),
    shape = MaterialTheme.shapes.small,
    border = BorderStroke(0.75.dp, colors.goldAccent.copy(alpha = if (enabled) 0.6f else 0.3f)),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.goldAccent),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp).padding(end = 4.dp),
      )
    }
    Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
  }
}

@Composable
fun InkVaultBadge(
  text: String,
  modifier: Modifier = Modifier,
) {
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  Surface(
    color = colors.goldSubtle,
    shape = MaterialTheme.shapes.extraSmall,
    modifier = modifier,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = colors.goldAccent,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = spacing.xs, vertical = spacing.xxs),
    )
  }
}

@Composable
fun InkVaultSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  trailing: @Composable (RowScope.() -> Unit)? = null,
) {
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mutedInk,
          )
        }
      }
      if (trailing != null) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
          content = trailing,
        )
      }
    }
    Spacer(modifier = Modifier.height(spacing.xs))
    HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
  }
}

@Composable
fun InkVaultEmptyState(
  icon: ImageVector,
  title: String,
  description: String,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  val colors = InkVaultThemeTokens.colors
  val spacing = InkVaultThemeTokens.spacing
  Box(
    modifier = modifier.fillMaxWidth().padding(spacing.lg),
    contentAlignment = Alignment.Center,
  ) {
    InkVaultCard(modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp)) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
      ) {
        Surface(
          color = colors.goldSubtle,
          shape = MaterialTheme.shapes.large,
          modifier = Modifier.size(56.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = colors.goldAccent,
              modifier = Modifier.size(28.dp),
            )
          }
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = colors.mutedInk,
          textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
          Spacer(modifier = Modifier.height(spacing.xxs))
          InkVaultGoldButton(text = actionLabel, onClick = onAction)
        }
      }
    }
  }
}
