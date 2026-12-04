package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.cameraSettingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "camera_minimal_settings")

/**
 * Stores optional advanced camera preferences locally with DataStore.
 */
class SettingsRepository(private val context: Context) {

  private object Keys {
    val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
    val CAPTURE_FORMAT = stringPreferencesKey("capture_format")
    val FLASH_MODE = stringPreferencesKey("flash_mode")
    val AUTO_NIGHT = booleanPreferencesKey("auto_night_detection")
    val NATURAL_COLOR = booleanPreferencesKey("natural_color_calibration")
    val GRID_ENABLED = booleanPreferencesKey("grid_enabled")
    val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    val HISTOGRAM_ENABLED = booleanPreferencesKey("histogram_enabled")
    val ZEBRA_ENABLED = booleanPreferencesKey("zebra_enabled")
    val LEVEL_ENABLED = booleanPreferencesKey("level_enabled")
    val INSTAGRAM_COPY = booleanPreferencesKey("instagram_copy_enabled")
    val VOLUME_SHUTTER = booleanPreferencesKey("volume_shutter_enabled")
  }

  val settings: Flow<CameraSettings> =
    context.cameraSettingsDataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(androidx.datastore.preferences.core.emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs ->
        CameraSettings(
          aspectRatio =
            prefs[Keys.ASPECT_RATIO]?.let { name ->
              CaptureAspectRatio.entries.firstOrNull { it.name == name }
            } ?: CaptureAspectRatio.RATIO_4_3,
          captureFormat =
            prefs[Keys.CAPTURE_FORMAT]?.let { name ->
              CaptureFormat.entries.firstOrNull { it.name == name }
            } ?: CaptureFormat.JPEG_MAX,
          flashMode =
            prefs[Keys.FLASH_MODE]?.let { name ->
              CameraFlashMode.entries.firstOrNull { it.name == name }
            } ?: CameraFlashMode.AUTO,
          autoNightDetection = prefs[Keys.AUTO_NIGHT] ?: true,
          naturalColorCalibration = prefs[Keys.NATURAL_COLOR] ?: true,
          gridEnabled = prefs[Keys.GRID_ENABLED] ?: false,
          hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
          histogramEnabled = prefs[Keys.HISTOGRAM_ENABLED] ?: false,
          zebraEnabled = prefs[Keys.ZEBRA_ENABLED] ?: false,
          levelEnabled = prefs[Keys.LEVEL_ENABLED] ?: false,
          instagramCopyEnabled = prefs[Keys.INSTAGRAM_COPY] ?: true,
          volumeShutterEnabled = prefs[Keys.VOLUME_SHUTTER] ?: true,
        )
      }

  suspend fun updateAspectRatio(aspectRatio: CaptureAspectRatio) {
    context.cameraSettingsDataStore.edit { it[Keys.ASPECT_RATIO] = aspectRatio.name }
  }

  suspend fun updateCaptureFormat(captureFormat: CaptureFormat) {
    context.cameraSettingsDataStore.edit { it[Keys.CAPTURE_FORMAT] = captureFormat.name }
  }

  suspend fun cycleFlashMode(current: CameraFlashMode) {
    val next =
      when (current) {
        CameraFlashMode.AUTO -> CameraFlashMode.ON
        CameraFlashMode.ON -> CameraFlashMode.OFF
        CameraFlashMode.OFF -> CameraFlashMode.AUTO
      }
    context.cameraSettingsDataStore.edit { it[Keys.FLASH_MODE] = next.name }
  }

  suspend fun setAutoNightDetection(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.AUTO_NIGHT] = enabled }
  }

  suspend fun setNaturalColorCalibration(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.NATURAL_COLOR] = enabled }
  }

  suspend fun setGridEnabled(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.GRID_ENABLED] = enabled }
  }

  suspend fun setInstagramCopyEnabled(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.INSTAGRAM_COPY] = enabled }
  }

  suspend fun setLevelEnabled(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.LEVEL_ENABLED] = enabled }
  }

  suspend fun setVolumeShutterEnabled(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.VOLUME_SHUTTER] = enabled }
  }

  suspend fun setZebraEnabled(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.ZEBRA_ENABLED] = enabled }
  }

  suspend fun setHistogramEnabled(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.HISTOGRAM_ENABLED] = enabled }
  }

  suspend fun setHapticsEnabled(enabled: Boolean) {
    context.cameraSettingsDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
  }
}
