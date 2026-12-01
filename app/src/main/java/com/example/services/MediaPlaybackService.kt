package com.example.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.example.FloatBrowserApplication
import com.example.MainActivity
import com.example.R

class MediaPlaybackService : Service() {

    companion object {
        const val ACTION_START_OR_UPDATE = "com.example.media.START_OR_UPDATE"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.media.TOGGLE_PLAY_PAUSE"
        const val ACTION_STOP = "com.example.media.STOP"
        const val EXTRA_TITLE = "extra_media_title"
        const val EXTRA_URL = "extra_media_url"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        private const val CHANNEL_ID = "ba_media_playback_channel"
        private const val NOTIFICATION_ID = 4202
    }

    private lateinit var audioManager: AudioManager
    private var mediaSession: MediaSessionCompat? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private var currentTitle: String = "BA Float Audio"
    private var currentUrl: String = ""
    private var isPlaying: Boolean = false

    private val app by lazy { application as FloatBrowserApplication }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (isPlaying) {
                    isPlaying = false
                    syncPlaybackStateToBrowserAndPlayer(false)
                    updateMediaSessionState()
                    updateNotification()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Ready to resume if user initiates
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        initMediaSession()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                isPlaying = false
                syncPlaybackStateToBrowserAndPlayer(false)
                abandonAudioFocus()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAY_PAUSE -> {
                isPlaying = !isPlaying
                if (isPlaying) requestAudioFocus()
                syncPlaybackStateToBrowserAndPlayer(isPlaying)
            }
            ACTION_START_OR_UPDATE, null -> {
                currentTitle = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Browser Media" }
                currentUrl = intent?.getStringExtra(EXTRA_URL).orEmpty()
                isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, true) ?: true
                if (isPlaying) requestAudioFocus()
            }
        }

        updateMediaSessionState()
        val notification = buildMediaNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        abandonAudioFocus()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun initMediaSession() {
        mediaSession = MediaSessionCompat(this, "BAFloatMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    isPlaying = true
                    requestAudioFocus()
                    syncPlaybackStateToBrowserAndPlayer(true)
                    updateMediaSessionState()
                    updateNotification()
                }

                override fun onPause() {
                    isPlaying = false
                    syncPlaybackStateToBrowserAndPlayer(false)
                    updateMediaSessionState()
                    updateNotification()
                }

                override fun onStop() {
                    isPlaying = false
                    syncPlaybackStateToBrowserAndPlayer(false)
                    abandonAudioFocus()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            })
            isActive = true
        }
    }

    private fun syncPlaybackStateToBrowserAndPlayer(play: Boolean) {
        val videoManager = app.container.videoPlayerManager
        if (videoManager.floatingPlayerState.value.isVisible) {
            val player = videoManager.getOrCreateExoPlayer()
            if (play) player.play() else player.pause()
        }
        val activeTabId = app.container.browserManager.activeTabId.value
        if (activeTabId != null) {
            val js = if (play) {
                "document.querySelectorAll('video,audio').forEach(m => { try { m.play(); } catch(e){} });"
            } else {
                "document.querySelectorAll('video,audio').forEach(m => { try { m.pause(); } catch(e){} });"
            }
            app.container.browserManager.executeVideoControlJs(activeTabId, js)
        }
    }

    private fun updateMediaSessionState() {
        val stateCode = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        mediaSession?.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_STOP
                )
                .setState(stateCode, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f)
                .build()
        )
        mediaSession?.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "BA Float Browser")
                .build()
        )
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildMediaNotification())
    }

    private fun buildMediaNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, MediaPlaybackService::class.java).apply { action = ACTION_TOGGLE_PLAY_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            12,
            Intent(this, MediaPlaybackService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseLabel = if (isPlaying) "Pause" else "Play"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bubble_browser)
            .setContentTitle(currentTitle)
            .setContentText(if (isPlaying) "Playing in background" else "Paused • BA Float Browser")
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .addAction(playPauseIcon, playPauseLabel, toggleIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession?.sessionToken)
                    .setShowActionsInCompactView(0, 1)
            )
            .build()
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            audioFocusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusChangeListener)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_media),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }
}
