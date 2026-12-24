// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.flow.first

/** One small file of values. There may be only one of these for each file. */
fun savedValues(context: Context, name: String): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    // The car can lose power at any moment. A broken file is worth less than an app that starts.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
) { context.preferencesDataStoreFile(name) }

/** What is on the disk, or nothing when it cannot be read. */
suspend fun DataStore<Preferences>.load(): Preferences = try {
    data.first()
} catch (_: IOException) {
    emptyPreferences()
}

/** Returns when the values are on the disk. A full disk must never stop the radio. */
suspend fun DataStore<Preferences>.save(change: (MutablePreferences) -> Unit) {
    try {
        edit { change(it) }
    } catch (_: IOException) {
    }
}
