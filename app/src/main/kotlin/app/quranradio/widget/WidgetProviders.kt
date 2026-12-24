// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import app.quranradio.boot.BootTrigger
import app.quranradio.graph
import app.quranradio.holdWhile

/** "Play", 2x1. */
class CompactWidget : RadioWidget()

/** "On air", 4x2. */
class WideWidget : RadioWidget()

abstract class RadioWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = holdWhile(context.graph) {
        redrawWidgets().join()
        bootStart.onTrigger(BootTrigger.WIDGET_UPDATE)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        holdWhile(context.graph) { redrawWidgets().join() }
}
