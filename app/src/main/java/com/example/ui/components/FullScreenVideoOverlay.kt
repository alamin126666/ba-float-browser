package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.PureWhite
import com.example.video.FloatingExoPlayerState
import com.example.video.FullScreenVideoState
import com.example.video.VideoPlayerManager
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun FullScreenVideoOverlay(
    state: FullScreenVideoState,
    gesturesEnabled: Boolean,
    gestureSensitivity: Float,
    onExecuteVideoJs: (String) -> Unit,
    onEnterPip: () -> Unit,
    onStartBackgroundAudio: () -> Unit,
    onExitFullScreen: () -> Unit
) {
    if (!state.isActive || state.customView == null) return

    BackHandler { onExitFullScreen() }

    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var showControls by remember { mutableStateOf(true) }
    var hudIndicator by remember { mutableStateOf<Pair<ImageVector, String>?>(null) }
    var brightnessLevel by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.5f
        )
    }

    LaunchedEffect(hudIndicator) {
        if (hudIndicator != null) {
            delay(1100)
            hudIndicator = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    (state.customView.parent as? ViewGroup)?.removeView(state.customView)
                    addView(state.customView)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Gesture capture overlay (left vertical = brightness, right vertical = volume, horizontal = seek, double tap = play/pause)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(gesturesEnabled, gestureSensitivity) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = {
                            if (gesturesEnabled) {
                                onExecuteVideoJs(
                                    "document.querySelectorAll('video').forEach(v => { if(v.paused) v.play(); else v.pause(); });"
                                )
                                hudIndicator = Icons.Filled.PlayArrow to "Play / Pause"
                            }
                        }
                    )
                }
                .pointerInput(gesturesEnabled, gestureSensitivity) {
                    if (!gesturesEnabled) return@pointerInput
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        val dx = dragAmount.x
                        val dy = dragAmount.y

                        if (abs(dx) > abs(dy)) {
                            // Horizontal seek
                            val secondsDelta = ((dx / width) * 30f * gestureSensitivity).toInt()
                            if (secondsDelta != 0) {
                                onExecuteVideoJs(
                                    "document.querySelectorAll('video').forEach(v => { v.currentTime = Math.max(0, v.currentTime + ($secondsDelta)); });"
                                )
                                val sign = if (secondsDelta > 0) "+" else ""
                                hudIndicator = Icons.Filled.FastForward to "Seek ${sign}${secondsDelta}s"
                            }
                        } else {
                            val isLeftSide = change.position.x < width / 2f
                            if (isLeftSide) {
                                // App window brightness only
                                val delta = (-dy / height) * 1.2f * gestureSensitivity
                                brightnessLevel = (brightnessLevel + delta).coerceIn(0.05f, 1.0f)
                                activity?.window?.let { w ->
                                    val lp = w.attributes
                                    lp.screenBrightness = brightnessLevel
                                    w.attributes = lp
                                }
                                hudIndicator = Icons.Filled.BrightnessHigh to "Brightness ${(brightnessLevel * 100).toInt()}%"
                            } else {
                                // System media volume
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val step = if (dy < 0) 1 else -1
                                if (abs(dy) > 10f / gestureSensitivity) {
                                    val nextVol = (currentVol + step).coerceIn(0, maxVol)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                    val pct = ((nextVol.toFloat() / maxVol) * 100).toInt()
                                    hudIndicator = Icons.AutoMirrored.Filled.VolumeUp to "Volume $pct%"
                                }
                            }
                        }
                    }
                }
        )

        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(12.dp)
                .align(Alignment.TopCenter)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = PureWhite,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onStartBackgroundAudio) {
                        Icon(Icons.Filled.Headphones, contentDescription = "Background Audio", tint = PureWhite)
                    }
                    IconButton(onClick = onEnterPip) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = PureWhite)
                    }
                    IconButton(onClick = onExitFullScreen) {
                        Icon(Icons.Filled.Close, contentDescription = "Exit Fullscreen", tint = PureWhite)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = hudIndicator != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            hudIndicator?.let { (icon, label) ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.78f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge, color = PureWhite)
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingVideoPlayerCard(
    playerState: FloatingExoPlayerState,
    videoPlayerManager: VideoPlayerManager,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!playerState.isVisible) return

    LaunchedEffect(playerState.isVisible, playerState.isPlaying) {
        while (playerState.isVisible) {
            videoPlayerManager.syncFloatingPlayerProgress()
            delay(500)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp),
        shape = RoundedCornerShape(18.dp),
        color = PureWhite,
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = playerState.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Row {
                    IconButton(onClick = {
                        val nextSpeed = when {
                            playerState.playbackSpeed < 1.25f -> 1.25f
                            playerState.playbackSpeed < 1.5f -> 1.5f
                            playerState.playbackSpeed < 2.0f -> 2.0f
                            else -> 1.0f
                        }
                        videoPlayerManager.setPlaybackSpeed(nextSpeed)
                    }) {
                        Icon(Icons.Filled.Speed, contentDescription = "Playback speed ${playerState.playbackSpeed}x", tint = AccentBlue)
                    }
                    IconButton(onClick = onEnterPip) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = AccentBlue)
                    }
                    IconButton(onClick = { videoPlayerManager.closeFloatingPlayer() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close floating player")
                    }
                }
            }

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = videoPlayerManager.getOrCreateExoPlayer()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .size(width = 320.dp, height = 180.dp)
            )

            val duration = playerState.durationMs.coerceAtLeast(1L)
            val progress = (playerState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            Slider(
                value = progress,
                onValueChange = { fraction ->
                    videoPlayerManager.seekTo((fraction * duration).toLong())
                },
                colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatDuration(playerState.positionMs)} / ${formatDuration(playerState.durationMs)} • ${playerState.playbackSpeed}x",
                    style = MaterialTheme.typography.bodySmall
                )
                IconButton(onClick = { videoPlayerManager.toggleFloatingPlayPause() }) {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                        tint = AccentBlue
                    )
                }
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
