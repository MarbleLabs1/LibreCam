package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.camera.ActiveSceneMode
import com.example.camera.CameraController
import com.example.camera.CameraSessionState
import com.example.settings.CameraFlashMode
import com.example.settings.CameraSettings
import com.example.ui.components.AdvancedSettingsSheet
import com.example.ui.components.QuickGallerySheet
import com.example.ui.theme.CameraBlack
import com.example.ui.theme.CameraOutline
import com.example.ui.theme.CameraSurface
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.FocusAmber
import com.example.ui.theme.HdrEmerald
import com.example.ui.theme.NightMoonBlue
import com.example.ui.theme.PillScrim
import com.example.ui.theme.ShutterWhite
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
  viewModel: CameraViewModel = viewModel(),
) {
  val context = LocalContext.current
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()

  var hasLegacyWritePermission by remember {
    mutableStateOf(checkLegacyWritePermission(context))
  }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
      onResult = { granted -> viewModel.onPermissionResult(granted) },
    )

  val legacyStorageLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
      onResult = { granted ->
        hasLegacyWritePermission = granted
        if (granted) viewModel.capturePhoto(hasLegacyWritePermission = true)
      },
    )

  val triggerShutter: () -> Unit = {
    if (settings.hapticsEnabled) {
      view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && !hasLegacyWritePermission) {
      legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    } else {
      viewModel.capturePhoto(hasLegacyWritePermission = hasLegacyWritePermission)
    }
  }
  val currentTrigger by rememberUpdatedState(triggerShutter)
  val volumeEnabled by rememberUpdatedState(
    settings.volumeShutterEnabled &&
      uiState.hasCameraPermission &&
      !uiState.showAdvancedSettings &&
      !uiState.showQuickGallery,
  )
  // Re-check the camera permission when coming back from system settings.
  DisposableEffect(lifecycleOwner) {
    val observer =
      androidx.lifecycle.LifecycleEventObserver { _, event ->
        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
          val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
              PackageManager.PERMISSION_GRANTED
          viewModel.onPermissionResult(granted)
          viewModel.refreshRecentPhotos()
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
  DisposableEffect(context) {
    val activity = context as? com.example.MainActivity
    activity?.volumeShutterHandler = { if (volumeEnabled) { currentTrigger(); true } else false }
    onDispose { activity?.volumeShutterHandler = null }
  }

  LaunchedEffect(Unit) {
    val hasCamera =
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    viewModel.onPermissionResult(hasCamera)
    if (!hasCamera) {
      cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  // Keep PreviewView reference stable across recompositions
  val previewView = remember(context) {
    PreviewView(context).apply {
      scaleType = PreviewView.ScaleType.FIT_CENTER
      implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }
  }

  // Listen to display rotation changes so saved JPEG/DNG EXIF orientation matches physical rotation
  DisposableEffect(context) {
    val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    val listener =
      object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
          previewView.display?.rotation?.let { viewModel.updateDisplayRotation(it) }
        }
      }
    displayManager.registerDisplayListener(listener, null)
    onDispose { displayManager.unregisterDisplayListener(listener) }
  }

  // Rebind camera when permission is granted or key capture settings change
  LaunchedEffect(
    uiState.hasCameraPermission,
    settings.aspectRatio,
    settings.captureFormat,
    settings.autoNightDetection,
    settings.naturalColorCalibration,
  ) {
    if (uiState.hasCameraPermission) {
      viewModel.rebindWithUpdatedSettings(lifecycleOwner, previewView)
    }
  }

  Box(modifier = Modifier.fillMaxSize().background(CameraBlack)) {
    when {
      !uiState.hasCameraPermission -> {
        PermissionGateScreen(
          onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
          onOpenAppSettings = { openAppSettings(context) },
        )
      }

      sessionState.errorMessage != null && !sessionState.isBound -> {
        CameraErrorScreen(
          message = sessionState.errorMessage ?: stringResource(R.string.camera_unavailable_description),
          onRetry = { viewModel.bindCamera(lifecycleOwner, previewView) },
        )
      }

      else -> {
        CameraViewfinderContent(
          previewView = previewView,
          uiState = uiState,
          sessionState = sessionState,
          settings = settings,
          onTapToFocus = { x, y -> viewModel.tapToFocus(x, y, previewView) },
          onPinchZoom = { ratio -> viewModel.setZoomRatio(ratio, animated = false) },
          onSelectZoomPill = { ratio ->
            if (settings.hapticsEnabled) {
              view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            viewModel.setZoomRatio(ratio, animated = true)
          },
          onRevealZoomSlider = { viewModel.revealZoomSliderTemporarily() },
          onSliderZoomChange = { ratio ->
            viewModel.revealZoomSliderTemporarily()
            viewModel.setZoomRatio(ratio, animated = false)
          },
          onExposureChange = { idx -> viewModel.setExposureIndex(idx) },
          onCycleFlash = { viewModel.cycleFlashMode() },
          onOpenSettings = { viewModel.setAdvancedSettingsOpen(true) },
          onOpenGallery = { viewModel.setQuickGalleryOpen(true) },
          onFlipCamera = {
            if (settings.hapticsEnabled) {
              view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
            viewModel.toggleFrontBackCamera(lifecycleOwner, previewView)
          },
          onShutterClick = triggerShutter,
        )
      }
    }

    // Transient feedback pill (e.g., storage errors)
    AnimatedVisibility(
      visible = uiState.feedbackMessage != null,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(220)),
      modifier =
        Modifier.align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 64.dp, start = 24.dp, end = 24.dp),
    ) {
      Surface(
        color = if (uiState.isErrorFeedback) ErrorCrimson.copy(alpha = 0.92f) else PillScrim,
        shape = RoundedCornerShape(50),
        modifier = Modifier.clickable { viewModel.clearFeedback() },
      ) {
        Text(
          text = uiState.feedbackMessage.orEmpty(),
          style = MaterialTheme.typography.labelMedium,
          color = TextPrimary,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
          textAlign = TextAlign.Center,
        )
      }
    }
  }

  if (uiState.showAdvancedSettings) {
    AdvancedSettingsSheet(
      settings = settings,
      capabilities = sessionState.capabilities,
      onAspectRatioChange = viewModel::updateAspectRatio,
      onFormatChange = viewModel::updateCaptureFormat,
      onAutoNightChange = viewModel::setAutoNightDetection,
      onNaturalColorChange = viewModel::setNaturalColorCalibration,
      onGridChange = viewModel::setGridEnabled,
      onHistogramChange = viewModel::setHistogramEnabled,
      onZebraChange = viewModel::setZebraEnabled,
      onLevelChange = viewModel::setLevelEnabled,
      onInstagramCopyChange = viewModel::setInstagramCopyEnabled,
      onVolumeShutterChange = viewModel::setVolumeShutterEnabled,
      onHapticsChange = viewModel::setHapticsEnabled,
      onDismiss = { viewModel.setAdvancedSettingsOpen(false) },
    )
  }

  if (uiState.showQuickGallery) {
    QuickGallerySheet(
      photos = uiState.recentPhotos,
      onDismiss = { viewModel.setQuickGalleryOpen(false) },
    )
  }
}

@Composable
private fun CameraViewfinderContent(
  previewView: PreviewView,
  uiState: CameraUiState,
  sessionState: CameraSessionState,
  settings: CameraSettings,
  onTapToFocus: (Float, Float) -> Unit,
  onPinchZoom: (Float) -> Unit,
  onSelectZoomPill: (Float) -> Unit,
  onRevealZoomSlider: () -> Unit,
  onSliderZoomChange: (Float) -> Unit,
  onExposureChange: (Int) -> Unit,
  onCycleFlash: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenGallery: () -> Unit,
  onFlipCamera: () -> Unit,
  onShutterClick: () -> Unit,
) {
  val currentZoom by rememberUpdatedState(sessionState.zoomRatio)
  val shutterAlpha = remember { Animatable(0f) }

  LaunchedEffect(uiState.shutterPulseId) {
    if (uiState.shutterPulseId > 0L) {
      shutterAlpha.snapTo(0.75f)
      shutterAlpha.animateTo(0f, animationSpec = tween(durationMillis = 190))
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(CameraBlack)) {
    // Full-screen CameraX PreviewView with touch focus & pinch-to-zoom
    AndroidView(
      factory = { previewView },
      modifier =
        Modifier.fillMaxSize()
          .pointerInput(sessionState.minZoomRatio, sessionState.maxZoomRatio) {
            detectTransformGestures { _, _, zoom, _ ->
              if (zoom != 1f) {
                onPinchZoom(currentZoom * zoom)
              }
            }
          }
          .pointerInput(Unit) {
            detectTapGestures { offset ->
              onTapToFocus(offset.x, offset.y)
            }
          },
    )

    // Optional minimalist rule-of-thirds composition grid
    if (settings.gridEnabled) {
      CompositionGridOverlay(modifier = Modifier.fillMaxSize())
    }

    // Optional horizon level (uses the accelerometer)
    if (settings.levelEnabled && hasAccelerometer(LocalContext.current)) {
      LevelIndicator(modifier = Modifier.align(Alignment.Center))
    }

    // Optional zebra stripes over blown-out highlights
    if (settings.zebraEnabled && sessionState.zebraCells.isNotEmpty()) {
      ZebraOverlay(cells = sessionState.zebraCells, modifier = Modifier.fillMaxSize())
    }

    // Optional live histogram with highlight/shadow clipping warning
    if (settings.histogramEnabled && sessionState.histogram.isNotEmpty()) {
      HistogramOverlay(
        histogram = sessionState.histogram,
        highlightClipPercent = sessionState.highlightClipPercent,
        shadowClipPercent = sessionState.shadowClipPercent,
        modifier =
          Modifier.align(Alignment.TopStart)
            .statusBarsPadding()
            .padding(start = 16.dp, top = 76.dp),
      )
    }

    // Subtle shutter blink animation
    if (shutterAlpha.value > 0.01f) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .alpha(shutterAlpha.value)
            .background(CameraBlack),
      )
    }

    // Tap-to-focus reticle + integrated iPhone-style exposure compensation slider
    uiState.focusReticle?.let { reticle ->
      FocusAndExposureOverlay(
        reticle = reticle,
        sessionState = sessionState,
        onExposureChange = onExposureChange,
        containerWidthPx = constraints.maxWidth.toFloat(),
        containerHeightPx = constraints.maxHeight.toFloat(),
      )
    }

    // Minimalist Top Floating Bar (Flash, Auto Status Badge, Optional Settings)
    Row(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Flash pill
      Surface(
        onClick = onCycleFlash,
        shape = CircleShape,
        color = PillScrim,
        modifier = Modifier.size(48.dp).testTag("flash_toggle_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          val (icon, tint) =
            when (settings.flashMode) {
              CameraFlashMode.AUTO -> Icons.Outlined.FlashAuto to TextPrimary
              CameraFlashMode.ON -> Icons.Outlined.FlashOn to FocusAmber
              CameraFlashMode.OFF -> Icons.Outlined.FlashOff to TextSecondary
            }
          Icon(
            imageVector = icon,
            contentDescription = stringResource(R.string.cd_flash_toggle),
            tint = tint,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      // Dynamic computational mode badge (shows only helpful minimal state)
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        when (sessionState.activeSceneMode) {
          ActiveSceneMode.NIGHT -> {
            StatusModePill(
              text = stringResource(R.string.mode_night),
              accentColor = NightMoonBlue,
              icon = Icons.Rounded.Nightlight,
            )
          }
          ActiveSceneMode.HDR -> {
            StatusModePill(
              text = stringResource(R.string.mode_hdr),
              accentColor = HdrEmerald,
              icon = null,
            )
          }
          ActiveSceneMode.AUTO -> {
            StatusModePill(
              text = stringResource(R.string.mode_auto),
              accentColor = TextPrimary,
              icon = null,
            )
          }
        }

        if (sessionState.isRawActive) {
          StatusModePill(
            text = "RAW",
            accentColor = FocusAmber,
            icon = null,
          )
        }
      }

      // Optional Advanced Settings trigger
      Surface(
        onClick = onOpenSettings,
        shape = CircleShape,
        color = PillScrim,
        modifier = Modifier.size(48.dp).testTag("advanced_settings_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Outlined.Tune,
            contentDescription = stringResource(R.string.cd_advanced_settings),
            tint = TextPrimary,
            modifier = Modifier.size(22.dp),
          )
        }
      }
    }

    // Bottom One-Handed Ergonomic Control Deck
    Column(
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .fillMaxWidth()
          .widthIn(max = 560.dp)
          .navigationBarsPadding()
          .padding(bottom = 20.dp, start = 20.dp, end = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Discrete expandable zoom slider
      AnimatedVisibility(
        visible = uiState.showZoomSlider && sessionState.maxZoomRatio > sessionState.minZoomRatio,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(200)),
      ) {
        Surface(
          color = PillScrim,
          shape = RoundedCornerShape(24.dp),
          modifier = Modifier.fillMaxWidth(0.86f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = formatZoomLabel(sessionState.zoomRatio),
              style = MaterialTheme.typography.labelMedium,
              color = FocusAmber,
              modifier = Modifier.width(42.dp),
            )
            Slider(
              value = sessionState.zoomRatio.coerceIn(
                sessionState.minZoomRatio,
                sessionState.maxZoomRatio.coerceAtMost(10f),
              ),
              onValueChange = onSliderZoomChange,
              valueRange =
                sessionState.minZoomRatio..sessionState.maxZoomRatio.coerceAtMost(10f),
              modifier = Modifier.weight(1f).testTag("zoom_slider"),
              colors =
                SliderDefaults.colors(
                  thumbColor = FocusAmber,
                  activeTrackColor = FocusAmber,
                  inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                ),
            )
          }
        }
      }

      // Lens selector pills (0.5x when ultra-wide exists, 1x, 2x when zoom >= 2x)
      if (sessionState.lensFacing == CameraSelector.LENS_FACING_BACK) {
        LensSelectorRow(
          sessionState = sessionState,
          onSelectZoom = onSelectZoomPill,
          onToggleZoomSlider = onRevealZoomSlider,
        )
      }

      // Shutter row: Gallery Thumbnail | Shutter Button | Flip Camera
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Quick Gallery Thumbnail
        val latestUri = uiState.recentPhotos.firstOrNull()?.uri
        Box(
          modifier =
            Modifier.size(52.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(CameraSurface)
              .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
              .clickable(onClick = onOpenGallery)
              .testTag("gallery_button")
              .semantics {
                contentDescription = "Abrir galeria"
              },
          contentAlignment = Alignment.Center,
        ) {
          if (latestUri != null && latestUri != Uri.EMPTY) {
            AsyncImage(
              model = latestUri,
              contentDescription = stringResource(R.string.cd_gallery_preview),
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              imageVector = Icons.Outlined.PhotoLibrary,
              contentDescription = stringResource(R.string.cd_gallery_preview),
              tint = TextSecondary,
              modifier = Modifier.size(24.dp),
            )
          }
        }

        // Central Circular Shutter Button
        ShutterButton(
          isCapturing = uiState.isCapturing,
          isNightMode = sessionState.activeSceneMode == ActiveSceneMode.NIGHT,
          onClick = onShutterClick,
        )

        // Switch Front/Back Camera Button
        var flipRotation by remember { mutableFloatStateOf(0f) }
        val animatedRotation by animateFloatAsState(
          targetValue = flipRotation,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          label = "flip_rotation",
        )
        Surface(
          onClick = {
            flipRotation += 180f
            onFlipCamera()
          },
          shape = CircleShape,
          color = PillScrim,
          enabled =
            sessionState.capabilities.hasFrontCamera && sessionState.capabilities.hasBackCamera,
          modifier = Modifier.size(52.dp).testTag("switch_camera_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Cameraswitch,
              contentDescription = stringResource(R.string.cd_switch_camera),
              tint = TextPrimary,
              modifier = Modifier.size(24.dp).rotate(animatedRotation),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LensSelectorRow(
  sessionState: CameraSessionState,
  onSelectZoom: (Float) -> Unit,
  onToggleZoomSlider: () -> Unit,
) {
  val presets = remember(sessionState.capabilities) {
    buildList {
      if (sessionState.capabilities.supportsZoomOutUltraWide) {
        add(sessionState.capabilities.minZoomRatio.coerceAtLeast(0.5f) to "0.5")
      }
      add(1.0f to "1")
      if (sessionState.capabilities.maxZoomRatio >= 2.0f) {
        add(2.0f to "2")
      }
    }
  }

  Surface(
    color = PillScrim,
    shape = RoundedCornerShape(50),
    modifier = Modifier.testTag("lens_selector_row"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      presets.forEach { (presetRatio, label) ->
        val isActive =
          when (label) {
            "0.5" -> sessionState.zoomRatio < 0.85f
            "1" -> sessionState.zoomRatio in 0.85f..1.55f
            "2" -> sessionState.zoomRatio > 1.55f
            else -> false
          }
        val pillSize by animateFloatAsState(
          targetValue = if (isActive) 1.06f else 0.94f,
          animationSpec = spring(stiffness = Spring.StiffnessMedium),
          label = "pill_scale",
        )
        val displayLabel =
          if (isActive && label != "0.5") {
            formatZoomLabel(sessionState.zoomRatio)
          } else {
            "${label}x"
          }

        Box(
          modifier =
            Modifier.size(width = 48.dp, height = 36.dp)
              .scale(pillSize)
              .clip(CircleShape)
              .background(
                if (isActive) Color.White.copy(alpha = 0.22f) else Color.Transparent,
              )
              .clickable {
                if (isActive) {
                  onToggleZoomSlider()
                } else {
                  onSelectZoom(presetRatio)
                }
              }
              .testTag("lens_pill_$label"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = displayLabel,
            fontSize = 12.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            color = if (isActive) FocusAmber else TextPrimary,
          )
        }
      }
    }
  }
}

@Composable
private fun ShutterButton(
  isCapturing: Boolean,
  isNightMode: Boolean,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val innerScale by animateFloatAsState(
    targetValue = if (isPressed || isCapturing) 0.84f else 1.0f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "shutter_scale",
  )

  Box(
    modifier =
      Modifier.size(78.dp)
        .clip(CircleShape)
        .border(width = 4.dp, color = ShutterWhite, shape = CircleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = !isCapturing,
          onClick = onClick,
        )
        .testTag("shutter_button")
        .semantics { contentDescription = "Tirar foto" },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(62.dp)
          .graphicsLayer {
            scaleX = innerScale
            scaleY = innerScale
          }
          .clip(CircleShape)
          .background(if (isNightMode) NightMoonBlue.copy(alpha = 0.92f) else ShutterWhite),
    )

    if (isCapturing) {
      CircularProgressIndicator(
        modifier = Modifier.size(70.dp),
        color = FocusAmber,
        strokeWidth = 3.dp,
      )
    }
  }
}

@Composable
private fun StatusModePill(
  text: String,
  accentColor: Color,
  icon: androidx.compose.ui.graphics.vector.ImageVector?,
) {
  Surface(
    color = PillScrim,
    shape = RoundedCornerShape(50),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(13.dp),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = accentColor,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

private fun hasAccelerometer(context: android.content.Context): Boolean =
  (context.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager)
    ?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) != null

@Composable
private fun LevelIndicator(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  var tilt by remember { mutableStateOf(0f) }
  DisposableEffect(context) {
    val sm = context.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager
    val sensor = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
    val listener =
      object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) {
          val angle = Math.toDegrees(Math.atan2(e.values[0].toDouble(), e.values[1].toDouble())).toFloat()
          // Fold into [-45, 45] so portrait and landscape both read as "level" near zero.
          val folded = ((angle + 45f) % 90f + 90f) % 90f - 45f
          tilt = tilt * 0.8f + folded * 0.2f
        }
        override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) = Unit
      }
    if (sensor != null) sm.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI)
    onDispose { sm?.unregisterListener(listener) }
  }
  val level = kotlin.math.abs(tilt) < 1f
  Canvas(modifier = modifier.size(120.dp, 24.dp).testTag("level_indicator")) {
    val color = if (level) HdrEmerald else Color.White.copy(alpha = 0.85f)
    rotate(degrees = -tilt) {
      drawLine(
        color = color,
        start = androidx.compose.ui.geometry.Offset(0f, size.height / 2),
        end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2),
        strokeWidth = 4f,
      )
    }
    drawLine(
      color = color.copy(alpha = 0.5f),
      start = androidx.compose.ui.geometry.Offset(size.width / 2 - 8f, size.height / 2),
      end = androidx.compose.ui.geometry.Offset(size.width / 2 + 8f, size.height / 2),
      strokeWidth = 2f,
    )
  }
}

@Composable
private fun ZebraOverlay(cells: List<Boolean>, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.testTag("zebra_overlay")) {
    val cols = CameraController.ZEBRA_COLS
    val rows = CameraController.ZEBRA_ROWS
    val cw = size.width / cols
    val ch = size.height / rows
    cells.forEachIndexed { i, hot ->
      if (!hot) return@forEachIndexed
      val x = (i % cols) * cw
      val y = (i / cols) * ch
      clipRect(left = x, top = y, right = x + cw, bottom = y + ch) {
        var d = -ch
        while (d < cw) {
          drawLine(
            color = FocusAmber.copy(alpha = 0.75f),
            start = androidx.compose.ui.geometry.Offset(x + d, y + ch),
            end = androidx.compose.ui.geometry.Offset(x + d + ch, y),
            strokeWidth = 3f,
          )
          d += 14f
        }
      }
    }
  }
}

