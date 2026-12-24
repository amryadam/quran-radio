// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.media.AudioManager
import android.view.KeyEvent
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class CarSoundTest {
    private val audio = testContext().getSystemService(AudioManager::class.java)
    private val sound = AndroidCarSound(audio)

    @Test fun everyModeButNormalCountsAsACall() {
        assertFalse(sound.inCall)
        listOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION).forEach {
            audio.mode = it
            assertTrue(sound.inCall)
        }
    }

    @Test fun musicActiveIsReadEachTime() {
        assertFalse(sound.musicActive)
        shadowOf(audio).setIsMusicActive(true)
        assertTrue(sound.musicActive)
    }

    @Test fun thePauseKeyIsPressedAndLetGo() {
        sound.sendPauseKey()
        val keys = shadowOf(audio).dispatchedMediaKeyEvents
        assertEquals(listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP), keys.map { it.action })
        assertTrue(keys.all { it.keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE })
    }
}
