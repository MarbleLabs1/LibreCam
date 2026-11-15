package com.example.camera

import android.hardware.camera2.CameraCharacteristics
import android.os.Build
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import kotlin.math.atan

enum class LensRole(val label: String) {
  ULTRA_WIDE("0.5x"),
  MAIN("1x"),
  TELEPHOTO("2x"),
  FRONT("Frontal"),
}

data class CameraHardwareCapabilities(
  val hasBackCamera: Boolean = false,
  val hasFrontCamera: Boolean = false,
  val hasDedicatedUltraWideCamera: Boolean = false,
  val ultraWideCameraId: String? = null,
  val mainBackCameraId: String? = null,
  val telephotoCameraId: String? = null,
  val supportsZoomOutUltraWide: Boolean = false,
  val minZoomRatio: Float = 1f,
  val maxZoomRatio: Float = 4f,
  val supportsNightExtension: Boolean = false,
  val supportsHdrExtension: Boolean = false,
  val supportsRawCapture: Boolean = false,
  val supportsLowLightBoost: Boolean = false,
)

/**
 * Inspects device cameras via CameraX + Camera2Interop to discover physical lenses
 * (ultra-wide, main, telephoto, front), Extensions (Night/HDR), and RAW capability.
 */
object LensInventory {

  @OptIn(ExperimentalCamera2Interop::class)
  fun inspect(
    cameraProvider: ProcessCameraProvider,
    extensionsManager: ExtensionsManager?,
    lensFacing: Int,
  ): CameraHardwareCapabilities {
    val availableInfos = cameraProvider.availableCameraInfos
    val backInfos =
      availableInfos.filter { info ->
        Camera2CameraInfo.from(info).getCameraCharacteristic(CameraCharacteristics.LENS_FACING) ==
          CameraCharacteristics.LENS_FACING_BACK
      }
    val frontInfos =
      availableInfos.filter { info ->
        Camera2CameraInfo.from(info).getCameraCharacteristic(CameraCharacteristics.LENS_FACING) ==
          CameraCharacteristics.LENS_FACING_FRONT
      }

    val backFocalProfiles =
      backInfos.map { info ->
        val cam2 = Camera2CameraInfo.from(info)
        val eqFocal = estimate35mmFocalLength(cam2)
        Triple(info, cam2.cameraId, eqFocal)
      }

    // Identify main wide (~24-35mm) and any discrete ultra-wide (<21mm) or telephoto (>45mm)
    val mainEntry =
      backFocalProfiles
        .minByOrNull { (_, _, eq) -> kotlin.math.abs(eq - 26f) }
        ?: backFocalProfiles.firstOrNull()

    val ultraWideEntry =
      backFocalProfiles
        .filter { it.second != mainEntry?.second }
        .firstOrNull { (_, _, eq) -> eq in 8f..21f }

    val teleEntry =
      backFocalProfiles
        .filter { it.second != mainEntry?.second }
        .firstOrNull { (_, _, eq) -> eq >= 45f }

    val activeSelector =
      if (lensFacing == CameraSelector.LENS_FACING_FRONT && frontInfos.isNotEmpty()) {
        CameraSelector.DEFAULT_FRONT_CAMERA
      } else {
        CameraSelector.DEFAULT_BACK_CAMERA
      }

    val activeInfo =
      if (lensFacing == CameraSelector.LENS_FACING_FRONT && frontInfos.isNotEmpty()) {
        frontInfos.first()
      } else {
        mainEntry?.first ?: backInfos.firstOrNull()
      }

    val zoomState = activeInfo?.zoomState?.value
    val minZoom = zoomState?.minZoomRatio ?: 1f
    val maxZoom = zoomState?.maxZoomRatio ?: 4f

    val supportsNight =
      extensionsManager?.isExtensionAvailable(activeSelector, ExtensionMode.NIGHT) == true
    val supportsHdr =
      extensionsManager?.isExtensionAvailable(activeSelector, ExtensionMode.HDR) == true

    val supportsRaw =
      activeInfo?.let { info ->
        runCatching {
          val caps = ImageCapture.getImageCaptureCapabilities(info)
          caps.supportedOutputFormats.contains(ImageCapture.OUTPUT_FORMAT_RAW_JPEG) ||
            caps.supportedOutputFormats.contains(ImageCapture.OUTPUT_FORMAT_RAW)
        }.getOrDefault(false)
      } ?: false

    val supportsLlb =
      activeInfo?.let { info ->
        runCatching { info.isLowLightBoostSupported }.getOrDefault(false)
      } ?: false

    val hasZoomOutUltraWide =
      lensFacing == CameraSelector.LENS_FACING_BACK &&
        (minZoom < 0.9f || ultraWideEntry != null)

    return CameraHardwareCapabilities(
      hasBackCamera = backInfos.isNotEmpty(),
      hasFrontCamera = frontInfos.isNotEmpty(),
      hasDedicatedUltraWideCamera = ultraWideEntry != null,
      ultraWideCameraId = ultraWideEntry?.second,
      mainBackCameraId = mainEntry?.second,
      telephotoCameraId = teleEntry?.second,
      supportsZoomOutUltraWide = hasZoomOutUltraWide,
      minZoomRatio = if (ultraWideEntry != null && minZoom >= 1f) 0.5f else minZoom,
      maxZoomRatio = maxZoom.coerceAtLeast(2f),
      supportsNightExtension = supportsNight,
      supportsHdrExtension = supportsHdr,
      supportsRawCapture = supportsRaw,
      supportsLowLightBoost = supportsLlb,
    )
  }

  /**
   * Computes approximate 35mm equivalent focal length from focal length & physical sensor width.
   */
  @OptIn(ExperimentalCamera2Interop::class)
  private fun estimate35mmFocalLength(cam2: Camera2CameraInfo): Float {
    val focalLengths =
      cam2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
    val sensorSize =
      cam2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
    val focal = focalLengths?.firstOrNull() ?: return 26f
    val width = sensorSize?.width ?: return 26f
    if (width <= 0f || focal <= 0f) return 26f
    // 36mm full-frame horizontal sensor width reference for field-of-view classification
    return (36f * focal) / width
  }

  @OptIn(ExperimentalCamera2Interop::class)
  fun buildSelectorForCameraId(cameraId: String, lensFacing: Int): CameraSelector =
    CameraSelector.Builder()
      .requireLensFacing(lensFacing)
      .addCameraFilter { cameraInfos ->
        val matched =
          cameraInfos.filter { Camera2CameraInfo.from(it).cameraId == cameraId }
        matched.ifEmpty { cameraInfos }
      }
      .build()

  @OptIn(ExperimentalCamera2Interop::class)
  fun supportsHighQualityNoiseReduction(cameraInfo: CameraInfo): Boolean {
    val modes =
      Camera2CameraInfo.from(cameraInfo)
        .getCameraCharacteristic(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
        ?: return false
    return modes.contains(CameraCharacteristics.NOISE_REDUCTION_MODE_HIGH_QUALITY)
  }

  @OptIn(ExperimentalCamera2Interop::class)
  fun supportsOpticalStabilization(cameraInfo: CameraInfo): Boolean {
    val modes =
      Camera2CameraInfo.from(cameraInfo)
        .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        ?: return false
    return modes.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON)
  }
}
