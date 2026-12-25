package com.sh1vvy.tarang

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

class MainActivity : ComponentActivity() {
  private var controller: ListenableFuture<MediaController>? = null
  private val askForMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val app = application as TarangApp
    setContent {
      val air by app.air.state.collectAsStateWithLifecycle()
      var hasKey by remember { mutableStateOf(app.key.isNotBlank()) }
      if (!hasKey) KeyScreen { app.key = it; hasKey = true }
      else StationScreen(
        air = air,
        onCall = {
          if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) app.air.call()
          else askForMic.launch(Manifest.permission.RECORD_AUDIO)
        },
        onHangUp = app.air::hangUp,
        onAsk = app.air::ask,
        onToggle = app.air::toggle,
        onNext = app.air::next,
        onLanguage = app.air::speakIn,
      )
    }
  }

  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    if (BuildConfig.DEBUG && intent.hasExtra("skipToEnd")) (application as TarangApp).air.skipToEnd()
    if (BuildConfig.DEBUG && intent.hasExtra("replayCall")) (application as TarangApp).air.replayCall()
  }

  // Holding a controller is what binds AirService, which then stays up on its own while music plays.
  override fun onStart() {
    super.onStart()
    controller = MediaController.Builder(this, SessionToken(this, ComponentName(this, AirService::class.java))).buildAsync()
  }

  override fun onStop() {
    (application as TarangApp).air.hangUp()
    controller?.let(MediaController::releaseFuture)
    controller = null
    super.onStop()
  }
}
