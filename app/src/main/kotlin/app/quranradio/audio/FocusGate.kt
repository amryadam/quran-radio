// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import app.quranradio.radio.FocusAnswer
import app.quranradio.radio.FocusChange
import app.quranradio.radio.RadioEvent

interface FocusGate {
    fun request(): FocusAnswer
    fun abandon()
}

class AndroidFocusGate(
    private val audio: AudioManager,
    handler: Handler,
    private val emit: (RadioEvent) -> Unit,
) : FocusGate {
    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> FocusChange.GAIN
            AudioManager.AUDIOFOCUS_LOSS -> FocusChange.LOSS
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> FocusChange.LOSS_TRANSIENT
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> FocusChange.LOSS_TRANSIENT_CAN_DUCK
            else -> null
        }?.let { emit(RadioEvent.FocusChanged(it)) }
    }

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setWillPauseWhenDucked(true)     // never half volume under another voice
        .setAcceptsDelayedFocusGain(true) // a tap during a call is granted when the call ends
        .setOnAudioFocusChangeListener(listener, handler)
        .build()

    override fun request(): FocusAnswer = when (audio.requestAudioFocus(focusRequest)) {
        AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> FocusAnswer.GRANTED
        AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> FocusAnswer.DELAYED
        else -> FocusAnswer.FAILED
    }

    override fun abandon() {
        audio.abandonAudioFocusRequest(focusRequest)
    }
}
