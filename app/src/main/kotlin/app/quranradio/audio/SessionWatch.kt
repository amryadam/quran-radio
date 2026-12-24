// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.content.Context
import android.database.ContentObserver
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.provider.Settings
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.SessionSnapshot

interface SessionWatch {
    fun start()
    fun stop()
    fun snapshot(): SessionSnapshot
    fun pauseCarPlay()
}

/** Reads two facts of each media session: its app, and whether it is playing. Nothing else. */
class AndroidSessionWatch(
    private val context: Context,
    private val handler: Handler,
    private val elapsedMs: () -> Long,
    private val emit: (RadioEvent) -> Unit,
) : SessionWatch {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val component = SessionAccessService.component(context)
    private var sessions = emptyList<Session>()
    private var last = SessionSnapshot()
    private var carPlayApps = emptySet<String>()

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }

    /** One session and its last value. It is asked once, and after that Android hands over every change. */
    private inner class Session(val controller: MediaController) : MediaController.Callback() {
        val isCarPlay = controller.packageName in DIPLAY
        var playing = false
            private set

        fun follow() {
            controller.registerCallback(this, handler)
            playing = isPlaying(controller.playbackState)
        }

        fun leave() = controller.unregisterCallback(this)

        /** Comes for each new song position too, and that is no news. */
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (isPlaying(state) == playing) return
            playing = !playing
            report()
        }
    }

    /** Notification access can be granted or taken away while the radio plays. */
    private val accessChanged = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = connect()
    }

    override fun start() {
        last = SessionSnapshot()
        val uri = Settings.Secure.getUriFor(LISTENERS)
        context.contentResolver.registerContentObserver(uri, false, accessChanged)
        connect(first = true)
    }

    override fun stop() {
        context.contentResolver.unregisterContentObserver(accessChanged)
        disconnect()
    }

    override fun snapshot(): SessionSnapshot = last

    override fun pauseCarPlay() {
        sessions.filter { it.isCarPlay }.forEach { it.controller.transportControls.pause() }
    }

    private fun connect(first: Boolean = false) {
        disconnect()
        try {
            val active = manager.getActiveSessions(component)
            manager.addOnActiveSessionsChangedListener(sessionsChanged, component, handler)
            follow(active, first = first || !last.access)
        } catch (_: SecurityException) { // notification access is missing
            update(SessionSnapshot(access = false))
        }
    }

    private fun disconnect() {
        manager.removeOnActiveSessionsChangedListener(sessionsChanged)
        sessions.forEach { it.leave() }
        sessions = emptyList()
    }

    /** `first` marks sessions that were there before the watch: they did not just appear. */
    private fun follow(active: List<MediaController>, first: Boolean = false) {
        val before = sessions.associateBy { it.controller.sessionToken }
        sessions = active.filter { it.packageName != context.packageName }
            .map { before[it.sessionToken] ?: Session(it).also(Session::follow) }
        (before.values - sessions.toSet()).forEach { it.leave() }
        report(first)
    }

    private fun report(first: Boolean = false) {
        val (carPlay, others) = sessions.partition { it.isCarPlay }
        val apps = carPlay.map { it.controller.packageName }.toSet()
        val appearedAt = when {
            apps.isEmpty() || first -> null
            carPlayApps.containsAll(apps) -> last.carPlayAppearedAtMs
            else -> elapsedMs()
        }
        carPlayApps = apps
        update(
            SessionSnapshot(
                access = true,
                carPlayPresent = carPlay.isNotEmpty(),
                carPlayAppearedAtMs = appearedAt,
                carPlayPlaying = carPlay.any { it.playing },
                otherPlaying = others.any { it.playing },
            )
        )
    }

    private fun isPlaying(state: PlaybackState?) = state?.state == PlaybackState.STATE_PLAYING

    private fun update(new: SessionSnapshot) {
        if (new == last) return
        last = new
        emit(RadioEvent.SessionsChanged(new))
    }

    companion object {
        /** The three builds of DiPlay: release, debug and automotive. Each of them is CarPlay. */
        val DIPLAY = setOf("com.shihab.diplay", "com.shihab.diplay.hudtest", "com.shilapi.xcertplay")
        const val LISTENERS = "enabled_notification_listeners"
    }
}
