// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.text

import android.app.Application
import app.quranradio.R
import app.quranradio.prayer.Position
import app.quranradio.radio.EndReason
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioState
import app.quranradio.radio.StreamSource
import app.quranradio.radio.VoiceSnapshot
import app.quranradio.schedule.Programme
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.usage.Usage
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class RadioTextsTest {
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private val english = RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh)
    private val arabic = RadioTexts.of(testContext(), AppLanguage.ARABIC, riyadh)

    private val wanted = RadioState(wanted = true, online = true)
    private val held = wanted.copy(focus = Focus.HELD)
    private val call = VoiceSnapshot(callOrAssistant = true, guidance = true)

    /** Every row of the table "States": state, English, Arabic, and whether the button is Play. */
    @Test fun everyStateHasItsWords() {
        listOf(
            Row(RadioState(), "Stopped", "متوقف", true),
            Row(RadioState(end = EndReason.CARPLAY_MUSIC), "Stopped for CarPlay music", "توقّف لأن CarPlay يشغّل الصوت", true),
            Row(RadioState(end = EndReason.OTHER_APP), "Stopped for another app", "توقّف لأن تطبيقًا آخر يستخدم الصوت", true),
            Row(wanted.copy(gate = Gate.CARPLAY_MUSIC), "Waiting for CarPlay music to end", "في انتظار انتهاء موسيقى CarPlay", true),
            Row(wanted.copy(gate = Gate.CARPLAY_MUSIC, pauseFailed = true), "Pause CarPlay music first", "أوقف موسيقى CarPlay أولًا", true),
            Row(wanted.copy(focus = Focus.CHECKING), "Paused for a moment", "توقّف مؤقت", false),
            Row(wanted.copy(online = false), "Waiting for internet", "في انتظار الإنترنت", false),
            Row(wanted.copy(gate = Gate.OTHER_SOUND), "Waiting for other sound to end", "في انتظار انتهاء صوت آخر", false),
            Row(wanted.copy(gate = Gate.CARPLAY_PAUSE), "Pausing CarPlay music", "جارٍ إيقاف موسيقى CarPlay", false),
            Row(held.copy(voice = call), "Paused for a call or assistant", "توقّف مؤقت لمكالمة أو مساعد صوتي", false),
            Row(held.copy(voice = VoiceSnapshot(guidance = true)), "Paused for directions", "توقّف مؤقت لإرشادات الطريق", false),
            Row(wanted.copy(focus = Focus.LOST_FOR_NOW), "Paused for a moment", "توقّف مؤقت", false),
            Row(wanted.copy(focus = Focus.LOST_FOR_NOW, needsTap = true), "Paused. Tap Play to go on", "توقّف مؤقت. اضغط «تشغيل» للمتابعة", true),
            Row(held.copy(player = PlayerPhase.RETRY_WAIT), "No sound from the station. Trying again", "لا يصل البث. جارٍ المحاولة مرة أخرى", false),
            Row(held.copy(player = PlayerPhase.CONNECTING), "Connecting", "جارٍ الاتصال", false),
            Row(held.copy(player = PlayerPhase.PLAYING), "Live", "مباشر", false),
        ).forEach { (state, inEnglish, inArabic, play) ->
            assertEquals(inEnglish, english.state(state))
            assertEquals(inArabic, arabic.state(state))
            assertEquals(inEnglish, play, english.offersPlay(state))
        }
    }

    private data class Row(val state: RadioState, val english: String, val arabic: String, val play: Boolean)

    @Test fun noTextIsMissingInArabic() {
        val sameInBoth = setOf("app_name") // checked below by its value
        R.string::class.java.fields.filter { it.name in ownStrings() }.forEach { field ->
            val id = field.getInt(null)
            val same = english.context.getString(id) == arabic.context.getString(id)
            assertFalse("${field.name} is not translated", same && field.name !in sameInBoth)
        }
        assertEquals("إذاعة القرآن الكريم", arabic.appName)
        assertEquals("Quran Radio", english.appName)
    }

    /** The app's own string names, read from its source, so that library strings are left out. */
    private fun ownStrings(): Set<String> = Regex("<string name=\"(\\w+)\"")
        .findAll(java.io.File("src/main/res/values/strings.xml").readText())
        .map { it.groupValues[1] }.toSet().also { assertTrue(it.size > 70) }

    @Test fun datesInBothLanguagesWithLatinDigits() {
        val day = LocalDate.parse("2026-12-24")
        assertEquals("Thu 24 December", english.shortDate(day))
        assertEquals("الخميس 24 ديسمبر", arabic.shortDate(day))
        assertEquals("15 Rajab 1448", english.hijri(day))
        assertEquals("15 رجب 1448", arabic.hijri(day))
        assertEquals("1 Ramadan 1448", english.hijri(LocalDate.parse("2027-02-08")))
    }

    private val evening = Programme(
        "أ", null, LocalDateTime.parse("2026-12-24T17:00"), LocalDateTime.parse("2026-12-24T17:27"),
    )

    @Test fun timesAreInTheCarsZoneAndStayInOnePiece() {
        ShadowSettings.set24HourTimeFormat(true)
        val car = RadioTexts.of(testContext(), AppLanguage.ARABIC, riyadh)
        assertEquals("\u206618:00 – 18:27\u2069", car.range(evening))
    }

    @Test fun timesFollowTheTwelveHourSetting() {
        ShadowSettings.set24HourTimeFormat(false)
        assertEquals("6:00 PM", RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh).startOf(evening))
        assertTrue(RadioTexts.of(testContext(), AppLanguage.ARABIC, riyadh).startOf(evening).startsWith("6:00 "))
        val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh)
        assertEquals("\u20666:00 – 6:27 PM\u2069", texts.range(evening))
        val overNoon = evening.copy(startCairo = LocalDateTime.parse("2026-12-24T10:30"))
        assertEquals("\u206611:30 AM – 6:27 PM\u2069", texts.range(overNoon))
        val sixInTheEvening = Instant.parse("2026-12-24T15:00:00Z")
        assertEquals("6:00", RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh).shortTime(sixInTheEvening))
    }

    @Test fun usage() {
        assertEquals("42 min", english.listening(Usage(sessionSeconds = 42 * 60 + 59)))
        assertEquals("1 h 5 min", english.listening(Usage(sessionSeconds = 65 * 60)))
        assertEquals("111 MB", english.data(111_900_000))
        assertEquals("1.2 GB", english.data(1_234_000_000))
    }

    @Test fun wholeNumbersHaveNoPointZero() {
        assertEquals("1 h", english.listening(Usage(sessionSeconds = 60 * 60)))
        assertEquals("1 GB", english.data(1_000_000_000))
        assertEquals("1 غ.ب", arabic.data(1_000_000_000))
    }

    /** Minutes, then how much is left and how long until, in both languages. */
    @Test fun minutesAndHoursHaveTheirOwnWords() = listOf(
        Triple(1L, "1 min", "دقيقة" to "دقيقة"),
        Triple(2L, "2 min", "دقيقتان" to "دقيقتين"),
        Triple(3L, "3 min", "3 دقائق" to "3 دقائق"),
        Triple(17L, "17 min", "17 دقيقة" to "17 دقيقة"),
        Triple(60L, "1 h", "ساعة" to "ساعة"),
        Triple(102L, "1 h 42 min", "ساعة و42 دقيقة" to "ساعة و42 دقيقة"),
        Triple(122L, "2 h 2 min", "ساعتان ودقيقتان" to "ساعتين ودقيقتين"),
        Triple(185L, "3 h 5 min", "3 ساعات و5 دقائق" to "3 ساعات و5 دقائق"),
        Triple(671L, "11 h 11 min", "11 ساعة و11 دقيقة" to "11 ساعة و11 دقيقة"),
    ).forEach { (minutes, inEnglish, inArabic) ->
        val now = Instant.EPOCH
        val then = now.plusSeconds(minutes * 60)
        assertEquals("$inEnglish left", english.timeLeft(now, then))
        assertEquals("in $inEnglish", english.timeUntil(now, then))
        assertEquals("باقي ${inArabic.first}", arabic.timeLeft(now, then))
        assertEquals("بعد ${inArabic.second}", arabic.timeUntil(now, then))
    }

    @Test fun startedMinutesCountAsWhole() {
        val now = Instant.EPOCH
        assertEquals("2 min left", english.timeLeft(now, now.plusSeconds(61)))
        assertEquals("1 min left", english.timeLeft(now, now.plusMillis(300)))
    }

    @Test fun theLastPositionSaysWhereItComesFrom() {
        ShadowSettings.set24HourTimeFormat(true)
        val english = RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh)
        val arabic = RadioTexts.of(testContext(), AppLanguage.ARABIC, riyadh)
        val gps = Position(24.71, 46.68, Instant.parse("2026-12-24T22:30:00Z")) // already the next day in the car
        assertEquals("Last position: Fri 25 December 01:30", english.lastPosition(gps))
        assertEquals("آخر تحديد للموقع: الجمعة 25 ديسمبر 01:30", arabic.lastPosition(gps))
        val city = gps.copy(approximate = true, city = "Riyadh")
        assertEquals(
            "Last position: Fri 25 December 01:30, near \u2068Riyadh\u2069. Approximate, from the internet connection",
            english.lastPosition(city),
        )
        assertEquals(
            "آخر تحديد للموقع: الجمعة 25 ديسمبر 01:30، قرب \u2068Riyadh\u2069. موقع تقريبي من اتصال الإنترنت",
            arabic.lastPosition(city),
        )
        val noCity = gps.copy(approximate = true)
        assertEquals(
            "Last position: Fri 25 December 01:30. Approximate, from the internet connection",
            english.lastPosition(noCity),
        )
        assertEquals(
            "آخر تحديد للموقع: الجمعة 25 ديسمبر 01:30. موقع تقريبي من اتصال الإنترنت", arabic.lastPosition(noCity),
        )
    }

    /** The name comes from a server, so it is only ever text. */
    @Test fun aCityWithSignsOfAFormatIsShownAsItIs() {
        val place = Position(24.71, 46.68, Instant.EPOCH, approximate = true, city = "%1\$s %d %")
        assertTrue("near \u2068%1\$s %d %\u2069" in english.lastPosition(place))
    }

    @Test fun streams() {
        assertEquals("Official stream", english.stream(StreamSource.OFFICIAL))
        assertEquals("البث البديل", arabic.stream(StreamSource.RELAY))
    }

    @Test @Config(qualifiers = "ar") fun theLanguageFollowsAnArabicCar() {
        assertTrue(RadioTexts.of(testContext(), AppLanguage.SAME_AS_CAR, riyadh).rightToLeft)
        assertFalse(RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh).rightToLeft)
    }

    @Test @Config(qualifiers = "fr") fun anyOtherCarLanguageMeansEnglish() {
        val texts = RadioTexts.of(testContext(), AppLanguage.SAME_AS_CAR, riyadh)
        assertFalse(texts.rightToLeft)
        assertEquals("Stop", texts.stop)
    }
}
