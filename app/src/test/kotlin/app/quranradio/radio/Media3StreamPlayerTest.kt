// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** No test calls prepare(), so nothing here reaches the live streams. */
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

    @Test fun mutingAndClosingWithoutAConnectionDoNothing() {
        player.setMuted(true)
        player.disconnect()
        assertTrue(events.isEmpty())
    }
}
