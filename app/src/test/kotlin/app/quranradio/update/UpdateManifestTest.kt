// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal val SHA = "ab".repeat(32)

internal fun manifestText(code: String = "12", name: String = "1.2", size: String = "6100000", sha: String = SHA) =
    """{"versionCode":$code,"versionName":"$name","minSdk":28,"size":$size,"sha256":"$sha",
        "notes":{"en":"Better","ar":"أفضل"}}"""

@RunWith(RobolectricTestRunner::class) // org.json is Android's
@Config(sdk = [28], application = android.app.Application::class)
class UpdateManifestTest {
    private fun refused(text: String) {
        assertThrows(text, IOException::class.java) { parseManifest(text) }
    }

    @Test fun aGoodFileIsRead() = assertEquals(
        UpdateManifest(12, "1.2", 28, 6_100_000, SHA, "Better", "أفضل"), parseManifest(manifestText(sha = SHA.uppercase())),
    )

    /** The name becomes a part of the download's address. */
    @Test fun aVersionIsDigitsAndDots() = listOf("1", "1.0", "1.12.3").forEach {
        assertEquals(it, parseManifest(manifestText(name = it)).versionName)
    }

    @Test fun notesMayBeMissing() {
        val text = """{"versionCode":2,"versionName":"1.1","minSdk":28,"size":5,"sha256":"$SHA"}"""
        assertEquals("", parseManifest(text).notesArabic)
    }

    @Test fun aMissingFieldRefusesAll() {
        listOf("versionCode", "versionName", "minSdk", "size", "sha256").forEach {
            refused(manifestText().replace("\"$it\"", "\"other\""))
        }
        listOf("", "not json", "[]").forEach(::refused)
    }

    @Test fun aWrongOrOversizedFieldRefusesAll() {
        listOf("0", "-1", "3000000000", "\"x\"").forEach { refused(manifestText(code = it)) }
        listOf("", "1.2 beta", "1.2-rc1", "1..2", "1.", ".1", "v1.2", "1/2", "..", "1.2\\n", "9".repeat(21), "../x", "١.٢").forEach { refused(manifestText(name = it)) }
        listOf("0", "20000001").forEach { refused(manifestText(size = it)) }
        listOf("", "ab", "zz".repeat(32)).forEach { refused(manifestText(sha = it)) }
        refused(manifestText().replace("Better", "x".repeat(501)))
    }
}
