package com.example.settings

/**
 * Aspect ratio presets for photo capture and viewfinder framing.
 */
enum class CaptureAspectRatio(val label: String) {
  RATIO_4_3("4:3"),
  RATIO_16_9("16:9"),
}

/**
 * Preferred output encoding format.
 * RAW + JPEG is only used when hardware reports OUTPUT_FORMAT_RAW support.
 */
enum class CaptureFormat(val label: String) {
  JPEG_MAX("JPEG"),
  RAW_PLUS_JPEG("RAW + JPEG"),
}

/**
 * Flash behavior for still captures.
 */
enum class CameraFlashMode(val label: String) {
  AUTO("Auto"),
  ON("Ligado"),
  OFF("Desligado"),
}

/**
 * Persistent user preferences for Camera Minimal.
 * Defaults keep the experience completely automatic and distraction-free.
 */
data class CameraSettings(
  val aspectRatio: CaptureAspectRatio = CaptureAspectRatio.RATIO_4_3,
  val captureFormat: CaptureFormat = CaptureFormat.JPEG_MAX,
  val flashMode: CameraFlashMode = CameraFlashMode.AUTO,
  val autoNightDetection: Boolean = true,
  val naturalColorCalibration: Boolean = true,
  val gridEnabled: Boolean = false,
  val hapticsEnabled: Boolean = true,
  val histogramEnabled: Boolean = false,
  val zebraEnabled: Boolean = false,
  val levelEnabled: Boolean = false,
  val instagramCopyEnabled: Boolean = true,
  val volumeShutterEnabled: Boolean = true,
)
