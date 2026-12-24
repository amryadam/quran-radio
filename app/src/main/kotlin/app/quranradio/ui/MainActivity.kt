// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.quranradio.audio.SessionAccessService
import app.quranradio.graph
import app.quranradio.radio.Media3StreamPlayer
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.RadioService
import app.quranradio.radio.StartKind
import app.quranradio.radio.StreamSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A plain screen for the first car check. Task 31 replaces it. */
class MainActivity : ComponentActivity() {
    private lateinit var facts: TextView
    private var relayBytes = 0L
    private val relay by lazy {
        Media3StreamPlayer(this, { true }, { relayBytes += it }) {
            if (it is RadioEvent.PlayerReady || it is RadioEvent.PlayerFailed) graph.log.add("Relay test: $it")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        facts = TextView(this).apply { textSize = 14f }
        val buttons = LinearLayout(this).apply {
            addView(button("Play") { RadioService.play(this@MainActivity, StartKind.DRIVER) })
            addView(button("Stop") { graph.controller.stop() })
            addView(button("Access page", ::openAccessPage))
            addView(button("Relay on") { relay.connect(StreamSource.RELAY) })
            addView(button("Relay off") { relay.disconnect() })
            addView(button("Clear log") { graph.log.clear() })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(buttons)
            addView(ScrollView(context).apply { addView(facts) })
        })
        lifecycleScope.launch {
            while (true) {
                if (graph.screenOpen.value) facts.text = describe()
                delay(1_000)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        graph.screenOpen.value = true
    }

    override fun onStop() {
        graph.screenOpen.value = false
        super.onStop()
    }

    override fun onDestroy() {
        relay.disconnect()
        super.onDestroy()
    }

    private fun button(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, (76 * resources.displayMetrics.density).toInt())
        setOnClickListener { action() }
    }

    private fun openAccessPage() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            graph.log.add("This car has no page for notification access")
        }
    }

    private suspend fun describe(): String {
        val screen = resources.configuration
        val light = when (screen.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
            Configuration.UI_MODE_NIGHT_YES -> "night"
            Configuration.UI_MODE_NIGHT_NO -> "day"
            else -> "not said"
        }
        val log = graph.log.read()
        return buildString {
            appendLine("${graph.texts().state(graph.controller.state.value)}, ${graph.controller.state.value.source}")
            appendLine("Notification access: ${SessionAccessService.granted(this@MainActivity)}")
            appendLine("Screen: ${screen.screenWidthDp} x ${screen.screenHeightDp} dp, ${screen.densityDpi} dpi")
            appendLine("Car mode: $light")
            appendLine("Schedule: ${graph.schedule.today.value?.items?.size ?: graph.schedule.status.value}")
            appendLine("Relay bytes: $relayBytes")
            append(log.lines().takeLast(200).asReversed().joinToString("\n"))
        }
    }
}