@Composable
private fun HistogramOverlay(
  histogram: List<Float>,
  highlightClipPercent: Float,
  shadowClipPercent: Float,
  modifier: Modifier = Modifier,
) {
  val highlightWarn = highlightClipPercent >= 2f
  val shadowWarn = shadowClipPercent >= 2f
  Column(
    modifier =
      modifier
        .background(PillScrim, RoundedCornerShape(10.dp))
        .padding(horizontal = 8.dp, vertical = 6.dp)
        .testTag("histogram_overlay"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Canvas(modifier = Modifier.width(96.dp).height(40.dp)) {
      val barWidth = size.width / histogram.size
      histogram.forEachIndexed { i, v ->
        val h = size.height * v
        val tint =
          when {
            i == histogram.lastIndex && highlightWarn -> FocusAmber
            i == 0 && shadowWarn -> NightMoonBlue
            else -> Color.White.copy(alpha = 0.85f)
          }
        drawRect(
          color = tint,
          topLeft = androidx.compose.ui.geometry.Offset(i * barWidth, size.height - h),
          size = androidx.compose.ui.geometry.Size(barWidth * 0.8f, h),
        )
      }
    }
    Text(
      text =
        "☀ ${highlightClipPercent.toInt()}%  ◐ ${shadowClipPercent.toInt()}%",
      style = MaterialTheme.typography.labelSmall,
      color = if (highlightWarn || shadowWarn) FocusAmber else TextSecondary,
    )
  }
}

@Composable
private fun FocusAndExposureOverlay(
  reticle: FocusReticleUi,
  sessionState: CameraSessionState,
  onExposureChange: (Int) -> Unit,
  containerWidthPx: Float,
  containerHeightPx: Float,
) {
  val density = LocalDensity.current
  val reticleSizePx = with(density) { 74.dp.toPx() }
  // Keep the reticle plus the exposure bar fully on screen when tapping near the edges.
  val rowWidthPx = with(density) { 140.dp.toPx() }
  val rowHeightPx = with(density) { 130.dp.toPx() }
  val maxX = (containerWidthPx - rowWidthPx - 16f).coerceAtLeast(16f)
  val maxY = (containerHeightPx - rowHeightPx - 120f).coerceAtLeast(100f)
  val scale by animateFloatAsState(
    targetValue = if (reticle.locked) 0.94f else 1.06f,
    animationSpec = spring(stiffness = Spring.StiffnessMedium),
    label = "focus_reticle_scale",
  )

  Row(
    modifier =
      Modifier.offset {
        IntOffset(
          x = (reticle.x - reticleSizePx / 2f).roundToInt().coerceIn(16, maxX.roundToInt()),
          y = (reticle.y - reticleSizePx / 2f).roundToInt().coerceIn(100, maxY.roundToInt()),
        )
      },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Classic golden square focus frame
    Box(
      modifier =
        Modifier.size(74.dp)
          .scale(scale)
          .border(1.5.dp, FocusAmber, RoundedCornerShape(4.dp)),
    ) {
      // Subtle top/bottom/side cross-ticks
      Canvas(modifier = Modifier.fillMaxSize()) {
        val tick = 7.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawLine(FocusAmber, Offset(cx, 0f), Offset(cx, tick), strokeWidth = 2f)
        drawLine(FocusAmber, Offset(cx, size.height - tick), Offset(cx, size.height), strokeWidth = 2f)
        drawLine(FocusAmber, Offset(0f, cy), Offset(tick, cy), strokeWidth = 2f)
        drawLine(FocusAmber, Offset(size.width - tick, cy), Offset(size.width, cy), strokeWidth = 2f)
      }
    }

    // Exposure bias bar when hardware supports EV adjustment
    if (sessionState.exposureRange.upper > sessionState.exposureRange.lower) {
      Surface(
        color = PillScrim,
        shape = RoundedCornerShape(16.dp),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(
            imageVector = Icons.Rounded.WbSunny,
            contentDescription = null,
            tint = FocusAmber,
            modifier = Modifier.size(14.dp),
          )
          Slider(
            value = sessionState.exposureIndex.toFloat(),
            onValueChange = { onExposureChange(it.roundToInt()) },
            valueRange =
              sessionState.exposureRange.lower.toFloat()..sessionState.exposureRange.upper.toFloat(),
            modifier = Modifier.width(86.dp),
            colors =
              SliderDefaults.colors(
                thumbColor = FocusAmber,
                activeTrackColor = FocusAmber,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
              ),
          )
        }
      }
    }
  }
}

