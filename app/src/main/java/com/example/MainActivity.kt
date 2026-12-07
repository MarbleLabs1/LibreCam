package com.example

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.CameraScreen
import com.example.ui.theme.CameraMinimalTheme

class MainActivity : ComponentActivity() {
  /** Set by the camera screen; returns true when the volume key was consumed as a shutter press. */
  var volumeShutterHandler: (() -> Boolean)? = null

  private var volumeDownConsumed = false

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val isVolume =
      event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
    if (isVolume) {
      when {
        event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 ->
          volumeDownConsumed = volumeShutterHandler?.invoke() == true
        // Holding the key repeats ACTION_DOWN, and ACTION_UP ends the press: keep swallowing both
        // so the system volume doesn't change during a shutter press.
        else -> if (volumeDownConsumed && event.action == KeyEvent.ACTION_UP) {
          volumeDownConsumed = false
          return true
        }
      }
      if (volumeDownConsumed) return true
    }
    return super.dispatchKeyEvent(event)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      CameraMinimalTheme {
        CameraScreen()
      }
    }
  }
}
