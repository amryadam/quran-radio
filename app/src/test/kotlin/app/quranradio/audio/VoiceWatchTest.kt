// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.VoiceSnapshot
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class VoiceWatchTest {
    private val audio = testContext().getSystemService(AudioManager::class.java)
    private val events = mutableListOf<RadioEvent>()
    private val watch = AndroidVoiceWatch(audio, Handler(Looper.getMainLooper())) { events += it }

    private fun sounding(vararg usages: Int) {
        shadowOf(audio).setActivePlaybackConfigurationsFor(
            usages.map { AudioAttributes.Builder().setUsage(it).build() }, true,
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun voices() = events.map { (it as RadioEvent.VoiceChanged).voice }

    @Test fun callsSiriAndDirectionsAreReported() {
        watch.start()
        sounding(AudioAttributes.USAGE_VOICE_COMMUNICATION)
        sounding(AudioAttributes.USAGE_ASSISTANT, AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        sounding(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        sounding()
        assertEquals(
            listOf(
                VoiceSnapshot(callOrAssistant = true),
                VoiceSnapshot(callOrAssistant = true, guidance = true),
                VoiceSnapshot(guidance = true),
                VoiceSnapshot(),
            ),
            voices(),
        )
    }

    @Test fun otherUsagesAndRepeatsAreNotReported() {
        watch.start()
        sounding(AudioAttributes.USAGE_MEDIA)
        sounding(AudioAttributes.USAGE_NOTIFICATION, AudioAttributes.USAGE_GAME)
        assertTrue(events.isEmpty())
        sounding(AudioAttributes.USAGE_ASSISTANT)
        sounding(AudioAttributes.USAGE_ASSISTANT, AudioAttributes.USAGE_MEDIA)
        assertEquals(1, events.size)
    }

    @Test fun whatSoundsAtTheStartIsInTheSnapshotWithoutAnEvent() {
        sounding(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        watch.start()
        assertEquals(VoiceSnapshot(guidance = true), watch.snapshot())
        assertTrue(events.isEmpty())
    }

    @Test fun nothingIsReportedAfterStop() {
        watch.start()
        watch.stop()
        sounding(AudioAttributes.USAGE_VOICE_COMMUNICATION)
        assertTrue(events.isEmpty())
    }
}
