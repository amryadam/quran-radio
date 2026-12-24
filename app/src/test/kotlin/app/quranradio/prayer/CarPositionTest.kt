// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import android.Manifest
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import app.quranradio.FakeLog
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.testContext
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class CarPositionTest {
    private val context = testContext()
    private val manager = context.getSystemService(LocationManager::class.java)
    private var now = Instant.parse("2026-12-24T10:00:00Z")

    private val values = MemoryValues()
    private val noInternet = PlaceSearch(
        { throw IOException() }, { FakeNetwork(online = false, it) }, mainScope, { now }, { ZoneId.of("UTC") }, FakeLog(),
    )
    private fun position() = CarPosition(context, values, mainScope, Handler(Looper.getMainLooper()), noInternet) { now }
        .also { onMain { it.load() } }

    private fun allow() = shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun location(at: Instant) = Location(LocationManager.GPS_PROVIDER).apply {
        latitude = 30.04449
        longitude = 31.2357
        time = at.toEpochMilli()
        elapsedRealtimeNanos = 1
        accuracy = 5f
    }

    @Suppress("DEPRECATION") // setting it this way delivers nothing to listeners
    private fun last(at: Instant) =
        shadowOf(manager).setLastKnownLocation(LocationManager.GPS_PROVIDER, location(at))

    private fun gpsOn() = shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun withoutPermissionNothingIsRead() {
        gpsOn()
        last(now)
        val car = position()
        car.refreshIfOld()
        assertNull(car.position.value)
        assertFalse(car.searching.value)
    }

    @Test fun theLastPositionIsRoundedAndKept() {
        allow()
        gpsOn()
        last(now)
        val car = position()
        car.refreshIfOld()
        assertEquals(Position(30.04, 31.24, now), car.position.value)
        assertFalse("a fresh position needs no search", car.searching.value)
        assertEquals(car.position.value, position().position.value)
    }

    @Test fun anOldPositionAsksTheGpsOnce() {
        allow()
        gpsOn()
        last(now.minus(Duration.ofHours(25)))
        val car = position()
        car.refreshIfOld()
        assertTrue(car.searching.value)
        shadowOf(manager).simulateLocation(location(now))
        idle()
        assertFalse(car.searching.value)
        assertEquals(now, car.position.value?.at)
    }

    @Test fun aPositionFromTheFutureCountsAsOld() {
        allow()
        gpsOn()
        last(now.plus(Duration.ofDays(400)))
        position().readLast()
        last(now.minus(Duration.ofHours(25)))
        val car = position()
        car.refreshIfOld()
        assertEquals(now.minus(Duration.ofHours(25)), car.position.value?.at)
        assertTrue(car.searching.value)
    }

    @Test fun aPositionFromTheFutureAsksTheGps() {
        allow()
        gpsOn()
        last(now.plus(Duration.ofDays(400)))
        val car = position()
        car.refreshIfOld()
        assertTrue(car.searching.value)
    }

    @Test fun theSearchEndsAfterSixtySeconds() {
        allow()
        gpsOn()
        val car = position()
        car.refreshIfOld()
        idle(59_999)
        assertTrue(car.searching.value)
        idle(1)
        assertFalse(car.searching.value)
        assertTrue(shadowOf(manager).getLocationRequests(LocationManager.GPS_PROVIDER).isEmpty())
    }

    @Test fun aSwitchedOffGpsIsNotAsked() {
        allow()
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        val car = position()
        car.refreshIfOld()
        assertFalse(car.searching.value)
    }
}
