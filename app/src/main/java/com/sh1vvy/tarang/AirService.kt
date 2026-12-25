package com.sh1vvy.tarang

import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Keeps the station on air with the app off screen, and gives the lock screen its controls. */
class AirService : MediaSessionService() {
  private var session: MediaSession? = null

  override fun onCreate() {
    super.onCreate()
    session = MediaSession.Builder(this, (application as TarangApp).air.music).build()
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

  override fun onTaskRemoved(rootIntent: Intent?) {
    if (session?.player?.isPlaying != true) stopSelf()
  }

  override fun onDestroy() {
    session?.release()
    session = null
    super.onDestroy()
  }
}
