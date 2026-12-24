// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.compose.runtime.RecomposeScope
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.tooling.CompositionObserver
import androidx.compose.runtime.tooling.ObservableComposition
import androidx.compose.runtime.tooling.setObserver
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The car is weak, so the main screen may work only for what changed. */
@OptIn(ExperimentalComposeRuntimeApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w1200dp-h480dp-land")
class RedrawTest {
    @get:Rule val compose = createComposeRule()
    private var model by mutableStateOf(fullHome)
    private var draws = 0
    private var parts = 0
    private val actions = HomeActions({}, {}, {}, {}, {})

    private val counter = object : CompositionObserver {
        override fun onScopeEnter(scope: RecomposeScope) { parts++ }
        override fun onBeginComposition(composition: ObservableComposition) = Unit
        override fun onReadInScope(scope: RecomposeScope, value: Any) = Unit
        override fun onScopeExit(scope: RecomposeScope) = Unit
        override fun onEndComposition(composition: ObservableComposition) = Unit
        override fun onScopeInvalidated(scope: RecomposeScope, value: Any?) = Unit
        override fun onScopeDisposed(scope: RecomposeScope) = Unit
    }

    private fun show() {
        val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, ZoneId.of("Asia/Riyadh"))
        val palette = Palette(testContext())
        compose.setContent {
            currentComposer.composition.setObserver(counter)
            RadioTheme(texts, palette) {
                Box(Modifier.drawWithContent { draws++; drawContent() }) { HomeScreen(model, actions) }
            }
        }
        compose.waitForIdle()
    }

    /** How many parts and drawings one change costs. */
    private fun cost(change: () -> Unit): Pair<Int, Int> {
        parts = 0
        draws = 0
        change()
        compose.waitForIdle()
        return parts to draws
    }

    @Test fun theSameTextsDrawNothing() {
        show()
        assertEquals(0 to 0, cost { model = model.copy() })
        assertEquals("a minute without news", 0 to 0, cost { compose.mainClock.advanceTimeBy(60_000) })
    }

    @Test fun aMinuteTouchesOnlyItsOwnTexts() {
        show()
        val all = parts
        val (minute, _) = cost { model = model.copy(programmeLeft = "16 min left") }
        assertTrue("$minute of $all", minute in 1..all / 3)
    }
}
