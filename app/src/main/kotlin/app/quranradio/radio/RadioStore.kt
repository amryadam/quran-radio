// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.content.ContentResolver
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import app.quranradio.storage.load
import app.quranradio.storage.save

/**
 * "Wanted" and the last boot that was handled, in the file "radio".
 * After load() the answers come from memory. A save returns when it is on the disk.
 */
class RadioStore(private val file: DataStore<Preferences>, private val bootCount: () -> Int?) {
    private var handledInThisProcess = false
    private var wantedInBoot = UNKNOWN
    private var handledBoot = UNKNOWN

    suspend fun load() {
        val saved = file.load()
        wantedInBoot = saved[WANTED_IN_BOOT] ?: UNKNOWN
        handledBoot = saved[HANDLED_BOOT] ?: UNKNOWN
    }

    /** The radio starts now, so it is wanted, and this boot is handled. */
    suspend fun saveStart() {
        handledInThisProcess = true
        handledBoot = bootCount() ?: UNKNOWN
        wantedInBoot = handledBoot
        write()
    }

    /** The driver said no, so this boot starts nothing any more. */
    suspend fun saveStop() {
        wantedInBoot = UNKNOWN
        saveBootHandled()
    }

    suspend fun saveEnd() {
        wantedInBoot = UNKNOWN
        write()
    }

    suspend fun saveBootHandled() {
        handledInThisProcess = true
        handledBoot = bootCount() ?: UNKNOWN
        write()
    }

    /** False when it was wanted in an earlier boot, or when the boot cannot be told. */
    fun wantedInThisBoot(): Boolean = bootCount().let { it != null && it == wantedInBoot }

    fun bootHandled(): Boolean = bootCount()?.let { it == handledBoot } ?: handledInThisProcess

    private suspend fun write() {
        val wanted = wantedInBoot
        val handled = handledBoot
        file.save {
            it[WANTED_IN_BOOT] = wanted
            it[HANDLED_BOOT] = handled
        }
    }

    companion object {
        private const val UNKNOWN = -1
        private val WANTED_IN_BOOT = intPreferencesKey("wantedInBoot")
        private val HANDLED_BOOT = intPreferencesKey("handledBoot")

        fun bootCount(resolver: ContentResolver): Int? = try {
            Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT)
        } catch (_: Settings.SettingNotFoundException) {
            null
        }
    }
}
