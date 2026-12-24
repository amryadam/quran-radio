// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat

/** Exists only so that Android can grant notification access. It reads nothing. */
class SessionAccessService : NotificationListenerService() {
    override fun onListenerConnected() = requestUnbind()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit

    companion object {
        fun component(context: Context) = ComponentName(context, SessionAccessService::class.java)

        fun granted(context: Context): Boolean =
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    }
}
