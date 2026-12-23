package com.gray.player.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.runtime.snapshotFlow
import com.gray.player.R
import com.gray.player.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val BACK = "back"
private const val FORWARD = "forward"

private fun PlaybackController.skip(forward: Boolean) {
    val e = engine ?: return
    val by = Settings.skipSeconds.value * 1000L
    e.seekTo((e.positionMs + if (forward) by else -by).coerceAtLeast(0))
}

/** Tells Android what is playing, so the lock screen, headset buttons and watches can control it, whichever engine is at work. */
internal class PlaybackSession(private val context: Context, private val player: PlaybackController) {
    private val session = MediaSession(context, "Aether").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() { player.engine?.play() }
            override fun onPause() = player.pause()
            override fun onStop() = player.pause()
            override fun onSeekTo(pos: Long) { player.engine?.seekTo(pos); update() }
            override fun onRewind() { player.skip(false); update() }
            override fun onFastForward() { player.skip(true); update() }
            override fun onCustomAction(action: String, extras: android.os.Bundle?) { player.skip(action == FORWARD); update() }
        })
    }
    val token: MediaSession.Token get() = session.sessionToken

    /** On play, pause and seeks; in between, Android moves the clock on by itself. */
    fun update() {
        val e = player.engine ?: return
        val s = e.state.value
        val skip = Settings.skipSeconds.value
        session.setMetadata(
            MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, player.title).putLong(MediaMetadata.METADATA_KEY_DURATION, s.durationMs).build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_REWIND or PlaybackState.ACTION_FAST_FORWARD,
                )
                .addCustomAction(BACK, "Back $skip seconds", R.drawable.ic_back)
                .addCustomAction(FORWARD, "Forward $skip seconds", R.drawable.ic_forward)
                .setState(if (s.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, e.positionMs, if (s.playing) player.speed else 0f)
                .build(),
        )
        if (s.playing) session.isActive = true
    }

    fun release() = session.release()
}

/** Keeps the sound going and shows the controls while Aether is in the background; see "Play in the background". */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val awake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aether:sound") }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val c = playing ?: run { stopSelf(); return START_NOT_STICKY }
        when (intent?.action) {
            BACK, FORWARD -> { c.skip(intent.action == FORWARD); return START_NOT_STICKY }
            TOGGLE -> { c.engine?.let { if (it.state.value.playing) c.pause() else it.play() }; return START_NOT_STICKY }
        }
        // Android refuses this once Aether has been out of sight for too long; then the video pauses, as with the setting off.
        if (runCatching { startForeground(1, notification(c), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) }.isFailure) {
            stopSelf()
            return START_NOT_STICKY
        }
        scope.coroutineContext.cancelChildren()
        scope.launch {
            // Auto may change the engine while nobody is looking.
            snapshotFlow { c.engine }.filterNotNull().flatMapLatest { it.state }.map { it.playing }.distinctUntilChanged().collectLatest { on ->
                getSystemService(NotificationManager::class.java).notify(1, notification(c))
                if (on) awake.acquire(6 * 60 * 60_000L) else {
                    if (awake.isHeld) awake.release()
                    delay(10 * 60_000L) // paused and forgotten: let the phone have its memory back
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(c: PlaybackController): Notification {
        val on = c.engine?.state?.value?.playing == true
        fun act(name: String, label: String, icon: Int) = Notification.Action.Builder(
            Icon.createWithResource(this, icon), label,
            PendingIntent.getService(this, name.hashCode(), Intent(this, PlaybackService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE),
        ).build()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("playback", "Background playback", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "playback")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(c.title)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(on)
            .setContentIntent(PendingIntent.getActivity(this, 0, back, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(act(BACK, "Back", R.drawable.ic_back))
            .addAction(if (on) act(TOGGLE, "Pause", R.drawable.ic_pause) else act(TOGGLE, "Play", R.drawable.ic_play))
            .addAction(act(FORWARD, "Forward", R.drawable.ic_forward))
            .setStyle(Notification.MediaStyle().setMediaSession(c.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    /** Swiped away from the recent apps: stop. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        playing?.pause()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (awake.isHeld) awake.release()
        playing?.pause() // null when Aether is back on screen and takes over
        playing = null
    }

    companion object {
        private const val TOGGLE = "toggle"

        /** The one whose sound this service keeps going. */
        var playing: PlaybackController? = null
            private set
        private var back = Intent()

        fun start(context: Context, controller: PlaybackController) {
            playing = controller
            // Back to the screen that is playing, not to a new one.
            back = Intent(context, context.javaClass).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startService(Intent(context, PlaybackService::class.java))
        }

        fun stop(context: Context, controller: PlaybackController) {
            if (playing !== controller) return
            playing = null
            context.stopService(Intent(context, PlaybackService::class.java))
        }
    }
}
