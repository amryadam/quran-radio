// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import app.quranradio.radio.FocusAnswer
import app.quranradio.radio.FocusChange
import app.quranradio.radio.RadioEvent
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
class FocusGateTest {
    private val audio = testContext().getSystemService(AudioManager::class.java)
    private val events = mutableListOf<RadioEvent>()
    private val gate = AndroidFocusGate(audio, Handler(Looper.getMainLooper())) { events += it }

    @Test fun asksForLongFocusForSpeechThatPausesAndMayBeDelayed() {
        gate.request()
        val request = shadowOf(audio).lastAudioFocusRequest.audioFocusRequest
        assertEquals(AudioManager.AUDIOFOCUS_GAIN, request.focusGain)
        assertEquals(AudioAttributes.USAGE_MEDIA, request.audioAttributes.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, request.audioAttributes.contentType)
        assertTrue(request.willPauseWhenDucked())
        assertTrue(request.acceptsDelayedFocusGain())
    }

    @Test fun everyAnswerIsTranslated() {
        val answers = mapOf(
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED to FocusAnswer.GRANTED,
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED to FocusAnswer.DELAYED,
            AudioManager.AUDIOFOCUS_REQUEST_FAILED to FocusAnswer.FAILED,
        )
        answers.forEach { (android, answer) ->
            shadowOf(audio).setNextFocusRequestResponse(android)
            assertEquals(answer, gate.request())
        }
    }

    @Test fun everyChangeIsTranslated() {
        gate.request()
        val listener = shadowOf(audio).lastAudioFocusRequest.listener
        listOf(
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            AudioManager.AUDIOFOCUS_GAIN, AudioManager.AUDIOFOCUS_LOSS,
        ).forEach(listener::onAudioFocusChange)
        assertEquals(
            listOf(
                FocusChange.LOSS_TRANSIENT, FocusChange.LOSS_TRANSIENT_CAN_DUCK, FocusChange.GAIN, FocusChange.LOSS,
            ).map(RadioEvent::FocusChanged),
            events,
        )
    }

    @Test fun abandonGivesUpTheSameRequest() {
        gate.request()
        val request = shadowOf(audio).lastAudioFocusRequest.audioFocusRequest
        gate.abandon()
        assertEquals(request, shadowOf(audio).lastAbandonedAudioFocusRequest)
    }
}