@Composable
private fun CompositionGridOverlay(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val lineColor = Color.White.copy(alpha = 0.22f)
    val stroke = 1.dp.toPx()
    val wThird = size.width / 3f
    val hThird = size.height / 3f
    drawLine(lineColor, Offset(wThird, 0f), Offset(wThird, size.height), strokeWidth = stroke)
    drawLine(lineColor, Offset(wThird * 2, 0f), Offset(wThird * 2, size.height), strokeWidth = stroke)
    drawLine(lineColor, Offset(0f, hThird), Offset(size.width, hThird), strokeWidth = stroke)
    drawLine(lineColor, Offset(0f, hThird * 2), Offset(size.width, hThird * 2), strokeWidth = stroke)
  }
}

@Composable
private fun PermissionGateScreen(
  onRequestPermission: () -> Unit,
  onOpenAppSettings: () -> Unit,
) {
  Column(
    modifier =
      Modifier.fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Surface(
      shape = CircleShape,
      color = CameraSurface,
      border = BorderStroke(1.dp, CameraOutline),
      modifier = Modifier.size(84.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Outlined.CameraAlt,
          contentDescription = null,
          tint = FocusAmber,
          modifier = Modifier.size(38.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(24.dp))
    Text(
      text = stringResource(R.string.permission_title),
      style = MaterialTheme.typography.headlineSmall,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = stringResource(R.string.permission_description),
      style = MaterialTheme.typography.bodyMedium,
      color = TextSecondary,
      textAlign = TextAlign.Center,
      modifier = Modifier.widthIn(max = 360.dp),
    )
    Spacer(modifier = Modifier.height(28.dp))
    Button(
      onClick = onRequestPermission,
      modifier = Modifier.fillMaxWidth().widthIn(max = 280.dp).height(50.dp).testTag("grant_permission_button"),
      colors = ButtonDefaults.buttonColors(containerColor = FocusAmber, contentColor = CameraBlack),
    ) {
      Text(
        text = stringResource(R.string.permission_grant_button),
        fontWeight = FontWeight.SemiBold,
      )
    }
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedButton(
      onClick = onOpenAppSettings,
      modifier = Modifier.fillMaxWidth().widthIn(max = 280.dp).height(48.dp),
      border = BorderStroke(1.dp, CameraOutline),
    ) {
      Text(text = stringResource(R.string.permission_open_settings), color = TextPrimary)
    }
  }
}

@Composable
private fun CameraErrorScreen(
  message: String,
  onRetry: () -> Unit,
) {
  Column(
    modifier =
      Modifier.fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Outlined.CameraAlt,
      contentDescription = null,
      tint = ErrorCrimson,
      modifier = Modifier.size(48.dp),
    )
    Spacer(modifier = Modifier.height(18.dp))
    Text(
      text = stringResource(R.string.camera_unavailable_title),
      style = MaterialTheme.typography.headlineSmall,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = TextSecondary,
      textAlign = TextAlign.Center,
      modifier = Modifier.widthIn(max = 340.dp),
    )
    Spacer(modifier = Modifier.height(24.dp))
    Button(
      onClick = onRetry,
      modifier = Modifier.height(48.dp).testTag("retry_camera_button"),
      colors = ButtonDefaults.buttonColors(containerColor = FocusAmber, contentColor = CameraBlack),
    ) {
      Text(text = stringResource(R.string.retry_button), fontWeight = FontWeight.SemiBold)
    }
  }
}

private fun formatZoomLabel(ratio: Float): String {
  return if (ratio < 1f) {
    String.format(Locale.US, "%.1fx", ratio)
  } else if (absDiff(ratio, ratio.roundToInt().toFloat()) < 0.08f) {
    "${ratio.roundToInt()}x"
  } else {
    String.format(Locale.US, "%.1fx", ratio)
  }
}

private fun absDiff(a: Float, b: Float): Float = kotlin.math.abs(a - b)

private fun checkLegacyWritePermission(context: Context): Boolean {
  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    true
  } else {
    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
      PackageManager.PERMISSION_GRANTED
  }
}

private fun openAppSettings(context: Context) {
  val intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = Uri.fromParts("package", context.packageName, null)
    }
  runCatching { context.startActivity(intent) }
}
