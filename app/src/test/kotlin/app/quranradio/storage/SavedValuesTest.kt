// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.storage

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import app.quranradio.testContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The only tests with real files. The others use a store in memory. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SavedValuesTest {
    private val context = testContext()
    private val file = context.preferencesDataStoreFile("test")
    private val number = intPreferencesKey("number")

    @Test fun aSavedValueIsOnTheDiskWhenSaveReturns() = runBlocking {
        val job = Job()
        val first = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        first.save { it[number] = 7 }
        assertTrue(file.length() > 0)
        job.cancelAndJoin() // the process ends
        assertEquals(7, savedValues(context, "test").load()[number])
    }

    @Test fun aBrokenFileStartsEmptyAndCanBeWrittenAgain() = runBlocking {
        file.parentFile!!.mkdirs()
        file.writeBytes(ByteArray(40) { 0x7F })
        val values = savedValues(context, "test")
        assertNull(values.load()[number])
        values.save { it[number] = 8 }
        assertEquals(8, values.load()[number])
    }

    @Test fun aFileThatCannotBeWrittenIsIgnored() = runBlocking {
        file.mkdirs() // a folder stands where the file should be
        val values = savedValues(context, "test")
        values.save { it[number] = 9 }
        assertNull(values.load()[number])
    }
}
