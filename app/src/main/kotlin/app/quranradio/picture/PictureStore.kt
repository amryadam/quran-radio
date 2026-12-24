// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.picture

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import app.quranradio.log.EventLog
import java.io.File
import java.io.IOException
import java.net.URL
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Programme pictures for the main screen. Whatever goes wrong, there is simply no picture. */
class PictureStore(
    private val folder: File,
    private val source: PictureSource,
    private val log: EventLog,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val maxBytes: Long = 8_000_000,
) {
    /** The picture, just large enough to cover this size in pixels. The address is never logged. */
    suspend fun load(address: String, width: Int, height: Int): Bitmap? = runInterruptible(io) {
        try {
            val url = URL(address)
            if (url.protocol != "https") throw IOException("not HTTPS")
            val file = File(folder, name(address))
            saved(file, width, height) ?: fresh(url, file, width, height)
        } catch (e: IOException) {
            log.add("No picture: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun saved(file: File, width: Int, height: Int): Bitmap? {
        if (!file.exists()) return null
        return try {
            decode(file.readBytes(), width, height)
        } catch (_: IOException) { // the car lost power while it was written
            file.delete()
            null
        }
    }

    /** Decodes first, so that only a real picture is saved. */
    private fun fresh(url: URL, file: File, width: Int, height: Int): Bitmap {
        val bytes = source.load(url)
        return decode(bytes, width, height).also { save(file, bytes) }
    }

    private fun decode(bytes: ByteArray, width: Int, height: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            val full = info.size
            val scale = maxOf(width.toFloat() / full.width, height.toFloat() / full.height).coerceAtMost(1f)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(
                (full.width * scale).roundToInt().coerceAtLeast(1),
                (full.height * scale).roundToInt().coerceAtLeast(1),
            )
        }

    private fun save(file: File, bytes: ByteArray) {
        folder.mkdirs()
        val fresh = File(folder, "new.tmp")
        fresh.writeBytes(bytes)
        fresh.renameTo(file) // never a half-written picture
        dropOldest()
    }

    private fun dropOldest() {
        val files = folder.listFiles().orEmpty().sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= maxBytes) return
            total -= file.length()
            file.delete()
        }
    }

    companion object {
        /** A hash, because an address is no file name and does not belong on the disk. */
        internal fun name(address: String): String =
            MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
