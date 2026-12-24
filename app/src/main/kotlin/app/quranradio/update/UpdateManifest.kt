// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.IOException
import org.json.JSONException
import org.json.JSONObject

/** One release, as its update.json describes it. */
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int,
    val size: Long,
    val sha256: String,
    val notesEnglish: String,
    val notesArabic: String,
)

/** The file comes from the internet, so every field has a limit. One wrong field refuses all of it. */
@Throws(IOException::class)
fun parseManifest(text: String): UpdateManifest = try {
    val json = JSONObject(text)
    val notes = json.optJSONObject("notes") ?: JSONObject()
    val manifest = UpdateManifest(
        versionCode = json.getLong("versionCode"),
        versionName = json.getString("versionName"),
        minSdk = json.getInt("minSdk"),
        size = json.getLong("size"),
        sha256 = json.getString("sha256").lowercase(),
        notesEnglish = notes.optString("en"),
        notesArabic = notes.optString("ar"),
    )
    val good = manifest.versionCode in 1..Int.MAX_VALUE &&
        manifest.versionName.matches(VERSION) &&
        manifest.minSdk in 1..1_000 &&
        manifest.size in 1..UpdateApi.MAX_APK_BYTES &&
        manifest.sha256.matches(Regex("[0-9a-f]{64}")) &&
        manifest.notesEnglish.length <= MAX_NOTES && manifest.notesArabic.length <= MAX_NOTES
    if (!good) throw IOException("a wrong field in update.json")
    manifest
} catch (e: JSONException) {
    throw IOException("update.json cannot be read", e)
}

/** Digits and dots, because the name becomes a part of the download's address. */
private val VERSION = Regex("[0-9]{1,4}([.][0-9]{1,4}){0,3}")
private const val MAX_NOTES = 500
