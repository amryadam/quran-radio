// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import app.quranradio.graph
import app.quranradio.holdWhile
import java.io.File
import java.io.IOException

/** Android always asks the driver. There is no silent installation, and this app does not try one. */
class SessionInstaller(private val context: Context) : ApkInstaller {
    private val installer = context.packageManager.packageInstaller

    override val allowed get() = context.packageManager.canRequestPackageInstalls()

    override fun newSession(file: File): Int = orIOException {
        installer.mySessions.forEach { abandon(it.sessionId) }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(file.length())
        installer.createSession(params)
    }

    override fun install(session: Int, file: File) = orIOException { handOver(session, file) }

    private fun <T> orIOException(work: () -> T): T = try {
        work()
    } catch (e: SecurityException) { // installing is forbidden, or the session ended in the meantime
        throw IOException("Android refused the session", e)
    } catch (e: IllegalStateException) { // too many sessions, or one that is not ready
        throw IOException("Android refused the session", e)
    }

    private fun handOver(id: Int, file: File) {
        var asked = false
        try {
            installer.openSession(id).use { session ->
                session.openWrite("quran-radio.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                session.commit(answer(id).intentSender)
                asked = true
            }
        } finally {
            if (!asked) abandon(id) // a half copy would keep its space
        }
    }

    override fun abandon(session: Int) = try {
        installer.abandonSession(session)
    } catch (_: SecurityException) { // it ended in the meantime
    }

    /** Android writes its answer into this intent, so it must be mutable. It can reach only our own receiver. */
    private fun answer(id: Int) = PendingIntent.getBroadcast(
        context, id, Intent(context, InstallReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
    )
}

/** Android's answers about an installation. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val asks = status == PackageInstaller.STATUS_PENDING_USER_ACTION
        if (asks && showQuestion(context, intent)) return
        val result = if (asks) InstallResult.BLOCKED else resultOf(status)
        holdWhile(context.graph) { updates?.onInstallResult(session, result)?.join() }
    }

    /** False in a car that has no page to confirm an installation, or that does not let this app open it. */
    private fun showQuestion(context: Context, intent: Intent): Boolean {
        @Suppress("DEPRECATION")
        val question = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return false
        return try {
            context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    internal companion object {
        fun resultOf(status: Int) = when (status) {
            PackageInstaller.STATUS_SUCCESS -> InstallResult.INSTALLED
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallResult.CANCELLED
            PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallResult.BLOCKED
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallResult.NO_SPACE
            else -> InstallResult.FAILED // a conflict, a wrong file, or a file for another car
        }
    }
}

/** Runs once in the new version. The widgets still show what the old one drew. */
class ReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) holdWhile(context.graph) { onAppReplaced() }
    }
}
