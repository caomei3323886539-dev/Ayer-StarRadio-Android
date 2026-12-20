package com.ayer.starradio.playback

import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.ayer.starradio.widget.StarRadioWidgetProvider

/** 后台播放服务：Media3 MediaSessionService + ExoPlayer，并实时同步桌面播放小组件。 */
class StarRadioPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    private val widgetSyncListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = pushWidgetState()
        override fun onIsPlayingChanged(isPlaying: Boolean) = pushWidgetState()
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = pushWidgetState()
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, extractorsFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(widgetSyncListener)
        mediaSession = MediaSession.Builder(this, player).build()
        pushWidgetState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = mediaSession?.player
        when (intent?.action) {
            StarRadioWidgetProvider.ACTION_TOGGLE_PLAY -> {
                if (player != null && player.mediaItemCount > 0) {
                    if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
                        player.pause()
                    } else {
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        if (player.playbackState == Player.STATE_ENDED) player.seekTo(player.currentMediaItemIndex, 0L)
                        player.play()
                    }
                    pushWidgetState()
                }
            }
            StarRadioWidgetProvider.ACTION_NEXT -> {
                if (player != null && player.mediaItemCount > 0) {
                    if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                    else player.seekTo(0, 0L)
                    pushWidgetState()
                }
            }
            StarRadioWidgetProvider.ACTION_PREV -> {
                if (player != null && player.mediaItemCount > 0) {
                    if (player.currentPosition > 3_000L || !player.hasPreviousMediaItem()) player.seekTo(0L)
                    else player.seekToPreviousMediaItem()
                    pushWidgetState()
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.removeListener(widgetSyncListener)
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun pushWidgetState() {
        val player = mediaSession?.player ?: return
        val md = player.currentMediaItem?.mediaMetadata
        StarRadioWidgetProvider.updateAll(
            context = this,
            title = md?.title?.toString(),
            artist = md?.artist?.toString(),
            coverUrl = md?.artworkUri?.toString(),
            isPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED,
        )
    }
}
