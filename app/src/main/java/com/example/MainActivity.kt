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

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val isVolume =
      event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
    if (isVolume) {
      if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
        if (volumeShutterHandler?.invoke() == true) return true
      } else if (volumeShutterHandler != null && event.action == KeyEvent.ACTION_UP) {
        // Swallow the matching key-up only while the shutter handler is active.
        return super.dispatchKeyEvent(event)
      }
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
