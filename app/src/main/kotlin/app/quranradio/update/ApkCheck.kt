// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Everything that must be true before a downloaded file may be installed. Android checks the signature again. */
class ApkCheck(private val context: Context) {
    /** Reads the whole file, so call it from a worker thread. */
    fun isRight(file: File, manifest: UpdateManifest): Boolean {
        if (file.length() != manifest.size || sha256(file) != manifest.sha256) return false
        // Android 9 reads the certificate of a file only when the older flag is there too.
        @Suppress("DEPRECATION")
        val found = context.packageManager.getPackageArchiveInfo(
            file.path, PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
        ) ?: return false
        val installed = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        return found.packageName == context.packageName &&
            found.longVersionCode == manifest.versionCode &&
            found.longVersionCode > installed.longVersionCode &&
            signers(found).let { it.isNotEmpty() && it == signers(installed) }
    }

    private fun signers(info: PackageInfo) = info.signingInfo?.apkContentsSigners.orEmpty().toSet()

    private fun sha256(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: IOException) {
        null
    }
}
