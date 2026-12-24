// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import app.quranradio.testContext
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The answers of Android about a file are put in by hand, because a test cannot sign an APK. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ApkCheckTest {
    private val context = testContext()
    private val manager = shadowOf(context.packageManager)
    private val file = File(context.cacheDir, "a.apk").also { it.writeText("apk") }
    // The SHA-256 of the three letters "apk".
    private val hash = java.security.MessageDigest.getInstance("SHA-256").digest("apk".toByteArray())
        .joinToString("") { "%02x".format(it) }
    private val manifest = UpdateManifest(12, "1.2", 28, 3, hash, "", "")
    private val ours = Signature("0a0b")

    private fun info(code: Long, name: String = context.packageName, key: Signature = ours) = PackageInfo().apply {
        packageName = name
        longVersionCode = code
        signingInfo = SigningInfo()
        shadowOf(signingInfo).setSignatures(arrayOf(key))
    }

    private fun check(found: PackageInfo?, manifest: UpdateManifest = this.manifest): Boolean {
        if (found != null) manager.setPackageArchiveInfo(file.path, found)
        return ApkCheck(context).isRight(file, manifest)
    }

    @Before fun install() {
        val installed = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_ACTIVITIES)
        installed.longVersionCode = 11
        installed.signingInfo = info(11).signingInfo
        manager.installPackage(installed)
    }

    @Test fun theRightFileIsAccepted() = assertTrue(check(info(12)))

    @Test fun aWrongSizeOrHashIsRefused() {
        assertFalse(check(info(12), manifest.copy(size = 4)))
        assertFalse(check(info(12), manifest.copy(sha256 = "0".repeat(64))))
    }

    @Test fun anotherAppIsRefused() = assertFalse(check(info(12, name = "example.other")))

    @Test fun anotherVersionThanTheManifestSaysIsRefused() = assertFalse(check(info(13)))

    @Test fun anOlderOrTheSameVersionIsRefused() {
        assertFalse(check(info(11), manifest.copy(versionCode = 11)))
        assertFalse(check(info(10), manifest.copy(versionCode = 10)))
    }

    @Test fun anotherCertificateIsRefused() {
        assertFalse(check(info(12, key = Signature("0c0d"))))
        assertFalse("none at all", check(info(12).apply { signingInfo = null }))
    }

    @Test fun aFileThatIsNoAppIsRefused() = assertFalse(check(null))
}
