// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import app.quranradio.storage.load
import app.quranradio.storage.save
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class Position(val lat: Double, val lng: Double, val at: Instant)

/** Gets and keeps the last position, rounded to about 1 km. It never leaves the device. */
@SuppressLint("MissingPermission") // allowed() is asked first, and gps() handles a refusal
class CarPosition(
    private val context: Context,
    private val file: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val handler: Handler,
    private val now: () -> Instant,
) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val kept = MutableStateFlow<Position?>(null)
    private val looking = MutableStateFlow(false)
    val position: StateFlow<Position?> = kept
    val searching: StateFlow<Boolean> = looking

    /** When the kept position was taken. One from the future counts as old, or it would block every newer one. */
    private val keptAt get() = kept.value?.at?.takeIf { it <= now() }

    // Android 9 calls every method of this interface, so all of them must exist.
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            stopSearch()
            keep(location)
        }
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = stopSearch()
        @Deprecated("Still called by Android 9")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }
    private val giveUp = Runnable { stopSearch() }

    fun allowed(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Reads the last known GPS position. This does not switch the GPS on. */
    fun readLast() {
        if (!allowed()) return
        val last = gps { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) } ?: return
        if (last.time > (keptAt?.toEpochMilli() ?: 0)) keep(last)
    }

    /** Asks the GPS for one new position when the kept one is older than a day. Only while the screen is open. */
    fun refreshIfOld() {
        readLast()
        val at = keptAt
        if (at != null && Duration.between(at, now()) < MAX_AGE) return
        if (!allowed() || looking.value) return
        gps {
            if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return@gps
            looking.value = true
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0f, listener, handler.looper)
            handler.postDelayed(giveUp, SEARCH_MS)
        }
    }

    fun stopSearch() {
        if (!looking.value) return
        handler.removeCallbacks(giveUp)
        manager.removeUpdates(listener)
        looking.value = false
    }

    /** The permission can be taken away, and a car may have no GPS provider at all. */
    private fun <T> gps(block: () -> T): T? = try {
        block()
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun keep(location: Location) {
        val at = if (location.time > 0) Instant.ofEpochMilli(location.time) else now()
        val position = Position(rounded(location.latitude), rounded(location.longitude), at)
        scope.launch {
            file.save {
                it[LAT] = position.lat
                it[LNG] = position.lng
                it[AT] = at.toEpochMilli()
            }
        }
        kept.value = position
    }

    private fun rounded(degrees: Double) = (degrees * 100).roundToInt() / 100.0

    suspend fun load() {
        val saved = file.load()
        val lat = saved[LAT] ?: return
        val lng = saved[LNG] ?: return
        kept.value = Position(lat, lng, Instant.ofEpochMilli(saved[AT] ?: 0))
    }

    private companion object {
        val MAX_AGE: Duration = Duration.ofHours(24)
        const val SEARCH_MS = 60_000L
        val LAT = doublePreferencesKey("lat")
        val LNG = doublePreferencesKey("lng")
        val AT = longPreferencesKey("at")
    }
}
