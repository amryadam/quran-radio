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
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.storage.load
import app.quranradio.storage.save
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class Position(
    val lat: Double,
    val lng: Double,
    val at: Instant,
    val approximate: Boolean = false, // from the internet connection, not from the GPS
    val city: String? = null,          // only with an approximate one
)

/**
 * Gets and keeps the last position, rounded to about 1 km. It never leaves the device.
 *
 * | Kept now | A GPS position | An approximate place |
 * | --- | --- | --- |
 * | Nothing, or older than a day | is kept | is kept |
 * | From the GPS, younger | is kept if newer | is ignored |
 * | Approximate, younger | is kept, unless it is older than a day | is not asked for |
 */
@SuppressLint("MissingPermission") // allowed() is asked first, and gps() handles a refusal
class CarPosition(
    private val context: Context,
    private val file: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val handler: Handler,
    private val places: PlaceSearch,
    private val now: () -> Instant,
) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val kept = MutableStateFlow<Position?>(null)
    private val looking = MutableStateFlow(false)
    val position: StateFlow<Position?> = kept
    val searching: StateFlow<Boolean> = looking

    private var gpsRuns = false

    /** When the kept position was taken. One from the future counts as old, or it would block every newer one. */
    private val keptAt get() = kept.value?.at?.takeIf { it <= now() }

    private fun isFresh(at: Instant) = at <= now() && Duration.between(at, now()) < MAX_AGE
    private val keptIsFresh get() = kept.value?.let { isFresh(it.at) } ?: false

    // Android 9 calls every method of this interface, so all of them must exist.
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            stopSearch()
            keep(location)
        }
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = stopGps()
        @Deprecated("Still called by Android 9")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }
    private val giveUp = Runnable { stopGps() }

    private val fromInternet = object : PlaceSearch.Listener {
        override fun onFound(place: Place) {
            val better = kept.value?.takeIf { !it.approximate && isFresh(it.at) }
            if (better == null) keep(Position(place.lat, place.lng, now(), approximate = true, place.city))
            tellSearching()
        }
        override fun onAskingChanged() = tellSearching()
    }

    fun allowed(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Reads the last known GPS position. This does not switch the GPS on. */
    fun readLast() {
        if (!allowed()) return
        val last = gps { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) } ?: return
        if (isBetter(Instant.ofEpochMilli(last.time))) keep(last)
    }

    private fun isBetter(last: Instant): Boolean {
        val newer = last > (keptAt ?: Instant.EPOCH)
        if (kept.value?.approximate != true) return newer
        // One that is older than a day was replaced for its age and must not come back.
        return last <= now() && (newer || isFresh(last))
    }

    /**
     * Asks the GPS and the internet at the same time when the kept position is older than a day.
     * Only while the screen is open. A second call changes nothing for what is still running.
     */
    fun refreshIfOld() {
        readLast()
        if (keptIsFresh || !allowed()) return
        places.start(fromInternet)
        if (!gpsRuns) startGps()
        tellSearching()
    }

    fun stopSearch() {
        places.stop()
        stopGps()
        tellSearching()
    }

    private fun startGps() {
        gps {
            if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return@gps
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0f, listener, handler.looper)
            gpsRuns = true
            handler.postDelayed(giveUp, SEARCH_MS)
        }
    }

    private fun stopGps() {
        if (!gpsRuns) return
        handler.removeCallbacks(giveUp)
        manager.removeUpdates(listener)
        gpsRuns = false
        tellSearching()
    }

    /** The driver waits only for the first answer, although the GPS may go on after it. */
    private fun tellSearching() {
        looking.value = (gpsRuns || places.asking) && !keptIsFresh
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
        keep(Position(rounded(location.latitude), rounded(location.longitude), at))
        if (keptIsFresh) places.stop()
        tellSearching()
    }

    private fun keep(position: Position) {
        scope.launch {
            file.save {
                it[LAT] = position.lat
                it[LNG] = position.lng
                it[AT] = position.at.toEpochMilli()
                it[APPROXIMATE] = position.approximate
                if (position.city == null) it.remove(CITY) else it[CITY] = position.city
            }
        }
        kept.value = position
    }

    suspend fun load() {
        val saved = file.load()
        val lat = saved[LAT] ?: return
        val lng = saved[LNG] ?: return
        val approximate = saved[APPROXIMATE] ?: false // values without the mark are from the GPS
        kept.value = Position(lat, lng, Instant.ofEpochMilli(saved[AT] ?: 0), approximate, saved[CITY])
    }

    private companion object {
        val MAX_AGE: Duration = Duration.ofHours(24)
        const val SEARCH_MS = 60_000L
        val LAT = doublePreferencesKey("lat")
        val LNG = doublePreferencesKey("lng")
        val AT = longPreferencesKey("at")
        val APPROXIMATE = booleanPreferencesKey("approximate")
        val CITY = stringPreferencesKey("city")
    }
}
