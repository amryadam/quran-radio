// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.quranradio.details.Details
import app.quranradio.log.EventLog
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.RadioState
import app.quranradio.settings.Settings
import app.quranradio.settings.SettingsValues
import app.quranradio.usage.Usage
import java.io.InputStream
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** Works only while a screen collects it, and 5 s longer, so that a short look elsewhere starts nothing again. */
private fun <T> Flow<T>.asUiState(owner: ViewModel): StateFlow<T?> =
    stateIn(owner.viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

/** What the whole window needs: the language and the appearance. Null until the saved values are known. */
data class MainState(val settings: SettingsValues, val clockChanges: Int)

class MainViewModel(
    load: suspend () -> Unit,
    settings: StateFlow<SettingsValues>,
    clockChanges: StateFlow<Int>,
) : ViewModel() {
    val uiState: StateFlow<MainState?> = combine(settings, clockChanges, ::MainState).onStart { load() }.asUiState(this)
}

/** The facts of the main screen. The words are added on the screen, because they need the car's language. */
class HomeViewModel(
    details: Flow<Details>,
    radio: StateFlow<RadioState>,
    usage: StateFlow<Usage>,
    searching: StateFlow<Boolean>,
    private val positionAllowed: () -> Boolean,
    private val loadPicture: suspend (address: String, width: Int, height: Int) -> Bitmap?,
    val play: () -> Unit,
    val stop: () -> Unit,
) : ViewModel() {
    private val asked = MutableStateFlow(false)

    val uiState: StateFlow<HomeState?> = combine(details, radio, usage, searching, asked) { now, state, use, looking, was ->
        HomeState(state, now, use, PositionSearch(positionAllowed(), looking, was))
    }.asUiState(this)

    fun askedForPosition() {
        asked.value = true
    }

    /** In pixels. Null for any failure. */
    suspend fun picture(address: String, width: Int, height: Int): Bitmap? = loadPicture(address, width, height)
}

class TodayViewModel(details: Flow<Details>) : ViewModel() {
    val uiState: StateFlow<Details?> = details.asUiState(this)
}

data class SettingsState(
    val values: SettingsValues,
    val methodInUse: PrayerMethod,     // never AUTOMATIC
    val accessGranted: Boolean,
    val updateAvailable: Boolean,
)

class SettingsViewModel(
    details: Flow<Details>,
    private val settings: Settings,
    updateAvailable: Flow<Boolean>,
    private val accessIsGranted: () -> Boolean,
    private val log: EventLog,
) : ViewModel() {
    private val access = MutableStateFlow(accessIsGranted())

    val uiState: StateFlow<SettingsState?> = combine(details, settings.values, access, updateAvailable) { now, values, on, update ->
        SettingsState(values, now.prayerMethod, on, update)
    }.asUiState(this)

    /** The driver may come back from the car's own page for notification access. */
    fun lookAtAccess() {
        access.value = accessIsGranted()
    }

    fun update(change: (SettingsValues) -> SettingsValues) = settings.update(change)

    fun noAccessPage() = log.add("This car has no page for notification access")
}

class AboutViewModel(
    val position: StateFlow<Position?>,
    private val log: EventLog,
    private val openLicence: (file: String) -> InputStream,
) : ViewModel() {
    fun noInstallPage() = log.add("This car has no page for installing from an app")

    suspend fun readLog(): String = log.read()

    fun clearLog() = log.clear()

    suspend fun readLicence(licence: Licence): String =
        withContext(Dispatchers.IO) { openLicence(licence.file).bufferedReader().use { it.readText() } }
}
