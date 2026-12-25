// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.quranradio.R
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.SettingsValues
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val CAR = "w1760dp-h656dp-land-mdpi" // what the car reports, without its bars

/**
 * Pictures of every screen, in both languages, by day and by night. The programme picture is drawn here.
 * Those that start with `car` have the size and density of the real car.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w1200dp-h480dp-land-hdpi")
class ScreenshotTest(private val language: AppLanguage, private val night: Boolean) {
    @get:Rule val compose = createComposeRule()
    private val arabic = language == AppLanguage.ARABIC
    private val texts by lazy { RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh")) }

    private val picture = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888).also {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val canvas = Canvas(it)
        canvas.drawColor(0xFF2E6E8E.toInt())
        paint.color = 0xFFE8D9A8.toInt()
        canvas.drawCircle(240f, 150f, 90f, paint)
    }.asImageBitmap()

    private val home by lazy {
        if (!arabic) fullHome else fullHome.copy(
            state = "مباشر", stateLine = "البث الرسمي · 42 دقيقة · نحو 111 م.ب", programmeLeft = "باقي 17 دقيقة",
            date = "الخميس 24 ديسمبر", hijri = "15 رجب 1448", prayer = Labelled("العصر", "14:51"),
            prayerTitle = "الصلاة التالية", prayerLeft = "باقي 31 دقيقة", sourceNote = "من جدول برامج الإذاعة",
            dial = fullHome.dial!!.copy(prayer = DialMark(51, "العصر")),
        )
    }

    private fun take(name: String, screen: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(if (night) "+night" else "+notnight")
        compose.setContent {
            PageFrame(texts, Palette(testContext()), screen)
        }
        val file = "${name}_${if (arabic) "ar" else "en"}_${if (night) "night" else "day"}.png"
        compose.onRoot().captureRoboImage("src/test/screens/$file")
    }

    private val actions = HomeActions({}, {}, {}, {}, {})

    @Test fun playing() = playing("main_playing")
    @Test fun waitingForCarPlayMusic() = waitingForCarPlayMusic("main_waiting")
    @Test fun withoutDetails() = withoutDetails("main_no_details")
    @Test fun programmeList() = programmeList("today")
    @Test fun settings() = settings("settings")
    @Test fun about() = about("about")
    @Test @Config(qualifiers = "w880dp-h360dp-land-hdpi") fun onALowScreen() =
        take("main_low") { HomeScreen(home, actions, picture) }

    @Test @Config(qualifiers = CAR) fun playingInTheCar() = playing("car_main_playing")
    @Test @Config(qualifiers = CAR) fun waitingForCarPlayMusicInTheCar() = waitingForCarPlayMusic("car_main_waiting")
    @Test @Config(qualifiers = CAR) fun withoutDetailsInTheCar() = withoutDetails("car_main_no_details")
    @Test @Config(qualifiers = CAR) fun programmeListInTheCar() = programmeList("car_today")
    @Test @Config(qualifiers = CAR) fun settingsInTheCar() = settings("car_settings")
    @Test @Config(qualifiers = CAR) fun aboutInTheCar() = about("car_about")

    private fun playing(name: String) = take(name) { HomeScreen(home, actions, picture) }

    private fun waitingForCarPlayMusic(name: String) = take(name) {
        HomeScreen(
            home.copy(
                state = texts[R.string.state_yielded], stateLine = texts[R.string.comes_back],
                live = false, offersPlay = true, offersStayStopped = true,
            ),
            actions, picture,
        )
    }

    private fun withoutDetails(name: String) = take(name) {
        HomeScreen(
            home.copy(
                programmeTitle = null, programmeNote = texts[R.string.schedule_not_available],
                pictureUrl = null, next = null, sourceNote = null, prayerPanel = PrayerPanel.ASK, prayer = null,
                prayerLeft = null, dial = home.dial!!.copy(blocks = emptyList(), prayer = null),
            ),
            actions,
        )
    }

    private fun programmeList(name: String) = take(name) {
        val names = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")
        val prayers = fullToday.prayers.mapIndexed { i, it -> if (arabic) it.copy(name = names[i]) else it }
        TodayScreen(fullToday.copy(prayers = prayers)) {}
    }

    private fun settings(name: String) = take(name) {
        SettingsScreen(
            SettingsState(SettingsValues(), PrayerMethod.UMM_AL_QURA, accessGranted = true, updateAvailable = true),
            SettingsActions({}, {}, {}, {}),
        )
    }

    private fun about(name: String) = take(name) {
        val card = if (arabic) {
            UpdateCard(
                texts.format(R.string.update_ready, "1.2"), texts[R.string.install_when_parked], null, null,
                UpdateTap.INSTALL, strong = true, showHelp = false,
            )
        } else {
            UpdateCard(
                texts.format(R.string.downloading, "1.2"), texts.progress(3_700_000, 6_100_000), null, 0.6f,
                UpdateTap.CANCEL, strong = false, showHelp = false,
            )
        }
        AboutScreen("1.1", card, null, AboutActions({}, {}, { "" }, {}, "", { "" }, {}))
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, night {1}")
        fun cases() = listOf(AppLanguage.ENGLISH, AppLanguage.ARABIC).flatMap { listOf(arrayOf<Any>(it, true), arrayOf<Any>(it, false)) }
    }
}
