// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.File
import java.io.IOException

enum class InstallResult { INSTALLED, CANCELLED, BLOCKED, NO_SPACE, FAILED }

interface ApkInstaller {
    /** False until the driver allows this app to install others. */
    val allowed: Boolean

    /** Takes every earlier session back and opens a new one, whose number Android puts into each answer. */
    @Throws(IOException::class)
    fun newSession(file: File): Int

    /** Hands the file to Android, which then asks the driver. Any refusal is an IOException. For a worker thread. */
    @Throws(IOException::class)
    fun install(session: Int, file: File)

    fun abandon(session: Int)
}
