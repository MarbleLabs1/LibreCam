package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Camera
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HdrOn
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RawOn
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.camera.CameraHardwareCapabilities
import com.example.settings.CameraSettings
import com.example.settings.CaptureAspectRatio
import com.example.settings.CaptureFormat
import com.example.ui.theme.CameraOutline
import com.example.ui.theme.CameraSurface
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.FocusAmber
import com.example.ui.theme.HdrEmerald
import com.example.ui.theme.NightMoonBlue
import com.example.ui.theme.TextSecondary

/**
 * Optional advanced settings panel hidden from the main viewfinder to preserve minimalism.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdvancedSettingsSheet(
  settings: CameraSettings,
  capabilities: CameraHardwareCapabilities,
  onAspectRatioChange: (CaptureAspectRatio) -> Unit,
  onFormatChange: (CaptureFormat) -> Unit,
  onAutoNightChange: (Boolean) -> Unit,
  onNaturalColorChange: (Boolean) -> Unit,
  onGridChange: (Boolean) -> Unit,
  onHistogramChange: (Boolean) -> Unit,
  onZebraChange: (Boolean) -> Unit,
  onLevelChange: (Boolean) -> Unit,
  onInstagramCopyChange: (Boolean) -> Unit,
  onVolumeShutterChange: (Boolean) -> Unit,
  onHapticsChange: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = CameraSurface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.settings_title),
          style = MaterialTheme.typography.headlineSmall,
        )
        Text(
          text = stringResource(R.string.settings_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
      }

      // Detected hardware capabilities summary
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CapabilityPill(
          icon = Icons.Outlined.Camera,
          label = if (capabilities.supportsZoomOutUltraWide) "Ultra-angular" else "Lente principal",
          active = capabilities.supportsZoomOutUltraWide,
        )
        CapabilityPill(
          icon = Icons.Outlined.Nightlight,
          label =
            if (capabilities.supportsNightExtension || capabilities.supportsLowLightBoost) {
              "Noite HW"
            } else {
              "Noite padrão"
            },
          active = capabilities.supportsNightExtension || capabilities.supportsLowLightBoost,
          accentColor = NightMoonBlue,
        )
        CapabilityPill(
          icon = Icons.Outlined.HdrOn,
          label = if (capabilities.supportsHdrExtension) "HDR nativo" else "Auto HDR",
          active = capabilities.supportsHdrExtension,
          accentColor = HdrEmerald,
        )
        CapabilityPill(
          icon = Icons.Outlined.RawOn,
          label = if (capabilities.supportsRawCapture) "DNG RAW" else "JPEG máx.",
          active = capabilities.supportsRawCapture,
          accentColor = FocusAmber,
        )
      }

      HorizontalDivider(color = CameraOutline)

      // Aspect ratio selection
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.settings_aspect_ratio),
          style = MaterialTheme.typography.titleMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          CaptureAspectRatio.entries.forEach { ratio ->
            val selected = settings.aspectRatio == ratio
            FilterChip(
              selected = selected,
              onClick = { onAspectRatioChange(ratio) },
              label = { Text(ratio.label) },
              modifier = Modifier.testTag("aspect_chip_${ratio.name}"),
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = FocusAmber.copy(alpha = 0.18f),
                  selectedLabelColor = FocusAmber,
                ),
            )
          }
        }
      }

      // Output format selection (RAW only enabled if hardware supports it)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.settings_format),
          style = MaterialTheme.typography.titleMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          FilterChip(
            selected = settings.captureFormat == CaptureFormat.JPEG_MAX,
            onClick = { onFormatChange(CaptureFormat.JPEG_MAX) },
            label = { Text("JPEG Máximo") },
            modifier = Modifier.testTag("format_chip_jpeg"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = FocusAmber.copy(alpha = 0.18f),
                selectedLabelColor = FocusAmber,
              ),
          )
          FilterChip(
            selected =
              settings.captureFormat == CaptureFormat.RAW_PLUS_JPEG &&
                capabilities.supportsRawCapture,
            enabled = capabilities.supportsRawCapture,
            onClick = { onFormatChange(CaptureFormat.RAW_PLUS_JPEG) },
            label = { Text("RAW + JPEG") },
            modifier = Modifier.testTag("format_chip_raw"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = FocusAmber.copy(alpha = 0.18f),
                selectedLabelColor = FocusAmber,
              ),
          )
        }
        Text(
          text =
            if (capabilities.supportsRawCapture) {
              stringResource(R.string.raw_supported_badge)
            } else {
              stringResource(R.string.raw_unsupported_badge)
            },
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }

      HorizontalDivider(color = CameraOutline)

      SettingToggleRow(
        icon = Icons.Outlined.Nightlight,
        title = stringResource(R.string.settings_night_auto),
        subtitle = stringResource(R.string.settings_night_auto_desc),
        checked = settings.autoNightDetection,
        testTag = "switch_auto_night",
        onCheckedChange = onAutoNightChange,
      )

      SettingToggleRow(
        icon = Icons.Outlined.Palette,
        title = stringResource(R.string.settings_natural_color),
        subtitle = stringResource(R.string.settings_natural_color_desc),
        checked = settings.naturalColorCalibration,
        testTag = "switch_natural_color",
        onCheckedChange = onNaturalColorChange,
      )

      SettingToggleRow(
        icon = Icons.Outlined.GridOn,
        title = stringResource(R.string.settings_grid),
        subtitle = stringResource(R.string.settings_grid_desc),
        checked = settings.gridEnabled,
        testTag = "switch_grid",
        onCheckedChange = onGridChange,
      )

      SettingToggleRow(
        icon = Icons.Outlined.BarChart,
        title = stringResource(R.string.settings_histogram),
        subtitle = stringResource(R.string.settings_histogram_desc),
        checked = settings.histogramEnabled,
        testTag = "switch_histogram",
        onCheckedChange = onHistogramChange,
      )

      SettingToggleRow(
        icon = Icons.Outlined.WbSunny,
        title = stringResource(R.string.settings_zebra),
        subtitle = stringResource(R.string.settings_zebra_desc),
        checked = settings.zebraEnabled,
        testTag = "switch_zebra",
        onCheckedChange = onZebraChange,
      )

      SettingToggleRow(
        icon = Icons.Outlined.AutoAwesome,
        title = stringResource(R.string.settings_instagram),
        subtitle = stringResource(R.string.settings_instagram_desc),
        checked = settings.instagramCopyEnabled,
        testTag = "switch_instagram",
        onCheckedChange = onInstagramCopyChange,
      )

      SettingToggleRow(
        icon = Icons.Outlined.GridOn,
        title = stringResource(R.string.settings_level),
        subtitle = stringResource(R.string.settings_level_desc),
        checked = settings.levelEnabled,
        testTag = "switch_level",
        onCheckedChange = onLevelChange,
      )

      SettingToggleRow(
        icon = Icons.Outlined.Camera,
        title = stringResource(R.string.settings_volume_shutter),
        subtitle = stringResource(R.string.settings_volume_shutter_desc),
        checked = settings.volumeShutterEnabled,
        testTag = "switch_volume_shutter",
        onCheckedChange = onVolumeShutterChange,
      )

      SettingToggleRow(
        icon = Icons.Outlined.Vibration,
        title = stringResource(R.string.settings_haptics),
        subtitle = stringResource(R.string.settings_haptics_desc),
        checked = settings.hapticsEnabled,
        testTag = "switch_haptics",
        onCheckedChange = onHapticsChange,
      )

      Surface(
        color = CameraSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CameraOutline),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = FocusAmber,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.settings_hardware_info),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
      }

      Spacer(modifier = Modifier.height(4.dp))
    }
  }
}

@Composable
private fun CapabilityPill(
  icon: ImageVector,
  label: String,
  active: Boolean,
  accentColor: androidx.compose.ui.graphics.Color = FocusAmber,
) {
  Surface(
    color = if (active) accentColor.copy(alpha = 0.14f) else CameraSurfaceElevated,
    shape = RoundedCornerShape(50),
    border = BorderStroke(1.dp, if (active) accentColor.copy(alpha = 0.45f) else CameraOutline),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (active) accentColor else TextSecondary,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (active) accentColor else TextSecondary,
      )
    }
  }
}

@Composable
private fun SettingToggleRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(22.dp),
    )
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = title, style = MaterialTheme.typography.bodyMedium)
      Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
          checkedTrackColor = FocusAmber,
        ),
    )
  }
}
