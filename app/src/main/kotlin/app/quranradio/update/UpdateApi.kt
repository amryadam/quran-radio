// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection

/** The two files of a release. `open` can bind a request to one network, or keep its connection to close it. */
interface UpdateSource {
    /** Of the newest release. */
    @Throws(IOException::class)
    fun manifest(open: (URL) -> URLConnection = URL::openConnection): String

    /** Writes the APK of exactly this release into the file, and says how many bytes have arrived. */
    @Throws(IOException::class)
    fun apk(
        into: File, found: UpdateManifest, open: (URL) -> URLConnection = URL::openConnection, progress: (Long) -> Unit,
    )
}

/** Only GitHub itself and the hosts that keep its files, and only over HTTPS. */
internal fun fromGitHub(url: URL): Boolean =
    url.protocol == "https" && (url.port == -1 || url.port == 443) &&
        (url.host == "github.com" || url.host.endsWith(".githubusercontent.com"))

/**
 * Reads the plain links of the releases. GitHub's REST API is not used: it allows 60 requests an hour for one
 * internet address, which a phone can share with many people. Call it from a worker thread.
 */
class UpdateApi(
    private val releases: String,
    private val addBytes: (Long) -> Unit,
    private val allowed: (URL) -> Boolean = ::fromGitHub,
) : UpdateSource {
    override fun manifest(open: (URL) -> URLConnection): String {
        val body = ByteArrayOutputStream()
        read(URL("$releases/latest/download/update.json"), body, MAX_MANIFEST_BYTES, Deadline(MAX_CHECK_MS), open) {}
        return body.toString("UTF-8")
    }

    override fun apk(
        into: File, found: UpdateManifest, open: (URL) -> URLConnection, progress: (Long) -> Unit,
    ) {
        // Not "latest": a newer release may have come since the check, and its file would not fit this manifest.
        val address = URL("$releases/download/v${found.versionName}/quran-radio.apk")
        into.outputStream().use { read(address, it, minOf(found.size, MAX_APK_BYTES), null, open, progress) }
        if (into.length() != found.size) throw IOException("the file ended early")
    }

    private fun read(
        start: URL, into: OutputStream, limit: Long, deadline: Deadline?, open: (URL) -> URLConnection,
        progress: (Long) -> Unit,
    ) {
        val connection = follow(start, deadline, open)
        try {
            if (connection.contentLengthLong > limit) throw IOException(TOO_LARGE)
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            connection.inputStream.use { input ->
                while (true) {
                    if (Thread.interrupted()) throw InterruptedIOException() // cancelled
                    deadline?.leftMs()
                    val count = input.read(buffer)
                    if (count < 0) break
                    addBytes(count.toLong())
                    total += count
                    if (total > limit) throw IOException(TOO_LARGE)
                    into.write(buffer, 0, count)
                    progress(total)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Follows the redirects itself, because each of them must stay with GitHub. */
    private fun follow(start: URL, deadline: Deadline?, open: (URL) -> URLConnection): HttpURLConnection {
        var url = start
        repeat(MAX_STEPS) {
            if (!allowed(url)) throw IOException("a foreign address")
            val connection = open(url) as HttpURLConnection
            // Half of what is left for connecting, and half for the answer.
            val timeout = deadline?.let { (it.leftMs() / 2).coerceAtLeast(1) } ?: TIMEOUT_MS
            connection.connectTimeout = timeout
            connection.readTimeout = timeout
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "QuranRadio/1.0")
            val status = try {
                connection.responseCode
            } catch (e: IOException) {
                connection.disconnect()
                throw e
            }
            if (status == HttpURLConnection.HTTP_OK) return connection
            val next = connection.getHeaderField("Location")
            connection.disconnect()
            if (status !in REDIRECTS || next == null) throw IOException("status $status")
            url = URL(url, next)
        }
        throw IOException("too many redirects")
    }

    /** A check may keep the car awake for 20 seconds and no longer. */
    private class Deadline(allMs: Int) {
        private val end = System.nanoTime() + allMs * 1_000_000L
        fun leftMs(): Int {
            val left = (end - System.nanoTime()) / 1_000_000
            if (left <= 0) throw IOException("too slow")
            return left.toInt()
        }
    }

    companion object {
        const val MAX_APK_BYTES = 20_000_000L
        private const val MAX_MANIFEST_BYTES = 16_384L
        private const val TIMEOUT_MS = 15_000
        private const val MAX_CHECK_MS = 20_000
        private const val MAX_STEPS = 5
        private const val TOO_LARGE = "larger than allowed"
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)

        fun releasesOf(repository: String) = "https://github.com/$repository/releases"
    }
}
