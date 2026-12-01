package com.example.video

import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.webkit.WebChromeClient
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.models.MediaPlaybackState
import com.example.services.MediaPlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class FullScreenVideoState(
    val isActive: Boolean = false,
    val customView: View? = null,
    val callback: WebChromeClient.CustomViewCallback? = null,
    val title: String = "Video Playback"
)

data class FloatingExoPlayerState(
    val isVisible: Boolean = false,
    val url: String = "",
    val title: String = "Floating Video",
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f
)

class VideoPlayerManager(private val context: Context) {

    private var exoPlayer: ExoPlayer? = null

    private val _fullScreenState = MutableStateFlow(FullScreenVideoState())
    val fullScreenState: StateFlow<FullScreenVideoState> = _fullScreenState.asStateFlow()

    private val _floatingPlayerState = MutableStateFlow(FloatingExoPlayerState())
    val floatingPlayerState: StateFlow<FloatingExoPlayerState> = _floatingPlayerState.asStateFlow()

    private val _mediaState = MutableStateFlow(MediaPlaybackState())
    val mediaState: StateFlow<MediaPlaybackState> = _mediaState.asStateFlow()

    fun enterFullScreen(view: View, callback: WebChromeClient.CustomViewCallback, title: String) {
        _fullScreenState.value = FullScreenVideoState(
            isActive = true,
            customView = view,
            callback = callback,
            title = title
        )
    }

    fun exitFullScreen() {
        val cb = _fullScreenState.value.callback
        _fullScreenState.value = FullScreenVideoState()
        runCatching { cb?.onCustomViewHidden() }
    }

    fun getOrCreateExoPlayer(): ExoPlayer {
        exoPlayer?.let { return it }
        return ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _floatingPlayerState.update { it.copy(isPlaying = isPlaying) }
                    _mediaState.update { it.copy(isPlaying = isPlaying) }
                }
            })
            exoPlayer = this
        }
    }

    fun openMediaInFloatingPlayer(mediaUrl: String, title: String, playbackSpeed: Float = 1.0f) {
        val player = getOrCreateExoPlayer()
        player.setMediaItem(MediaItem.fromUri(mediaUrl))
        player.setPlaybackSpeed(playbackSpeed)
        player.prepare()
        player.playWhenReady = true
        _floatingPlayerState.value = FloatingExoPlayerState(
            isVisible = true,
            url = mediaUrl,
            title = title,
            isPlaying = true,
            playbackSpeed = playbackSpeed
        )
        startBackgroundAudioService(title = title, url = mediaUrl, isPlaying = true)
    }

    fun toggleFloatingPlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
        startBackgroundAudioService(
            title = _floatingPlayerState.value.title,
            url = _floatingPlayerState.value.url,
            isPlaying = player.isPlaying
        )
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        val next = (player.currentPosition + deltaMs).coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(next)
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        player.seekTo(positionMs.coerceIn(0L, player.duration.coerceAtLeast(0L)))
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed.coerceIn(0.5f, 2.0f))
        _floatingPlayerState.update { it.copy(playbackSpeed = speed) }
    }

    fun syncFloatingPlayerProgress() {
        val player = exoPlayer ?: return
        _floatingPlayerState.update {
            it.copy(
                isPlaying = player.isPlaying,
                durationMs = player.duration.coerceAtLeast(0L),
                positionMs = player.currentPosition.coerceAtLeast(0L)
            )
        }
    }

    fun closeFloatingPlayer() {
        exoPlayer?.stop()
        _floatingPlayerState.value = FloatingExoPlayerState()
        stopBackgroundAudioService()
    }

    fun startBackgroundAudioService(title: String, url: String, isPlaying: Boolean) {
        _mediaState.value = MediaPlaybackState(
            isPlaying = isPlaying,
            title = title.ifBlank { "Browser Media" },
            sourceUrl = url,
            isBackgroundAudioActive = true
        )
        val intent = Intent(context, MediaPlaybackService::class.java).apply {
            action = MediaPlaybackService.ACTION_START_OR_UPDATE
            putExtra(MediaPlaybackService.EXTRA_TITLE, title.ifBlank { "Browser Media" })
            putExtra(MediaPlaybackService.EXTRA_URL, url)
            putExtra(MediaPlaybackService.EXTRA_IS_PLAYING, isPlaying)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun stopBackgroundAudioService() {
        _mediaState.value = MediaPlaybackState()
        val intent = Intent(context, MediaPlaybackService::class.java).apply {
            action = MediaPlaybackService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun release() {
        exoPlayer?.release()
        exoPlayer = null
    }
}
