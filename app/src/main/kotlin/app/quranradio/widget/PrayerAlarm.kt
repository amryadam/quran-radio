// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.quranradio.graph
import app.quranradio.holdWhile
import java.time.Instant

/**
 * The app's only alarm. It redraws the prayer widget, also while the radio is stopped.
 * It is set only while such a widget is placed, and it never wakes the car.
 */
class PrayerAlarm(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val receiver = ComponentName(context, PrayerReceiver::class.java)
    private val intent = PendingIntent.getBroadcast(
        context, 4, Intent(context, PrayerReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    /** Sets the one alarm, or removes it when there is no widget to redraw. */
    fun plan(at: Instant?) {
        listen(at != null)
        when {
            at == null -> manager.cancel(intent)
            // The car needs no permission for an exact alarm. A newer Android may refuse one.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms() ->
                manager.set(AlarmManager.RTC, at.toEpochMilli(), intent)
            else -> manager.setExact(AlarmManager.RTC, at.toEpochMilli(), intent)
        }
    }

    /** Without a prayer widget the receiver is off, so a newly set clock does not wake the app. */
    private fun listen(on: Boolean) {
        val wanted =
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val packages = context.packageManager
        if (packages.getComponentEnabledSetting(receiver) == wanted) return
        packages.setComponentEnabledSetting(receiver, wanted, PackageManager.DONT_KILL_APP)
    }
}

/** Receives the alarm, and Android's word that the car's clock or time zone was set. */
class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        holdWhile(context.graph) { redrawWidgets().join() }
}
