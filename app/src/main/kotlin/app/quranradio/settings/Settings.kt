// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.prayer.PrayerMethod
import app.quranradio.storage.load
import app.quranradio.storage.save
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class AppLanguage { SAME_AS_CAR, ARABIC, ENGLISH }

/** Light and dark, fixed or by day and night like the car. */
enum class Appearance { SAME_AS_CAR, LIGHT, DARK }

data class SettingsValues(
    val startWithCar: Boolean = true,
    val resumeAfterCarPlay: Boolean = true,
    val steadyVolume: Boolean = true,
    val language: AppLanguage = AppLanguage.SAME_AS_CAR,
    val appearance: Appearance = Appearance.SAME_AS_CAR,
    val prayerMethod: PrayerMethod = PrayerMethod.AUTOMATIC,
)

/** The user's choices, in the file "settings". A change counts at once and is saved a moment later. */
class Settings(private val file: DataStore<Preferences>, private val scope: CoroutineScope) {
    private val state = MutableStateFlow(SettingsValues())
    val values: StateFlow<SettingsValues> = state

    suspend fun load() {
        val saved = file.load()
        val default = SettingsValues()
        state.value = SettingsValues(
            startWithCar = saved[START] ?: default.startWithCar,
            resumeAfterCarPlay = saved[RESUME] ?: default.resumeAfterCarPlay,
            steadyVolume = saved[STEADY] ?: default.steadyVolume,
            // An unknown name, perhaps from another version, falls back to the default.
            language = AppLanguage.entries.find { it.name == saved[LANGUAGE] } ?: default.language,
            appearance = Appearance.entries.find { it.name == saved[APPEARANCE] } ?: default.appearance,
            prayerMethod = PrayerMethod.entries.find { it.name == saved[METHOD] } ?: default.prayerMethod,
        )
    }

    fun update(change: (SettingsValues) -> SettingsValues) {
        val new = change(state.value)
        state.value = new
        scope.launch {
            file.save {
                it[START] = new.startWithCar
                it[RESUME] = new.resumeAfterCarPlay
                it[STEADY] = new.steadyVolume
                it[LANGUAGE] = new.language.name
                it[APPEARANCE] = new.appearance.name
                it[METHOD] = new.prayerMethod.name
            }
        }
    }

    private companion object {
        val START = booleanPreferencesKey("startWithCar")
        val RESUME = booleanPreferencesKey("resumeAfterCarPlay")
        val STEADY = booleanPreferencesKey("steadyVolume")
        val LANGUAGE = stringPreferencesKey("language")
        val APPEARANCE = stringPreferencesKey("appearance")
        val METHOD = stringPreferencesKey("prayerMethod")
    }
}
