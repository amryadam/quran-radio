// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.settings

import android.app.Application
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.prayer.PrayerMethod
import app.quranradio.storage.save
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SettingsTest {
    private val values = MemoryValues()
    private fun settings() = Settings(values, mainScope).also { onMain { it.load() } }

    @Test fun defaults() = assertEquals(
        SettingsValues(true, true, true, AppLanguage.SAME_AS_CAR, Appearance.SAME_AS_CAR, PrayerMethod.AUTOMATIC),
        settings().values.value,
    )

    @Test fun choicesAreKept() {
        val chosen = SettingsValues(false, false, false, AppLanguage.ARABIC, Appearance.LIGHT, PrayerMethod.UMM_AL_QURA)
        settings().update { chosen }
        assertEquals(chosen, settings().values.value)
    }

    @Test fun anUnknownSavedValueFallsBackToTheDefault() {
        onMain {
            values.save {
                it[stringPreferencesKey("language")] = "KLINGON"
                it[stringPreferencesKey("appearance")] = "PINK"
            }
        }
        assertEquals(AppLanguage.SAME_AS_CAR, settings().values.value.language)
        assertEquals(Appearance.SAME_AS_CAR, settings().values.value.appearance)
    }
}
