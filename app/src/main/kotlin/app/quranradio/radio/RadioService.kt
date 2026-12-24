// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import androidx.core.app.ServiceCompat
import app.quranradio.R
import app.quranradio.graph
import app.quranradio.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps the app alive in the foreground while the radio is wanted. */
class RadioService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val radio get() = graph.controller
    internal lateinit var session: MediaSession
        private set
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "QuranRadio").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    scope.launch { radio.play(StartKind.DRIVER) }
                }
                override fun onStop() = radio.stop()
                override fun onPause() = radio.stop() // live radio has nothing to resume
            })
        }
        radio.endService = ::end
        scope.launch { radio.state.collect { if (it.wanted) show(it) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        goForeground(radio.state.value)
        scope.launch {
            graph.load() // nothing is decided before the saved values are known
            if (intent == null) { // restarted by Android
                if (graph.store.wantedInThisBoot()) radio.play(StartKind.AUTOMATIC) else end()
            } else {
                radio.play(intent.getStringExtra(KIND)?.let(StartKind::valueOf) ?: StartKind.DRIVER)
                graph.redrawWidgets()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        radio.endService = {}
        scope.cancel()
        session.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Does nothing if a newer start is on its way. */
    private fun end() {
        session.isActive = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelfResult(lastStartId)
    }

    private fun goForeground(state: RadioState) {
        // ServiceCompat leaves the type out before Android 10.
        val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(state), type)
    }

    private fun show(state: RadioState) {
        val sounding = state.phase == Phase.CONNECTING || state.phase == Phase.PLAYING
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_STOP or PlaybackState.ACTION_PAUSE)
                .setState(
                    if (state.phase == Phase.PLAYING) PlaybackState.STATE_PLAYING else PlaybackState.STATE_CONNECTING,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    1f,
                )
                .build()
        )
        // Otherwise a pause key meant for CarPlay would reach the radio.
        session.isActive = sounding
        goForeground(state) // also replaces the notification that is shown
    }

    private fun notification(state: RadioState): Notification {
        val texts = graph.texts()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, texts.appName, NotificationManager.IMPORTANCE_LOW)
        )
        val actions = buildList {
            if (texts.offersPlay(state)) add(action(R.drawable.ic_play, texts.play, playIntent(this@RadioService)))
            if (state.wanted) add(action(R.drawable.ic_stop, texts.stop, stopIntent(this@RadioService)))
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_radio)
            .setContentTitle(texts.appName)
            .setContentText(texts.state(state))
            .setContentIntent(open)
            .setOngoing(true)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(*actions.indices.toList().toIntArray())
            )
            .apply { actions.forEach(::addAction) }
            .build()
    }

    private fun action(icon: Int, title: String, intent: PendingIntent) =
        Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), title, intent).build()

    companion object {
        private const val CHANNEL = "radio"
        private const val NOTIFICATION_ID = 1
        private const val KIND = "kind"

        private fun intent(context: Context, kind: StartKind) =
            Intent(context, RadioService::class.java).putExtra(KIND, kind.name)

        /** Every way to play goes through the service, so that it is in the foreground before any sound. */
        fun play(context: Context, kind: StartKind) {
            context.startForegroundService(intent(context, kind))
        }

        fun playIntent(context: Context): PendingIntent = PendingIntent.getForegroundService(
            context, 1, intent(context, StartKind.DRIVER), PendingIntent.FLAG_IMMUTABLE,
        )

        fun stopIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 2, Intent(context, StopReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
