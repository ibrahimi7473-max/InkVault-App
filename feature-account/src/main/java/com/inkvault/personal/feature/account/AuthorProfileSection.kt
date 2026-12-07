package com.inkvault.personal.feature.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inkvault.personal.core.common.model.ScriptDirection
import com.inkvault.personal.core.designsystem.components.InkVaultBadge
import com.inkvault.personal.core.designsystem.components.InkVaultCard
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthorProfileSection(
  viewModel: AuthorProfileViewModel,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val spacing = InkVaultThemeTokens.spacing
  val colors = InkVaultThemeTokens.colors

  InkVaultCard(modifier = modifier.fillMaxWidth().testTag("author_profile_section")) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(spacing.md),
      verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(spacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Outlined.Badge, contentDescription = null, tint = colors.goldAccent)
          Text(text = "Local Author Profile", style = MaterialTheme.typography.titleMedium)
        }
        InkVaultBadge(text = "OFFLINE IDENTITY")
      }

      Text(
        text =
          "Pre-fills author metadata on new books, imports, and PDF colophons. Stored locally without any cloud account.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.mutedInk,
      )

      OutlinedTextField(
        value = state.authorName,
        onValueChange = viewModel::updateAuthorName,
        label = { Text("Author Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("author_name_input"),
      )

      OutlinedTextField(
        value = state.penName,
        onValueChange = viewModel::updatePenName,
        label = { Text("Pen Name / Takhallus (Optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("author_pen_name_input"),
      )

      OutlinedTextField(
        value = state.vaultSignature,
        onValueChange = viewModel::updateVaultSignature,
        label = { Text("Edition Signature") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("author_signature_input"),
      )

      Text(text = "Default Writing Script", style = MaterialTheme.typography.labelLarge)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
      ) {
        for (script in ScriptDirection.entries) {
          val label =
            when (script) {
              ScriptDirection.URDU_RTL -> "Urdu (RTL)"
              ScriptDirection.ENGLISH_LTR -> "English (LTR)"
              ScriptDirection.ROMAN_URDU_LTR -> "Roman Urdu"
              ScriptDirection.MIXED -> "Bilingual"
            }
          FilterChip(
            selected = state.preferredScript == script,
            onClick = { viewModel.selectPreferredScript(script) },
            label = { Text(label) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
            modifier = Modifier.testTag("author_script_${script.name}"),
          )
        }
      }

      if (!state.statusMessage.isNullOrBlank()) {
        Surface(
          color = colors.goldSubtle,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("author_profile_status"),
        ) {
          Text(
            text = state.statusMessage!!,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(spacing.sm),
          )
        }
      }

      InkVaultGoldButton(
        text = if (state.isSaving) "Saving..." else "Save Author Profile",
        icon = Icons.Outlined.Save,
        enabled = !state.isSaving,
        onClick = viewModel::saveProfile,
        modifier = Modifier.fillMaxWidth().testTag("author_profile_save_button"),
      )
    }
  }
}
