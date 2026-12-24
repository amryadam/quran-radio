// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.SessionSnapshot
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowMediaSessionManager

/** Refuses to list sessions without notification access, as Android does. */
private const val RELEASE = "com.shihab.diplay"
private const val DEBUG = "com.shihab.diplay.hudtest"
private const val AUTOMOTIVE = "com.shilapi.xcertplay"

@Implements(MediaSessionManager::class)
class SessionsWithAccess : ShadowMediaSessionManager() {
    @Implementation
    override fun getActiveSessions(listener: ComponentName): List<MediaController> {
        if (!granted) throw SecurityException("no notification access")
        return super.getActiveSessions(listener)
    }

    companion object {
        var granted = true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, shadows = [SessionsWithAccess::class])
class SessionWatchTest {
    private val context = testContext()
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val events = mutableListOf<RadioEvent>()
    private var now = 5_000L
    private val watch = AndroidSessionWatch(context, Handler(Looper.getMainLooper()), { now }) { events += it }

    @Before fun grant() {
        SessionsWithAccess.granted = true
    }

    private fun controller(packageName: String, state: Int?): MediaController {
        val controller = MediaController(context, MediaSession(context, packageName).sessionToken)
        shadowOf(controller).setPackageName(packageName)
        shadowOf(controller).setPlaybackState(state?.let(::playback))
        return controller
    }

    private fun playback(state: Int) = PlaybackState.Builder().setState(state, 0, 1f).build()

    private fun MediaController.becomes(state: Int) {
        shadowOf(this).setPlaybackState(playback(state))
        shadowOf(this).executeOnPlaybackStateChanged(playback(state))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun appears(controller: MediaController) {
        shadowOf(manager).addController(controller)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun diPlayPlayingAndPausedAreReported() {
        watch.start()
        val diPlay = controller(RELEASE, PlaybackState.STATE_PAUSED)
        appears(diPlay)
        assertEquals(SessionSnapshot(true, true, 5_000, false, false), watch.snapshot())
        now = 9_000
        diPlay.becomes(PlaybackState.STATE_PLAYING)
        assertEquals(SessionSnapshot(true, true, 5_000, true, false), watch.snapshot())
        assertEquals(RadioEvent.SessionsChanged(watch.snapshot()), events.last())
    }

    @Test fun aSessionThatWasThereAtTheStartDidNotAppear() {
        shadowOf(manager).addController(controller(RELEASE, PlaybackState.STATE_PAUSED))
        watch.start()
        assertTrue(watch.snapshot().carPlayPresent)
        assertNull(watch.snapshot().carPlayAppearedAtMs)
    }

    private fun isCarPlay(packageName: String) {
        watch.start()
        appears(controller(packageName, PlaybackState.STATE_PLAYING))
        assertEquals(SessionSnapshot(true, true, 5_000, carPlayPlaying = true, otherPlaying = false), watch.snapshot())
    }

    @Test fun theReleaseBuildOfDiPlayIsCarPlay() = isCarPlay(RELEASE)

    @Test fun theDebugBuildOfDiPlayIsCarPlay() = isCarPlay(DEBUG)

    @Test fun theAutomotiveBuildOfDiPlayIsCarPlay() = isCarPlay(AUTOMOTIVE)

    @Test fun aSimilarNameIsAnotherApp() {
        watch.start()
        appears(controller("$RELEASE.other", PlaybackState.STATE_PLAYING))
        assertFalse(watch.snapshot().carPlayPresent)
        assertTrue(watch.snapshot().otherPlaying)
    }

    @Test fun twoBuildsTogetherAreBothCarPlay() {
        watch.start()
        appears(controller(RELEASE, PlaybackState.STATE_PAUSED))
        now = 9_000
        appears(controller(DEBUG, PlaybackState.STATE_PLAYING))
        assertEquals(
            "the second one appeared at 9 seconds",
            SessionSnapshot(true, true, 9_000, carPlayPlaying = true, otherPlaying = false), watch.snapshot(),
        )
    }

    /** Asking a session costs a call into another process, so each one is asked only once, when it appears. */
    @Test fun aChangeUsesTheStateThatAndroidHandsOver() {
        watch.start()
        val diPlay = controller(RELEASE, PlaybackState.STATE_PAUSED)
        val other = controller("com.example.music", PlaybackState.STATE_PAUSED)
        appears(diPlay)
        appears(other)
        events.clear()
        shadowOf(other).setPlaybackState(playback(PlaybackState.STATE_PLAYING)) // nobody is told, so nobody may see it
        shadowOf(diPlay).executeOnPlaybackStateChanged(playback(PlaybackState.STATE_PLAYING))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(watch.snapshot().carPlayPlaying)
        assertFalse(watch.snapshot().otherPlaying)
        // A song position comes every few seconds. It is no news.
        shadowOf(diPlay).executeOnPlaybackStateChanged(playback(PlaybackState.STATE_PLAYING))
        appears(controller("com.example.third", null))
        assertFalse("a session that was there is not asked again", watch.snapshot().otherPlaying)
        assertEquals(1, events.size)
    }

    @Test fun onlyPlayingCountsAsPlaying() {
        watch.start()
        val other = controller("com.example.music", null)
        appears(other)
        listOf(PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING, PlaybackState.STATE_STOPPED).forEach {
            other.becomes(it)
            assertFalse(watch.snapshot().otherPlaying)
        }
        other.becomes(PlaybackState.STATE_PLAYING)
        assertTrue(watch.snapshot().otherPlaying)
        assertFalse(watch.snapshot().carPlayPresent)
    }

    @Test fun theRadiosOwnSessionIsNeverCounted() {
        watch.start()
        appears(controller(context.packageName, PlaybackState.STATE_PLAYING))
        assertEquals(SessionSnapshot(access = true), watch.snapshot())
    }

    @Test fun missingAccessIsNoError() {
        SessionsWithAccess.granted = false
        watch.start()
        assertEquals(SessionSnapshot(access = false), watch.snapshot())
        watch.stop()
    }

    @Test fun accessTakenAwayAndGivenBackIsNoticed() {
        watch.start()
        assertTrue(watch.snapshot().access)
        SessionsWithAccess.granted = false
        changeAccess("")
        assertFalse(watch.snapshot().access)
        SessionsWithAccess.granted = true
        changeAccess(SessionAccessService.component(context).flattenToString())
        assertTrue(watch.snapshot().access)
    }

    private fun changeAccess(value: String) {
        val key = AndroidSessionWatch.LISTENERS
        Settings.Secure.putString(context.contentResolver, key, value)
        context.contentResolver.notifyChange(Settings.Secure.getUriFor(key), null)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun nothingIsReportedAfterStop() {
        watch.start()
        watch.stop()
        events.clear()
        appears(controller("com.example.music", PlaybackState.STATE_PLAYING))
        assertTrue(events.isEmpty())
    }
}
