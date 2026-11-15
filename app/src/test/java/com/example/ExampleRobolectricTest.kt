package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.image.PhotoStorageManager
import com.example.settings.CameraFlashMode
import com.example.settings.CameraSettings
import com.example.settings.CaptureAspectRatio
import com.example.settings.CaptureFormat
import com.example.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app_name matches Camera Minimal`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Camera Minimal", appName)
  }

  @Test
  fun `default settings enable automatic mode`() {
    val defaults = CameraSettings()
    assertEquals(CaptureAspectRatio.RATIO_4_3, defaults.aspectRatio)
    assertEquals(CaptureFormat.JPEG_MAX, defaults.captureFormat)
    assertEquals(CameraFlashMode.AUTO, defaults.flashMode)
    assertEquals(true, defaults.autoNightDetection)
    assertEquals(true, defaults.naturalColorCalibration)
    assertEquals(false, defaults.gridEnabled)
  }

  @Test
  fun `settings repository persists updates`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = SettingsRepository(context)
    repo.updateAspectRatio(CaptureAspectRatio.RATIO_16_9)
    repo.setGridEnabled(true)

    val updated = repo.settings.first()
    assertEquals(CaptureAspectRatio.RATIO_16_9, updated.aspectRatio)
    assertEquals(true, updated.gridEnabled)
  }

  @Test
  fun `photo storage manager builds valid output options`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = PhotoStorageManager(context)
    val (options, _) = storage.createJpegOutputOptions(hasLegacyWritePermission = false)
    assertNotNull(options)
  }
}
