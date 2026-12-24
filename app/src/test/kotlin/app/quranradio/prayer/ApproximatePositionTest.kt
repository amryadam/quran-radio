// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import android.Manifest
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import app.quranradio.FakeLog
import app.quranradio.MemoryValues
import app.quranradio.eventually
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.testContext
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The place of the internet connection beside the GPS: when it is asked for, and which of the two wins. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ApproximatePositionTest {
    private val context = testContext()
    private val manager = context.getSystemService(LocationManager::class.java)
    private var now = Instant.parse("2026-12-24T10:00:00Z")
    private val values = MemoryValues()
    private val log = FakeLog()
    private lateinit var network: FakeNetwork

    private val good = """{"ip":"192.0.2.1","city":"Riyadh","latitude":"24.7136","longitude":"46.6753","accuracy":20,"timezone":"Asia/Riyadh"}"""
    private val asked = AtomicInteger()
    private val finished = AtomicInteger()
    @Volatile private var answer: () -> String = { good }
    private val held = CountDownLatch(1)

    private fun source(): String {
        asked.incrementAndGet()
        try {
            return answer()
        } finally {
            finished.incrementAndGet()
        }
    }

    private fun position(online: Boolean = true): CarPosition {
        val places = PlaceSearch(
            ::source, { emit -> FakeNetwork(online, emit).also { network = it } }, mainScope, { now },
            { ZoneId.of("Asia/Riyadh") }, log,
        )
        return CarPosition(context, values, mainScope, Handler(Looper.getMainLooper()), places) { now }
            .also { car -> onMain { car.load() } }
    }

    private val hours: (Long) -> Duration = Duration::ofHours
    private val riyadh get() = Position(24.71, 46.68, now, approximate = true, city = "Riyadh")
    private fun cairo(at: Instant) = Position(30.04, 31.24, at)

    private fun allow() = shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    private fun gps(on: Boolean) = shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, on)
    private fun gpsIsAsked() = shadowOf(manager).getLocationRequests(LocationManager.GPS_PROVIDER).isNotEmpty()
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun location(at: Instant) = Location(LocationManager.GPS_PROVIDER).apply {
        latitude = 30.04449
        longitude = 31.2357
        time = at.toEpochMilli()
        elapsedRealtimeNanos = 1
        accuracy = 5f
    }

    @Suppress("DEPRECATION") // setting it this way delivers nothing to listeners
    private fun last(at: Instant) = shadowOf(manager).setLastKnownLocation(LocationManager.GPS_PROVIDER, location(at))

    /** Waits until this many requests have ended and the app has heard of it. */
    private fun ended(count: Int) {
        eventually { finished.get() >= count }
        repeat(20) {
            Thread.sleep(2)
            idle()
        }
        assertEquals(count, asked.get())
    }

    /** An answer that no interruption hurries, like a slow socket. */
    private fun hold() {
        answer = {
            while (held.count > 0) try { held.await() } catch (_: InterruptedException) { }
            good
        }
    }

    @After fun letGo() = held.countDown()

    @Test fun withoutThePermissionNothingIsAsked() {
        gps(on = true)
        val car = position()
        car.refreshIfOld()
        ended(0)
        assertNull(car.position.value)
        assertFalse(network.watched)
    }

    @Test fun theInternetIsAskedAtTheSameTimeAsTheGps() {
        allow()
        gps(on = true)
        val car = position()
        car.refreshIfOld()
        assertTrue(gpsIsAsked())
        assertTrue(car.searching.value)
        eventually { car.position.value != null }
        assertEquals(riyadh, car.position.value)
        assertFalse("one answer is enough for the screen", car.searching.value)
        assertTrue("the GPS may still do better", gpsIsAsked())
        assertFalse(network.watched)
        assertEquals("kept with its mark", riyadh, position().position.value)
    }

    @Test fun aCarWithoutGpsOnlySaysThatItLooksUntilTheAnswer() {
        allow()
        gps(on = false)
        val car = position()
        car.refreshIfOld()
        assertTrue(car.searching.value)
        eventually { car.position.value != null }
        assertFalse(car.searching.value)
    }

    @Test fun nobodyIsAskedForADayAfterASuccess() {
        allow()
        gps(on = false)
        val car = position()
        car.refreshIfOld()
        eventually { car.position.value != null }
        car.stopSearch()
        now += hours(23)
        car.refreshIfOld()
        ended(1)
        car.stopSearch()
        now += hours(1)
        car.refreshIfOld()
        ended(2)
        assertEquals(riyadh, car.position.value)
    }

    @Test fun aFreshGpsPositionAsksNobody() {
        allow()
        gps(on = true)
        last(now - hours(23))
        val car = position()
        car.refreshIfOld()
        ended(0)
        assertEquals(cairo(now - hours(23)), car.position.value)
    }

    @Test fun afterAFailureOnlyNewInternetOrANewLookAsksAgain() {
        allow()
        gps(on = false)
        answer = { throw IOException("https://example.invalid 192.0.2.1 Riyadh") }
        val car = position()
        car.refreshIfOld()
        ended(1)
        assertFalse("not available", car.searching.value)
        idle(3_600_000)
        car.refreshIfOld()
        ended(1)
        network.change(online = false)
        ended(1)
        network.change(online = true)
        ended(2)
        car.stopSearch()
        network.change(online = true)
        ended(2)
        car.refreshIfOld()
        ended(3)
        answer = { good }
        network.change(online = true)
        ended(4)
        assertEquals(riyadh, car.position.value)
        network.change(online = true)
        ended(4)
    }

    @Test fun aRefusedAnswerIsAFailure() {
        allow()
        gps(on = false)
        answer = { good.replace("Asia/Riyadh", "Europe/Berlin") }
        val car = position()
        car.refreshIfOld()
        ended(1)
        assertNull(car.position.value)
        assertFalse(car.searching.value)
        assertTrue(network.watched)
    }

    @Test fun withoutInternetNothingIsAskedUntilItComes() {
        allow()
        gps(on = false)
        val car = position(online = false)
        car.refreshIfOld()
        ended(0)
        assertFalse(car.searching.value)
        network.change(online = true)
        ended(1)
        assertEquals(riyadh, car.position.value)
    }

    @Test fun whenTheScreenClosesTheAnswerIsNoLongerWanted() {
        allow()
        gps(on = true)
        hold()
        val car = position()
        car.refreshIfOld()
        eventually { asked.get() == 1 }
        car.stopSearch()
        assertFalse(car.searching.value)
        assertFalse(network.watched)
        assertFalse(gpsIsAsked())
        held.countDown()
        ended(1)
        assertNull(car.position.value)
    }

    @Test fun theGpsReplacesAnApproximatePositionLater() {
        allow()
        gps(on = true)
        val car = position()
        car.refreshIfOld()
        eventually { car.position.value != null }
        shadowOf(manager).simulateLocation(location(now))
        idle()
        assertEquals(cairo(now), car.position.value)
        assertFalse(gpsIsAsked())
        assertEquals("also on the disk, without the city", cairo(now), position().position.value)
    }

    @Test fun anAnswerAfterTheGpsIsIgnored() {
        allow()
        gps(on = true)
        hold()
        val car = position()
        car.refreshIfOld()
        eventually { asked.get() == 1 }
        shadowOf(manager).simulateLocation(location(now))
        idle()
        assertFalse(car.searching.value)
        held.countDown()
        ended(1)
        assertEquals(cairo(now), car.position.value)
        assertFalse(network.watched)
    }

    /** The radio starts meanwhile and reads the last position of another app. */
    @Test fun anAnswerAfterAFreshLastPositionIsIgnored() {
        allow()
        gps(on = false)
        hold()
        val car = position()
        car.refreshIfOld()
        eventually { asked.get() == 1 }
        last(now - hours(5))
        car.readLast()
        held.countDown()
        ended(1)
        assertEquals(cairo(now - hours(5)), car.position.value)
    }

    /** The first try failed, and before other internet comes the position is known. */
    @Test fun aFreshPositionEndsTheWaitForInternet() {
        allow()
        gps(on = false)
        answer = { throw IOException() }
        val car = position()
        car.refreshIfOld()
        ended(1)
        last(now - hours(5))
        car.readLast()
        assertFalse(network.watched)
        network.change(online = true)
        ended(1)
    }

    @Test fun anOldGpsPositionIsReplacedAndStaysAway() {
        allow()
        gps(on = false)
        last(now - hours(24))
        val car = position()
        car.refreshIfOld()
        assertEquals("until the answer it is the best one", cairo(now - hours(24)), car.position.value)
        ended(1)
        assertEquals(riyadh, car.position.value)
        car.readLast()
        assertEquals(riyadh, car.position.value)
    }

    @Test fun aLastGpsPositionOfTodayReplacesAnApproximateOne() {
        allow()
        gps(on = false)
        val car = position()
        car.refreshIfOld()
        eventually { car.position.value != null }
        last(now + hours(400)) // a wrong clock of the GPS
        car.readLast()
        assertEquals(riyadh, car.position.value)
        last(now - hours(1)) // older than the answer, but exact
        car.readLast()
        assertEquals(cairo(now - hours(1)), car.position.value)
    }

    /** Values saved by the first version have no mark. */
    @Test fun aSavedPositionWithoutTheMarkIsFromTheGps() {
        onMain {
            values.edit {
                it[doublePreferencesKey("lat")] = 30.04
                it[doublePreferencesKey("lng")] = 31.24
                it[longPreferencesKey("at")] = (now - hours(2)).toEpochMilli()
            }
        }
        allow()
        val car = position()
        assertEquals(cairo(now - hours(2)), car.position.value)
        car.refreshIfOld()
        ended(0)
    }

    @Test fun theLogNeverSaysWhere() {
        allow()
        gps(on = false)
        val car = position()
        answer = { throw IOException("https://example.invalid 192.0.2.1 Riyadh 24.7136") }
        car.refreshIfOld()
        ended(1)
        answer = { good.replace("Asia/Riyadh", "Europe/Berlin") }
        network.change(online = true)
        ended(2)
        answer = { good }
        network.change(online = true)
        ended(3)
        assertEquals(
            listOf(
                "No place from the internet: IOException", "No place from the internet: refused",
                "Place from the internet: found",
            ),
            log.lines,
        )
    }
}
