package com.example.camera

import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import android.util.Log
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.settings.CameraFlashMode
import com.example.settings.CameraSettings
import com.example.settings.CaptureAspectRatio
import com.example.settings.CaptureFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class ActiveSceneMode {
  AUTO,
  HDR,
  NIGHT,
}

data class CameraSessionState(
  val isBound: Boolean = false,
  val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
  val activeLensRole: LensRole = LensRole.MAIN,
  val zoomRatio: Float = 1f,
  val minZoomRatio: Float = 1f,
  val maxZoomRatio: Float = 4f,
  val capabilities: CameraHardwareCapabilities = CameraHardwareCapabilities(),
  val activeSceneMode: ActiveSceneMode = ActiveSceneMode.AUTO,
  val isLowLight: Boolean = false,
  val sceneLuma: Float = 128f,
  /** 32 normalized luma bins (0..1, tallest bin = 1) for the live histogram. */
  val histogram: List<Float> = emptyList(),
  val highlightClipPercent: Float = 0f,
  val shadowClipPercent: Float = 0f,
  /** ZEBRA_COLS x ZEBRA_ROWS upright cells (row-major); true = blown highlights. */
  val zebraCells: List<Boolean> = emptyList(),
  val exposureRange: Range<Int> = Range(0, 0),
  val exposureIndex: Int = 0,
  val exposureStep: Float = 0f,
  val isRawActive: Boolean = false,
  val errorMessage: String? = null,
)

/**
 * Coordinates CameraX lifecycle, automatic lens selection, Camera2Interop calibration,
 * low-light analysis, touch metering, and smooth zoom transitions.
 */
