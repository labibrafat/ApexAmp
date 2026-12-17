package com.labib.apexamp.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

@OptIn(UnstableApi::class)
class ApexAmpMediaService : MediaSessionService() {
  private var mediaSession: MediaSession? = null
  private var enginePlayer: NativeEnginePlayer? = null

  override fun onCreate() {
    super.onCreate()
    ensureNotificationChannel()
    val player = NativeEnginePlayer(Looper.getMainLooper(), applicationContext)
    enginePlayer = player
    mediaSession = MediaSession.Builder(this, player).build()
    setMediaNotificationProvider(
      DefaultMediaNotificationProvider.Builder(this)
        .setChannelId(CHANNEL_ID)
        .build(),
    )
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  override fun onDestroy() {
    mediaSession?.run {
      player.release()
      release()
    }
    mediaSession = null
    enginePlayer = null
    AudioEngineController.destroyHandle()
    super.onDestroy()
  }

  private fun ensureNotificationChannel() {
    val nm = getSystemService(NotificationManager::class.java)
    if (nm.getNotificationChannel(CHANNEL_ID) == null) {
      nm.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          "ApexAmp Playback",
          NotificationManager.IMPORTANCE_LOW,
        ),
      )
    }
  }

  companion object {
    private const val CHANNEL_ID = "apexamp_playback"
  }
}
