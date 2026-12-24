// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import app.quranradio.eventually
import app.quranradio.testContext
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Nothing here reaches the live streams: where a test connects, it is to a server in this test that never answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class Media3StreamPlayerTest {
    private var bytes = 0L
    private val events = mutableListOf<RadioEvent>()
    private val player = Media3StreamPlayer(testContext(), { true }, { bytes += it }, { events += it })

    @Test fun thePictureIsOffAndTheSoundIsSpeech() {
        val media3 = player.build()
        assertTrue(C.TRACK_TYPE_VIDEO in media3.trackSelectionParameters.disabledTrackTypes)
        assertEquals(C.USAGE_MEDIA, media3.audioAttributes.usage)
        assertEquals(C.AUDIO_CONTENT_TYPE_SPEECH, media3.audioAttributes.contentType)
        media3.release()
    }

    /** For such a track, which nobody reads, Media3 would wake up 100 times a second. */
    @Test fun theDataBesideTheSoundIsOff() {
        val media3 = player.build()
        assertTrue(C.TRACK_TYPE_METADATA in media3.trackSelectionParameters.disabledTrackTypes)
        media3.release()
    }

    @Test fun theVoiceIsNeverStretchedToFollowTheLiveSound() {
        StreamSource.entries.forEach {
            val live = player.mediaItem(it).liveConfiguration
            assertEquals(1f, live.minPlaybackSpeed)
            assertEquals(1f, live.maxPlaybackSpeed)
        }
    }

    @Test fun onlyTheOfficialStreamIsHls() {
        val official = player.mediaItem(StreamSource.OFFICIAL).localConfiguration!!
        val relay = player.mediaItem(StreamSource.RELAY).localConfiguration!!
        assertEquals(MimeTypes.APPLICATION_M3U8, official.mimeType)
        assertEquals(StreamSource.OFFICIAL.url, official.uri.toString())
        assertNull(relay.mimeType)
        assertEquals("https://stream.radiojar.com/8s5u5tpdtwzuv", relay.uri.toString())
    }

    @Test fun onlyBytesFromTheNetworkAreCounted() {
        val counter = ByteCounter { bytes += it }
        val source = DefaultHttpDataSource.Factory().createDataSource()
        val spec = DataSpec(android.net.Uri.EMPTY)
        counter.onBytesTransferred(source, spec, true, 1_000)
        counter.onBytesTransferred(source, spec, false, 500)
        assertEquals(1_000, bytes)
    }

    private val connections = AtomicInteger()
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val open = mutableListOf<Socket>()
    private val local = Media3StreamPlayer(
        testContext(), { true }, {}, { events += it }, { "http://127.0.0.1:${server.localPort}/${it.name}" },
    )

    private fun serve() = thread(isDaemon = true) {
        try {
            while (true) synchronized(open) { open }.add(server.accept().also { connections.incrementAndGet() })
        } catch (_: IOException) { // the test is over
        }
    }

    @After fun close() {
        local.disconnect()
        server.close()
        open.forEach(Socket::close)
    }

    @Test fun aHeldStreamLoadsWithoutPlaying() {
        serve()
        local.hold()
        eventually { connections.get() == 1 }
        val media3 = local.player!!
        assertFalse(media3.playWhenReady)
        assertEquals("http://127.0.0.1:${server.localPort}/OFFICIAL", media3.currentMediaItem!!.localConfiguration!!.uri.toString())
    }

    @Test fun connectingAHeldStreamGoesOnWithTheSameConnection() {
        serve()
        local.hold()
        eventually { connections.get() == 1 }
        val media3 = local.player
        local.connect(StreamSource.OFFICIAL)
        assertSame(media3, local.player)
        assertTrue(media3!!.playWhenReady)
        assertEquals(1f, media3.volume)
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("the stream was loaded again", 1, connections.get())
    }

    /** The last jump while it was held can be 10 s old. */
    @Test fun aHeldStreamGoesOnWithTheLiveSound() {
        serve()
        local.hold()
        eventually { connections.get() == 1 }
        val jumps = mutableListOf<Int>()
        local.player!!.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(
                old: Player.PositionInfo, new: Player.PositionInfo, reason: Int,
            ) {
                jumps += reason
            }
        })
        local.connect(StreamSource.OFFICIAL)
        shadowOf(Looper.getMainLooper()).idle()
        // Media3 may correct the place a little afterwards, which it reports as another reason.
        assertEquals(1, jumps.count { it == Player.DISCONTINUITY_REASON_SEEK })
    }

    @Test fun holdingAPlayingStreamKeepsItsConnection() {
        serve()
        local.connect(StreamSource.OFFICIAL)
        eventually { connections.get() == 1 }
        local.setMuted(true)
        local.hold()
        assertFalse(local.player!!.playWhenReady)
        Thread.sleep(300)
        assertEquals(1, connections.get())
        local.connect(StreamSource.OFFICIAL)
        assertEquals("it sounds again", 1f, local.player!!.volume)
    }

    @Test fun theOtherStreamIsNotHeld() {
        serve()
        local.connect(StreamSource.RELAY)
        eventually { connections.get() == 1 }
        local.hold()
        eventually { connections.get() == 2 }
        local.connect(StreamSource.RELAY)
        eventually { connections.get() == 3 }
    }

    /** A paused player would fall behind the live sound, so it moves on, and after a failure it tries again. */
    @Test fun aHeldStreamThatFailedIsLoadedAgain() {
        serve()
        local.hold()
        eventually { connections.get() == 1 }
        eventually { // Media3 tries by itself a few times first, later and later
            synchronized(open) { open.toList() }.forEach(Socket::close)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            local.player!!.playerError != null
        }
        val before = connections.get()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))
        eventually { connections.get() > before }
        assertFalse(local.player!!.playWhenReady)
    }

    /** The rules ask again when the network has changed. The old connection may be dead without a word. */
    @Test fun holdingAgainLoadsTheStreamAgain() {
        serve()
        local.hold()
        eventually { connections.get() == 1 }
        val asked = System.nanoTime()
        local.hold()
        eventually { connections.get() == 2 }
        assertTrue("that was Media3 after its 8 s without an answer", System.nanoTime() - asked < 6_000_000_000)
        assertFalse(local.player!!.playWhenReady)
    }

    @Test fun closingAHeldStreamEndsItsWork() {
        serve()
        local.hold()
        local.disconnect()
        assertNull(local.player)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(60))
        assertNull(local.player)
    }

    @Test fun mutingAndClosingWithoutAConnectionDoNothing() {
        player.setMuted(true)
        player.disconnect()
        assertTrue(events.isEmpty())
    }
}
