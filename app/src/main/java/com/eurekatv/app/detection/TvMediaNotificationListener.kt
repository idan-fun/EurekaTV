package com.eurekatv.app.detection

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import com.eurekatv.app.data.ServiceStateStore
import java.lang.ref.WeakReference

data class NotificationMediaHint(
    val title: String,
    val subtitle: String,
    val description: String
)

class TvMediaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = WeakReference(this)
        ServiceStateStore.setNotificationListenerConnected(true)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        activeInstance = WeakReference(null)
        ServiceStateStore.setNotificationListenerConnected(false)
    }

    companion object {
        @Volatile
        private var activeInstance: WeakReference<TvMediaNotificationListener?> = WeakReference(null)

        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, TvMediaNotificationListener::class.java)

        fun isEnabled(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = componentName(context).flattenToString()
            return enabledListeners.split(':').any { entry ->
                entry.equals(target, ignoreCase = true) ||
                    ComponentName.unflattenFromString(entry) == componentName(context)
            }
        }

        /**
         * Reads active notification extras for a streaming package as a secondary metadata source
         * when apps (such as Netflix on certain Android TV builds) leave MediaMetadata sparse.
         */
        fun findMediaHintForPackage(packageName: String): NotificationMediaHint? {
            if (packageName.isBlank()) return null
            val service = activeInstance.get() ?: return null
            return try {
                val match = service.activeNotifications.orEmpty()
                    .firstOrNull { it.packageName.equals(packageName, ignoreCase = true) }
                    ?: return null
                val extras = match.notification?.extras ?: return null
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
                val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
                if (title.isBlank() && text.isBlank() && bigText.isBlank()) {
                    null
                } else {
                    NotificationMediaHint(
                        title = title,
                        subtitle = subText.ifBlank { text },
                        description = bigText.ifBlank { text }
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
