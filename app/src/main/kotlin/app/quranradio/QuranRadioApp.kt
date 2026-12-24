// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.app.Application
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.StrictMode
import android.os.UserManager

open class QuranRadioApp : Application() {
    /** A test puts a silent player into it. */
    protected open fun newGraph() = AppGraph(this)

    /** Not touched before the user is unlocked, because it needs normal storage. */
    val graph: AppGraph by lazy { newGraph().also(AppGraph::start) }

    private val unlocked get() = getSystemService(UserManager::class.java).isUserUnlocked

    /** What the widgets were drawn for. */
    private val shown = Configuration()

    override fun onCreate() {
        super.onCreate()
        shown.setTo(resources.configuration)
        if (BuildConfig.DEBUG) logSlowWork()
        // Corrects a state that a killed process left on the widgets.
        if (unlocked) graph.redrawWidgets()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val changed = shown.updateFrom(newConfig)
        if (changed and DRAWN_FOR != 0 && unlocked) graph.redrawWidgets()
    }

    /** Adds to Android's own rules: the log names all disk and network use on the main thread. */
    private fun logSlowWork() = StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy.Builder(StrictMode.getThreadPolicy())
            .detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build()
    )

    private companion object {
        /** The app chooses words, colours and what fits, so each of these needs a new drawing. */
        const val DRAWN_FOR = ActivityInfo.CONFIG_UI_MODE or ActivityInfo.CONFIG_LOCALE or
            ActivityInfo.CONFIG_FONT_SCALE or ActivityInfo.CONFIG_DENSITY or ActivityInfo.CONFIG_ORIENTATION
    }
}

val Context.graph: AppGraph get() = (applicationContext as QuranRadioApp).graph