class CameraController(
  private val context: Context,
  private val scope: CoroutineScope,
) {
  companion object {
    private const val TAG = "CameraController"
    private const val LOW_LIGHT_ENTER_LUMA = 40f
    private const val LOW_LIGHT_EXIT_LUMA = 68f
    private const val ANALYSIS_INTERVAL_MS = 650L
    private const val NIGHT_HYSTERESIS_MS = 1800L
    private const val HISTOGRAM_BINS = 32
    private const val NIGHT_EXIT_LUMA = 110f
    private const val NIGHT_REBIND_COOLDOWN_MS = 8000L
    const val ZEBRA_COLS = 12
    const val ZEBRA_ROWS = 16
  }

  private val mainExecutor = ContextCompat.getMainExecutor(context)
  val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

  private var cameraProvider: ProcessCameraProvider? = null
  private var extensionsManager: ExtensionsManager? = null
  private var camera: Camera? = null
  private var preview: Preview? = null
  var imageCapture: ImageCapture? = null
    private set
  private var imageAnalysis: ImageAnalysis? = null
  @Volatile private var lastNightRebindAt = 0L

  private var currentPreviewView: PreviewView? = null
  private var currentLifecycleOwner: LifecycleOwner? = null
  private var currentSettings: CameraSettings = CameraSettings()
  private var usingDedicatedUltraWide = false
  private var zoomAnimJob: Job? = null
  private var lastAnalysisTimestamp = 0L
  private var lowLightCandidateSince = 0L
  private var brightCandidateSince = 0L

  private val _state = MutableStateFlow(CameraSessionState())
  val state: StateFlow<CameraSessionState> = _state.asStateFlow()

  suspend fun bindCamera(
    lifecycleOwner: LifecycleOwner,
    previewView: PreviewView,
    settings: CameraSettings,
    lensFacing: Int = _state.value.lensFacing,
  ) {
    currentLifecycleOwner = lifecycleOwner
    currentPreviewView = previewView
    currentSettings = settings

    try {
      val provider =
        cameraProvider
          ?: ProcessCameraProvider.getInstance(context).awaitOn(mainExecutor).also {
            cameraProvider = it
          }

      val extManager =
        extensionsManager
          ?: runCatching {
            ExtensionsManager.getInstanceAsync(context, provider).awaitOn(mainExecutor)
          }
            .getOrNull()
            ?.also { extensionsManager = it }

      val caps = LensInventory.inspect(provider, extManager, lensFacing)
      val effectiveFacing =
        when {
          lensFacing == CameraSelector.LENS_FACING_BACK && caps.hasBackCamera ->
            CameraSelector.LENS_FACING_BACK
          lensFacing == CameraSelector.LENS_FACING_FRONT && caps.hasFrontCamera ->
            CameraSelector.LENS_FACING_FRONT
          caps.hasBackCamera -> CameraSelector.LENS_FACING_BACK
          caps.hasFrontCamera -> CameraSelector.LENS_FACING_FRONT
          else -> {
            _state.update {
              it.copy(
                isBound = false,
                capabilities = caps,
                errorMessage = "Nenhuma câmera detectada neste dispositivo.",
              )
            }
            return
          }
        }

      bindUseCasesInternal(
        provider = provider,
        extManager = extManager,
        lifecycleOwner = lifecycleOwner,
        previewView = previewView,
        settings = settings,
        caps = caps,
        lensFacing = effectiveFacing,
        useDedicatedUltraWide =
          usingDedicatedUltraWide &&
            effectiveFacing == CameraSelector.LENS_FACING_BACK &&
            caps.hasDedicatedUltraWideCamera,
        desiredZoomAfterBind =
          if (effectiveFacing != _state.value.lensFacing) 1f else _state.value.zoomRatio,
      )
    } catch (e: Exception) {
      Log.e(TAG, "Failed to bind camera", e)
      _state.update {
        it.copy(
          isBound = false,
          errorMessage = e.localizedMessage ?: "Não foi possível iniciar a câmera.",
        )
      }
    }
  }

  @OptIn(ExperimentalCamera2Interop::class)
  private fun bindUseCasesInternal(
    provider: ProcessCameraProvider,
    extManager: ExtensionsManager?,
    lifecycleOwner: LifecycleOwner,
    previewView: PreviewView,
    settings: CameraSettings,
    caps: CameraHardwareCapabilities,
    lensFacing: Int,
    useDedicatedUltraWide: Boolean,
    desiredZoomAfterBind: Float,
  ) {
    usingDedicatedUltraWide = useDedicatedUltraWide

    // Base selector picks main back camera, dedicated ultra-wide, or front camera
    val baseSelector =
      when {
        lensFacing == CameraSelector.LENS_FACING_FRONT -> CameraSelector.DEFAULT_FRONT_CAMERA
        useDedicatedUltraWide && caps.ultraWideCameraId != null ->
          LensInventory.buildSelectorForCameraId(caps.ultraWideCameraId, lensFacing)
        caps.mainBackCameraId != null ->
          LensInventory.buildSelectorForCameraId(caps.mainBackCameraId, lensFacing)
        else -> CameraSelector.DEFAULT_BACK_CAMERA
      }

    val rawRequestedAndSupported =
      settings.captureFormat == CaptureFormat.RAW_PLUS_JPEG && caps.supportsRawCapture

    // Extensions (Night / HDR) cannot be combined with RAW output
    val targetSceneMode =
      when {
        rawRequestedAndSupported -> ActiveSceneMode.AUTO
        settings.autoNightDetection && _state.value.isLowLight && caps.supportsNightExtension ->
          ActiveSceneMode.NIGHT
        caps.supportsHdrExtension && settings.naturalColorCalibration -> ActiveSceneMode.HDR
        else -> ActiveSceneMode.AUTO
      }

    val finalSelector =
      if (extManager != null && !useDedicatedUltraWide) {
        when (targetSceneMode) {
          ActiveSceneMode.NIGHT ->
            if (extManager.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT)) {
              extManager.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.NIGHT)
            } else baseSelector
          ActiveSceneMode.HDR ->
            if (extManager.isExtensionAvailable(baseSelector, ExtensionMode.HDR)) {
              extManager.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.HDR)
            } else baseSelector
          ActiveSceneMode.AUTO -> baseSelector
        }
      } else {
        baseSelector
      }

    val aspectStrategy =
      when (settings.aspectRatio) {
        CaptureAspectRatio.RATIO_4_3 -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        CaptureAspectRatio.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
      }

    val resolutionSelector =
      ResolutionSelector.Builder()
        .setAspectRatioStrategy(aspectStrategy)
        .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
        .build()

    val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0

    val previewBuilder =
      Preview.Builder()
        .setResolutionSelector(resolutionSelector)
        .setTargetRotation(rotation)

    // Apply natural color & computational noise reduction via Camera2Interop
    val captureBuilder =
      ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        .setResolutionSelector(resolutionSelector)
        .setJpegQuality(95)
        .setFlashMode(mapFlashMode(settings.flashMode))
        .setTargetRotation(rotation)

    if (rawRequestedAndSupported) {
      captureBuilder.setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW_JPEG)
    }

    if (settings.naturalColorCalibration) {
      applyNaturalCalibration(captureBuilder)
    }

    val analysisBuilder =
      ImageAnalysis.Builder()
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .setTargetRotation(rotation)

    val builtPreview = previewBuilder.build().also {
      it.surfaceProvider = previewView.surfaceProvider
    }
    val builtCapture = captureBuilder.build()
    val builtAnalysis =
      analysisBuilder.build().also { analysis ->
        analysis.setAnalyzer(cameraExecutor) { image -> analyzeFrameLuma(image) }
      }

    provider.unbindAll()

    val boundCamera =
      try {
        provider.bindToLifecycle(
          lifecycleOwner,
          finalSelector,
          builtPreview,
          builtCapture,
          builtAnalysis,
        )
      } catch (e: Exception) {
        // Fallback without ImageAnalysis if device has strict stream combination limits
        Log.w(TAG, "Rebinding without ImageAnalysis due to stream limit", e)
        provider.unbindAll()
        provider.bindToLifecycle(lifecycleOwner, finalSelector, builtPreview, builtCapture)
      }

    camera = boundCamera
    preview = builtPreview
    imageCapture = builtCapture
    imageAnalysis = builtAnalysis

    // Enable hardware Low-Light Boost if supported & low light is active
    if (settings.autoNightDetection && _state.value.isLowLight && caps.supportsLowLightBoost) {
      runCatching { boundCamera.cameraControl.enableLowLightBoostAsync(true) }
    }

    // Apply requested zoom safely within the bound camera's physical bounds
    val zoomState = boundCamera.cameraInfo.zoomState.value
    val boundMin = zoomState?.minZoomRatio ?: 1f
    val boundMax = zoomState?.maxZoomRatio ?: 4f
    val targetRatio =
      if (useDedicatedUltraWide) {
        1f
      } else {
        desiredZoomAfterBind.coerceIn(boundMin, boundMax)
      }
    boundCamera.cameraControl.setZoomRatio(targetRatio)

    val exposureState = boundCamera.cameraInfo.exposureState
    val displayRole =
      when {
        lensFacing == CameraSelector.LENS_FACING_FRONT -> LensRole.FRONT
        useDedicatedUltraWide || targetRatio < 0.85f -> LensRole.ULTRA_WIDE
        targetRatio >= 1.9f -> LensRole.TELEPHOTO
        else -> LensRole.MAIN
      }

    _state.update {
      it.copy(
        isBound = true,
        lensFacing = lensFacing,
        activeLensRole = displayRole,
        zoomRatio = if (useDedicatedUltraWide) 0.5f else targetRatio,
        minZoomRatio = caps.minZoomRatio,
        maxZoomRatio = caps.maxZoomRatio,
        capabilities = caps,
        activeSceneMode = targetSceneMode,
        exposureRange = exposureState.exposureCompensationRange,
        exposureIndex = exposureState.exposureCompensationIndex,
        exposureStep = exposureState.exposureCompensationStep.toFloat(),
        isRawActive = rawRequestedAndSupported,
        errorMessage = null,
      )
    }
  }

  @OptIn(ExperimentalCamera2Interop::class)
  private fun applyNaturalCalibration(builder: ImageCapture.Builder) {
    val extender = Camera2Interop.Extender(builder)
    extender.setCaptureRequestOption(
      CaptureRequest.CONTROL_AWB_MODE,
      CaptureRequest.CONTROL_AWB_MODE_AUTO,
    )
    extender.setCaptureRequestOption(
      CaptureRequest.CONTROL_AF_MODE,
      CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
    )
    // Avoid aggressive artificial oversharpening; favor natural edge rendering
    extender.setCaptureRequestOption(
      CaptureRequest.EDGE_MODE,
      CaptureRequest.EDGE_MODE_FAST,
    )
    extender.setCaptureRequestOption(
      CaptureRequest.NOISE_REDUCTION_MODE,
      CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY,
    )
  }

  private fun mapFlashMode(mode: CameraFlashMode): Int =
    when (mode) {
      CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
      CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
      CameraFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
    }

  /**
   * Computes average Y-plane luma at ~1.5 Hz to automatically detect low-light scenes.
   */
  private fun analyzeFrameLuma(image: ImageProxy) {
    try {
      val now = SystemClock.elapsedRealtime()
      if (now - lastAnalysisTimestamp < ANALYSIS_INTERVAL_MS) return
      lastAnalysisTimestamp = now

      val yPlane = image.planes.firstOrNull() ?: return
      val buffer = yPlane.buffer
      val step = 8 // Subsample stride (pixels) for minimal CPU overhead
      var sum = 0L
      var count = 0
      val limit = buffer.limit()
      val bins = IntArray(HISTOGRAM_BINS)
      var highlights = 0
      var shadows = 0
      val rowStride = yPlane.rowStride
      val pixelStride = yPlane.pixelStride
      var row = 0
      while (row < image.height) {
        var col = 0
        while (col < image.width) {
          val pos = row * rowStride + col * pixelStride
          if (pos < limit) {
            val y = buffer.get(pos).toInt() and 0xFF
            sum += y
            bins[y * HISTOGRAM_BINS / 256]++
            if (y >= 250) highlights++
            if (y <= 5) shadows++
            count++
          }
          col += step
        }
        row += step
      }
      if (count == 0) return
      val zebra =
        if (currentSettings.zebraEnabled) {
          computeZebraCells(buffer, image.width, image.height, yPlane.rowStride,
            yPlane.pixelStride, image.imageInfo.rotationDegrees)
        } else {
          emptyList()
        }
      val tallest = (bins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
      val normalized = bins.map { it / tallest }
      val highlightPct = highlights * 100f / count
      val shadowPct = shadows * 100f / count
      _state.update {
        it.copy(
          histogram = normalized,
          highlightClipPercent = highlightPct,
          shadowClipPercent = shadowPct,
          zebraCells = zebra,
        )
      }
      val avgLuma = sum.toFloat() / count.toFloat()
      val currentlyLowLight = _state.value.isLowLight

      if (!currentlyLowLight && avgLuma < LOW_LIGHT_ENTER_LUMA) {
        if (lowLightCandidateSince == 0L) lowLightCandidateSince = now
        brightCandidateSince = 0L
        if (now - lowLightCandidateSince >= NIGHT_HYSTERESIS_MS) {
          onLowLightChanged(true, avgLuma)
        } else {
          _state.update { it.copy(sceneLuma = avgLuma) }
        }
      } else if (currentlyLowLight && avgLuma > exitLumaThreshold()) {
        if (brightCandidateSince == 0L) brightCandidateSince = now
        lowLightCandidateSince = 0L
        if (now - brightCandidateSince >= NIGHT_HYSTERESIS_MS) {
          onLowLightChanged(false, avgLuma)
        } else {
          _state.update { it.copy(sceneLuma = avgLuma) }
        }
      } else {
        lowLightCandidateSince = 0L
        brightCandidateSince = 0L
        _state.update { it.copy(sceneLuma = avgLuma) }
      }
    } catch (e: Exception) {
      Log.w(TAG, "Frame analysis failed", e)
    } finally {
      image.close()
    }
  }

  /**
   * Flags upright grid cells where most sampled pixels are blown out (Y >= 250).
   * The analysis frame is in sensor orientation, so cells are mapped through [rotation].
   */
  private fun computeZebraCells(
    buffer: java.nio.ByteBuffer,
    width: Int,
    height: Int,
    rowStride: Int,
    pixelStride: Int,
    rotation: Int,
  ): List<Boolean> {
    val samples = 4
    val out = ArrayList<Boolean>(ZEBRA_COLS * ZEBRA_ROWS)
    for (row in 0 until ZEBRA_ROWS) {
      for (col in 0 until ZEBRA_COLS) {
        var hot = 0
        for (sy in 0 until samples) {
          for (sx in 0 until samples) {
            val u = (col + (sx + 0.5f) / samples) / ZEBRA_COLS
            val v = (row + (sy + 0.5f) / samples) / ZEBRA_ROWS
            val (nx, ny) =
              when (rotation) {
                90 -> v to (1f - u)
                180 -> (1f - u) to (1f - v)
                270 -> (1f - v) to u
                else -> u to v
              }
            val px = (nx * (width - 1)).toInt().coerceIn(0, width - 1)
            val py = (ny * (height - 1)).toInt().coerceIn(0, height - 1)
            val pos = py * rowStride + px * pixelStride
            if (pos < buffer.limit() && (buffer.get(pos).toInt() and 0xFF) >= 250) hot++
          }
        }
        out.add(hot * 2 >= samples * samples)
      }
    }
    return out
  }

  /** While the NIGHT extension brightens the preview, require a much brighter scene to leave it. */
  private fun exitLumaThreshold(): Float =
    if (_state.value.activeSceneMode == ActiveSceneMode.NIGHT) NIGHT_EXIT_LUMA else LOW_LIGHT_EXIT_LUMA

  private fun onLowLightChanged(isLow: Boolean, luma: Float) {
    _state.update { it.copy(isLowLight = isLow, sceneLuma = luma) }
    val cam = camera ?: return
    val caps = _state.value.capabilities
    if (currentSettings.autoNightDetection && caps.supportsLowLightBoost) {
      scope.launch(Dispatchers.Main) {
        runCatching { cam.cameraControl.enableLowLightBoostAsync(isLow) }
      }
    } else if (currentSettings.autoNightDetection && caps.supportsNightExtension && !caps.supportsLowLightBoost) {
      // Smoothly rebind to ExtensionMode.NIGHT when hardware uses Vendor Extensions instead of LLB
      val inNight = _state.value.activeSceneMode == ActiveSceneMode.NIGHT
      if (inNight == isLow) return // already in the right mode: no rebind needed
      val now = SystemClock.elapsedRealtime()
      if (now - lastNightRebindAt < NIGHT_REBIND_COOLDOWN_MS) return
      lastNightRebindAt = now
      val owner = currentLifecycleOwner ?: return
      val previewView = currentPreviewView ?: return
      scope.launch(Dispatchers.Main) {
        bindCamera(owner, previewView, currentSettings, _state.value.lensFacing)
      }
    }
  }

  /**
   * Sets zoom smoothly or directly, automatically switching between ultra-wide and main lens
   * on devices with discrete physical camera IDs.
   */
  fun setZoomRatio(targetRatio: Float, animated: Boolean = false) {
    val cam = camera ?: return
    val caps = _state.value.capabilities
    val clamped = targetRatio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)

    // Handle devices where ultra-wide is a separate physical CameraSelector
    if (_state.value.lensFacing == CameraSelector.LENS_FACING_BACK &&
      caps.hasDedicatedUltraWideCamera &&
      (cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f) >= 1f
    ) {
      if (clamped < 0.85f && !usingDedicatedUltraWide) {
        switchPhysicalUltraWide(true)
        return
      } else if (clamped >= 0.92f && usingDedicatedUltraWide) {
        switchPhysicalUltraWide(false, targetZoom = clamped)
        return
      }
    }

    zoomAnimJob?.cancel()
    if (!animated) {
      applyZoomImmediate(cam, clamped)
      return
    }

    val start = _state.value.zoomRatio
    if (abs(start - clamped) < 0.02f) {
      applyZoomImmediate(cam, clamped)
      return
    }

    zoomAnimJob =
      scope.launch(Dispatchers.Main) {
        val steps = 12
        val stepDelay = 14L
        for (i in 1..steps) {
          val fraction = i.toFloat() / steps.toFloat()
          // Ease-out cubic interpolation for fluid lens transition
          val eased = 1f - (1f - fraction) * (1f - fraction) * (1f - fraction)
          val value = start + (clamped - start) * eased
          applyZoomImmediate(cam, value)
          delay(stepDelay)
        }
      }
  }

  private fun applyZoomImmediate(cam: Camera, ratio: Float) {
    val zoomState = cam.cameraInfo.zoomState.value ?: return
    val hardwareRatio = ratio.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
    cam.cameraControl.setZoomRatio(hardwareRatio)
    val role =
      when {
        _state.value.lensFacing == CameraSelector.LENS_FACING_FRONT -> LensRole.FRONT
        hardwareRatio < 0.85f || usingDedicatedUltraWide -> LensRole.ULTRA_WIDE
        hardwareRatio >= 1.9f -> LensRole.TELEPHOTO
        else -> LensRole.MAIN
      }
    _state.update { it.copy(zoomRatio = if (usingDedicatedUltraWide) 0.5f else hardwareRatio, activeLensRole = role) }
  }

  private fun switchPhysicalUltraWide(enableUltraWide: Boolean, targetZoom: Float = 1f) {
    val provider = cameraProvider ?: return
    val owner = currentLifecycleOwner ?: return
    val previewView = currentPreviewView ?: return
    bindUseCasesInternal(
      provider = provider,
      extManager = extensionsManager,
      lifecycleOwner = owner,
      previewView = previewView,
      settings = currentSettings,
      caps = _state.value.capabilities,
      lensFacing = _state.value.lensFacing,
      useDedicatedUltraWide = enableUltraWide,
      desiredZoomAfterBind = targetZoom,
    )
  }

  fun updateFlashMode(mode: CameraFlashMode) {
    currentSettings = currentSettings.copy(flashMode = mode)
    imageCapture?.flashMode = mapFlashMode(mode)
  }

  fun updateDisplayRotation(rotation: Int) {
    preview?.targetRotation = rotation
    imageCapture?.targetRotation = rotation
    imageAnalysis?.targetRotation = rotation
  }

  fun focusAt(x: Float, y: Float, previewView: PreviewView, onResult: (Boolean) -> Unit = {}) {
    val cam = camera ?: return
    val point = previewView.meteringPointFactory.createPoint(x, y)
    val action =
      FocusMeteringAction.Builder(
        point,
        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB,
      )
        .setAutoCancelDuration(4, TimeUnit.SECONDS)
        .build()
    val future = cam.cameraControl.startFocusAndMetering(action)
    future.addListener(
      {
        val success = runCatching { future.get().isFocusSuccessful }.getOrDefault(true)
        onResult(success)
      },
      mainExecutor,
    )
  }

  fun setExposureIndex(index: Int) {
    val cam = camera ?: return
    val range = cam.cameraInfo.exposureState.exposureCompensationRange
    val clamped = index.coerceIn(range.lower, range.upper)
    cam.cameraControl.setExposureCompensationIndex(clamped)
    _state.update { it.copy(exposureIndex = clamped) }
  }

  fun release() {
    zoomAnimJob?.cancel()
    // Stop the analyzer first so an in-flight frame can't hit a shut-down executor.
    imageAnalysis?.clearAnalyzer()
    cameraProvider?.unbindAll()
    cameraExecutor.shutdown()
  }
}
