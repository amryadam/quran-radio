// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.quranradio.audio.SteadyVolumeProcessor

/** Plays one address with Media3. The player exists only while it is connected. */
@OptIn(UnstableApi::class)
class Media3StreamPlayer(
    private val context: Context,
    private val steadyVolume: () -> Boolean,
    private val addBytes: (Long) -> Unit,
    private val emit: (RadioEvent) -> Unit,
    private val address: (StreamSource) -> String = StreamSource::url,
) : StreamPlayer {
    internal var player: ExoPlayer? = null
        private set
    private val handler = Handler(Looper.getMainLooper())
    private var held = false

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) emit(RadioEvent.PlayerReady)
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_BUFFERING) emit(RadioEvent.PlayerBuffering)
            if (state == Player.STATE_ENDED) emit(RadioEvent.PlayerFailed("the stream ended"))
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                jumpToLive()
            } else {
                emit(RadioEvent.PlayerFailed(error.errorCodeName)) // the name only: a message can hold an address
            }
        }
    }

    override fun connect(source: StreamSource) {
        val player = player ?: build().also { this.player = it }
        val ready = held && source == StreamSource.OFFICIAL && player.playbackState != Player.STATE_IDLE // idle: it failed
        letGo()
        player.volume = 1f
        if (ready) player.seekToDefaultPosition() else load(player, source) // the live sound is already loaded
        player.play()
    }

    private fun load(player: ExoPlayer, source: StreamSource) {
        player.setMediaItem(mediaItem(source))
        player.prepare()
    }

    override fun setMuted(muted: Boolean) {
        player?.volume = if (muted) 0f else 1f
    }

    /** A paused player has no open sound track, so neither Android nor another app takes it for music. */
    override fun hold() {
        val player = player ?: build().also { this.player = it }
        player.pause()
        // Asked again, it loads again: the network has changed, and the old connection may be dead without a word.
        val healthy = !held && player.playbackState != Player.STATE_IDLE
        if (!healthy || player.currentMediaItem != mediaItem(StreamSource.OFFICIAL)) load(player, StreamSource.OFFICIAL)
        letGo()
        held = true
        handler.postDelayed(stayLive, STAY_LIVE_MS)
    }

    /**
     * A paused player stands still while the broadcast goes on. So it moves to the live sound again and again.
     * That place is already loaded, and Media3 only loads what is new, as if the stream was playing.
     */
    private val stayLive = object : Runnable {
        override fun run() {
            jumpToLive() // after a failure this also tries again
            handler.postDelayed(this, STAY_LIVE_MS)
        }
    }

    private fun letGo() {
        held = false
        handler.removeCallbacks(stayLive)
    }

    override fun disconnect() {
        letGo()
        player?.removeListener(listener)
        player?.release()
        player = null
    }

    private fun jumpToLive() {
        player?.seekToDefaultPosition()
        player?.prepare()
    }

    internal fun mediaItem(source: StreamSource): MediaItem = MediaItem.Builder()
        .setUri(address(source))
        .setMimeType(if (source == StreamSource.OFFICIAL) MimeTypes.APPLICATION_M3U8 else null)
        .setLiveConfiguration(NEVER_STRETCHED)
        .build()

    internal fun build(): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false) // the processor works on 16-bit sound
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                .setAudioProcessors(arrayOf(SteadyVolumeProcessor(steadyVolume)))
                .build()
        }
        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpSource()))
            .setLoadControl(loadControl())
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                // The state machine handles audio focus, so Media3 must not.
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                        .build(),
                    false,
                )
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_METADATA, true) // for this one Media3 wakes up every 10 ms
                    .build()
                addListener(listener)
            }
    }

    /** Media3 keeps 50 s by default. Live sound needs less, and every second of it costs memory and data. */
    private fun loadControl() = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            MIN_BUFFER_MS, MAX_BUFFER_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
        )
        .build()

    private fun httpSource() = DefaultHttpDataSource.Factory()
        .setUserAgent(USER_AGENT)
        .setAllowCrossProtocolRedirects(true) // the relay goes from HTTPS to HTTP
        .setTransferListener(ByteCounter(addBytes))

    companion object {
        const val USER_AGENT = "QuranRadio/1.0"
        const val MIN_BUFFER_MS = 15_000
        const val MAX_BUFFER_MS = 30_000
        const val STAY_LIVE_MS = 10_000L

        /** Media3 could play a little faster or slower to follow the live sound. A recitation keeps its own speed. */
        val NEVER_STRETCHED: MediaItem.LiveConfiguration = MediaItem.LiveConfiguration.Builder()
            .setMinPlaybackSpeed(1f)
            .setMaxPlaybackSpeed(1f)
            .build()
    }
}

/** Counts what arrives from the network. Called on Media3's loading threads. */
@OptIn(UnstableApi::class)
internal class ByteCounter(private val addBytes: (Long) -> Unit) : TransferListener {
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork) addBytes(bytesTransferred.toLong())
    }

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
}
