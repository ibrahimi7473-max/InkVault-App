package com.inkvault.personal.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@Composable
fun VaultLockScreen(
  state: SecurityUiState,
  onAppendDigit: (Char) -> Unit,
  onBackspace: () -> Unit,
  onSubmitPin: () -> Unit,
  onRequestBiometric: () -> Unit,
  modifier: Modifier = Modifier,
) {
  // Prevent bypassing the vault gate via hardware/gesture back press.
  BackHandler(enabled = true) {}

  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors
  val isRateLimited = state.cooldownRemainingSeconds > 0

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              MaterialTheme.colorScheme.background,
              colors.elevatedCard,
              MaterialTheme.colorScheme.background,
            )
          )
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .testTag("vault_lock_screen"),
    contentAlignment = Alignment.Center,
  ) {
    // Consume un-handled touches on the lock backdrop so underlying app UI cannot be tapped.
    Box(
      modifier =
        Modifier.fillMaxSize().pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              val event = awaitPointerEvent()
              event.changes.forEach { it.consume() }
            }
          }
        }
    )
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 420.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = spacing.lg, vertical = spacing.md),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      Surface(
        shape = CircleShape,
        color = colors.goldSubtle,
        modifier =
          Modifier.size(72.dp).border(1.dp, colors.goldAccent.copy(alpha = 0.55f), CircleShape),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = "Vault Locked",
            tint = colors.goldAccent,
            modifier = Modifier.size(34.dp),
          )
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.xxs),
      ) {
        Text(
          text = "InkVault Protected",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "Enter your PIN to unlock manuscripts & encrypted vault",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.mutedInk,
          textAlign = TextAlign.Center,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
        if (state.vault.isDatabaseEncrypted) {
          InkVaultBadge(text = "SQLCipher AES-256")
        }
        if (state.vault.isAttachmentEncryptionEnabled) {
          InkVaultBadge(text = "Tink AEAD")
        }
      }

      // PIN dot bar
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = spacing.xs).testTag("lock_pin_dots"),
      ) {
        val visibleDots = maxOf(4, state.enteredUnlockPin.length)
        for (i in 0 until visibleDots) {
          val filled = i < state.enteredUnlockPin.length
          Box(
            modifier =
              Modifier.size(14.dp)
                .clip(CircleShape)
                .background(if (filled) colors.goldAccent else MaterialTheme.colorScheme.surface)
                .border(
                  width = 1.dp,
                  color = if (filled) colors.goldAccent else colors.hairlineDivider,
                  shape = CircleShape,
                )
          )
        }
      }

      val bannerText =
        when {
          isRateLimited ->
            "Too many failed attempts. Wait ${state.cooldownRemainingSeconds}s before retrying."
          !state.unlockError.isNullOrBlank() -> state.unlockError
          else -> null
        }

      if (bannerText != null) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("lock_error_banner"),
        ) {
          Text(
            text = bannerText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
          )
        }
      }

      // Numeric Keypad
      val keypadRows =
        listOf(
          listOf('1', '2', '3'),
          listOf('4', '5', '6'),
          listOf('7', '8', '9'),
        )
      Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        for (rowDigits in keypadRows) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            for (d in rowDigits) {
              KeypadDigitButton(
                digit = d,
                enabled = !isRateLimited,
                onClick = { onAppendDigit(d) },
              )
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (state.vault.isBiometricEnabled) {
            Surface(
              onClick = onRequestBiometric,
              shape = CircleShape,
              color = colors.goldSubtle,
              modifier =
                Modifier.size(64.dp)
                  .border(0.75.dp, colors.goldAccent.copy(alpha = 0.5f), CircleShape)
                  .testTag("lock_biometric_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Outlined.Fingerprint,
                  contentDescription = "Unlock with Biometrics",
                  tint = colors.goldAccent,
                  modifier = Modifier.size(28.dp),
                )
              }
            }
          } else {
            Spacer(modifier = Modifier.size(64.dp))
          }

          KeypadDigitButton(
            digit = '0',
            enabled = !isRateLimited,
            onClick = { onAppendDigit('0') },
          )

          Surface(
            onClick = onBackspace,
            enabled = state.enteredUnlockPin.isNotEmpty() && !isRateLimited,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            modifier =
              Modifier.size(64.dp)
                .border(0.5.dp, colors.hairlineDivider, CircleShape)
                .testTag("lock_pin_backspace"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.Backspace,
                contentDescription = "Backspace",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(spacing.xxs))

      InkVaultGoldButton(
        text = if (isRateLimited) "Locked (${state.cooldownRemainingSeconds}s)" else "Unlock Vault",
        enabled = !isRateLimited && state.enteredUnlockPin.length >= 4,
        onClick = onSubmitPin,
        modifier = Modifier.fillMaxWidth().testTag("lock_unlock_button"),
      )
    }
  }
}

@Composable
private fun KeypadDigitButton(
  digit: Char,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val colors = InkVaultThemeTokens.colors
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(32.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier =
      Modifier.size(64.dp)
        .border(0.75.dp, colors.hairlineDivider, RoundedCornerShape(32.dp))
        .testTag("lock_pin_digit_$digit"),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = digit.toString(),
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
        color =
          if (enabled) MaterialTheme.colorScheme.onSurface
          else colors.mutedInk.copy(alpha = 0.4f),
      )
    }
  }
}
