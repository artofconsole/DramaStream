package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppSettings
import com.example.data.DomainConfig
import com.example.data.DomainValidationResult
import com.example.ui.formatDomainError
import com.example.ui.theme.ShieldEmerald
import com.example.ui.theme.ShieldEmeraldContainer

@Composable
fun SettingsScreen(
  settings: AppSettings,
  sessionBlockedCount: Int,
  onSaveBaseDomain: (String) -> DomainValidationResult,
  onResetBaseDomain: () -> Unit,
  onToggleShield: (Boolean) -> Unit,
  onToggleCosmeticHide: (Boolean) -> Unit,
  onToggleAutoLandscape: (Boolean) -> Unit,
  onToggleAutoVerticalReel: (Boolean) -> Unit,
  onClearCache: () -> Unit,
  onOpenShieldLog: () -> Unit,
  onBackToBrowse: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBackToBrowse)

  var domainDraft by rememberSaveable { mutableStateOf(settings.baseDomain) }
  var errorText by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(settings.baseDomain) {
    domainDraft = settings.baseDomain
    errorText = null
  }

  val validationPreview = remember(domainDraft) { DomainConfig.validate(domainDraft) }

  Box(
    modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = 680.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Text(
        text = stringResource(R.string.settings_title),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )

      // 1. Configurable Base Domain Card
      SettingsSectionCard(title = stringResource(R.string.settings_domain_section)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = domainDraft,
            onValueChange = {
              domainDraft = it
              errorText = null
            },
            modifier = Modifier.fillMaxWidth().testTag("domain_input"),
            label = { Text(stringResource(R.string.settings_domain_label)) },
            leadingIcon = { Icon(Icons.Default.Language, contentDescription = null) },
            singleLine = true,
            isError = errorText != null,
            supportingText = {
              when {
                errorText != null -> {
                  Text(errorText.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
                validationPreview is DomainValidationResult.Valid -> {
                  Text(
                    text =
                      stringResource(
                        R.string.settings_domain_normalized_preview,
                        validationPreview.normalizedUrl,
                      ),
                    color = ShieldEmerald,
                  )
                }
                else -> {
                  Text(
                    text = stringResource(R.string.settings_domain_helper),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            },
            shape = RoundedCornerShape(14.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
              ),
            keyboardOptions =
              KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions =
              KeyboardActions(
                onDone = {
                  when (val result = onSaveBaseDomain(domainDraft)) {
                    is DomainValidationResult.Valid -> {
                      domainDraft = result.normalizedUrl
                      errorText = null
                    }
                    is DomainValidationResult.Invalid -> {
                      errorText = formatDomainError(result.reason)
                    }
                  }
                }
              ),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = {
                when (val result = onSaveBaseDomain(domainDraft)) {
                  is DomainValidationResult.Valid -> {
                    domainDraft = result.normalizedUrl
                    errorText = null
                  }
                  is DomainValidationResult.Invalid -> {
                    errorText = formatDomainError(result.reason)
                  }
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
              modifier = Modifier.weight(1f).testTag("save_domain_button"),
            ) {
              Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.settings_domain_save))
            }

            OutlinedButton(
              onClick = {
                errorText = null
                onResetBaseDomain()
              },
              modifier = Modifier.testTag("reset_domain_button"),
            ) {
              Icon(
                Icons.Default.RestartAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.settings_domain_reset))
            }
          }
        }
      }

      // 2. Anti-Ad & Popup Protection Card
      SettingsSectionCard(title = stringResource(R.string.settings_shield_section)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
          SettingsToggleRow(
            title = stringResource(R.string.settings_shield_toggle_title),
            description = stringResource(R.string.settings_shield_toggle_desc),
            checked = settings.shieldEnabled,
            onCheckedChange = onToggleShield,
            testTag = "shield_master_switch",
          )
          SettingsDivider()
          SettingsToggleRow(
            title = stringResource(R.string.settings_cosmetic_toggle_title),
            description = stringResource(R.string.settings_cosmetic_toggle_desc),
            checked = settings.cosmeticHideEnabled,
            enabled = settings.shieldEnabled,
            onCheckedChange = onToggleCosmeticHide,
            testTag = "cosmetic_hide_switch",
          )
          SettingsDivider()
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ShieldEmeraldContainer)
                .clickable(onClick = onOpenShieldLog)
                .padding(14.dp)
                .testTag("open_shield_log_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = ShieldEmerald)
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.shield_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                color = ShieldEmerald,
              )
              Text(
                text =
                  stringResource(
                    R.string.settings_shield_counts,
                    sessionBlockedCount,
                    settings.totalBlockedCount,
                  ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      // 3. Playback & Browsing Card
      SettingsSectionCard(title = stringResource(R.string.settings_playback_section)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
          SettingsToggleRow(
            title = stringResource(R.string.settings_auto_reel_toggle_title),
            description = stringResource(R.string.settings_auto_reel_toggle_desc),
            checked = settings.autoOpenVerticalReel,
            onCheckedChange = onToggleAutoVerticalReel,
            testTag = "auto_vertical_reel_switch",
          )
          SettingsDivider()
          SettingsToggleRow(
            title = stringResource(R.string.settings_landscape_toggle_title),
            description = stringResource(R.string.settings_landscape_toggle_desc),
            checked = settings.autoLandscapeFullscreen,
            onCheckedChange = onToggleAutoLandscape,
            testTag = "auto_landscape_switch",
          )
          SettingsDivider()
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClearCache)
                .padding(vertical = 6.dp)
                .testTag("clear_cache_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Default.CleaningServices,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.settings_clear_cache_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = stringResource(R.string.settings_clear_cache_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceVariant,
    tonalElevation = 2.dp,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      content()
    }
  }
}

@Composable
private fun SettingsToggleRow(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
  enabled: Boolean = true,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color =
          if (enabled) MaterialTheme.colorScheme.onSurface
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
          checkedTrackColor = MaterialTheme.colorScheme.primary,
        ),
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun SettingsDivider() {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .height(1.dp)
        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
  )
}
