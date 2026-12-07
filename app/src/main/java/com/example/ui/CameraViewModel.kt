package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.camera.CameraController
import com.example.camera.CameraSessionState
import com.example.image.PhotoStorageManager
import com.example.image.SavedPhoto
import com.example.settings.CameraFlashMode
import com.example.settings.CameraSettings
import com.example.settings.CaptureAspectRatio
import com.example.settings.CaptureFormat
import com.example.settings.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FocusReticleUi(
  val x: Float,
  val y: Float,
  val visible: Boolean = true,
  val locked: Boolean = false,
)

data class CameraUiState(
  val hasCameraPermission: Boolean = false,
  val isCapturing: Boolean = false,
  val shutterPulseId: Long = 0L,
  val focusReticle: FocusReticleUi? = null,
  val showZoomSlider: Boolean = false,
  val showAdvancedSettings: Boolean = false,
  val showQuickGallery: Boolean = false,
  val recentPhotos: List<SavedPhoto> = emptyList(),
  val feedbackMessage: String? = null,
  val isErrorFeedback: Boolean = false,
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {

  private val settingsRepository = SettingsRepository(application)
  private val storageManager = PhotoStorageManager(application)
  val cameraController = CameraController(application, viewModelScope)

  val settings: StateFlow<CameraSettings> =
    settingsRepository.settings.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = CameraSettings(),
    )

  val sessionState: StateFlow<CameraSessionState> = cameraController.state

  private val _uiState = MutableStateFlow(CameraUiState())
  val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

  private var focusHideJob: Job? = null
  private var zoomSliderHideJob: Job? = null
  private var feedbackHideJob: Job? = null

  init {
    refreshRecentPhotos()
  }

  fun onPermissionResult(granted: Boolean) {
    _uiState.update { it.copy(hasCameraPermission = granted) }
  }

  fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
    if (!_uiState.value.hasCameraPermission) return
    viewModelScope.launch {
      cameraController.bindCamera(
        lifecycleOwner = lifecycleOwner,
        previewView = previewView,
        settings = settings.value,
      )
    }
  }

  fun rebindWithUpdatedSettings(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
    if (!_uiState.value.hasCameraPermission) return
    viewModelScope.launch {
      cameraController.bindCamera(
        lifecycleOwner = lifecycleOwner,
        previewView = previewView,
        settings = settings.value,
        lensFacing = sessionState.value.lensFacing,
      )
    }
  }

  fun toggleFrontBackCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
    val caps = sessionState.value.capabilities
    val currentFacing = sessionState.value.lensFacing
    val nextFacing =
      if (currentFacing == CameraSelector.LENS_FACING_BACK && caps.hasFrontCamera) {
        CameraSelector.LENS_FACING_FRONT
      } else if (caps.hasBackCamera) {
        CameraSelector.LENS_FACING_BACK
      } else {
        showMessage("Câmera alternativa não disponível neste aparelho.", isError = true)
        return
      }

    viewModelScope.launch {
      cameraController.bindCamera(
        lifecycleOwner = lifecycleOwner,
        previewView = previewView,
        settings = settings.value,
        lensFacing = nextFacing,
      )
    }
  }

  fun setZoomRatio(ratio: Float, animated: Boolean = false) {
    cameraController.setZoomRatio(ratio, animated)
  }

  fun revealZoomSliderTemporarily() {
    _uiState.update { it.copy(showZoomSlider = true) }
    zoomSliderHideJob?.cancel()
    zoomSliderHideJob =
      viewModelScope.launch {
        delay(3200)
        _uiState.update { it.copy(showZoomSlider = false) }
      }
  }

  fun tapToFocus(x: Float, y: Float, previewView: PreviewView) {
    _uiState.update {
      it.copy(focusReticle = FocusReticleUi(x = x, y = y, visible = true, locked = false))
    }
    cameraController.focusAt(x, y, previewView) { success ->
      _uiState.update { state ->
        state.copy(focusReticle = state.focusReticle?.copy(locked = success))
      }
    }
    scheduleFocusReticleHide()
  }

  fun setExposureIndex(index: Int) {
    cameraController.setExposureIndex(index)
    scheduleFocusReticleHide()
  }

  private fun scheduleFocusReticleHide() {
    focusHideJob?.cancel()
    focusHideJob =
      viewModelScope.launch {
        delay(3200)
        _uiState.update { it.copy(focusReticle = null) }
      }
  }

  fun cycleFlashMode() {
    val current = settings.value.flashMode
    val next =
      when (current) {
        CameraFlashMode.AUTO -> CameraFlashMode.ON
        CameraFlashMode.ON -> CameraFlashMode.OFF
        CameraFlashMode.OFF -> CameraFlashMode.AUTO
      }
    cameraController.updateFlashMode(next)
    viewModelScope.launch { settingsRepository.cycleFlashMode(current) }
  }

  private val captureInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

  fun capturePhoto(hasLegacyWritePermission: Boolean) {
    val capture = cameraController.imageCapture
    if (capture == null || !sessionState.value.isBound) {
      showMessage("Câmera ainda inicializando. Tente novamente.", isError = true)
      return
    }
    if (!captureInFlight.compareAndSet(false, true)) return

    val useRaw =
      settings.value.captureFormat == CaptureFormat.RAW_PLUS_JPEG &&
        sessionState.value.isRawActive

    _uiState.update {
      it.copy(isCapturing = true, shutterPulseId = System.currentTimeMillis())
    }

    viewModelScope.launch {
      try {
        val saved =
          storageManager.capturePhoto(
            imageCapture = capture,
            executor = cameraController.cameraExecutor,
            rawSupportedAndEnabled = useRaw,
            hasLegacyWritePermission = hasLegacyWritePermission,
          )
        _uiState.update { state ->
          val updatedList = (listOf(saved) + state.recentPhotos).distinctBy { it.uri }.take(24)
          state.copy(isCapturing = false, recentPhotos = updatedList)
        }
        if (settings.value.instagramCopyEnabled && saved.uri != android.net.Uri.EMPTY) {
          launch {
            val ig = storageManager.createInstagramCopy(saved.uri, saved.displayName.removeSuffix(".jpg"))
            if (ig == null) showMessage("Não foi possível criar a cópia para Instagram", isError = true)
          }
        }
      } catch (e: kotlinx.coroutines.CancellationException) {
        _uiState.update { it.copy(isCapturing = false) }
        throw e
      } catch (e: Exception) {
        _uiState.update { it.copy(isCapturing = false) }
        showMessage(
          e.localizedMessage ?: "Erro ao salvar foto. Verifique o armazenamento.",
          isError = true,
        )
      } finally {
        captureInFlight.set(false)
      }
    }
  }

  fun refreshRecentPhotos() {
    viewModelScope.launch {
      val loaded = storageManager.loadOwnedRecentPhotos()
      if (loaded.isNotEmpty()) {
        // Replace (not merge): photos deleted elsewhere must disappear from the quick gallery.
        _uiState.update { state -> state.copy(recentPhotos = loaded.take(24)) }
      }
    }
  }

  fun setAdvancedSettingsOpen(open: Boolean) {
    _uiState.update { it.copy(showAdvancedSettings = open) }
  }

  fun setQuickGalleryOpen(open: Boolean) {
    _uiState.update { it.copy(showQuickGallery = open) }
  }

  fun updateAspectRatio(aspectRatio: CaptureAspectRatio) {
    viewModelScope.launch { settingsRepository.updateAspectRatio(aspectRatio) }
  }

  fun updateCaptureFormat(format: CaptureFormat) {
    viewModelScope.launch { settingsRepository.updateCaptureFormat(format) }
  }

  fun setAutoNightDetection(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setAutoNightDetection(enabled) }
  }

  fun setNaturalColorCalibration(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setNaturalColorCalibration(enabled) }
  }

  fun setGridEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setGridEnabled(enabled) }
  }

  fun setInstagramCopyEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setInstagramCopyEnabled(enabled) }
  }

  fun setLevelEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setLevelEnabled(enabled) }
  }

  fun setVolumeShutterEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setVolumeShutterEnabled(enabled) }
  }

  fun setZebraEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setZebraEnabled(enabled) }
  }

  fun setHistogramEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setHistogramEnabled(enabled) }
  }

  fun setHapticsEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setHapticsEnabled(enabled) }
  }

  fun updateDisplayRotation(rotation: Int) {
    cameraController.updateDisplayRotation(rotation)
  }

  private fun showMessage(message: String, isError: Boolean) {
    _uiState.update { it.copy(feedbackMessage = message, isErrorFeedback = isError) }
    feedbackHideJob?.cancel()
    feedbackHideJob =
      viewModelScope.launch {
        delay(3000)
        _uiState.update { it.copy(feedbackMessage = null) }
      }
  }

  fun clearFeedback() {
    _uiState.update { it.copy(feedbackMessage = null) }
  }

  override fun onCleared() {
    super.onCleared()
    cameraController.release()
  }
}
