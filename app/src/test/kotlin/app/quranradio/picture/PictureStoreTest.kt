// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.picture

import android.app.Application
import android.graphics.Bitmap
import app.quranradio.FakeLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A real JPEG of this size. */
internal fun jpeg(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it)
}.toByteArray()

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real pictures
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class PictureStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder by lazy { File(temporary.root, "pictures") }
    private val asked = mutableListOf<URL>()
    private var body: ByteArray? = null
    private val log = FakeLog()
    private val address = "https://example.invalid/%D8%A3.jpeg"

    private fun store(maxBytes: Long = 8_000_000) = PictureStore(
        folder, { asked += it; body ?: throw IOException("no answer") }, log, Dispatchers.Unconfined, maxBytes,
    )

    private fun size(bitmap: Bitmap?) = bitmap?.let { it.width to it.height }

    @Test fun thePictureIsDecodedDownToTheShownSize() = runTest {
        body = jpeg(1138, 640)
        assertEquals(480 to 270, size(store().load(address, 480, 270)))
        body = jpeg(254, 254)
        assertEquals("covers the width", 200 to 200, size(store().load("$address?square", 200, 100)))
        assertEquals("never enlarged", 254 to 254, size(store().load("$address?square", 480, 270)))
    }

    @Test fun aSavedPictureNeedsNoInternet() = runTest {
        body = jpeg(1138, 640)
        store().load(address, 480, 270)
        body = null
        assertNotNull(store().load(address, 480, 270))
        assertEquals(1, asked.size)
    }

    @Test fun onlyHttpsIsAsked() = runTest {
        listOf("http://example.invalid/a.jpeg", "ftp://example.invalid/a.jpeg", "picture.jpeg", "").forEach {
            assertNull(it, store().load(it, 480, 270))
        }
        assertTrue(asked.isEmpty())
    }

    @Test fun aFailedDownloadGivesNoPicture() = runTest {
        assertNull(store().load(address, 480, 270))
        assertEquals(1, asked.size)
    }

    @Test fun whatIsNoPictureIsNotSaved() = runTest {
        body = "<html>busy</html>".toByteArray()
        assertNull(store().load(address, 480, 270))
        assertTrue(folder.list().orEmpty().isEmpty())
    }

    @Test fun aBrokenSavedPictureIsLoadedAgain() = runTest {
        body = jpeg(1138, 640)
        store().load(address, 480, 270)
        folder.listFiles()!!.single().writeBytes(byteArrayOf(1, 2, 3))
        assertNotNull(store().load(address, 480, 270))
        assertEquals(2, asked.size)
    }

    @Test fun theOldestPictureGoesFirst() = runTest {
        body = jpeg(1138, 640)
        val limit = body!!.size * 2L
        listOf(1, 2).forEach {
            store(limit).load("$address?$it", 480, 270)
            File(folder, PictureStore.name("$address?$it")).setLastModified(it * 1_000L)
        }
        store(limit).load("$address?3", 480, 270)
        assertEquals(
            setOf(PictureStore.name("$address?2"), PictureStore.name("$address?3")), folder.list()!!.toSet(),
        )
    }

    @Test fun neitherTheFileNameNorTheLogHoldsTheAddress() = runTest {
        body = jpeg(1138, 640)
        store().load(address, 480, 270)
        body = null
        store().load("$address?other", 480, 270)
        assertTrue(folder.list()!!.single().matches(Regex("[0-9a-f]{64}")))
        assertEquals(listOf("No picture: IOException"), log.lines)
    }
}
